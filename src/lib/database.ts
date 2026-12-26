import { settingsDb, SettingsDb } from "./settingsDb"
import { startTiming } from "./performanceLogger"
import { logWithTimestamp, logErrorWithTimestamp } from "./logger"

// The schema for the database.
export interface DatabaseSettings {
    /** The unique identifier for the setting. */
    id: number
    /** The category of the setting. */
    category: string
    /** The key of the setting. */
    key: string
    /** The value of the setting. */
    value: string
    /** The timestamp of when the setting was last updated. */
    updated_at: string
}

export interface DatabaseRace {
    /** The unique identifier for the race. */
    id: number
    /** The key of the race. */
    key: string
    /** The name of the race. */
    name: string
    /** The date of the race. */
    date: string
    /** The race track of the race. */
    raceTrack: string
    /** The course of the race. */
    course: string | null
    /** The direction of the race. */
    direction: string
    /** The grade of the race. */
    grade: string
    /** The terrain of the race. */
    terrain: string
    /** The distance type of the race. */
    distanceType: string
    /** The distance of the race in meters. */
    distanceMeters: number
    /** The number of fans for the race. */
    fans: number
    /** The number of turns for the race. */
    turnNumber: number
    /** The formatted name of the race. */
    nameFormatted: string
}

export interface DatabaseRaceVenue {
    /** The key of the race this course is an alternate of. */
    raceKey: string
    /** The race list label of the alternate course. */
    nameFormatted: string
    /** The race track of the alternate course. */
    raceTrack: string
    /** The distance type of the alternate course. */
    distanceType: string
    /** The distance of the alternate course in meters. */
    distanceMeters: number
}

export interface DatabaseSkill {
    /** The unique identifier for the skill. */
    id: number
    /** The key of the skill. */
    key: string
    /** The skill ID. */
    skill_id: number
    /** The name of the skill. */
    name_en: string
    /** The description of the skill. */
    desc_en: string
    /** The icon ID of the skill. */
    icon_id: number
    /** The cost of the skill. */
    cost: number
    /** The evaluation point of the skill. */
    eval_pt: number
    /** The condition of the skill. */
    condition: string
    /** The precondition of the skill. */
    precondition: string
    /** Whether the skill is inherited. */
    inherited: boolean
    /** The community tier of the skill. */
    community_tier: number | null
    /** The upgrade of the skill. */
    upgrade: number | null
    /** The downgrade of the skill. */
    downgrade: number | null
}

export interface DatabaseProfile {
    /** The unique identifier for the profile. */
    id: number
    /** The name of the profile. */
    name: string
    /** The settings of the profile. */
    settings: string
    /** The timestamp of when the profile was created. */
    created_at: string
    /** The timestamp of when the profile was last updated. */
    updated_at: string
}

export interface DatabaseCustomPreset {
    /** Stable immutable custom preset identifier (`cp_...`). */
    id: string
    /** Schema version for forward migrations (currently 1). */
    schema_version: number
    /** Display name shown to the player. */
    name: string
    /** Normalized uniqueness key (`name.trim().replace(/\s+/g, " ").toLowerCase()`). */
    name_key: string
    /** Canonical in-game trainee identity. */
    trainee_name: string
    /** Canonical career scenario key. */
    scenario: string
    /** Optional short build note (`""` when absent). */
    notes: string
    /** Serialized JSON string of `CustomPresetOverrides`. */
    overrides: string
    /** ISO-8601 UTC creation timestamp. */
    created_at: string
    /** ISO-8601 UTC last-updated timestamp. */
    updated_at: string
}

/** Rows the queue put aside before it wrote a rotation trainee's preset over them: the player's own values. */
const OWN_SETTINGS_PREFIX = "own_"

/**
 * Database utility class for managing settings persistence with `SQLite`.
 * Stores settings as key-value pairs organized by category for efficient querying.
 */
export class DatabaseManager {
    private STRING_ONLY_SETTINGS = [
        "racingPlan",
        "racingPlanData",
        "appliedRacingSnapshot",
        "discordToken",
        "discordUserID",
        "hostInputPairingCode",
        "currentProfileName",
    ]
    private TABLE_SETTINGS = "settings"
    private TABLE_RACES = "races"
    private TABLE_RACE_VENUES = "race_venues"
    private TABLE_SKILLS = "skills"
    private TABLE_PROFILES = "profiles"
    private TABLE_CUSTOM_PRESETS = "custom_presets"

    private db: SettingsDb | null = null
    private isInitializing = false
    private initializationPromise: Promise<void> | null = null
    private isTransactionActive = false
    // Queued (not-yet-started) write operations. Each entry carries its caller's resolve/reject so
    // a failed or stalled writer REJECTS pending writes instead of abandoning their promises.
    private transactionQueue: {
        operation: () => Promise<any>
        resolve: (value: any) => void
        reject: (error: unknown) => void
    }[] = []
    // Set when a flush timeout declared the ACTIVE write stalled. While the stalled operation
    // is still (possibly) in flight, new writes fail fast instead of queueing behind the hang;
    // if the hung native call ever settles, its finally clears this and the writer is usable
    // again. Never force-reset: issuing ROLLBACK under a possibly-in-flight statement could
    // let a retry's transaction interleave with the old writer's statements (order corruption).
    private writerStalled = false

    /**
     * Serialize a value to a string for storage.
     * @param value - The value to serialize.
     * @returns The serialized string value.
     */
    private serializeValue(value: any): string {
        return typeof value === "string" ? value : JSON.stringify(value)
    }

    /**
     * Deserialize a value from a string, handling string-only settings.
     * @param key - The setting key to check if it should remain as a string.
     * @param value - The string value to deserialize.
     * @returns The deserialized value.
     */
    private deserializeValue(key: string, value: string): any {
        if (this.STRING_ONLY_SETTINGS.includes(key)) {
            return value
        }
        try {
            return JSON.parse(value)
        } catch {
            return value
        }
    }

    // ============================================================================
    // Initialization and Migration Methods
    // ============================================================================

    /**
     * Ensure the database is initialized, throwing an error if not.
     * @throws Error if database is not initialized.
     */
    private ensureInitialized(): void {
        if (!this.db) {
            throw new Error("Database not initialized")
        }
    }

    /**
     * Initialize the database and create tables if they don't exist.
     * @returns A promise that resolves when the database is initialized.
     */
    async initialize(): Promise<void> {
        const endTiming = startTiming("database_initialize", "database")

        // If already initializing, wait for the existing initialization to complete.
        if (this.isInitializing && this.initializationPromise) {
            logWithTimestamp("Database initialization already in progress, waiting...")
            endTiming({ status: "already_initializing" })
            return this.initializationPromise
        }

        // If already initialized, return immediately.
        if (this.db) {
            logWithTimestamp("Database already initialized, skipping...")
            endTiming({ status: "already_initialized" })
            return
        }

        this.isInitializing = true
        this.initializationPromise = this._performInitialization()

        try {
            await this.initializationPromise
            endTiming({ status: "success" })
        } finally {
            this.isInitializing = false
            this.initializationPromise = null
        }
    }

    /**
     * Perform the database initialization.
     * @returns A promise that resolves when the database is initialized.
     */
    private async _performInitialization(): Promise<void> {
        try {
            logWithTimestamp("Starting database initialization...")
            // The native SettingsDatabase owns the one connection to this file (write-ahead
            // logging, opened when the app process starts); this side only sends it statements.
            await settingsDb.open()
            this.db = settingsDb
            logWithTimestamp("Database opened successfully")

            // Create settings table.
            logWithTimestamp("Creating settings table...")
            await this.db.exec([
                `CREATE TABLE IF NOT EXISTS ${this.TABLE_SETTINGS} (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    category TEXT NOT NULL,
                    key TEXT NOT NULL,
                    value TEXT NOT NULL,
                    updated_at DATETIME DEFAULT CURRENT_TIMESTAMP,
                    UNIQUE(category, key)
                )`,
            ])
            logWithTimestamp("Settings table created successfully.")

            // Create races table.
            logWithTimestamp("Creating races table...")
            await this.db.exec([
                `CREATE TABLE IF NOT EXISTS ${this.TABLE_RACES} (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    key TEXT UNIQUE NOT NULL,
                    name TEXT NOT NULL,
                    date TEXT NOT NULL,
                    raceTrack TEXT NOT NULL,
                    course TEXT,
                    direction TEXT NOT NULL,
                    grade TEXT NOT NULL,
                    terrain TEXT NOT NULL,
                    distanceType TEXT NOT NULL,
                    distanceMeters INTEGER NOT NULL,
                    fans INTEGER NOT NULL,
                    turnNumber INTEGER NOT NULL,
                    nameFormatted TEXT NOT NULL
                )`,
            ])
            logWithTimestamp("Races table created successfully.")

            // Alternate courses a race can be drawn on. Its own table: the races table keeps one row per race and turn.
            await this.db.exec([
                `CREATE TABLE IF NOT EXISTS ${this.TABLE_RACE_VENUES} (
                    raceKey TEXT NOT NULL,
                    nameFormatted TEXT NOT NULL,
                    raceTrack TEXT NOT NULL,
                    distanceType TEXT NOT NULL,
                    distanceMeters INTEGER NOT NULL,
                    PRIMARY KEY (raceKey, nameFormatted)
                )`,
            ])

            // Create skills table.
            logWithTimestamp("Creating skills table...")
            // Two statements, one call: Android runs only a string's first statement, and exec runs
            // its elements in one transaction, so the table is never left dropped.
            await this.db.exec([
                `DROP TABLE IF EXISTS ${this.TABLE_SKILLS}`,
                `CREATE TABLE ${this.TABLE_SKILLS} (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    key TEXT UNIQUE NOT NULL,
                    skill_id INTEGER NOT NULL,
                    name_en TEXT NOT NULL,
                    desc_en TEXT NOT NULL,
                    icon_id INTEGER NOT NULL,
                    cost INTEGER NOT NULL,
                    eval_pt INTEGER NOT NULL,
                    condition TEXT NOT NULL,
                    precondition TEXT NOT NULL,
                    inherited BOOLEAN NOT NULL DEFAULT 0,
                    community_tier INTEGER,
                    upgrade INTEGER,
                    downgrade INTEGER
                )`,
            ])
            logWithTimestamp("Skills table created successfully.")

            // Create profiles table.
            logWithTimestamp("Creating profiles table...")
            await this.db.exec([
                `CREATE TABLE IF NOT EXISTS ${this.TABLE_PROFILES} (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    name TEXT UNIQUE NOT NULL,
                    settings TEXT NOT NULL,
                    created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
                    updated_at DATETIME DEFAULT CURRENT_TIMESTAMP
                )`,
            ])
            logWithTimestamp("Profiles table created successfully.")

            // Migrate existing profiles from old to new schema.
            await this.migrateProfilesSchema()

            // Create custom_presets table.
            logWithTimestamp("Creating custom_presets table...")
            await this.db.exec([
                `CREATE TABLE IF NOT EXISTS ${this.TABLE_CUSTOM_PRESETS} (
                    id TEXT PRIMARY KEY NOT NULL,
                    schema_version INTEGER NOT NULL DEFAULT 1,
                    name TEXT NOT NULL,
                    name_key TEXT NOT NULL,
                    trainee_name TEXT NOT NULL,
                    scenario TEXT NOT NULL,
                    notes TEXT NOT NULL DEFAULT '',
                    overrides TEXT NOT NULL,
                    created_at TEXT NOT NULL,
                    updated_at TEXT NOT NULL,
                    UNIQUE(name_key, scenario)
                )`,
            ])
            logWithTimestamp("Custom presets table created successfully.")

            // Create indexes for faster queries.
            logWithTimestamp("Creating indexes...")
            await this.db.exec([
                `CREATE INDEX IF NOT EXISTS idx_settings_category_key ON ${this.TABLE_SETTINGS}(category, key)`,
                `CREATE INDEX IF NOT EXISTS idx_races_turn_number ON ${this.TABLE_RACES}(turnNumber)`,
                `CREATE INDEX IF NOT EXISTS idx_races_name_formatted ON ${this.TABLE_RACES}(nameFormatted)`,
                `CREATE INDEX IF NOT EXISTS idx_race_venues_name_formatted ON ${this.TABLE_RACE_VENUES}(nameFormatted)`,
                `CREATE INDEX IF NOT EXISTS idx_skills_name_en ON ${this.TABLE_SKILLS}(name_en)`,
                `CREATE INDEX IF NOT EXISTS idx_profiles_name ON ${this.TABLE_PROFILES}(name)`,
                `CREATE INDEX IF NOT EXISTS idx_custom_presets_scenario ON ${this.TABLE_CUSTOM_PRESETS}(scenario)`,
                `CREATE INDEX IF NOT EXISTS idx_custom_presets_name_key ON ${this.TABLE_CUSTOM_PRESETS}(name_key)`,
            ])
            logWithTimestamp("Indexes created successfully.")

            logWithTimestamp("Database initialized successfully.")
        } catch (error) {
            logErrorWithTimestamp("Failed to initialize database:", error)
            this.db = null // Reset database on error.
            throw error
        }
    }

    /**
     * Migrate profiles table schema from old to new format (settings JSON).
     * @returns A promise that resolves when the profiles table is migrated.
     */
    private async migrateProfilesSchema(): Promise<void> {
        if (!this.db) {
            return
        }

        try {
            const tableInfo = await this.db.query<{ name: string; type: string }>(`PRAGMA table_info(${this.TABLE_PROFILES})`)
            const hasTrainingSettings = tableInfo.some((col) => col.name === "training_settings")
            const hasTrainingStatTarget = tableInfo.some((col) => col.name === "trainingStatTarget_settings")
            const hasSettings = tableInfo.some((col) => col.name === "settings")

            // If old columns exist and new column doesn't, migrate.
            if ((hasTrainingSettings || hasTrainingStatTarget) && !hasSettings) {
                logWithTimestamp("[DB] Migrating profiles table to new settings format...")

                // Create new table with settings column.
                await this.createProfilesMigrationTable()

                // Migrate existing data: combine training and training stat target settings into a single settings JSON.
                await this.migrateProfilesData(hasTrainingSettings, hasTrainingStatTarget)

                // Complete the migration by replacing the old table.
                await this.completeProfilesMigration()

                logWithTimestamp("[DB] Successfully migrated profiles table to new settings format.")
            }
        } catch (error) {
            // Allow app to continue even if migration fails.
            logErrorWithTimestamp("[DB] Failed to migrate profiles table:", error)
        }
    }

    /**
     * Create the new profiles table for migration.
     * @returns A promise that resolves when the new profiles table is created.
     */
    private async createProfilesMigrationTable(): Promise<void> {
        if (!this.db) {
            return
        }
        await this.db.exec([
            `CREATE TABLE IF NOT EXISTS ${this.TABLE_PROFILES}_new (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                name TEXT UNIQUE NOT NULL,
                settings TEXT NOT NULL,
                created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
                updated_at DATETIME DEFAULT CURRENT_TIMESTAMP
            )`,
        ])
    }

    /**
     * Migrate profiles data from old schema to new schema.
     * @param hasTrainingSettings - Whether the `training_settings` column exists.
     * @param hasTrainingStatTarget - Whether the `trainingStatTarget_settings` column exists.
     * @returns A promise that resolves when the profiles are migrated.
     */
    private async migrateProfilesData(hasTrainingSettings: boolean, hasTrainingStatTarget: boolean): Promise<void> {
        if (!this.db) {
            return
        }

        // Build json_object() dynamically based on which columns exist.
        const jsonObjectParts: string[] = []
        if (hasTrainingSettings) {
            jsonObjectParts.push("'training', json(training_settings)")
        }
        if (hasTrainingStatTarget) {
            jsonObjectParts.push("'trainingStatTarget', json(trainingStatTarget_settings)")
        }

        const jsonObjectSql = `json_object(${jsonObjectParts.join(", ")})`

        await this.db.exec([
            `INSERT INTO ${this.TABLE_PROFILES}_new (id, name, settings, created_at, updated_at)
            SELECT
                id,
                name,
                ${jsonObjectSql} as settings,
                created_at,
                updated_at
            FROM ${this.TABLE_PROFILES}`,
        ])
    }

    /**
     * Complete the profiles migration by replacing the old table with the new one.
     * @returns A promise that resolves when the migration is completed.
     */
    private async completeProfilesMigration(): Promise<void> {
        if (!this.db) {
            return
        }
        await this.db.exec([
            `DROP TABLE ${this.TABLE_PROFILES}`,
            `ALTER TABLE ${this.TABLE_PROFILES}_new RENAME TO ${this.TABLE_PROFILES}`,
            `CREATE INDEX IF NOT EXISTS idx_profiles_name ON ${this.TABLE_PROFILES}(name)`,
        ])
    }

    // ============================================================================
    // Settings Methods
    // ============================================================================

    /**
     * Save settings to database by category and key.
     * @param category - The category of the setting to save.
     * @param key - The key of the setting to save.
     * @param value - The value of the setting to save.
     * @param suppressLogging - Whether to suppress logging of the setting being saved.
     * @returns A promise that resolves when the setting is saved.
     */
    async saveSetting(category: string, key: string, value: any, suppressLogging: boolean = false): Promise<void> {
        const endTiming = startTiming("database_save_setting", "database")

        this.ensureInitialized()

        try {
            const valueString = this.serializeValue(value)
            if (!suppressLogging) {
                logWithTimestamp(`[DB] Saving setting: ${category}.${key} = ${valueString.substring(0, 100)}...`)
            }
            await this.db!.run(
                `INSERT OR REPLACE INTO ${this.TABLE_SETTINGS} (category, key, value, updated_at)
                 VALUES (?, ?, ?, CURRENT_TIMESTAMP)`,
                [category, key, valueString]
            )
            if (!suppressLogging) {
                logWithTimestamp(`[DB] Successfully saved setting: ${category}.${key}`)
            }
            endTiming({ status: "success", category, key })
        } catch (error) {
            logErrorWithTimestamp(`[DB] Failed to save setting ${category}.${key}:`, error)
            endTiming({ status: "error", category, key, error: error instanceof Error ? error.message : String(error) })
            throw error
        }
    }

    // ============================================================================
    // Utility Methods
    // ============================================================================

    /**
     * Execute a database operation with queue management to prevent concurrent operations.
     * Note: This is a queue system, not `SQLite` transactions. `SQLite` transactions are handled within the operations.
     * @param operation - The operation to execute.
     * @returns A promise that resolves when the operation is executed.
     */
    private async executeWithQueue<T>(operation: () => Promise<T>): Promise<T> {
        if (this.isTransactionActive && this.writerStalled) {
            // Fail-closed: the active writer was declared stalled. Queueing behind it
            // would hang this caller too; reject visibly and let the caller retry
            // after the writer recovers (or after an app restart).
            throw new Error("the settings writer is stalled; retry once it recovers or restart the app")
        }

        return new Promise((resolve, reject) => {
            this.transactionQueue.push({ operation, resolve, reject })
            if (!this.isTransactionActive) {
                void this.drainTransactionQueue()
            }
        })
    }

    private async drainTransactionQueue(): Promise<void> {
        if (this.isTransactionActive) return
        this.isTransactionActive = true
        try {
            while (this.transactionQueue.length > 0) {
                const next = this.transactionQueue.shift()!
                try {
                    const result = await next.operation()
                    // The writer settled, so it is provably alive again before any continuation runs.
                    this.writerStalled = false
                    next.resolve(result)
                } catch (error) {
                    this.writerStalled = false
                    // Reject every queued operation too: they were waiting behind a failed
                    // writer, and silently abandoning their promises hangs their callers.
                    this.rejectQueuedWrites(error instanceof Error ? error : new Error(String(error)))
                    next.reject(error)
                }
            }
        } finally {
            this.isTransactionActive = false
            this.writerStalled = false
        }
    }

    /**
     * Save multiple settings in a single transaction for better performance.
     * @param settings - The settings to save.
     * @returns A promise that resolves when the settings are saved.
     */
    async saveSettingsBatch(settings: { category: string; key: string; value: any }[]): Promise<void> {
        const endTiming = startTiming("database_save_settings_batch", "database")

        this.ensureInitialized()

        if (settings.length === 0) {
            endTiming({ status: "skipped", reason: "no_settings" })
            return
        }

        try {
            await this.executeWithQueue(async () => {
                logWithTimestamp(`[DB] Saving ${settings.length} settings in batch.`)

                // One native transaction: every row commits, or the whole batch rolls back.
                await this.db!.transaction([
                    {
                        sql: `INSERT OR REPLACE INTO ${this.TABLE_SETTINGS} (category, key, value, updated_at)
                         VALUES (?, ?, ?, CURRENT_TIMESTAMP)`,
                        rows: settings.map((setting) => [setting.category, setting.key, this.serializeValue(setting.value)]),
                    },
                    // The live row is the player's own again, so an older value put aside must not win at the next load.
                    {
                        sql: `DELETE FROM ${this.TABLE_SETTINGS} WHERE category = ? AND key = ?`,
                        rows: settings.filter((setting) => !/^rot[0-9]/.test(setting.category)).map((setting) => [OWN_SETTINGS_PREFIX + setting.category, setting.key]),
                    },
                ])

                logWithTimestamp(`[DB] Successfully saved ${settings.length} settings in batch.`)
            })

            endTiming({ status: "success", settingsCount: settings.length })
        } catch (error) {
            const settingsInfo = settings.length > 0 ? ` (${settings.length} settings: ${settings.map((s) => `${s.category}.${s.key}`).join(", ")})` : " (no settings)"
            logErrorWithTimestamp(`[DB] Failed to save settings batch${settingsInfo}:`, error)

            endTiming({ status: "error", settingsCount: settings.length, error: error instanceof Error ? error.message : String(error) })
            throw error
        }
    }

    /**
     * Load a specific setting from database.
     * @param category - The category of the setting to load.
     * @param key - The key of the setting to load.
     * @returns The value of the setting, or null if not found.
     */
    async loadSetting(category: string, key: string): Promise<any> {
        const endTiming = startTiming("database_load_setting", "database")
        this.ensureInitialized()

        try {
            const result = (await this.db!.query<DatabaseSettings>(`SELECT * FROM ${this.TABLE_SETTINGS} WHERE category = ? AND key = ?`, [category, key]))[0] ?? null

            if (!result) {
                endTiming({ status: "not_found", category, key })
                return null
            }

            const value = this.deserializeValue(key, result.value)
            endTiming({ status: "success", category, key })
            return value
        } catch (error) {
            logErrorWithTimestamp(`[DB] Failed to load setting ${category}.${key}:`, error)
            endTiming({ status: "error", category, key, error: error instanceof Error ? error.message : String(error) })
            throw error
        }
    }

    /**
     * Load all settings from database.
     * @returns A promise that resolves with a record of settings organized by category and key.
     */
    async loadAllSettings(): Promise<Record<string, Record<string, any>>> {
        const endTiming = startTiming("database_load_all_settings", "database")

        this.ensureInitialized()

        try {
            // Exclude trainee-rotation snapshot rows (`rot{i}_*`): written only here and consumed
            // only by the Kotlin queue. Loading them into the typed Settings object pollutes it with
            // synthetic `rot*` categories that buildRotationSnapshotRows then re-prefixes
            // (`rot0_` -> `rot0_rot0_` ...) — the runaway that ballooned settings.db to 319 MB / 72k
            // rows. Same GLOB as clearRotationSnapshots. `queueState` is excluded for the same
            // ownership reason: it is Kotlin-owned live queue state, and loading a bootstrap-time
            // snapshot into Settings let later RN saves clobber it mid-run (convertSettingsToBatch
            // carries the matching serialization gate).
            const results = await this.db!.query<DatabaseSettings>(`SELECT * FROM ${this.TABLE_SETTINGS} WHERE category NOT GLOB 'rot[0-9]*' AND category != 'queueState' ORDER BY category, key`)

            // During and after a rotation the live rows are a trainee's; the player's own values win.
            const isOwn = (row: DatabaseSettings) => row.category.startsWith(OWN_SETTINGS_PREFIX)
            const settings: Record<string, Record<string, any>> = {}
            for (const result of [...results.filter((row) => !isOwn(row)), ...results.filter(isOwn)]) {
                const category = isOwn(result) ? result.category.slice(OWN_SETTINGS_PREFIX.length) : result.category
                if (!settings[category]) {
                    settings[category] = {}
                }
                settings[category][result.key] = this.deserializeValue(result.key, result.value)
            }

            endTiming({ status: "success", totalSettings: results.length, categoriesCount: Object.keys(settings).length })
            return settings
        } catch (error) {
            logErrorWithTimestamp("[DB] Failed to load all settings:", error)
            endTiming({ status: "error", error: error instanceof Error ? error.message : String(error) })
            throw error
        }
    }

    // ============================================================================
    // Races Methods
    // ============================================================================

    /**
     * Save multiple races using prepared statements for better performance and security.
     * @param races - The races to save.
     * @returns A promise that resolves when the races are saved.
     */
    async saveRacesBatch(races: Omit<DatabaseRace, "id">[]): Promise<void> {
        const endTiming = startTiming("database_save_races_batch", "database")

        this.ensureInitialized()

        if (races.length === 0) {
            endTiming({ status: "skipped", reason: "no_races" })
            return
        }

        try {
            await this.executeWithQueue(async () => {
                logWithTimestamp(`[DB] Saving ${races.length} races using prepared statement.`)

                // One native transaction: every row commits, or the whole batch rolls back.
                await this.db!.transaction([
                    {
                        sql: `INSERT OR REPLACE INTO ${this.TABLE_RACES} (key, name, date, raceTrack, course, direction, grade, terrain, distanceType, distanceMeters, fans, turnNumber, nameFormatted)
                         VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)`,
                        rows: races.map((race) => [
                            race.key,
                            race.name,
                            race.date,
                            race.raceTrack,
                            race.course,
                            race.direction,
                            race.grade,
                            race.terrain,
                            race.distanceType,
                            race.distanceMeters,
                            race.fans,
                            race.turnNumber,
                            race.nameFormatted,
                        ]),
                    },
                ])

                logWithTimestamp(`[DB] Successfully saved ${races.length} races in batch.`)
            })

            endTiming({ status: "success", racesCount: races.length })
        } catch (error) {
            const racesInfo = races.length > 0 ? ` (${races.length} races: ${races.map((r) => `${r.name} (turn ${r.turnNumber})`).join(", ")})` : " (no races)"
            logErrorWithTimestamp(`[DB] Failed to save races batch${racesInfo}:`, error)

            endTiming({ status: "error", racesCount: races.length, error: error instanceof Error ? error.message : String(error) })
            throw error
        }
    }

    /**
     * Save the alternate courses of races in one native transaction.
     * @param venues - The alternate courses to save.
     * @returns A promise that resolves when the venues are saved.
     */
    async saveRaceVenuesBatch(venues: DatabaseRaceVenue[]): Promise<void> {
        this.ensureInitialized()
        if (venues.length === 0) return

        try {
            await this.executeWithQueue(async () => {
                await this.db!.transaction([
                    {
                        sql: `INSERT OR REPLACE INTO ${this.TABLE_RACE_VENUES} (raceKey, nameFormatted, raceTrack, distanceType, distanceMeters) VALUES (?, ?, ?, ?, ?)`,
                        rows: venues.map((venue) => [venue.raceKey, venue.nameFormatted, venue.raceTrack, venue.distanceType, venue.distanceMeters]),
                    },
                ])
                logWithTimestamp(`[DB] Successfully saved ${venues.length} race venues in batch.`)
            })
        } catch (error) {
            logErrorWithTimestamp(`[DB] Failed to save race venues batch (${venues.length} venues):`, error)
            throw error
        }
    }

    /**
     * Clear all races, and their alternate courses, from the database.
     * @returns A promise that resolves when the races are cleared.
     */
    async clearRaces(): Promise<void> {
        const endTiming = startTiming("database_clear_races", "database")

        this.ensureInitialized()

        try {
            await this.db!.exec([`DELETE FROM ${this.TABLE_RACES}`, `DELETE FROM ${this.TABLE_RACE_VENUES}`])
            logWithTimestamp("[DB] Successfully cleared all races.")
            endTiming({ status: "success" })
        } catch (error) {
            logErrorWithTimestamp("[DB] Failed to clear races:", error)
            endTiming({ status: "error", error: error instanceof Error ? error.message : String(error) })
            throw error
        }
    }

    // ============================================================================
    // Skills Methods
    // ============================================================================

    /**
     * Save multiple skills using prepared statements for better performance and security.
     * @param skills - The skills to save.
     * @returns A promise that resolves when the skills are saved.
     */
    async saveSkillsBatch(skills: Omit<DatabaseSkill, "id">[]): Promise<void> {
        const endTiming = startTiming("database_save_skills_batch", "database")

        this.ensureInitialized()

        if (skills.length === 0) {
            endTiming({ status: "skipped", reason: "no_skills" })
            return
        }

        try {
            await this.executeWithQueue(async () => {
                logWithTimestamp(`[DB] Saving ${skills.length} skills using prepared statement.`)

                // One native transaction: every row commits, or the whole batch rolls back.
                await this.db!.transaction([
                    {
                        sql: `INSERT OR REPLACE INTO ${this.TABLE_SKILLS} (key, skill_id, name_en, desc_en, icon_id, cost, eval_pt, condition, precondition, inherited, community_tier, upgrade, downgrade)
                         VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)`,
                        rows: skills.map((skill) => [
                            skill.key,
                            skill.skill_id,
                            skill.name_en,
                            skill.desc_en,
                            skill.icon_id,
                            skill.cost,
                            skill.eval_pt,
                            skill.condition,
                            skill.precondition,
                            skill.inherited,
                            skill.community_tier,
                            skill.upgrade,
                            skill.downgrade,
                        ]),
                    },
                ])

                logWithTimestamp(`[DB] Successfully saved ${skills.length} skills in batch.`)
            })

            endTiming({ status: "success", skillsCount: skills.length })
        } catch (error) {
            const skillsInfo = skills.length > 0 ? ` (${skills.length} skills: ${skills.map((s) => `${s.name_en} (id ${s.skill_id})`).join(", ")})` : " (no skills)"
            logErrorWithTimestamp(`[DB] Failed to save skills batch${skillsInfo}:\n`, error)

            endTiming({ status: "error", skillsCount: skills.length, error: error instanceof Error ? error.message : String(error) })
            throw error
        }
    }

    /**
     * Clear all skills from the database.
     * @returns A promise that resolves when the skills are cleared.
     */
    async clearSkills(): Promise<void> {
        const endTiming = startTiming("database_clear_skills", "database")

        this.ensureInitialized()

        try {
            await this.db!.run(`DELETE FROM ${this.TABLE_SKILLS}`)
            logWithTimestamp("[DB] Successfully cleared all skills.")
            endTiming({ status: "success" })
        } catch (error) {
            logErrorWithTimestamp("[DB] Failed to clear skills:", error)
            endTiming({ status: "error", error: error instanceof Error ? error.message : String(error) })
            throw error
        }
    }

    /**
     * Check if the database is properly initialized.
     * @returns True if the database is initialized, false otherwise.
     */
    isInitialized(): boolean {
        return this.db !== null
    }

    /**
     * Clear the transaction queue and reset transaction state (for error recovery).
     */
    /** Reject and drop every QUEUED (not-yet-started) write operation. */
    private rejectQueuedWrites(error: Error): void {
        const queued = this.transactionQueue.splice(0)
        for (const op of queued) {
            op.reject(error)
        }
    }

    /**
     * Fail-closed handling for a stalled settings writer, called when the Start barrier's
     * flush times out.
     *
     * The write queue serializes every batch behind a single `isTransactionActive` flag with
     * no stall ceiling; after a bot-service session the underlying writer has been observed to
     * stop making progress. This does NOT force-reset that shared state: the hung operation
     * still owns the native transaction, and issuing ROLLBACK (or clearing the active flag)
     * while its statements may still be in flight would let a retry's new transaction
     * interleave with the old writer's statements -- database-order corruption to save a
     * button press. Instead: reject every queued write (their callers see the failure), and
     * mark the writer stalled so new writes fail fast rather than hang. If the stalled native
     * call ever settles, its own finally clears the marker and the writer is usable again;
     * until then Start stays blocked with a visible, retryable error.
     */
    async failStalledWriter(reason: string): Promise<void> {
        if (this.isTransactionActive) {
            this.writerStalled = true
            logErrorWithTimestamp(`[DB] Settings writer marked stalled (fail-closed, no forced reset): ${reason}`)
        }
        this.rejectQueuedWrites(new Error(reason))
    }

    /**
     * Read every settings row in ONE statement, returning the RAW stored value strings keyed
     * "category.key". Used by the Start barrier's read-back: a single SELECT is one consistent
     * SQLite snapshot, so a commit landing mid-read-back can never produce a mixed old/new row
     * set -- and raw strings are exactly the storage form the barrier hashes on both sides
     * (deserializing here would re-introduce the parse asymmetry for strings that look like
     * JSON, e.g. appliedRacingSnapshot). Excludes the Kotlin-owned rot-snapshot and queueState
     * categories, mirroring loadAllSettings.
     */
    async loadSettingsRowsSnapshot(): Promise<Record<string, string>> {
        const endTiming = startTiming("database_load_settings_snapshot", "database")
        this.ensureInitialized()
        try {
            const results = await this.db!.query<DatabaseSettings>(`SELECT category, key, value FROM ${this.TABLE_SETTINGS} WHERE category NOT GLOB 'rot[0-9]*' AND category != 'queueState'`)
            const rows: Record<string, string> = {}
            for (const result of results) {
                rows[`${result.category}.${result.key}`] = result.value
            }
            endTiming({ status: "success", rowCount: results.length })
            return rows
        } catch (error) {
            endTiming({ status: "error", error: error instanceof Error ? error.message : String(error) })
            throw error
        }
    }

    // ============================================================================
    // Profiles Methods
    // ============================================================================

    /**
     * Get all profiles from the database.
     * @returns A promise that resolves with an array of all profiles.
     */
    async getAllProfiles(): Promise<DatabaseProfile[]> {
        const endTiming = startTiming("database_get_all_profiles", "database")

        this.ensureInitialized()

        try {
            const results = await this.db!.query<DatabaseProfile>(`SELECT * FROM ${this.TABLE_PROFILES} ORDER BY name`)
            endTiming({ status: "success", totalProfiles: results.length })
            return results
        } catch (error) {
            logErrorWithTimestamp("[DB] Failed to load all profiles:", error)
            endTiming({ status: "error", error: error instanceof Error ? error.message : String(error) })
            throw error
        }
    }

    /**
     * Get a single profile by ID.
     * @param id - The ID of the profile to load.
     * @returns A promise that resolves with the profile of the given ID, or null if not found.
     */
    async getProfile(id: number): Promise<DatabaseProfile | null> {
        const endTiming = startTiming("database_get_profile", "database")

        this.ensureInitialized()

        try {
            const result = (await this.db!.query<DatabaseProfile>(`SELECT * FROM ${this.TABLE_PROFILES} WHERE id = ?`, [id]))[0] ?? null
            endTiming({ status: "success", found: !!result })
            return result || null
        } catch (error) {
            logErrorWithTimestamp(`[DB] Failed to load profile ${id}:`, error)
            endTiming({ status: "error", error: error instanceof Error ? error.message : String(error) })
            throw error
        }
    }

    /**
     * Save a profile (create or update).
     * @param profile - The profile to save.
     * @returns A promise that resolves with the ID of the saved profile.
     */
    async saveProfile(profile: { id?: number; name: string; settings: any }): Promise<number> {
        const endTiming = startTiming("database_save_profile", "database")

        this.ensureInitialized()

        try {
            const settingsJson = JSON.stringify(profile.settings)

            if (profile.id) {
                // Update existing profile.
                logWithTimestamp(`[DB] Updating profile: ${profile.name} (id: ${profile.id})`)
                try {
                    await this.db!.run(
                        `UPDATE ${this.TABLE_PROFILES} 
                         SET name = ?, settings = ?, updated_at = CURRENT_TIMESTAMP 
                         WHERE id = ?`,
                        [profile.name, settingsJson, profile.id]
                    )
                    logWithTimestamp(`[DB] Successfully updated profile: ${profile.name}`)
                    endTiming({ status: "success", profileId: profile.id, isUpdate: true })
                    return profile.id
                } catch (updateError: any) {
                    // If UNIQUE constraint error and name hasn't changed, check if it's the same profile.
                    if (updateError?.message?.includes("UNIQUE constraint")) {
                        // Check if this profile already has this name (name wasn't actually changed).
                        const existingProfile = await this.getProfile(profile.id)
                        if (existingProfile && existingProfile.name === profile.name) {
                            // Name is the same, just update settings.
                            await this.db!.run(
                                `UPDATE ${this.TABLE_PROFILES} 
                                 SET settings = ?, updated_at = CURRENT_TIMESTAMP 
                                 WHERE id = ?`,
                                [settingsJson, profile.id]
                            )
                            logWithTimestamp(`[DB] Successfully updated profile settings: ${profile.name}`)
                            endTiming({ status: "success", profileId: profile.id, isUpdate: true })
                            return profile.id
                        }
                    }
                    throw updateError
                }
            } else {
                // Create new profile.
                logWithTimestamp(`[DB] Creating profile: ${profile.name}`)
                const result = await this.db!.run(
                    `INSERT INTO ${this.TABLE_PROFILES} (name, settings, created_at, updated_at) 
                     VALUES (?, ?, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)`,
                    [profile.name, settingsJson]
                )
                const profileId = result.lastInsertRowId
                logWithTimestamp(`[DB] Successfully created profile: ${profile.name} (id: ${profileId})`)
                endTiming({ status: "success", profileId, isUpdate: false })
                return profileId
            }
        } catch (error) {
            logErrorWithTimestamp(`[DB] Failed to save profile ${profile.name}:`, error)
            endTiming({ status: "error", profileName: profile.name, error: error instanceof Error ? error.message : String(error) })
            throw error
        }
    }

    /**
     * Delete a profile by ID.
     * @param id - The ID of the profile to delete.
     * @returns A promise that resolves when the profile is deleted.
     */
    async deleteProfile(id: number): Promise<void> {
        const endTiming = startTiming("database_delete_profile", "database")

        this.ensureInitialized()

        try {
            logWithTimestamp(`[DB] Deleting profile with id: ${id}`)
            await this.db!.run(`DELETE FROM ${this.TABLE_PROFILES} WHERE id = ?`, [id])
            logWithTimestamp(`[DB] Successfully deleted profile with id: ${id}`)
            endTiming({ status: "success", profileId: id })
        } catch (error) {
            logErrorWithTimestamp(`[DB] Failed to delete profile ${id}:`, error)
            endTiming({ status: "error", profileId: id, error: error instanceof Error ? error.message : String(error) })
            throw error
        }
    }

    /**
     * Replace every stored profile with `profiles` in one transaction: the old rows are deleted and the
     * new ones inserted inside the same native transaction, so a reader never observes zero profiles, and a
     * name shared between an old and a new profile never collides (the old row is already gone within the
     * same transaction before the new one is inserted). On any failure the transaction rolls back and the
     * previous profiles are left exactly as they were.
     * @param profiles - The complete new profile set to store, replacing everything currently saved.
     * @returns A promise that resolves when the replacement has committed.
     */
    async replaceAllProfiles(profiles: { name: string; settings: any }[]): Promise<void> {
        const endTiming = startTiming("database_replace_all_profiles", "database")

        this.ensureInitialized()

        try {
            await this.executeWithQueue(async () => {
                logWithTimestamp(`[DB] Replacing all profiles with ${profiles.length} imported profile(s).`)

                // One native transaction: the delete and every insert commit together, or the old
                // profiles stay exactly as they were.
                await this.db!.transaction([
                    { sql: `DELETE FROM ${this.TABLE_PROFILES}`, rows: [[]] },
                    {
                        sql: `INSERT INTO ${this.TABLE_PROFILES} (name, settings, created_at, updated_at)
                         VALUES (?, ?, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)`,
                        rows: profiles.map((profile) => [profile.name, JSON.stringify(profile.settings)]),
                    },
                ])

                logWithTimestamp(`[DB] Successfully replaced all profiles with ${profiles.length} imported profile(s).`)
            })

            endTiming({ status: "success", profilesCount: profiles.length })
        } catch (error) {
            logErrorWithTimestamp(`[DB] Failed to replace all profiles (${profiles.length} imported profile(s)):`, error)

            endTiming({ status: "error", profilesCount: profiles.length, error: error instanceof Error ? error.message : String(error) })
            throw error
        }
    }

    /**
     * Get the current active profile name from settings.
     * @returns A promise that resolves with the current active profile name, or null if no profile is active.
     */
    async getCurrentProfileName(): Promise<string | null> {
        const endTiming = startTiming("database_get_current_profile_name", "database")
        this.ensureInitialized()

        try {
            const profileName = await this.loadSetting("misc", "currentProfileName")
            endTiming({ status: "success", profileName })
            return profileName || null
        } catch (error) {
            logErrorWithTimestamp("[DB] Failed to load current profile name:", error)
            endTiming({ status: "error", error: error instanceof Error ? error.message : String(error) })
            return null
        }
    }

    /**
     * Set the current active profile name in settings.
     * @param profileName - The name of the profile to set as active.
     * @returns A promise that resolves when the current active profile name is set or null if no profile is active.
     */
    async setCurrentProfileName(profileName: string | null): Promise<void> {
        const endTiming = startTiming("database_set_current_profile_name", "database")
        this.ensureInitialized()

        try {
            if (profileName) {
                await this.saveSetting("misc", "currentProfileName", profileName, true)
            } else {
                // Delete the setting if profileName is null.
                await this.db!.run(`DELETE FROM ${this.TABLE_SETTINGS} WHERE category = ? AND key = ?`, ["misc", "currentProfileName"])
            }
            endTiming({ status: "success", profileName })
        } catch (error) {
            logErrorWithTimestamp("[DB] Failed to save current profile name:", error)
            endTiming({ status: "error", error: error instanceof Error ? error.message : String(error) })
            throw error
        }
    }

    /**
     * Delete every trainee-rotation snapshot row (categories namespaced `rot{i}_...`).
     *
     * Run before re-writing the snapshots so a shrunk rotation list leaves no orphaned `rot{i}_*`
     * rows for indexes that no longer exist. GLOB `rot[0-9]*` matches only the synthetic snapshot
     * namespace — no real settings category begins with `rot` + a digit.
     */
    async clearRotationSnapshots(): Promise<void> {
        this.ensureInitialized()
        try {
            await this.db!.run(`DELETE FROM ${this.TABLE_SETTINGS} WHERE category GLOB 'rot[0-9]*'`)
        } catch (error) {
            logErrorWithTimestamp("[DB] Failed to clear rotation snapshots:", error)
            throw error
        }
    }

    // ============================================================================
    // Custom Presets Methods
    // ============================================================================

    /**
     * Load all stored custom presets ordered deterministically by normalized name and scenario.
     */
    async getAllCustomPresets(): Promise<DatabaseCustomPreset[]> {
        const endTiming = startTiming("database_get_all_custom_presets", "database")
        this.ensureInitialized()

        try {
            const results = await this.db!.query<DatabaseCustomPreset>(
                `SELECT * FROM ${this.TABLE_CUSTOM_PRESETS} ORDER BY name_key ASC, scenario ASC`
            )
            endTiming({ status: "success", totalCustomPresets: results.length })
            return results
        } catch (error) {
            logErrorWithTimestamp("[DB] Failed to load custom presets:", error)
            endTiming({ status: "error", error: error instanceof Error ? error.message : String(error) })
            throw error
        }
    }

    /**
     * Load a single custom preset row by its immutable ID.
     */
    async getCustomPresetById(id: string): Promise<DatabaseCustomPreset | null> {
        const endTiming = startTiming("database_get_custom_preset_by_id", "database")
        this.ensureInitialized()

        try {
            const result = (await this.db!.query<DatabaseCustomPreset>(`SELECT * FROM ${this.TABLE_CUSTOM_PRESETS} WHERE id = ?`, [id]))[0] ?? null
            endTiming({ status: "success", found: !!result })
            return result
        } catch (error) {
            logErrorWithTimestamp(`[DB] Failed to load custom preset ${id}:`, error)
            endTiming({ status: "error", error: error instanceof Error ? error.message : String(error) })
            throw error
        }
    }

    /**
     * Insert or update a single custom preset inside the serialized write queue.
     * Uses explicit UPDATE when `row.id` already exists (preserving `created_at`) and explicit
     * INSERT otherwise so `UNIQUE(name_key, scenario)` collisions fail closed instead of silently
     * replacing another row.
     */
    async saveCustomPreset(row: DatabaseCustomPreset): Promise<void> {
        const endTiming = startTiming("database_save_custom_preset", "database")
        this.ensureInitialized()

        try {
            await this.executeWithQueue(async () => {
                const existing = (await this.db!.query<DatabaseCustomPreset>(`SELECT id FROM ${this.TABLE_CUSTOM_PRESETS} WHERE id = ?`, [row.id]))[0] ?? null
                if (existing) {
                    await this.db!.run(
                        `UPDATE ${this.TABLE_CUSTOM_PRESETS}
                         SET schema_version = ?, name = ?, name_key = ?, trainee_name = ?, scenario = ?, notes = ?, overrides = ?, updated_at = ?
                         WHERE id = ?`,
                        [row.schema_version, row.name, row.name_key, row.trainee_name, row.scenario, row.notes, row.overrides, row.updated_at, row.id]
                    )
                } else {
                    await this.db!.run(
                        `INSERT INTO ${this.TABLE_CUSTOM_PRESETS} (id, schema_version, name, name_key, trainee_name, scenario, notes, overrides, created_at, updated_at)
                         VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)`,
                        [
                            row.id,
                            row.schema_version,
                            row.name,
                            row.name_key,
                            row.trainee_name,
                            row.scenario,
                            row.notes,
                            row.overrides,
                            row.created_at,
                            row.updated_at,
                        ]
                    )
                }
            })
            endTiming({ status: "success", id: row.id })
        } catch (error) {
            logErrorWithTimestamp(`[DB] Failed to save custom preset "${row.name}" (${row.id}):`, error)
            endTiming({ status: "error", id: row.id, error: error instanceof Error ? error.message : String(error) })
            throw error
        }
    }

    /**
     * Atomically commit a batch of custom preset updates and inserts in ONE native transaction.
     * Any failure rolls back the entire batch, leaving prior rows untouched.
     */
    async commitCustomPresetBatch(batch: { toInsert: DatabaseCustomPreset[]; toUpdate: DatabaseCustomPreset[] }): Promise<void> {
        const endTiming = startTiming("database_commit_custom_preset_batch", "database")
        this.ensureInitialized()

        if (batch.toInsert.length === 0 && batch.toUpdate.length === 0) {
            endTiming({ status: "skipped" })
            return
        }

        try {
            await this.executeWithQueue(async () => {
                for (const row of batch.toUpdate) {
                    const existing = await this.db!.query<{ id: string }>(`SELECT id FROM ${this.TABLE_CUSTOM_PRESETS} WHERE id = ?`, [row.id])
                    if (existing.length === 0) {
                        throw new Error(`Cannot update custom preset "${row.name}" (${row.id}): row no longer exists.`)
                    }
                }

                const steps: { sql: string; rows: (string | number | boolean | null)[][] }[] = []

                if (batch.toUpdate.length > 0) {
                    steps.push({
                        sql: `UPDATE ${this.TABLE_CUSTOM_PRESETS}
                              SET schema_version = ?, name = ?, name_key = ?, trainee_name = ?, scenario = ?, notes = ?, overrides = ?, updated_at = ?
                              WHERE id = ?`,
                        rows: batch.toUpdate.map((row) => [
                            row.schema_version,
                            row.name,
                            row.name_key,
                            row.trainee_name,
                            row.scenario,
                            row.notes,
                            row.overrides,
                            row.updated_at,
                            row.id,
                        ]),
                    })
                }

                if (batch.toInsert.length > 0) {
                    steps.push({
                        sql: `INSERT INTO ${this.TABLE_CUSTOM_PRESETS} (id, schema_version, name, name_key, trainee_name, scenario, notes, overrides, created_at, updated_at)
                              VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)`,
                        rows: batch.toInsert.map((row) => [
                            row.id,
                            row.schema_version,
                            row.name,
                            row.name_key,
                            row.trainee_name,
                            row.scenario,
                            row.notes,
                            row.overrides,
                            row.created_at,
                            row.updated_at,
                        ]),
                    })
                }

                await this.db!.transaction(steps)
                logWithTimestamp(`[DB] Committed custom preset batch: ${batch.toInsert.length} inserted, ${batch.toUpdate.length} updated.`)
            })
            endTiming({ status: "success", inserted: batch.toInsert.length, updated: batch.toUpdate.length })
        } catch (error) {
            logErrorWithTimestamp(`[DB] Failed to commit custom preset batch:`, error)
            endTiming({ status: "error", error: error instanceof Error ? error.message : String(error) })
            throw error
        }
    }

    /**
     * Delete a custom preset by ID inside the serialized write queue.
     */
    async deleteCustomPreset(id: string): Promise<void> {
        const endTiming = startTiming("database_delete_custom_preset", "database")
        this.ensureInitialized()

        try {
            await this.executeWithQueue(async () => {
                await this.db!.run(`DELETE FROM ${this.TABLE_CUSTOM_PRESETS} WHERE id = ?`, [id])
            })
            logWithTimestamp(`[DB] Deleted custom preset ${id}.`)
            endTiming({ status: "success", id })
        } catch (error) {
            logErrorWithTimestamp(`[DB] Failed to delete custom preset ${id}:`, error)
            endTiming({ status: "error", id, error: error instanceof Error ? error.message : String(error) })
            throw error
        }
    }
}

// Available as a singleton instance.
export const databaseManager = new DatabaseManager()
