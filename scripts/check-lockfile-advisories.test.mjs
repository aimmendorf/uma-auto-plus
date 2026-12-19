import assert from "node:assert/strict"
import fs from "node:fs"
import path from "node:path"
import test from "node:test"
import { fileURLToPath } from "node:url"
import { checkLockfileAdvisories, compareSemver, extractPackageNameFromSpec, parseYarnLock } from "./check-lockfile-advisories.mjs"

const REPO_ROOT = path.resolve(path.dirname(fileURLToPath(import.meta.url)), "..")

test("compareSemver orders major, minor, patch, and prereleases numerically", () => {
    assert.ok(compareSemver("7.0.6", "7.1.1") < 0)
    assert.ok(compareSemver("7.1.2", "7.1.1") > 0)
    assert.equal(compareSemver("11.0.8", "11.0.8"), 0)
    assert.ok(compareSemver("3.1.5", "7.4.0") < 0)
    assert.ok(compareSemver("14.0.7", "14.0.5") > 0)
    assert.ok(compareSemver("7.1.1-rc.0", "7.1.1") < 0, "prerelease must sort below release")
    assert.ok(compareSemver("7.1.1", "7.1.1-rc.0") > 0)
    assert.ok(compareSemver("7.1.1-rc.2", "7.1.1-rc.10") < 0, "numeric prerelease identifiers compare numerically")
    assert.ok(compareSemver("7.1.1-rc.10", "7.1.1-rc.2") > 0)
    assert.ok(compareSemver("7.1.1-1", "7.1.1-alpha") < 0, "numeric prerelease identifier sorts below alphanumeric")
    assert.ok(compareSemver("7.1.1-alpha", "7.1.1-alpha.1") < 0, "shorter prerelease sorts below longer with same prefix")
})

test("npm aliases, prereleases, undocumented glob specs, and empty lockfiles all fail closed", () => {
    // Empty lockfile fails closed.
    assert.equal(checkLockfileAdvisories("").ok, false)
    assert.equal(checkLockfileAdvisories("# comment only\n").ok, false)

    // npm: alias resolving to a vulnerable tracked package is caught.
    const aliasedFixture = [
        '"x@npm:minimatch@^10.0.0":',
        '  version "10.2.5"',
        "",
        '"@babel/traverse--for-generate-function-map@npm:@babel/traverse@^7.25.3":',
        '  version "7.28.4"',
        "",
    ].join("\n")
    const parsedAliases = parseYarnLock(aliasedFixture)
    assert.deepEqual(parsedAliases.map((e) => e.name), ["minimatch", "@babel/traverse"])
    const aliasCheck = checkLockfileAdvisories(aliasedFixture)
    assert.equal(aliasCheck.ok, false)
    assert.deepEqual(aliasCheck.violations.map((v) => `${v.pkg}@${v.version}`), ["minimatch@10.2.5"])

    // Prerelease of fixed version is still treated as vulnerable.
    const prereleaseFixture = [
        'cross-spawn@^7.0.6:',
        '  version "7.1.1-rc.0"',
        "",
    ].join("\n")
    assert.equal(checkLockfileAdvisories(prereleaseFixture).ok, false)

    // A new undocumented consumer specifier resolving to glob@7.2.3 is NOT silently excepted.
    const extraSpecFixture = [
        'glob@^7.1.4, glob@^7.2.0:',
        '  version "7.2.3"',
        "",
    ].join("\n")
    const extraCheck = checkLockfileAdvisories(extraSpecFixture)
    assert.equal(extraCheck.ok, false)
    assert.deepEqual(extraCheck.violations.map((v) => `${v.pkg}@${v.version}`), ["glob@7.2.3"])

    // URL specifiers containing `@` (e.g. git+ssh://git@... or scoped https://user@...) keep the real package name.
    assert.equal(extractPackageNameFromSpec("glob@git+ssh://git@github.com/isaacs/node-glob.git"), "glob")
    assert.equal(extractPackageNameFromSpec("@scope/pkg@https://user@example.com/pkg.tgz"), "@scope/pkg")
    assert.equal(extractPackageNameFromSpec("alias@npm:glob@git+ssh://git@github.com/isaacs/node-glob.git"), "glob")
    const gitUrlFixture = [
        '"glob@git+ssh://git@github.com/isaacs/node-glob.git":',
        '  version "14.0.5"',
        "",
    ].join("\n")
    const gitUrlCheck = checkLockfileAdvisories(gitUrlFixture)
    assert.equal(gitUrlCheck.ok, false)
    assert.deepEqual(gitUrlCheck.violations.map((v) => `${v.pkg}@${v.version}`), ["glob@14.0.5"])

    // A non-comment lockfile block without a version line fails closed instead of being dropped silently.
    const versionlessFixture = [
        'cross-spawn@^7.0.6:',
        '  version "7.1.1"',
        "",
        'glob@^14.0.0:',
        '  resolved "https://registry.yarnpkg.com/glob/-/glob-14.0.5.tgz"',
        "",
    ].join("\n")
    const versionlessCheck = checkLockfileAdvisories(versionlessFixture)
    assert.equal(versionlessCheck.ok, false)
    assert.deepEqual(
        versionlessCheck.violations.map((v) => `${v.pkg}@${v.version}`),
        ["<unversioned-block>@missing"],
    )
})

test("fixture lockfile with vulnerable versions fails and reports every offending package", () => {
    const vulnerableFixture = [
        'cross-spawn@^7.0.3, cross-spawn@^7.0.6:',
        '  version "7.0.6"',
        "",
        'tar@^7.4.3:',
        '  version "8.0.0"',
        "",
        'terser@^5.15.0:',
        '  version "5.44.0"',
        "",
        'minimatch@^10.2.2:',
        '  version "10.2.5"',
        "",
        'glob@^10.5.0:',
        '  version "10.5.0"',
        "",
        'node-forge@^1.3.1:',
        '  version "1.4.3"',
        "",
        'semver@^6.3.0:',
        '  version "6.3.1"',
        "",
        'semver@7.7.2:',
        '  version "7.7.2"',
        "",
    ].join("\n")

    const result = checkLockfileAdvisories(vulnerableFixture)
    assert.equal(result.ok, false)
    const names = result.violations.map((v) => `${v.pkg}@${v.version}`).sort()
    assert.deepEqual(names, [
        "cross-spawn@7.0.6",
        "glob@10.5.0",
        "minimatch@10.2.5",
        "node-forge@1.4.3",
        "semver@6.3.1",
        "semver@7.7.2",
        "tar@8.0.0",
        "terser@5.44.0",
    ])
})

test("non-vulnerable legacy minimatch 3.1.5 and documented glob exceptions pass while undocumented glob fails", () => {
    const fixture = [
        'minimatch@^3.1.5:',
        '  version "3.1.5"',
        "",
        'glob@^7.1.4:',
        '  version "7.2.3"',
        "",
        'glob@^9.3.3:',
        '  version "9.3.5"',
        "",
        'glob@^13.0.0:',
        '  version "13.0.6"',
        "",
    ].join("\n")

    const parsed = parseYarnLock(fixture)
    assert.equal(parsed.length, 4)

    const result = checkLockfileAdvisories(fixture)
    assert.equal(result.ok, false)
    assert.deepEqual(
        result.violations.map((v) => `${v.pkg}@${v.version}`),
        ["glob@13.0.6"],
    )
    assert.deepEqual(
        result.excepted.map((e) => `${e.pkg}@${e.version}`).sort(),
        ["glob@7.2.3", "glob@9.3.5"],
    )
})

test("patched boundary versions pass while one patch below each fix fails", () => {
    const fixedBoundary = [
        'cross-spawn@^7.0.6:',
        '  version "7.1.1"',
        "",
        'tar@^8.0.0:',
        '  version "8.0.2"',
        "",
        'terser@^5.15.0:',
        '  version "5.51.3"',
        "",
        'minimatch@^11.0.0:',
        '  version "11.0.8"',
        "",
        'glob@^14.0.0:',
        '  version "14.0.6"',
        "",
        'node-forge@^1.4.0:',
        '  version "1.4.4"',
        "",
        'semver@^6.3.0:',
        '  version "6.3.2"',
        "",
        'semver@^7.6.0:',
        '  version "7.8.6"',
        "",
    ].join("\n")
    assert.equal(checkLockfileAdvisories(fixedBoundary).ok, true)

    const oneBelowBoundary = [
        'cross-spawn@^7.0.6:',
        '  version "7.1.0"',
        "",
        'tar@^8.0.0:',
        '  version "8.0.1"',
        "",
        'terser@^5.15.0:',
        '  version "5.51.2"',
        "",
        'minimatch@^11.0.0:',
        '  version "11.0.7"',
        "",
        'glob@^14.0.0:',
        '  version "14.0.5"',
        "",
        'node-forge@^1.4.0:',
        '  version "1.4.3"',
        "",
        'semver@^6.3.0:',
        '  version "6.3.1"',
        "",
        'semver@^7.6.0:',
        '  version "7.8.5"',
        "",
    ].join("\n")
    const below = checkLockfileAdvisories(oneBelowBoundary)
    assert.equal(below.ok, false)
    assert.deepEqual(
        below.violations.map((v) => `${v.pkg}@${v.version}`).sort(),
        [
            "cross-spawn@7.1.0",
            "glob@14.0.5",
            "minimatch@11.0.7",
            "node-forge@1.4.3",
            "semver@6.3.1",
            "semver@7.8.5",
            "tar@8.0.1",
            "terser@5.51.2",
        ],
    )
})

test("real repository yarn.lock passes with only the documented build-tooling exceptions", () => {
    const realLock = fs.readFileSync(path.join(REPO_ROOT, "yarn.lock"), "utf8")
    const result = checkLockfileAdvisories(realLock)
    assert.equal(result.ok, true, `unexpected vulnerable entries: ${JSON.stringify(result.violations)}`)
    assert.deepEqual(
        result.excepted.map((e) => `${e.pkg}@${e.version}`).sort(),
        ["glob@7.2.3", "glob@9.3.5"],
    )
})
