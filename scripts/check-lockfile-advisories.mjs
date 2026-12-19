#!/usr/bin/env node
/**
 * Lockfile advisory guard.
 *
 * Parses yarn.lock and fails when any resolved version of a tracked transitive package sits inside
 * a known vulnerable semver range, unless explicitly listed in DOCUMENTED_EXCEPTIONS with a reason
 * why the consumer cannot safely upgrade and why the vulnerable path is unreachable in this repo.
 */

import fs from "node:fs"
import path from "node:path"
import { fileURLToPath } from "node:url"

/**
 * Extracts the resolved package name from a Yarn v1 lockfile header specifier.
 * Unwraps `alias@npm:<target>` aliases, and splits on the first separator `@` after the
 * package name (skipping a leading `@scope/`) so URL specifiers that contain `@`
 * (e.g. `glob@git+ssh://git@github.com/...`) keep the real package name.
 */
export function extractPackageNameFromSpec(spec) {
    const npmAliasIdx = spec.indexOf("@npm:")
    const target = npmAliasIdx > 0 ? spec.slice(npmAliasIdx + "@npm:".length) : spec
    const searchFrom = target.startsWith("@") ? Math.max(1, target.indexOf("/") + 1) : 1
    const at = target.indexOf("@", searchFrom)
    return at > 0 ? target.slice(0, at) : target
}

/**
 * Parses a Yarn v1 lockfile into `{ entries, unversionedBlocks }`.
 * Each entry is `{ header, specs, name, version }`. Non-comment header blocks that lack a
 * `version "..."` line are recorded in `unversionedBlocks` so callers can fail closed instead of
 * silently dropping them.
 */
export function parseYarnLockDetailed(lockText) {
    const entries = []
    const unversionedBlocks = []
    const normalized = lockText.replace(/\r\n/g, "\n")
    for (const block of normalized.split("\n\n")) {
        const lines = block
            .split("\n")
            .map((line) => line.trimEnd())
            .filter((line) => line.trim() !== "" && !line.trimStart().startsWith("#"))
        if (lines.length === 0) continue
        const header = lines[0]
        if (!header.endsWith(":")) continue
        const specs = header
            .slice(0, -1)
            .split(",")
            .map((spec) => spec.trim().replace(/^"|"$/g, ""))
            .filter(Boolean)
        const versionLine = lines.find((line) => /^\s+version\s+"[^"]+"/.test(line))
        const versionMatch = versionLine ? versionLine.match(/version\s+"([^"]+)"/) : null
        if (!versionMatch) {
            unversionedBlocks.push({ header, specs })
            continue
        }
        const names = new Set(specs.map(extractPackageNameFromSpec).filter(Boolean))
        for (const name of names) {
            entries.push({
                name,
                version: versionMatch[1],
                specs,
                header,
            })
        }
    }
    return { entries, unversionedBlocks }
}

/**
 * Parses a Yarn v1 lockfile into `{ header, specs, name, version }` entries.
 * Each block's header lists one or more `name@range` specifiers resolved to a single `version`.
 */
export function parseYarnLock(lockText) {
    return parseYarnLockDetailed(lockText).entries
}

const NUMERIC_ID = /^\d+$/

/**
 * Compares two semver strings (`major.minor.patch[-prerelease]`).
 * A prerelease sorts strictly lower than its matching release (e.g. `7.1.1-rc.0 < 7.1.1`),
 * and numeric prerelease identifiers compare numerically (e.g. `7.1.1-rc.2 < 7.1.1-rc.10`).
 */
export function compareSemver(a, b) {
    const [coreA, preA = ""] = a.split("-", 2)
    const [coreB, preB = ""] = b.split("-", 2)
    const pa = coreA.split(".").map((n) => Number.parseInt(n, 10))
    const pb = coreB.split(".").map((n) => Number.parseInt(n, 10))
    for (let i = 0; i < 3; i++) {
        const diff = (pa[i] || 0) - (pb[i] || 0)
        if (diff !== 0) return diff
    }
    if (preA === preB) return 0
    if (preA === "") return 1
    if (preB === "") return -1
    const idsA = preA.split(".")
    const idsB = preB.split(".")
    const len = Math.min(idsA.length, idsB.length)
    for (let i = 0; i < len; i++) {
        if (idsA[i] === idsB[i]) continue
        const numA = NUMERIC_ID.test(idsA[i])
        const numB = NUMERIC_ID.test(idsB[i])
        if (numA && numB) return Number.parseInt(idsA[i], 10) - Number.parseInt(idsB[i], 10)
        if (numA !== numB) return numA ? -1 : 1
        return idsA[i] < idsB[i] ? -1 : 1
    }
    return idsA.length - idsB.length
}

/** Returns true when `version` falls inside the advisory's `[min, max]` bounds. */
export function matchesVulnerableRange(version, rule) {
    if (rule.minInclusive && compareSemver(version, rule.minInclusive) < 0) return false
    if (rule.maxExclusive && compareSemver(version, rule.maxExclusive) >= 0) return false
    if (rule.maxInclusive && compareSemver(version, rule.maxInclusive) > 0) return false
    return true
}

/**
 * Tracked transitive npm advisories checked on every lockfile change.
 * Keeping every rule declarative ensures both the CLI check and its unit tests share one source.
 */
export const ADVISORIES = [
    { pkg: "cross-spawn", minInclusive: "7.0.0", maxExclusive: "7.1.1", fixedIn: "7.1.1" },
    { pkg: "tar", maxExclusive: "8.0.2", fixedIn: "8.0.2" },
    { pkg: "terser", minInclusive: "5.0.0", maxExclusive: "5.51.3", fixedIn: "5.51.3" },
    { pkg: "minimatch", minInclusive: "7.4.0", maxInclusive: "11.0.7", fixedIn: "11.0.8" },
    { pkg: "glob", maxInclusive: "14.0.5", fixedIn: "14.0.6" },
    { pkg: "node-forge", maxInclusive: "1.4.3", fixedIn: "1.4.4" },
    { pkg: "semver", minInclusive: "6.0.0", maxExclusive: "6.3.2", fixedIn: "6.3.2" },
    { pkg: "semver", minInclusive: "7.0.0", maxExclusive: "7.8.6", fixedIn: "7.8.6" },
]

/**
 * Narrow, reasoned exceptions where forcing a cross-major upgrade breaks an upstream build-tool
 * consumer and the package never ships in the Android JS bundle.
 */
export const DOCUMENTED_EXCEPTIONS = [
    {
        pkg: "glob",
        version: "7.2.3",
        allowedSpecs: ["glob@^7.1.1", "glob@^7.1.3", "glob@^7.1.4"],
        reason: "react-native, @react-native/codegen, test-exclude, and rimraf call the glob v7 callback API removed in v9+; dev/build tooling on local repo paths only",
    },
    {
        pkg: "glob",
        version: "9.3.5",
        allowedSpecs: ["glob@^9.3.3"],
        reason: "babel-plugin-module-resolver 5.0.2 (installed) calls _interopRequireDefault(require('glob')).default.hasMagic, which throws on glob 14's CJS __esModule wrapper; build-time Babel plugin on local repo paths only",
    },
]

/**
 * Audits parsed yarn.lock entries against `advisories`, separating unexcepted violations from
 * explicitly documented exceptions. Fails closed on an empty/unparseable lockfile.
 */
export function checkLockfileAdvisories(lockText, advisories = ADVISORIES, exceptions = DOCUMENTED_EXCEPTIONS) {
    const { entries, unversionedBlocks } = parseYarnLockDetailed(lockText)
    if (entries.length === 0 && unversionedBlocks.length === 0) {
        return {
            ok: false,
            violations: [{ pkg: "<lockfile>", version: "none", specs: [], fixedIn: "valid non-empty yarn.lock" }],
            excepted: [],
        }
    }
    const violations = []
    const excepted = []

    for (const block of unversionedBlocks) {
        violations.push({
            pkg: "<unversioned-block>",
            version: "missing",
            specs: block.specs,
            fixedIn: "valid version field in yarn.lock block",
        })
    }

    for (const entry of entries) {
        const matchedRules = advisories.filter((rule) => rule.pkg === entry.name && matchesVulnerableRange(entry.version, rule))
        if (matchedRules.length === 0) continue

        const exception = exceptions.find(
            (ex) =>
                ex.pkg === entry.name &&
                ex.version === entry.version &&
                (!ex.allowedSpecs || entry.specs.every((spec) => ex.allowedSpecs.includes(spec))),
        )
        const fixedIn = matchedRules.map((r) => r.fixedIn).join(", ")
        if (exception) {
            excepted.push({ pkg: entry.name, version: entry.version, specs: entry.specs, fixedIn, reason: exception.reason })
        } else {
            violations.push({ pkg: entry.name, version: entry.version, specs: entry.specs, fixedIn })
        }
    }

    return { ok: violations.length === 0, violations, excepted }
}

const isMain = process.argv[1] && path.resolve(process.argv[1]) === fileURLToPath(import.meta.url)
if (isMain) {
    const repoRoot = path.resolve(path.dirname(fileURLToPath(import.meta.url)), "..")
    const lockPath = path.join(repoRoot, "yarn.lock")
    const lockText = fs.readFileSync(lockPath, "utf8")
    const result = checkLockfileAdvisories(lockText)

    for (const ex of result.excepted) {
        console.log(`[deps:check] documented exception: ${ex.pkg}@${ex.version} (${ex.specs.join(", ")}) -> ${ex.reason}`)
    }
    if (!result.ok) {
        console.error("[deps:check] FAILED: vulnerable lockfile entries found:")
        for (const v of result.violations) {
            console.error(`  - ${v.pkg}@${v.version} (${v.specs.join(", ")}): fixed in ${v.fixedIn}`)
        }
        process.exit(1)
    }
    console.log(`[deps:check] OK: zero unexcepted vulnerable entries (${result.excepted.length} documented exception(s)).`)
}
