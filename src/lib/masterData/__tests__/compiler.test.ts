import { readFileSync, mkdirSync, mkdtempSync, writeFileSync, rmSync } from "node:fs"
import { execFileSync } from "node:child_process"
import { createHash } from "node:crypto"
import { tmpdir } from "node:os"
import { join } from "node:path"
import process from "node:process"
import { compileMasterData } from "../compiler.ts"
import { createMasterDataReader } from "../reader.ts"
import { COMPILER_VERSION } from "../types.ts"
import type { RawFamily, RawInput, MasterDataManifest } from "../types.ts"

// Jest runs with cwd = repo root (jest.config.js lives there). import.meta is unavailable under the
// babel/Hermes transform, so paths are resolved from cwd instead.
const REPO_ROOT = process.cwd()
const DATA_DIR = join(REPO_ROOT, "src/data")

// ---- Synthetic fixture builder ----

const CANONICAL_PATH: Record<RawFamily, string> = {
    skills: "src/data/skills.json",
    races: "src/data/races.json",
    characters: "src/data/characters.json",
    supports: "src/data/supports.json",
    scenarios: "src/data/scenarios.json",
    objectives: "src/data/character_objectives.json",
}

function skill(id: number, over: Record<string, unknown> = {}): Record<string, unknown> {
    return { id, name_en: `Skill${id}`, desc_en: "d", icon_id: 1, cost: 100, eval_pt: 90, condition: "order>=1", precondition: "", inherited: false, community_tier: null, upgrade: null, downgrade: null, ...over }
}
function race(name: string, turnNumber: number, over: Record<string, unknown> = {}): Record<string, unknown> {
    return { name, turnNumber, date: "Junior Class January, First Half", raceTrack: "Tokyo", course: null, direction: "Left", grade: "G1", terrain: "Turf", distanceType: "Mile", distanceMeters: 1600, fans: 5000, nameFormatted: "f", ...over }
}

/** A minimal but fully valid six-file dataset. `over` replaces a family's whole object. */
function six(over: Partial<Record<RawFamily, unknown>> = {}): RawInput[] {
    const base: Record<RawFamily, unknown> = {
        skills: { A: skill(1), B: skill(2, { upgrade: 1 }) },
        // "Marine Cup" appears at two turns => a bare-name collision by design.
        races: { r1: race("Marine Cup", 10), r2: race("Marine Cup", 20), r3: race("Derby", 10, { grade: "G1", distanceType: "Medium", distanceMeters: 2400 }) },
        characters: { C1: { name: "C1" } },
        supports: { S1: { name: "S1" } },
        scenarios: { SC1: { name: "SC1" } },
        objectives: { C1: { name: "C1", mandatoryRaces: [{ turn: 10, isChoice: false, options: [{ raceName: "Marine Cup" }] }] } },
    }
    const merged = { ...base, ...over }
    return (Object.keys(merged) as RawFamily[]).map((family) => ({ family, path: CANONICAL_PATH[family], bytes: JSON.stringify(merged[family]) }))
}

function raw(family: RawFamily, bytes: string): RawInput {
    return { family, path: CANONICAL_PATH[family], bytes }
}

// ---- Baseline ----

describe("compileMasterData - valid baseline", () => {
    it("compiles a valid dataset with the expected identities and exit code", () => {
        const r = compileMasterData(six())
        expect(r.ok).toBe(true)
        expect(r.artifacts).not.toBeNull()
        expect(r.stats.skillCompiledCount).toBe(2)
        expect(r.stats.uniqueSkillIdCount).toBe(2)
        expect(r.stats.raceCompiledCount).toBe(3)
        expect(r.stats.uniqueRaceKeyCount).toBe(3)
        expect(r.stats.distinctBareRaceNameCount).toBe(2) // Marine Cup + Derby
        expect(r.stats.bareNameCollisionCount).toBe(1) // one extra Marine Cup
        expect(r.stats.objectiveReferencesChecked).toBe(1)
        expect(r.stats.objectiveReferencesUnresolved).toBe(0)
        expect(r.exitCode).toBe(0)
        expect(r.manifest?.source).toHaveLength(6)
    })

    it("sorts skills by id and races by (turnNumber, name)", () => {
        const doc = JSON.parse(compileMasterData(six()).artifacts!.skills)
        expect(doc.skills.map((s: { id: number }) => s.id)).toEqual([1, 2])
        const races = JSON.parse(compileMasterData(six()).artifacts!.races).races
        expect(races.map((x: { name: string; turnNumber: number }) => `${x.name}@${x.turnNumber}`)).toEqual(["Derby@10", "Marine Cup@10", "Marine Cup@20"])
    })
})

// ---- Race fan payout curve (optional, backwards-compatible) ----

describe("compileMasterData - race fan payout curve", () => {
    // Isolate the race under test: empty objectives so nothing references the default races.
    const noObjectives = { C1: { name: "C1", mandatoryRaces: [] } }
    const racesOf = (races: Record<string, unknown>) =>
        JSON.parse(compileMasterData(six({ races, objectives: noObjectives })).artifacts!.races).races as Record<string, unknown>[]

    it("carries the full placement curve, order-sorted, when the raw race has it", () => {
        const withCurve = race("Curve Cup", 10, { fans: 500, fanPayoutsByPlace: [{ place: 3, fans: 125 }, { place: 1, fans: 500 }, { place: 2, fans: 200 }] })
        const races = racesOf({ r1: withCurve })
        expect(races).toHaveLength(1)
        expect(races[0].fanPayoutsByPlace).toEqual([{ place: 1, fans: 500 }, { place: 2, fans: 200 }, { place: 3, fans: 125 }])
        // The scalar first-place fans is unchanged and equals the curve's place-1 payout.
        expect(races[0].fans).toBe(500)
    })

    it("omits the curve for a race whose raw record predates the field (backwards-compatible)", () => {
        const races = racesOf({ r1: race("No Curve", 10) })
        expect(races[0]).not.toHaveProperty("fanPayoutsByPlace")
    })

    it("rejects a malformed payout curve (bad place) as a hard error", () => {
        const r = compileMasterData(six({ races: { r1: race("Bad Curve", 10, { fanPayoutsByPlace: [{ place: 0, fans: 5 }] }) }, objectives: noObjectives }))
        expect(r.ok).toBe(false)
        expect(r.artifacts).toBeNull()
        expect(r.errors.map((e) => e.code)).toContain("raceInvalidNumeric")
    })

    it("rejects a non-array payout field as a hard error", () => {
        const r = compileMasterData(six({ races: { r1: race("Bad Curve 2", 10, { fanPayoutsByPlace: "nope" }) }, objectives: noObjectives }))
        expect(r.ok).toBe(false)
        expect(r.errors.map((e) => e.code)).toContain("raceInvalidNumeric")
    })
})

// ---- Race venues (alternate courses, validated but not compiled) ----

describe("compileMasterData - race venues", () => {
    const noObjectives = { C1: { name: "C1", mandatoryRaces: [] } }
    const venue = (over: Record<string, unknown> = {}) => ({ raceTrack: "Kawasaki", course: null, direction: "Left", distanceMeters: 2100, distanceType: "Medium", nameFormatted: "Kawasaki Dirt 2100m (Med) Left", ...over })
    const compileWith = (venues: unknown) => compileMasterData(six({ races: { r1: race("JBC Classic", 45, { terrain: "Dirt", venues }) }, objectives: noObjectives }))

    it("accepts well-formed venues, including the Outer-Inner course, and keeps them out of the compiled race", () => {
        const r = compileWith([venue(), venue({ raceTrack: "Hanshin", course: "Outer-Inner", direction: "Right", distanceMeters: 3200, distanceType: "Long", nameFormatted: "Hanshin Turf 3200m (Long) Right / Outer-Inner" })])
        expect(r.ok).toBe(true)
        expect(r.validation.warnings.map((w) => w.code)).not.toContain("schemaDriftUnknownField")
        expect(JSON.parse(r.artifacts!.races).races[0]).not.toHaveProperty("venues")
    })

    it.each([
        ["an empty list", []],
        ["a non-array", "nope"],
        ["a venue without a label", [venue({ nameFormatted: "" })]],
        ["an unknown distance type", [venue({ distanceType: "Short" })]],
        ["an unknown course", [venue({ course: "Middle" })]],
        ["a bad direction", [venue({ direction: "Up" })]],
        ["a non-integer distance", [venue({ distanceMeters: 2100.5 })]],
        ["the same label twice", [venue(), venue()]],
    ])("rejects %s as a hard error", (_label, venues) => {
        const r = compileWith(venues)
        expect(r.ok).toBe(false)
        expect(r.errors.map((e) => e.code)).toContain("raceInvalidVenue")
    })
})

// ---- Objective fan goals (master-route data) ----

describe("compileMasterData - objective fan goals", () => {
    const withFanGoals = (fanGoals: unknown) => ({
        C1: { name: "C1", mandatoryRaces: [{ turn: 10, isChoice: false, options: [{ raceName: "Marine Cup" }] }], fanGoals },
    })

    it("accepts a well-formed fanGoals array", () => {
        const r = compileMasterData(six({ objectives: withFanGoals([{ turn: 24, targetFans: 3000, scenarioGroupId: 100, appliesToScenarioIds: [1, 2, 3, 4] }]) }))
        expect(r.ok).toBe(true)
    })

    it("rejects a malformed fan goal (non-positive target) as a hard error", () => {
        const r = compileMasterData(six({ objectives: withFanGoals([{ turn: 24, targetFans: 0, scenarioGroupId: 100, appliesToScenarioIds: [3] }]) }))
        expect(r.ok).toBe(false)
        expect(r.errors.map((e) => e.code)).toContain("objectiveFanGoalMalformed")
    })

    it("rejects a non-array fanGoals field as a hard error", () => {
        const r = compileMasterData(six({ objectives: withFanGoals("nope") }))
        expect(r.ok).toBe(false)
        expect(r.errors.map((e) => e.code)).toContain("objectiveFanGoalMalformed")
    })

    it("a character with no fanGoals still compiles (backwards-compatible)", () => {
        const r = compileMasterData(six())
        expect(r.ok).toBe(true)
    })
})

// ---- Objective race-entry fan gate (fansNeeded) ----

describe("compileMasterData - objective fansNeeded", () => {
    // "Marine Cup" @ turn 10 resolves against the default six() race set.
    const withOption = (option: Record<string, unknown>) => ({
        C1: { name: "C1", mandatoryRaces: [{ turn: 10, isChoice: false, options: [{ raceName: "Marine Cup", ...option }] }] },
    })

    it("accepts a positive integer gate", () => {
        expect(compileMasterData(six({ objectives: withOption({ fans: 10000, fansNeeded: 12000 }) })).ok).toBe(true)
    })

    it("accepts a zero gate", () => {
        expect(compileMasterData(six({ objectives: withOption({ fans: 1800, fansNeeded: 0 }) })).ok).toBe(true)
    })

    it("accepts an absent gate (backwards-compatible)", () => {
        expect(compileMasterData(six({ objectives: withOption({ fans: 1800 }) })).ok).toBe(true)
    })

    it.each([
        ["negative", -1],
        ["non-integer float", 12.5],
        ["string", "12000"],
        ["null", null],
    ])("rejects a %s gate as a hard error", (_label, value) => {
        const r = compileMasterData(six({ objectives: withOption({ fansNeeded: value }) }))
        expect(r.ok).toBe(false)
        expect(r.artifacts).toBeNull()
        expect(r.errors.map((e) => e.code)).toContain("objectiveFansNeededMalformed")
    })

    it("lets fanGoals, mandatoryRaces, and fansNeeded coexist", () => {
        const objectives = {
            C1: {
                name: "C1",
                mandatoryRaces: [{ turn: 10, isChoice: false, options: [{ raceName: "Marine Cup", fans: 10000, fansNeeded: 12000 }] }],
                fanGoals: [{ turn: 24, targetFans: 3000, scenarioGroupId: 100, appliesToScenarioIds: [1, 2, 3, 4] }],
            },
        }
        expect(compileMasterData(six({ objectives })).ok).toBe(true)
    })

    it("changes the fingerprint deterministically when only fansNeeded changes", () => {
        const fp = (n: number) => compileMasterData(six({ objectives: withOption({ fans: 10000, fansNeeded: n }) })).manifest!.fingerprint
        expect(fp(12000)).toBe(fp(12000)) // deterministic for identical input
        expect(fp(12000)).not.toBe(fp(9000)) // objectives raw SHA participates in the fingerprint
    })
})

// ---- Part U: synthetic negative tests ----

describe("compileMasterData - hard errors (no artifact written)", () => {
    const expectHardError = (inputs: RawInput[], code: string) => {
        const r = compileMasterData(inputs)
        expect(r.ok).toBe(false)
        expect(r.artifacts).toBeNull()
        expect(r.exitCode).toBe(2)
        expect(r.errors.map((e) => e.code)).toContain(code)
    }

    it("1. duplicate skill id", () => {
        expectHardError(six({ skills: { A: skill(1), B: skill(1) } }), "skillDuplicateId")
    })
    it("2a. structurally malformed skill chain (non-integer) is a hard error", () => {
        expectHardError(six({ skills: { A: skill(1), B: skill(2, { upgrade: "one" }) } }), "skillChainMalformed")
    })
    it("2b. self-referencing skill chain is a hard error", () => {
        expectHardError(six({ skills: { A: skill(1, { upgrade: 1 }), B: skill(2) } }), "skillChainSelfReference")
    })
    it("3. duplicate race (name, turnNumber)", () => {
        expectHardError(six({ races: { a: race("Dup", 10), b: race("Dup", 10) } }), "raceDuplicateKey")
    })
    it("4. invalid race turn range", () => {
        expectHardError(six({ races: { a: race("X", 0), b: race("Y", 10) } }), "raceInvalidTurn")
    })
    it("5. invalid required race enum", () => {
        expectHardError(six({ races: { a: race("X", 10, { grade: "G9" }) } }), "raceInvalidEnum")
    })
    it("6. unresolved objective race reference", () => {
        expectHardError(six({ objectives: { C1: { name: "C1", mandatoryRaces: [{ turn: 99, isChoice: false, options: [{ raceName: "Marine Cup" }] }] } } }), "objectiveRaceUnresolved")
    })
    it("7a. malformed raw JSON", () => {
        const inputs = six()
        inputs[0] = raw("skills", "{not json")
        expectHardError(inputs, "malformedJson")
    })
    it("7b. unexpected top-level shape (array)", () => {
        const inputs = six()
        inputs[1] = raw("races", "[]")
        expectHardError(inputs, "unexpectedTopLevelShape")
    })
})

describe("compileMasterData - warnings and honest preservation", () => {
    it("8. additive unknown source field -> schema-drift warning (still compiles)", () => {
        const r = compileMasterData(six({ skills: { A: skill(1, { newFangledField: 7 }), B: skill(2) } }))
        expect(r.ok).toBe(true)
        expect(r.validation.warnings.map((w) => w.code)).toContain("schemaDriftUnknownField")
        expect(r.validation.warnings.find((w) => w.code === "schemaDriftUnknownField")?.detail).toContain("newFangledField")
        expect(r.exitCode).toBe(1)
    })
    it("9. large source-count change vs previous manifest -> warning", () => {
        const prev = { source: [{ path: "src/data/skills.json", recordCount: 1000 }] } as unknown as MasterDataManifest
        const r = compileMasterData(six(), { previousManifest: prev })
        expect(r.validation.warnings.map((w) => w.code)).toContain("largeCountChange")
    })
    it("10. nullable race field (course) is preserved as null, never defaulted", () => {
        const doc = JSON.parse(compileMasterData(six()).artifacts!.races).races
        expect(doc.every((x: { course: unknown }) => x.course === null)).toBe(true)
    })
    it("a dangling chain reference to an ABSENT skill id is a warning, not a hard error (real-data behavior)", () => {
        // upgrade: 999 is a valid integer but no skill 999 exists -> source incompleteness, not corruption.
        const r = compileMasterData(six({ skills: { A: skill(1, { upgrade: 999 }), B: skill(2) } }))
        expect(r.ok).toBe(true)
        expect(r.validation.warnings.map((w) => w.code)).toContain("chainReferenceUnresolved")
    })
})

// ---- Part L: determinism ----

describe("compileMasterData - determinism", () => {
    it("14. double compile of identical inputs is byte-identical for all three artifacts", () => {
        const a = compileMasterData(six()).artifacts!
        const b = compileMasterData(six()).artifacts!
        expect(a.skills).toBe(b.skills)
        expect(a.races).toBe(b.races)
        expect(a.manifest).toBe(b.manifest)
        expect(compileMasterData(six()).fingerprint).toBe(compileMasterData(six()).fingerprint)
    })
    it("manifest contains no wall-clock timestamp field", () => {
        const m = compileMasterData(six()).manifest as unknown as Record<string, unknown>
        expect(JSON.stringify(m)).not.toMatch(/\bgeneratedAt\b|\btimestamp\b/)
    })
    it("hashes CRLF and LF raw inputs identically", () => {
        const lfInputs: RawInput[] = six().map((i) => ({ ...i, bytes: JSON.stringify(JSON.parse(i.bytes), null, 2) + "\n" }))
        const crlfInputs: RawInput[] = lfInputs.map((i) => ({ ...i, bytes: i.bytes.replace(/\n/g, "\r\n") }))
        const lf = compileMasterData(lfInputs)
        const crlf = compileMasterData(crlfInputs)
        expect(lf.ok).toBe(true)
        expect(crlf.ok).toBe(true)
        expect(crlf.manifest?.source).toEqual(lf.manifest?.source)
        expect(crlf.fingerprint).toBe(lf.fingerprint)
        expect(crlf.artifacts?.manifest).toBe(lf.artifacts?.manifest)
    })
})

// ---- Part M + S: CLI safe-write and --check (integration via the real script) ----

describe("compile-master-data CLI", () => {
    const SCRIPT = join(REPO_ROOT, "scripts/compile-master-data.mjs")
    // Outside the source tree: tests that walk src/ (settingsDbOwnership) must never meet a directory
    // that appears and disappears under it while Jest runs files in parallel.
    let TMP = ""
    beforeAll(() => {
        TMP = mkdtempSync(join(tmpdir(), "compile-master-data-"))
    })
    const runCli = (args: string[]): { code: number; out: string } => {
        try {
            const out = execFileSync("node", [SCRIPT, ...args], { encoding: "utf8", stdio: ["ignore", "pipe", "pipe"] })
            return { code: 0, out }
        } catch (e: unknown) {
            const err = e as { status?: number; stdout?: string; stderr?: string }
            return { code: err.status ?? -1, out: (err.stdout ?? "") + (err.stderr ?? "") }
        }
    }
    beforeEach(() => {
        rmSync(TMP, { recursive: true, force: true })
        mkdirSync(join(TMP, "in"), { recursive: true })
        mkdirSync(join(TMP, "out"), { recursive: true })
    })
    afterAll(() => {
        if (TMP) rmSync(TMP, { recursive: true, force: true })
    })

    const writeSix = (dir: string, inputs: RawInput[]) => {
        const nameByFamily: Record<RawFamily, string> = { skills: "skills.json", races: "races.json", characters: "characters.json", supports: "supports.json", scenarios: "scenarios.json", objectives: "character_objectives.json" }
        for (const i of inputs) writeFileSync(join(dir, nameByFamily[i.family]), i.bytes, "utf8")
    }

    it("11. a failed compile leaves pre-existing compiled outputs untouched", () => {
        writeSix(join(TMP, "in"), six({ skills: { A: skill(1), B: skill(1) } })) // duplicate id -> hard error
        const sentinel = "SENTINEL-DO-NOT-OVERWRITE"
        for (const f of ["skills.json", "races.json", "manifest.json"]) writeFileSync(join(TMP, "out", f), sentinel, "utf8")
        const { code } = runCli(["--input-dir", join(TMP, "in"), "--output-dir", join(TMP, "out")])
        expect(code).toBe(2)
        for (const f of ["skills.json", "races.json", "manifest.json"]) expect(readFileSync(join(TMP, "out", f), "utf8")).toBe(sentinel)
    })

    it("15. --check is clean immediately after a successful compile", () => {
        writeSix(join(TMP, "in"), six())
        expect(runCli(["--input-dir", join(TMP, "in"), "--output-dir", join(TMP, "out")]).code).toBe(0)
        expect(runCli(["--input-dir", join(TMP, "in"), "--output-dir", join(TMP, "out"), "--check"]).code).toBe(0)
    })

    it("16. --check reports stale (exit 3) without rewriting when source changed", () => {
        writeSix(join(TMP, "in"), six())
        runCli(["--input-dir", join(TMP, "in"), "--output-dir", join(TMP, "out")])
        const before = readFileSync(join(TMP, "out", "skills.json"), "utf8")
        // Change the source so a recompile would differ.
        writeSix(join(TMP, "in"), six({ skills: { A: skill(1), B: skill(2), C: skill(3) } }))
        const { code } = runCli(["--input-dir", join(TMP, "in"), "--output-dir", join(TMP, "out"), "--check"])
        expect(code).toBe(3)
        expect(readFileSync(join(TMP, "out", "skills.json"), "utf8")).toBe(before) // not rewritten
    })
})

// ---- Part V: golden real-data tests (architecture-protecting, plus a labelled snapshot) ----

describe("real committed dataset", () => {
    const RAW = ["skills", "races", "characters", "supports", "scenarios", "objectives"] as const
    const FILE: Record<string, string> = { skills: "skills.json", races: "races.json", characters: "characters.json", supports: "supports.json", scenarios: "scenarios.json", objectives: "character_objectives.json" }
    const inputs = (): RawInput[] => RAW.map((family) => ({ family, path: CANONICAL_PATH[family], bytes: readFileSync(join(DATA_DIR, FILE[family]), "utf8") }))

    it("compiles cleanly (only explained source-incompleteness warnings) with all six sources in the manifest", () => {
        const r = compileMasterData(inputs())
        expect(r.ok).toBe(true)
        expect(r.manifest?.source.map((s) => s.family).sort()).toEqual(["characters", "objectives", "races", "scenarios", "skills", "supports"])
        expect(r.validation.warnings).toEqual([])
    })

    it("skill IDs are unique and race composite keys are unique (architecture invariants)", () => {
        const r = compileMasterData(inputs())
        expect(r.stats.uniqueSkillIdCount).toBe(r.stats.skillCompiledCount)
        expect(r.stats.uniqueRaceKeyCount).toBe(r.stats.raceCompiledCount)
        expect(r.stats.objectiveReferencesUnresolved).toBe(0)
    })

    it("bare-name collisions exist and the reader returns every colliding race", () => {
        const r = compileMasterData(inputs())
        expect(r.stats.bareNameCollisionCount).toBeGreaterThan(0)
        const reader = createMasterDataReader(r.artifacts!)
        const collidingName = reader.races.find((race) => reader.racesByName(race.name).length > 1)!.name
        expect(reader.racesByName(collidingName).length).toBeGreaterThan(1)
    })

    it("compiled artifacts hash-verify through the reader", () => {
        const r = compileMasterData(inputs())
        const reader = createMasterDataReader(r.artifacts!) // throws on any hash/version mismatch
        expect(reader.fingerprint).toBe(r.fingerprint)
    })

    it("current snapshot counts (update intentionally when the scrape changes)", () => {
        const r = compileMasterData(inputs())
        expect(r.stats.skillCompiledCount).toBe(895)
        expect(r.stats.uniqueSkillIdCount).toBe(895)
        expect(r.stats.raceCompiledCount).toBe(402)
        expect(r.stats.uniqueRaceKeyCount).toBe(402)
        expect(r.stats.distinctBareRaceNameCount).toBe(296)
        expect(r.stats.bareNameCollisionCount).toBe(106)
        expect(r.stats.objectiveReferencesChecked).toBe(596)
    })

    it("carries Daiichi Ruby unique and pressure-chain community tiers", () => {
        const r = compileMasterData(inputs())
        const reader = createMasterDataReader(r.artifacts!)
        const everSupreme = reader.skillById(100851)
        const vying = reader.skillById(202541)
        const creepingPressure = reader.skillById(202542)

        expect(everSupreme).toMatchObject({ id: 100851, name: "Ever Supreme", tier: 1 })
        expect(vying).toMatchObject({ id: 202541, name: "Vying for the Throne", tier: 0 })
        expect(creepingPressure).toMatchObject({ id: 202542, name: "Creeping Pressure", tier: 0 })
    })

    // Event names and ordered outcomes from src/data/supports.json.
    const supportEvents = {
        "Symboli Kris S": {
            "A Professional's Feelings": ["Guts +25\nSymboli Kris S bond +5", "Energy +15\nSymboli Kris S bond +5"],
            "A Professional's Creed": ["Stamina +15\nSymboli Kris S bond +5", "Cloudy Days ○ hint +1\nSymboli Kris S bond +5"],
            "(❯)\nA Day off with Kris S": ["Maximum Energy +4\nMood +1\nSymboli Kris S bond +5", "Stamina +7\nPower +7\nGuts +7\nSymboli Kris S bond +5"],
            "(❯❯)\nProud and Polar Opposites": ["Energy +15\nGuts +10\nCompetitive Spirit ○ hint +2\nSymboli Kris S bond +5"],
            "(❯❯❯)\nKris S the Coachinator": ["Stamina +15\nGuts +15\nSkill points +10\nClaw Forward hint +1\nSymboli Kris S bond +5"],
            "(❯)\nA Strange Day at Tracen Academy": ["Energy +10\nSymboli Kris S bond +5", "Stamina +5\nGuts +10\nSymboli Kris S bond +5"],
            "(❯❯)\nAn Unexpected Day at Tracen Academy": ["Stamina +7\nGuts +7\nHawkeye hint +1\nSymboli Kris S bond +5"],
            "(❯❯❯)\nWelcome to Tracen Academy": ["Stamina +7\nGuts +7\nSkill points +10\nBurning Soul hint +1\nSymboli Kris S bond +5"],
        },
        "Tanino Gimlet": {
            "The Euphoria of Destruction!": ["Energy +15\nTanino Gimlet bond +5", "Skill points +30\nTanino Gimlet bond +5"],
            "An Electrifying Present!": ["Power +10\nSkill points +5\nTanino Gimlet bond +5", "End Closer Savvy ○ hint +1\nTanino Gimlet bond +5"],
            "(❯)\nAs the Great Artists of Yore...": ["Randomly either\n----------\nPower +15\nSkill points +15\nTanino Gimlet bond +5\n----------\n\n----------\nSkill points +10\nTanino Gimlet bond +5"],
            "(❯❯)\nAs the Criminal from the North...": ["Randomly either\n----------\nStamina +15\nPower +15\nTanino Gimlet bond +5\n----------\n\n----------\nPower +10\nTanino Gimlet bond +5"],
            "(❯❯❯)\nAs Bacchus, God of Wine...": ["Stamina +10\nPower +10\nSturm und Drang hint +1\nTanino Gimlet bond +5"],
        },
    }

    it.each(Object.entries(supportEvents))("preserves the verified event and outcome order for %s", (name, expected) => {
        const supports = JSON.parse(readFileSync(join(DATA_DIR, "supports.json"), "utf8"))
        expect(Object.entries(supports[name])).toEqual(Object.entries(expected))
    })

    it("records the actual support source bytes and count in the committed manifest", () => {
        const text = readFileSync(join(DATA_DIR, "supports.json"), "utf8")
        const normalized = text.replace(/\r\n/g, "\n")
        const manifest = JSON.parse(readFileSync(join(DATA_DIR, "compiled/manifest.json"), "utf8")) as MasterDataManifest
        const source = manifest.source.find((entry) => entry.family === "supports")
        expect(COMPILER_VERSION).toBe("1.0.1")
        expect(manifest.compiler.version).toBe(COMPILER_VERSION)
        expect(source?.sha256).toBe(createHash("sha256").update(normalized, "utf8").digest("hex"))
        expect(source?.recordCount).toBe(Object.keys(JSON.parse(normalized)).length)
    })

    // Refs are extracted structurally from the deterministic detail, so a dangling ref cannot pass silently by sharing the warning class.
    it("the real dataset has no unresolved chain reference", () => {
        const r = compileMasterData(inputs())
        const refs = r.validation.warnings
            .filter((w) => w.code === "chainReferenceUnresolved")
            .map((w) => {
                const m = w.detail.match(/skill (\d+) (\w+) -> (\d+)/)
                if (!m) throw new Error(`unexpected chain-warning detail: ${w.detail}`)
                return `${m[1]}/${m[2]}/${m[3]}`
            })
            .sort()
        expect(refs).toEqual([])
        expect(r.ok).toBe(true)
        expect(r.exitCode).toBe(0)
    })
})

// Part B + C: U+2014 escaping is textual only, and no generated artifact carries a literal U+2014.
describe("U+2014 escaping in generated artifacts", () => {
    const EM_DASH = String.fromCharCode(0x2014)
    const RAW = ["skills", "races", "characters", "supports", "scenarios", "objectives"] as const
    const FILE: Record<string, string> = { skills: "skills.json", races: "races.json", characters: "characters.json", supports: "supports.json", scenarios: "scenarios.json", objectives: "character_objectives.json" }
    const inputs = (): RawInput[] => RAW.map((family) => ({ family, path: `src/data/${FILE[family]}`, bytes: readFileSync(join(DATA_DIR, FILE[family]), "utf8") }))

    it("Part C: no generated artifact (skills/races/manifest) contains a literal U+2014", () => {
        const a = compileMasterData(inputs()).artifacts!
        expect(a.skills.includes(EM_DASH)).toBe(false)
        expect(a.races.includes(EM_DASH)).toBe(false)
        expect(a.manifest.includes(EM_DASH)).toBe(false)
        // The escape is present in text form where the source had an em dash.
        expect(a.skills.includes("\\u2014")).toBe(true)
    })

    it("Part B: decoded compiled skill names equal the raw names exactly, em dash preserved", () => {
        const rawSkills = JSON.parse(readFileSync(join(DATA_DIR, "skills.json"), "utf8")) as Record<string, { id: number; name_en: string }>
        const compiled = JSON.parse(compileMasterData(inputs()).artifacts!.skills).skills as { id: number; name: string }[]
        // The one raw name that carries an em dash.
        for (const id of [100441]) {
            const rawName = Object.values(rawSkills).find((s) => s.id === id)!.name_en
            const compName = compiled.find((s) => s.id === id)!.name
            expect(rawName.includes(EM_DASH)).toBe(true) // raw genuinely has the code point
            expect(compName).toBe(rawName) // decoded value identical, not an ASCII-hyphen substitute
            expect(compName.includes(EM_DASH)).toBe(true)
        }
    })

    it("a synthetic em-dash name round-trips through the escape unchanged", () => {
        const name = `Alpha${EM_DASH}Beta`
        const raw: RawInput[] = inputs().map((i) => (i.family === "skills" ? { ...i, bytes: JSON.stringify({ X: { id: 1, name_en: name, cost: 10, eval_pt: 5, condition: "", precondition: "", inherited: false, community_tier: null, upgrade: null, downgrade: null } }) } : i))
        const art = compileMasterData(raw).artifacts!.skills
        expect(art.includes(EM_DASH)).toBe(false)
        expect(JSON.parse(art).skills[0].name).toBe(name)
    })
})
