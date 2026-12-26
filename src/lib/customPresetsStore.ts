import { useSyncExternalStore } from "react"
import {
    CAREER_SCENARIOS,
    CUSTOM_PRESET_SCHEMA_VERSION,
    MAX_PRESET_OVERRIDES_BYTES,
    MAX_TOTAL_CUSTOM_PRESETS,
    normalizePresetNameKey,
    resolveImportCommitPlan,
    sanitizeOverridesForExport,
    utf8ByteLength,
    type CareerScenario,
    type CustomPreset,
    type CustomPresetImportPlan,
    type CustomPresetOverrides,
    type ImportResolution,
    type ResolveCommitOptions,
} from "./customPresets"
import { databaseManager, type DatabaseCustomPreset } from "./database"
import { logErrorWithTimestamp } from "./logger"

export interface CustomPresetDbAdapter {
    isInitialized(): boolean
    initialize(): Promise<void>
    getAllCustomPresets(): Promise<DatabaseCustomPreset[]>
    getCustomPresetById(id: string): Promise<DatabaseCustomPreset | null>
    saveCustomPreset(row: DatabaseCustomPreset): Promise<void>
    commitCustomPresetBatch(batch: { toInsert: DatabaseCustomPreset[]; toUpdate: DatabaseCustomPreset[] }): Promise<void>
    deleteCustomPreset(id: string): Promise<void>
}

export interface CommitImportResult {
    added: number
    updated: number
    skipped: number
    inserted: CustomPreset[]
    updatedPresets: CustomPreset[]
}

const isCareerScenario = (scenario: string): scenario is CareerScenario => (CAREER_SCENARIOS as readonly string[]).includes(scenario)

function toDatabaseRow(preset: CustomPreset): DatabaseCustomPreset {
    const cleanOverrides = sanitizeOverridesForExport(preset.overrides)
    const serializedOverrides = JSON.stringify(cleanOverrides)
    const bytes = utf8ByteLength(serializedOverrides)
    if (bytes > MAX_PRESET_OVERRIDES_BYTES) {
        throw new Error(`Custom preset "${preset.name}" overrides exceed the ${MAX_PRESET_OVERRIDES_BYTES}-byte storage limit.`)
    }
    return {
        id: preset.id,
        schema_version: CUSTOM_PRESET_SCHEMA_VERSION,
        name: preset.name.trim().replace(/\s+/g, " "),
        name_key: normalizePresetNameKey(preset.name),
        trainee_name: preset.traineeName.trim(),
        scenario: preset.scenario,
        notes: preset.notes?.trim() ?? "",
        overrides: serializedOverrides,
        created_at: preset.createdAt,
        updated_at: preset.updatedAt,
    }
}

/**
 * Defensively deserializes one SQLite row into a `CustomPreset`.
 * If a single row on disk has corrupted JSON overrides, logs via `logErrorWithTimestamp` and
 * returns `null` so healthy presets still load cleanly.
 */
function fromDatabaseRow(row: DatabaseCustomPreset): CustomPreset | null {
    try {
        if (!row || typeof row.id !== "string" || row.id.trim() === "") {
            throw new Error("id column must be a non-empty string")
        }
        if (typeof row.name !== "string" || row.name.trim() === "") {
            throw new Error("name column must be a non-empty string")
        }
        if (typeof row.trainee_name !== "string") {
            throw new Error("trainee_name column must be a string")
        }
        if (typeof row.scenario !== "string") {
            throw new Error("scenario column must be a string")
        }
        if (typeof row.overrides !== "string") {
            throw new Error("overrides column must be a string")
        }
        if (typeof row.created_at !== "string" || typeof row.updated_at !== "string") {
            throw new Error("created_at and updated_at columns must be strings")
        }
        if (row.notes !== undefined && row.notes !== null && typeof row.notes !== "string") {
            throw new Error("notes column must be a string, null, or undefined")
        }
        const parsed = JSON.parse(row.overrides)
        if (!parsed || typeof parsed !== "object" || Array.isArray(parsed)) {
            throw new Error("overrides column is not a JSON object")
        }
        if (!isCareerScenario(row.scenario)) {
            throw new Error(`unsupported scenario "${row.scenario}"`)
        }
        return {
            id: row.id,
            schemaVersion: CUSTOM_PRESET_SCHEMA_VERSION,
            name: row.name,
            traineeName: row.trainee_name,
            scenario: row.scenario,
            ...(typeof row.notes === "string" && row.notes ? { notes: row.notes } : {}),
            overrides: parsed as CustomPresetOverrides,
            createdAt: row.created_at,
            updatedAt: row.updated_at,
        }
    } catch (error) {
        logErrorWithTimestamp(`[CustomPresetsStore] Skipping corrupted custom preset row "${row?.id ?? "unknown"}":`, error)
        return null
    }
}

export interface CustomPresetsStore {
    /** Hydrates the in-memory snapshot from SQLite and notifies subscribers. */
    hydrate(): Promise<CustomPreset[]>
    /** Reads fresh custom presets from SQLite, updates the reactive snapshot, and returns them. */
    getAll(): Promise<CustomPreset[]>
    /** Reads a single custom preset by ID from SQLite. */
    getById(id: string): Promise<CustomPreset | null>
    /** Saves (creates or updates) a single custom preset and refreshes the reactive snapshot. */
    save(preset: CustomPreset): Promise<CustomPreset>
    /** Deletes a custom preset by ID and refreshes the reactive snapshot. */
    delete(id: string): Promise<void>
    /** Resolves conflicts and commits an import plan in a single native SQLite transaction. */
    commitImportPlan(plan: CustomPresetImportPlan, resolutions?: Record<number, ImportResolution>, options?: ResolveCommitOptions): Promise<CommitImportResult>
    /** Reactive store subscription for `useSyncExternalStore`. */
    subscribe(listener: () => void): () => void
    /** Current in-memory snapshot for `useSyncExternalStore`. */
    getSnapshot(): readonly CustomPreset[]
    /** Whether the store has completed at least one successful read from SQLite. */
    isHydrated(): boolean
}

/**
 * Creates a reactive SQLite-backed custom presets store bound to `db`.
 * Production code uses the singleton `customPresetsStore`; unit tests inject a test `DatabaseManager`.
 */
export function createCustomPresetsStore(db: CustomPresetDbAdapter): CustomPresetsStore {
    let snapshot: CustomPreset[] = []
    let hydrated = false
    const listeners = new Set<() => void>()
    let mutationChain: Promise<unknown> = Promise.resolve()

    const runSerialized = <T>(work: () => Promise<T>): Promise<T> => {
        const next = mutationChain.then(work, work)
        mutationChain = next.then(
            () => undefined,
            () => undefined
        )
        return next
    }

    const emit = () => {
        listeners.forEach((listener) => listener())
    }

    const ensureDb = async () => {
        if (!db.isInitialized()) {
            await db.initialize()
        }
    }

    const loadAndPublish = async (): Promise<CustomPreset[]> => {
        await ensureDb()
        const rows = await db.getAllCustomPresets()
        const parsed: CustomPreset[] = []
        for (const row of rows) {
            const preset = fromDatabaseRow(row)
            if (preset) parsed.push(preset)
        }
        snapshot = parsed
        hydrated = true
        emit()
        return parsed
    }

    return {
        hydrate: loadAndPublish,

        getAll: loadAndPublish,

        getById: async (id: string): Promise<CustomPreset | null> => {
            await ensureDb()
            const row = await db.getCustomPresetById(id)
            return row ? fromDatabaseRow(row) : null
        },

        save: (preset: CustomPreset): Promise<CustomPreset> =>
            runSerialized(async () => {
                await ensureDb()
                const existing = await db.getCustomPresetById(preset.id)
                if (!existing) {
                    const current = await db.getAllCustomPresets()
                    if (current.length >= MAX_TOTAL_CUSTOM_PRESETS) {
                        throw new Error(`Maximum limit of ${MAX_TOTAL_CUSTOM_PRESETS} custom presets reached.`)
                    }
                }
                const row = toDatabaseRow(preset)
                await db.saveCustomPreset(row)
                await loadAndPublish()
                return fromDatabaseRow(row) ?? preset
            }),

        delete: (id: string): Promise<void> =>
            runSerialized(async () => {
                await ensureDb()
                await db.deleteCustomPreset(id)
                await loadAndPublish()
            }),

        commitImportPlan: (plan: CustomPresetImportPlan, resolutions: Record<number, ImportResolution> = {}, options: ResolveCommitOptions = {}): Promise<CommitImportResult> =>
            runSerialized(async () => {
                await ensureDb()
                const existing = await loadAndPublish()
                const commit = resolveImportCommitPlan(plan, existing, resolutions, options)
                if (!commit.ok) {
                    const detail = commit.errors[0]?.message ?? "Import plan could not be committed."
                    throw new Error(detail)
                }
                if (commit.toInsert.length > 0 || commit.toUpdate.length > 0) {
                    await db.commitCustomPresetBatch({
                        toInsert: commit.toInsert.map(toDatabaseRow),
                        toUpdate: commit.toUpdate.map(toDatabaseRow),
                    })
                    await loadAndPublish()
                }
                return {
                    added: commit.toInsert.length,
                    updated: commit.toUpdate.length,
                    skipped: commit.skipped,
                    inserted: commit.toInsert,
                    updatedPresets: commit.toUpdate,
                }
            }),

        subscribe: (listener: () => void) => {
            listeners.add(listener)
            return () => {
                listeners.delete(listener)
            }
        },

        getSnapshot: () => snapshot,

        isHydrated: () => hydrated,
    }
}

export const customPresetsStore = createCustomPresetsStore(databaseManager)

/** Reactive hook exposing the current custom presets stored in `settings.db`. */
export function useCustomPresets(): readonly CustomPreset[] {
    return useSyncExternalStore(customPresetsStore.subscribe, customPresetsStore.getSnapshot, customPresetsStore.getSnapshot)
}

/** Reactive hook reporting whether `customPresetsStore` has completed initial SQLite hydration. */
export function useCustomPresetsHydrated(): boolean {
    return useSyncExternalStore(customPresetsStore.subscribe, customPresetsStore.isHydrated, customPresetsStore.isHydrated)
}
