import { useState, useEffect, useContext, useMemo, useRef, useCallback } from "react"
import { NativeModules } from "react-native"
import * as Application from "expo-application"
import * as FileSystem from "expo-file-system"
import * as Sharing from "expo-sharing"
import { startActivityAsync } from "expo-intent-launcher"
import { defaultSettings, Settings, BotStateContext } from "../context/BotStateContext"
import { databaseManager } from "../lib/database"
import { startTiming } from "../lib/performanceLogger"
import { logWithTimestamp, logErrorWithTimestamp } from "../lib/logger"
import { deepMerge, convertSettingsToBatch, applyMigrations, withBundledData, changedSettingsRows, rememberPersistedRows, PersistedSettingsRows, BUNDLED_DATA_KEYS } from "../lib/settingsUtils"
import { buildRotationSnapshotRows, BuildRotationResult } from "../lib/rotationSnapshots"
import { customPresetsStore } from "../lib/customPresetsStore"
import { LaunchBarrierResult, launchConfigIdentity, identityFromRows, verifyLaunchConfigPersisted } from "../lib/launchConfig"
import { performSettingsImport, ImportSettingsResult, ImportedProfile } from "../lib/settingsImport"
import { diagnosticRequest, markDiagnosticClearedByImport, requestDiagnostic } from "../lib/diagnosticLaunch"

/** Flush-stall ceiling for the Start barrier. Generous enough for a healthy write, short
 * enough that a stalled writer surfaces a retryable failure instead of a frozen Start. */
const LAUNCH_FLUSH_TIMEOUT_MS = 8000

export { deepMerge, convertSettingsToBatch, applyMigrations }

/** Replaced settings never keep a diagnostic selection; revoke it natively before the superseding save, as the Debug Settings toggle does. */
function revokeSupersededDiagnostic(launchId: string | null) {
    if (launchId !== null) NativeModules.StartModule.revokeDiagnosticLaunch(launchId).catch(() => NativeModules.StartModule.stop())
}

/**
 * Manages settings persistence using `SQLite` database.
 * @returns An object containing the state and functions for managing settings persistence.
 */
export const useSettingsManager = () => {
    // Track whether settings are currently being saved.
    const [isSaving, setIsSaving] = useState(false)
    const [migrationCompleted, setMigrationCompleted] = useState(false)

    const bsc = useContext(BotStateContext)

    // Ref to always track the latest settings, avoiding stale closure issues.
    const settingsRef = useRef<Settings>(bsc.settings)

    // Track whether the initial load from database has completed.
    const hasLoadedRef = useRef(false)

    // Debounce timer for auto-saving settings.
    const autoSaveTimerRef = useRef<ReturnType<typeof setTimeout> | null>(null)

    // Settings rows as last loaded or written. During a queue the bot copies each trainee slot into the
    // live rows while memory keeps the Home settings, so routine saves write only the rows changed since.
    const persistedRef = useRef<PersistedSettingsRows>({})

    // Keep the ref in sync with the latest settings.
    useEffect(() => {
        settingsRef.current = bsc.settings
    }, [bsc.settings])

    // Direct database operations.
    const isSQLiteInitialized = databaseManager.isInitialized()
    const isSQLiteSaving = false

    // Auto-load settings when SQLite is initialized.
    useEffect(() => {
        if (isSQLiteInitialized && !migrationCompleted) {
            logWithTimestamp("[SettingsManager] SQLite initialized and loading settings will be handled by bootstrap.")
            setMigrationCompleted(true)
        }
    }, [isSQLiteInitialized, migrationCompleted])

    const saveChangedSettings = useCallback(async (settings: Settings) => {
        const rows = changedSettingsRows(settings, persistedRef.current)
        if (rows.length === 0) return
        await databaseManager.saveSettingsBatch(rows)
        rememberPersistedRows(persistedRef.current, rows)
    }, [])

    // Auto-save settings to SQLite whenever they change, with debouncing.
    // Skips saving during initial load to avoid re-writing defaults back on startup.
    useEffect(() => {
        if (!hasLoadedRef.current || !isSQLiteInitialized) {
            return
        }

        // Clear any pending debounce timer.
        if (autoSaveTimerRef.current) {
            clearTimeout(autoSaveTimerRef.current)
        }

        // Debounce the save to batch rapid changes.
        autoSaveTimerRef.current = setTimeout(async () => {
            try {
                logWithTimestamp("[SettingsManager] Auto-saving settings to database...")
                await saveChangedSettings(settingsRef.current)
                logWithTimestamp("[SettingsManager] Auto-save completed.")
            } catch (error) {
                logErrorWithTimestamp(`[SettingsManager] Auto-save failed: ${error}`)
            }
        }, 500)

        return () => {
            if (autoSaveTimerRef.current) {
                clearTimeout(autoSaveTimerRef.current)
            }
        }
    }, [bsc.settings, isSQLiteInitialized, saveChangedSettings])

    /**
     * Save settings to `SQLite` database.
     * @param newSettings - The `Settings` object to save. If not provided, the current settings from the `BotStateContext` will be used.
     * @returns A promise that resolves when the settings are saved.
     */
    const saveSettings = async (newSettings?: Settings) => {
        const endTiming = startTiming("settings_manager_save_settings", "settings")

        setIsSaving(true)

        try {
            // Read from the ref to always get the latest settings.
            const localSettings: Settings = newSettings ? newSettings : settingsRef.current
            await saveChangedSettings(localSettings)
            endTiming({ status: "success", hasNewSettings: !!newSettings })
        } catch (error) {
            logErrorWithTimestamp(`Error saving settings: ${error}`)
            endTiming({ status: "error", error: error instanceof Error ? error.message : String(error) })
        } finally {
            setIsSaving(false)
        }
    }

    /**
     * Save settings immediately without debouncing (for background/exit saves).
     * @param newSettings - The `Settings` object to save. If not provided, the current settings from the `BotStateContext` will be used.
     * @returns A promise that resolves when the settings are saved.
     */
    const saveSettingsImmediate = async (newSettings?: Settings) => {
        // Skip auto/background saves until the initial load completes. Without this guard,
        // backgrounding the app during bootstrap (a multi-second window on every cold start)
        // batch-wrote settingsRef's still-default values over the user's entire database.
        if (!hasLoadedRef.current && !newSettings) {
            return
        }

        const endTiming = startTiming("settings_manager_save_settings_immediate", "settings")

        setIsSaving(true)

        try {
            // Read from the ref to always get the latest settings.
            const localSettings: Settings = newSettings ? newSettings : settingsRef.current
            // Ensure the DB is open before writing. initialize() is idempotent and awaits any in-flight init.
            await databaseManager.initialize()
            await saveChangedSettings(localSettings)
            endTiming({ status: "success", hasNewSettings: !!newSettings, immediate: true })
        } catch (error) {
            logErrorWithTimestamp(`Error saving settings immediately: ${error}`)
            endTiming({ status: "error", error: error instanceof Error ? error.message : String(error) })
        } finally {
            setIsSaving(false)
        }
    }

    /**
     * The Start persistence barrier: flush the pending settings write, read the persisted rows
     * back in ONE atomic snapshot, and verify they match the intended configuration. Returns ok
     * only when the intended preset is provably on disk. The caller launches BotService only on ok.
     *
     * `intended` defaults to the current in-memory settings (what the UI shows). The read-back
     * uses `loadSettingsRowsSnapshot` -- a single SELECT (one consistent SQLite snapshot, never
     * a row-by-row read a landing commit could interleave with) that returns RAW stored strings,
     * the same storage form the identity hashes on both sides. A stalled flush times out into a
     * fail-closed writer state (queued writes rejected, no forced reset of a possibly in-flight
     * transaction), and even a silently-failed write is caught because the read-back won't match.
     */
    // useCallback (only stable refs/module-level values used) so this stays a stable member of the
    // exposed API object, unlike the render-fresh sibling savers.
    const flushAndVerifyLaunchConfig = useCallback(async (intended?: Settings): Promise<LaunchBarrierResult> => {
        const endTiming = startTiming("settings_manager_launch_barrier", "settings")
        const target = intended ? intended : settingsRef.current
        const intendedIdentity = launchConfigIdentity(target)
        try {
            const result = await verifyLaunchConfigPersisted({
                intended: intendedIdentity,
                // Self-contained durable write (not the render-scoped saveSettingsImmediate closure,
                // so this callback can stay stable). initialize() is idempotent and awaits any
                // in-flight open; the batch awaits its own transaction commit.
                flush: async () => {
                    await databaseManager.initialize()
                    const rows = convertSettingsToBatch(target)
                    await databaseManager.saveSettingsBatch(rows)
                    rememberPersistedRows(persistedRef.current, rows)
                    // The intended content is now durably persisted; a still-pending debounced
                    // auto-save would only rewrite the same rows AFTER verification (or, worse,
                    // rewrite different rows if state changed). Cancel it so no settings write
                    // remains scheduled behind a passed barrier.
                    if (autoSaveTimerRef.current) {
                        clearTimeout(autoSaveTimerRef.current)
                        autoSaveTimerRef.current = null
                    }
                },
                readback: async () => identityFromRows(await databaseManager.loadSettingsRowsSnapshot()),
                recover: () => databaseManager.failStalledWriter("saving the preset did not finish in time (the settings writer stalled)"),
                timeoutMs: LAUNCH_FLUSH_TIMEOUT_MS,
                schedule: (fn, ms) => setTimeout(fn, ms),
                cancel: (t) => clearTimeout(t),
            })
            endTiming({ status: result.ok ? "passed" : "blocked", stage: result.stage })
            return result
        } catch (error) {
            // Never let an unexpected barrier error fall through to a launch.
            endTiming({ status: "error", error: error instanceof Error ? error.message : String(error) })
            return { ok: false, stage: "flush", reason: `barrier failed: ${error instanceof Error ? error.message : String(error)}`, intended: intendedIdentity, persisted: null }
        }
    }, [])

    /**
     * Load settings from `SQLite` database.
     * @param skipInitializationCheck - Whether to skip the SQLite initialization check.
     * @returns A promise that resolves when the settings are loaded.
     */
    const loadSettings = async (skipInitializationCheck: boolean = false) => {
        const timingName = skipInitializationCheck ? "settings_manager_load_settings_bootstrap" : "settings_manager_load_settings"
        const endTiming = startTiming(timingName, "settings")
        const context = skipInitializationCheck ? "during bootstrap" : ""

        try {
            // Wait for SQLite to be initialized (unless explicitly skipped).
            if (!skipInitializationCheck && !isSQLiteInitialized) {
                logWithTimestamp("[SettingsManager] Waiting for SQLite initialization...")
                endTiming({ status: "skipped", reason: "sqlite_not_initialized" })
                return
            }

            // Load from SQLite database.
            let newSettings: Settings = JSON.parse(JSON.stringify(defaultSettings))
            try {
                const dbSettings = await databaseManager.loadAllSettings()
                // Use deep merge to preserve nested default values without mutating defaultSettings.
                newSettings = deepMerge(newSettings, dbSettings as Partial<Settings>)
                logWithTimestamp(`[SettingsManager] Settings loaded from SQLite database ${context}.`)
            } catch (sqliteError) {
                logWithTimestamp(`[SettingsManager] Failed to load from SQLite ${context}, using defaults:`)
                console.warn(sqliteError)
            }

            const persisted: PersistedSettingsRows = {}
            rememberPersistedRows(persisted, convertSettingsToBatch(newSettings))

            // Apply all migrations to the settings.
            const { settings: migratedSettings, anyMigrated } = applyMigrations(newSettings)
            newSettings = migratedSettings

            // If any migration occurred, save the rows it changed. Never all of them: the app can be opened again during a rotation career, whose live rows are the trainee's.
            if (anyMigrated) {
                try {
                    const rows = changedSettingsRows(newSettings, persisted)
                    await databaseManager.saveSettingsBatch(rows)
                    rememberPersistedRows(persisted, rows)
                    logWithTimestamp("[SettingsManager] Saved migrated settings to database.")
                } catch (migrationSaveError) {
                    logErrorWithTimestamp("[SettingsManager] Error saving migrated settings:", migrationSaveError)
                }
            }

            persistedRef.current = persisted
            bsc.setSettings(newSettings)
            // Mark that the initial load has completed so auto-save can begin.
            hasLoadedRef.current = true
            logWithTimestamp(`[SettingsManager] Settings loaded and applied to context ${context}.`)
            logWithTimestamp(`[SettingsManager] Scenario value after load: "${newSettings.general.scenario}"`)
            endTiming({ status: "success", usedDefaults: newSettings === defaultSettings })
        } catch (error) {
            logErrorWithTimestamp(`[SettingsManager] Error loading settings${context}:`, error)
            bsc.setSettings(JSON.parse(JSON.stringify(defaultSettings)))
            bsc.setReadyStatus(false)
            endTiming({ status: "error", error: error instanceof Error ? error.message : String(error) })
        }
    }

    /**
     * Import settings from a JSON file.
     * @param fileUri - The URI/path to the JSON settings file.
     * @returns A promise that resolves with the imported settings and profiles.
     */
    const loadFromJSONFile = async (fileUri: string): Promise<{ settings: Settings; profiles?: { id: number; name: string; settings: any; created_at: string; updated_at: string }[] }> => {
        try {
            const data = await FileSystem.readAsStringAsync(fileUri)
            const parsed: any = JSON.parse(data)

            // Extract profiles if they exist.
            const profiles = parsed.profiles
            delete parsed.profiles

            // Parse as Settings and fix missing fields.
            const fixedSettings: Settings = fixSettings(parsed as Settings)

            logWithTimestamp("Settings imported from JSON file successfully.")
            return { settings: fixedSettings, profiles }
        } catch (error: any) {
            logErrorWithTimestamp(`Error reading settings from JSON file: ${error}`)
            throw error
        }
    }

    /**
     * Ensure all required `Settings` fields exist by filling missing ones with defaults.
     * @param decoded - The `Settings` object to fix.
     * @returns A `Settings` object with all required fields populated.
     */
    const fixSettings = (decoded: Settings): Settings => {
        const clonedDefaults: Settings = JSON.parse(JSON.stringify(defaultSettings))
        const merged = deepMerge(clonedDefaults, decoded as Partial<Settings>)
        // Apply all migrations to the settings.
        const { settings } = applyMigrations(merged)
        return settings
    }

    /**
     * Import settings from a JSON file and save to `SQLite`.
     *
     * Delegates the sequencing (read, save settings, replace profiles) to the pure, independently
     * testable `performSettingsImport`, wired to this hook's live database and context. Profiles are
     * replaced through `databaseManager.replaceAllProfiles`, a single transaction, so a failure there
     * leaves the previously saved profiles exactly as they were instead of a half-replaced or empty set.
     *
     * @param fileUri - The URI/path to the JSON settings file.
     * @returns A promise that resolves with the structured outcome (success, partial, or failure) and a
     *          player-safe message. Raw error text is logged but never returned.
     */
    const importSettings = async (fileUri: string): Promise<ImportSettingsResult> => {
        const endTiming = startTiming("settings_manager_import_settings", "settings")

        setIsSaving(true)
        try {
            const result = await performSettingsImport({
                readFile: async () => {
                    // Ensure database is initialized before saving.
                    logWithTimestamp("Ensuring database is initialized before saving...")
                    if (!isSQLiteInitialized) {
                        logWithTimestamp("Database not initialized, triggering initialization...")
                        await databaseManager.initialize()
                    }

                    const { settings: fileSettings, profiles } = await loadFromJSONFile(fileUri)
                    const importedSettings = withBundledData(fileSettings, settingsRef.current)

                    // Preserve the current Discord token: export strips it for privacy, so re-importing
                    // your own config would otherwise wipe it.
                    if (importedSettings.discord) {
                        importedSettings.discord.discordToken = settingsRef.current.discord?.discordToken ?? ""
                    }
                    if (importedSettings.debug) {
                        importedSettings.debug.hostInputPairingCode = settingsRef.current.debug?.hostInputPairingCode ?? ""
                    }

                    const sanitizedProfiles: ImportedProfile[] | undefined =
                        profiles && Array.isArray(profiles)
                            ? profiles.map((profile) => {
                                  if (profile.settings?.debug) {
                                      delete profile.settings.debug.hostInputPairingCode
                                  }
                                  return { name: profile.name, settings: profile.settings }
                              })
                            : undefined

                    return { settings: importedSettings, profiles: sanitizedProfiles }
                },
                saveSettings: async (settings) => {
                    // An import is never a selection: clear and revoke before the save, but report the import only once it is saved.
                    revokeSupersededDiagnostic(requestDiagnostic(null))
                    const clearedRevision = diagnosticRequest().revision
                    const rows = convertSettingsToBatch(settings)
                    await databaseManager.saveSettingsBatch(rows)
                    rememberPersistedRows(persistedRef.current, rows)
                    markDiagnosticClearedByImport(clearedRevision)
                },
                applySettings: (settings) => {
                    bsc.setSettings(settings)
                },
                hasActiveProfile: async () => {
                    try {
                        return (await databaseManager.getCurrentProfileName()) !== null
                    } catch (error) {
                        logErrorWithTimestamp("[SettingsManager] Error getting current profile name (continuing with import):", error)
                        return false
                    }
                },
                replaceAllProfiles: async (profiles) => {
                    await databaseManager.replaceAllProfiles(profiles)
                    logWithTimestamp(`[SettingsManager] Replaced all profiles with ${profiles.length} imported profile(s).`)
                },
                setActiveProfileName: async (name) => {
                    await databaseManager.setCurrentProfileName(name)
                    logWithTimestamp(`[SettingsManager] Set active profile to first imported profile: ${name}`)
                },
            })

            if (result.outcome === "success") {
                logWithTimestamp("Settings imported successfully.")
            } else {
                logErrorWithTimestamp(`Settings import ended with outcome "${result.outcome}": ${result.message}`)
            }

            endTiming({ status: result.outcome, fileUri, profilesImported: result.profilesImported })
            return result
        } catch (error) {
            // Safety net: performSettingsImport already catches its own steps, so this only fires on a
            // bug in the wiring above. Never let a raw error escape to the player.
            logErrorWithTimestamp("Error importing settings:", error)
            endTiming({ status: "error", fileUri, error: error instanceof Error ? error.message : String(error) })
            return { outcome: "failure", message: "Something went wrong while importing settings. Your previous settings were not changed.", profilesImported: 0 }
        } finally {
            setIsSaving(false)
        }
    }

    /**
     * Export current settings to a JSON file which includes stripping large fields.
     * @returns A promise that resolves with the file URI of the exported settings, or null if the export failed.
     */
    const exportSettings = async (): Promise<string | null> => {
        const endTiming = startTiming("settings_manager_export_settings", "settings")

        try {
            // Fetch all profiles from database.
            let profiles: { id: number; name: string; settings: any; created_at: string; updated_at: string }[] = []
            try {
                if (isSQLiteInitialized) {
                    const dbProfiles = await databaseManager.getAllProfiles()
                    profiles = dbProfiles.map((p) => ({
                        id: p.id,
                        name: p.name,
                        settings: JSON.parse(p.settings),
                        created_at: p.created_at,
                        updated_at: p.updated_at,
                    }))
                    for (const profile of profiles) {
                        if (profile.settings?.debug) {
                            delete profile.settings.debug.hostInputPairingCode
                        }
                    }
                    logWithTimestamp(`[SettingsManager] Exported ${profiles.length} profiles.`)
                }
            } catch (profileError) {
                logErrorWithTimestamp("[SettingsManager] Error exporting profiles (continuing with settings export):", profileError)
            }

            // Create export object with settings and profiles, excluding large data fields.
            const settingsForExport = JSON.parse(JSON.stringify(bsc.settings))

            // Remove unnecessary fields before export.
            for (const [category, key] of BUNDLED_DATA_KEYS) delete settingsForExport[category][key]
            delete settingsForExport.misc.formattedSettingsString
            delete settingsForExport.misc.currentProfileName

            // Remove sensitive Discord credentials from export.
            if (settingsForExport.discord) {
                delete settingsForExport.discord.discordToken
            }
            if (settingsForExport.debug) {
                delete settingsForExport.debug.hostInputPairingCode
            }

            const exportData = {
                ...settingsForExport,
                profiles: profiles.length > 0 ? profiles : undefined,
            }

            const jsonString = JSON.stringify(exportData, null, 4)

            // Create a temporary file name with timestamp.
            const timestamp = new Date().toISOString().replace(/[:.]/g, "-")
            const fileName = `UAA-settings-${timestamp}.json`
            const fileUri = FileSystem.documentDirectory + fileName

            // Write the settings to file.
            await FileSystem.writeAsStringAsync(fileUri, jsonString)

            logWithTimestamp(`Settings exported successfully to: ${fileUri}`)

            endTiming({ status: "success", fileName, fileSize: jsonString.length, profilesCount: profiles.length })
            return fileUri
        } catch (error) {
            logErrorWithTimestamp("Error exporting settings:", error)
            endTiming({ status: "error", error: error instanceof Error ? error.message : String(error) })
            return null
        }
    }

    /**
     * Open the app's data directory using Storage Access Framework or fallback to file explorer.
     * @returns A promise that resolves when the data directory is opened.
     */
    const openDataDirectory = async () => {
        const endTiming = startTiming("settings_manager_open_data_dir", "settings")
        // The applicationId (com.lhceist41.uma_auto_plus) differs from the Kotlin namespace, and
        // the hardcoded namespace here pointed every intent at a nonexistent data directory.
        const packageName = Application.applicationId ?? "com.lhceist41.uma_auto_plus"

        try {
            // Try Storage Access Framework first (recommended for Android 11+).
            try {
                await startActivityAsync("android.intent.action.OPEN_DOCUMENT_TREE", {
                    data: `content://com.android.externalstorage.documents/tree/primary%3AAndroid%2Fdata%2F${packageName}/files`,
                    flags: 1, // FLAG_GRANT_READ_URI_PERMISSION
                })

                endTiming({ status: "success", method: "saf" })
                return
            } catch (safError) {
                console.warn("SAF approach failed, trying fallback:", safError)
            }

            // Fallback: Try to open the data folder with the android.intent.action.VIEW Intent.
            try {
                await startActivityAsync("android.intent.action.VIEW", {
                    data: `/storage/emulated/0/Android/data/${packageName}/files`,
                    type: "resource/folder",
                })

                endTiming({ status: "success", method: "intent" })
                return
            } catch (folderError) {
                console.warn("Folder approach failed, trying file sharing:", folderError)
            }

            // Final fallback: Share the settings file directly.
            const settingsPath = FileSystem.documentDirectory + "settings.json"
            const fileInfo = await FileSystem.getInfoAsync(settingsPath)

            if (fileInfo.exists) {
                const isAvailable = await Sharing.isAvailableAsync()
                if (isAvailable) {
                    await Sharing.shareAsync(settingsPath, {
                        mimeType: "application/json",
                        dialogTitle: "Share Settings File",
                    })
                    endTiming({ status: "success", method: "share" })
                } else {
                    throw new Error("Sharing not available")
                }
            } else {
                throw new Error("Settings file not found")
            }
        } catch (error) {
            logErrorWithTimestamp(`Error opening app data directory: ${error}`)
            endTiming({ status: "error", error: error instanceof Error ? error.message : String(error) })
        }
    }

    /**
     * Reset settings to default values.
     * @returns A promise that resolves with a boolean indicating whether the reset was successful.
     */
    const resetSettings = async (): Promise<boolean> => {
        const endTiming = startTiming("settings_manager_reset_settings", "settings")

        try {
            setIsSaving(true)

            // Ensure database is initialized before saving.
            logWithTimestamp("Ensuring database is initialized before resetting...")
            if (!isSQLiteInitialized) {
                logWithTimestamp("Database not initialized, triggering initialization...")
                await databaseManager.initialize()
            }

            // Create a deep copy of default settings to avoid reference issues.
            const defaultSettingsCopy = withBundledData(JSON.parse(JSON.stringify(defaultSettings)), settingsRef.current)

            // Save default settings to SQLite database.
            revokeSupersededDiagnostic(requestDiagnostic(null))
            const rows = convertSettingsToBatch(defaultSettingsCopy)
            await databaseManager.saveSettingsBatch(rows)
            rememberPersistedRows(persistedRef.current, rows)

            // Update the current settings in context.
            bsc.setSettings(defaultSettingsCopy)
            bsc.setReadyStatus(false)

            logWithTimestamp("Settings reset to defaults successfully.")

            endTiming({ status: "success" })
            return true
        } catch (error) {
            logErrorWithTimestamp("Error resetting settings:", error)
            endTiming({ status: "error", error: error instanceof Error ? error.message : String(error) })
            return false
        } finally {
            setIsSaving(false)
        }
    }

    /**
     * Precompute and persist the per-trainee settings snapshots for a rotation queue.
     *
     * Builds each trainee's full merged settings (Home preset-apply semantics) from the live
     * settings, clears stale snapshots, then writes the `rot{i}_*` rows the Kotlin queue copies
     * into active settings at each switch boundary. Idempotent: when rotation is disabled or the
     * list is empty it just clears the snapshots and returns.
     *
     * @returns the entries whose preset could not be resolved (a config error to surface to the
     *          user), or null if persistence failed or the launch was cancelled.
     */
    const prepareTraineeRotation = async (mayPrepare: () => boolean): Promise<BuildRotationResult["missing"] | null> => {
        try {
            if (!mayPrepare()) return null
            const live = settingsRef.current
            const rq = live.runQueue
            // Always clear stale snapshots first so a disabled or shrunk rotation leaves nothing behind.
            await databaseManager.clearRotationSnapshots()
            if (!mayPrepare()) return null
            if (!rq?.enableTraineeRotation || !rq.traineeRotation?.length) {
                return []
            }
            const customPresets = await customPresetsStore.getAll()
            if (!mayPrepare()) return null
            const { rows, missing } = buildRotationSnapshotRows(live, rq.traineeRotation, customPresets)
            if (missing.length === 0 && rows.length > 0) {
                await databaseManager.saveSettingsBatch(rows)
                if (!mayPrepare()) return null
            }
            logWithTimestamp(`[SettingsManager] Prepared ${rq.traineeRotation.length} rotation snapshot(s): ${rows.length} rows, ${missing.length} unresolved.`)
            return missing
        } catch (error) {
            logErrorWithTimestamp(`[SettingsManager] Failed to prepare trainee rotation: ${error}`)
            return null
        }
    }

    return useMemo(
        () => ({
            saveSettings,
            saveSettingsImmediate,
            flushAndVerifyLaunchConfig,
            loadSettings,
            importSettings,
            exportSettings,
            resetSettings,
            openDataDirectory,
            prepareTraineeRotation,
            isSaving: isSaving || isSQLiteSaving,
        }),
        [saveSettings, saveSettingsImmediate, flushAndVerifyLaunchConfig, loadSettings, importSettings, exportSettings, resetSettings, openDataDirectory, prepareTraineeRotation, isSaving, isSQLiteSaving]
    )
}
