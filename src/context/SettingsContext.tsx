import React, { createContext, useContext, ReactNode } from "react"
import { useSettingsManager } from "../hooks/useSettingsManager"
import { LaunchBarrierResult } from "../lib/launchConfig"
import { BuildRotationResult } from "../lib/rotationSnapshots"
import { ImportSettingsResult } from "../lib/settingsImport"

/**
 * Context value interface for the Settings provider.
 * Exposes methods for persisting, importing, exporting, and resetting settings.
 */
interface SettingsContextType {
    /** Saves the current settings with optional debouncing. */
    saveSettings: (newSettings?: any) => Promise<void>
    /** Saves settings immediately without debouncing. */
    saveSettingsImmediate: (newSettings?: any) => Promise<void>
    /**
     * The Start persistence barrier: flush pending writes, read the launch-critical rows back
     * out of SQLite, and verify they match the intended configuration. The caller launches the
     * bot only when the result is `ok`.
     */
    flushAndVerifyLaunchConfig: (newSettings?: any) => Promise<LaunchBarrierResult>
    /** Loads settings from persistent storage. */
    loadSettings: (skipInitializationCheck?: boolean) => Promise<void>
    /** Imports settings from a file at the given URI. Returns the structured outcome (success, partial, or failure). */
    importSettings: (fileUri: string) => Promise<ImportSettingsResult>
    /** Exports current settings to a file. Returns the file path or null on failure. */
    exportSettings: () => Promise<string | null>
    /** Resets all settings to defaults. Returns true on success. */
    resetSettings: () => Promise<boolean>
    /** Opens the app's data directory in the device's file manager. */
    openDataDirectory: () => Promise<void>
    /**
     * Precomputes and persists the per-trainee settings snapshots for a rotation queue.
     * Returns the entries whose preset could not be resolved (config errors to surface), an
     * empty array when there is nothing to do, or null if persistence failed or the launch was cancelled.
     */
    prepareTraineeRotation: (mayPrepare: () => boolean) => Promise<BuildRotationResult["missing"] | null>
    /** Whether a save operation is currently in progress. */
    isSaving: boolean
}

const SettingsContext = createContext<SettingsContextType | undefined>(undefined)

interface SettingsProviderProps {
    /** The children of the provider. */
    children: ReactNode
}

/**
 * Provider component for the Settings context.
 * Wraps the useSettingsManager hook to provide settings persistence throughout the app.
 * @param children The children of the provider.
 * @returns The settings provider.
 */
export const SettingsProvider: React.FC<SettingsProviderProps> = ({ children }) => {
    const settingsManager = useSettingsManager()

    return <SettingsContext.Provider value={settingsManager}>{children}</SettingsContext.Provider>
}

/**
 * Hook to access the Settings context. Must be used within a SettingsProvider.
 * @returns The settings context value with save, load, import, export, and reset methods.
 */
export const useSettings = (): SettingsContextType => {
    const context = useContext(SettingsContext)
    if (context === undefined) {
        throw new Error("useSettings must be used within a SettingsProvider")
    }
    return context
}
