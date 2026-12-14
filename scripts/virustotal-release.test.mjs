import assert from "node:assert/strict"
import crypto from "node:crypto"
import fs from "node:fs"
import os from "node:os"
import path from "node:path"
import test from "node:test"
import { fileURLToPath } from "node:url"
import {
    MAX_BACKOFF_MS,
    MIN_REQUEST_INTERVAL_MS,
    TOTAL_TIMEOUT_MS,
    buildCurlConfig,
    buildVirusTotalGuiUrl,
    curlRequest,
    expectedReleaseApkNames,
    formatSummaryMarkdown,
    formatVtLinkLine,
    hasCompletedFileReport,
    isAllowedVirusTotalUrl,
    normalizeSha256Digest,
    parseResponseHeaders,
    parseRetryAfterMs,
    scanReleaseApks,
    validateManifestForTag,
    validateReleaseTag,
    verifyDownloadedApkDigests,
} from "./virustotal-release.mjs"

const REPO_ROOT = path.resolve(path.dirname(fileURLToPath(import.meta.url)), "..")
const WORKFLOW_PATH = path.join(REPO_ROOT, ".github", "workflows", "virustotal.yml")

function sha256Hex(text) {
    return crypto.createHash("sha256").update(text).digest("hex")
}

test("constants, digest normalization, tag validation, URL allowlist, and VT link formatting", () => {
    assert.equal(MIN_REQUEST_INTERVAL_MS, 16_000)
    assert.equal(TOTAL_TIMEOUT_MS, 900_000)

    const sampleHash = sha256Hex("arm64-apk")
    assert.equal(normalizeSha256Digest(`sha256:${sampleHash.toUpperCase()}`), sampleHash)
    assert.equal(normalizeSha256Digest(sampleHash), sampleHash)
    assert.equal(normalizeSha256Digest("sha256:not-a-hash"), null)
    assert.equal(normalizeSha256Digest(null), null)

    assert.equal(validateReleaseTag("v1.10.1"), "v1.10.1")
    assert.equal(validateReleaseTag("v1.10.1+build.2"), "v1.10.1+build.2")
    assert.throws(() => validateReleaseTag("1.10.1"))
    assert.throws(() => validateReleaseTag("v1.10.1 extra"))
    assert.throws(() => validateReleaseTag("v1.10.1; rm -rf /"))
    assert.throws(() => validateReleaseTag("v1..2"))

    assert.equal(isAllowedVirusTotalUrl("https://www.virustotal.com/api/v3/files/upload_url"), true)
    assert.equal(isAllowedVirusTotalUrl("https://uploads.virustotal.com/_ah/upload/token"), true)
    assert.equal(isAllowedVirusTotalUrl("https://virustotal.com/api/v3/files"), true)
    assert.equal(isAllowedVirusTotalUrl("https://evil.example.com/upload"), false)
    assert.equal(isAllowedVirusTotalUrl("https://virustotal.com.evil.example/upload"), false)
    assert.equal(isAllowedVirusTotalUrl("https://user:pass@www.virustotal.com/api/v3"), false)
    assert.equal(isAllowedVirusTotalUrl("http://www.virustotal.com/api/v3"), false)

    assert.equal(
        buildVirusTotalGuiUrl(sampleHash),
        `https://www.virustotal.com/gui/file/${sampleHash}`,
    )
    assert.equal(
        formatVtLinkLine("UMA-Auto-Plus-v1.10.1-arm64-v8a-release.apk", sampleHash, true),
        `VT_LINK UMA-Auto-Plus-v1.10.1-arm64-v8a-release.apk https://www.virustotal.com/gui/file/${sampleHash} ready`,
    )
    assert.equal(
        formatVtLinkLine("UMA-Auto-Plus-v1.10.1-x86_64-release.apk", sampleHash, false),
        `VT_LINK UMA-Auto-Plus-v1.10.1-x86_64-release.apk https://www.virustotal.com/gui/file/${sampleHash} incomplete`,
    )
})

test("verifyDownloadedApkDigests enforces the exact 3 ABI release APKs, downloaded-set parity, and SHA-256 digests", async () => {
    const tmpDir = fs.mkdtempSync(path.join(os.tmpdir(), "vt-digest-test-"))
    try {
        const tag = "v1.10.1"
        const names = expectedReleaseApkNames(tag)
        assert.deepEqual(names, [
            "UMA-Auto-Plus-v1.10.1-arm64-v8a-release.apk",
            "UMA-Auto-Plus-v1.10.1-armeabi-v7a-release.apk",
            "UMA-Auto-Plus-v1.10.1-x86_64-release.apk",
        ])

        const hashes = new Map()
        for (const name of names) {
            const payload = `payload-${name}`
            fs.writeFileSync(path.join(tmpDir, name), payload)
            hashes.set(name, sha256Hex(payload))
        }

        const okRelease = {
            assets: [
                { name: "UMA-Auto-Plus-Open-Dashboard.zip", digest: `sha256:${sha256Hex("zip")}` },
                ...names.slice().reverse().map((name) => ({ name, digest: `sha256:${hashes.get(name)}` })),
            ],
        }
        const verified = await verifyDownloadedApkDigests({ releaseData: okRelease, apksDir: tmpDir, tag })
        assert.deepEqual(
            verified.map((v) => ({ name: v.name, sha256: v.sha256 })),
            names.map((name) => ({ name, sha256: hashes.get(name) })),
        )

        // Missing one ABI in release assets fails closed when tag is enforced.
        const missingAbiRelease = {
            assets: names.slice(0, 2).map((name) => ({ name, digest: `sha256:${hashes.get(name)}` })),
        }
        await assert.rejects(
            () => verifyDownloadedApkDigests({ releaseData: missingAbiRelease, apksDir: tmpDir, tag }),
            /does not match expected ABI APKs/,
        )

        // Downloaded set mismatch (extra APK on disk) fails closed.
        const extraPath = path.join(tmpDir, "UMA-Auto-Plus-v1.10.1-extra-release.apk")
        fs.writeFileSync(extraPath, "extra")
        await assert.rejects(
            () => verifyDownloadedApkDigests({ releaseData: okRelease, apksDir: tmpDir, tag }),
            /Downloaded APK set.*does not match release APK assets/,
        )
        fs.rmSync(extraPath)

        // Digest mismatch fails closed.
        const badDigestRelease = {
            assets: names.map((name, idx) => ({
                name,
                digest: idx === 0 ? `sha256:${"0".repeat(64)}` : `sha256:${hashes.get(name)}`,
            })),
        }
        await assert.rejects(
            () => verifyDownloadedApkDigests({ releaseData: badDigestRelease, apksDir: tmpDir, tag }),
            /SHA-256 digest mismatch/,
        )

        // Missing digest fails closed.
        const missingDigestRelease = {
            assets: names.map((name, idx) => ({
                name,
                digest: idx === 0 ? null : `sha256:${hashes.get(name)}`,
            })),
        }
        await assert.rejects(
            () => verifyDownloadedApkDigests({ releaseData: missingDigestRelease, apksDir: tmpDir, tag }),
            /missing a valid sha256 digest/,
        )
    } finally {
        fs.rmSync(tmpDir, { recursive: true, force: true })
    }
})

test("parseRetryAfterMs honors explicit Retry-After beyond 300 s up to total timeout and caps exponential fallback at 300 s", () => {
    const now = Date.UTC(2026, 11, 13, 2, 0, 0)
    assert.equal(parseRetryAfterMs("45", now, 1), 45_000)
    assert.equal(parseRetryAfterMs("5", now, 1), MIN_REQUEST_INTERVAL_MS)
    assert.equal(parseRetryAfterMs("600", now, 1), 600_000)
    assert.equal(parseRetryAfterMs("9999", now, 1), TOTAL_TIMEOUT_MS)
    assert.equal(parseRetryAfterMs("Sun, 13 Dec 2026 02:01:30 GMT", now, 1), 90_000)
    assert.equal(parseRetryAfterMs("Sun, 13 Dec 2026 02:10:00 GMT", now, 1), 600_000)
    assert.equal(parseRetryAfterMs("Sun, 13 Dec 2026 01:59:00 GMT", now, 1), MIN_REQUEST_INTERVAL_MS)
    assert.equal(parseRetryAfterMs("", now, 1), 32_000)
    assert.equal(parseRetryAfterMs("garbage", now, 2), 64_000)
    assert.equal(parseRetryAfterMs("", now, 10), MAX_BACKOFF_MS)

    const headers = parseResponseHeaders("HTTP/2 429\r\nRetry-After: 42\r\nContent-Type: application/json\r\n\r\n")
    assert.equal(headers.get("retry-after"), "42")
})

test("scanReleaseApks pre-checks existing reports, paces >= 16 s, honors Retry-After, emits ready links immediately, and leaks no secrets", async () => {
    const secretKey = "vt-super-secret-key-99999"
    const secretUploadUrl1 = "https://www.virustotal.com/_ah/upload/secret-token-one"
    const secretUploadUrl2 = "https://www.virustotal.com/_ah/upload/secret-token-two"
    const hash1 = sha256Hex("apk1")
    const hash2 = sha256Hex("apk2")
    const hash3 = sha256Hex("apk3-existing")

    let clockMs = 1_000_000
    const requestTimes = []
    const logs = []
    const readyOrder = []
    let uploadUrlCalls = 0
    let file1PreChecked = false
    let file2PreChecked = false
    let file1PostChecks = 0
    let analysis2Calls = 0

    const mockHttp = async ({ url, apiKey, formFilePath, maxTimeSec }) => {
        assert.equal(apiKey, secretKey)
        assert.ok(maxTimeSec >= 1 && maxTimeSec <= 300)
        requestTimes.push({ at: clockMs, url, hasFile: Boolean(formFilePath) })

        if (url.endsWith(`/files/${hash3}`)) {
            return {
                status: 200,
                headers: new Map(),
                json: { data: { id: hash3, attributes: { last_analysis_stats: { harmless: 0, undetected: 60 } } } },
            }
        }
        if (url.endsWith(`/files/${hash1}`)) {
            if (!file1PreChecked) {
                file1PreChecked = true
                return { status: 404, headers: new Map(), json: {} }
            }
            file1PostChecks += 1
            return {
                status: file1PostChecks === 1 ? 404 : 200,
                headers: new Map(),
                json:
                    file1PostChecks === 1
                        ? {}
                        : { data: { id: hash1, attributes: { last_analysis_stats: { harmless: 0, undetected: 62 } } } },
            }
        }
        if (url.endsWith(`/files/${hash2}`)) {
            if (!file2PreChecked) {
                file2PreChecked = true
                return { status: 404, headers: new Map(), json: {} }
            }
            return {
                status: 200,
                headers: new Map(),
                json: { data: { id: hash2, attributes: { last_analysis_stats: { harmless: 1, undetected: 61 } } } },
            }
        }
        if (url.endsWith("/files/upload_url")) {
            uploadUrlCalls += 1
            if (uploadUrlCalls === 1) return { status: 200, headers: new Map(), json: { data: secretUploadUrl1 } }
            return { status: 200, headers: new Map(), json: { data: secretUploadUrl2 } }
        }
        if (url === secretUploadUrl1) {
            return { status: 200, headers: new Map(), json: { data: { id: "an-1" } } }
        }
        if (url === secretUploadUrl2) {
            if (uploadUrlCalls === 2) {
                return {
                    status: 429,
                    headers: new Map([["retry-after", "25"]]),
                    json: null,
                }
            }
            return { status: 200, headers: new Map(), json: { data: { id: "an-2" } } }
        }
        if (url.endsWith("/analyses/an-1")) {
            return { status: 200, headers: new Map(), json: { data: { attributes: { status: "completed" } } } }
        }
        if (url.endsWith("/analyses/an-2")) {
            analysis2Calls += 1
            const status = analysis2Calls === 1 ? "queued" : "completed"
            return { status: 200, headers: new Map(), json: { data: { attributes: { status } } } }
        }
        throw new Error(`Unexpected mock URL: ${url}`)
    }

    const outcome = await scanReleaseApks({
        files: [
            { name: "UMA-Auto-Plus-v1.10.1-arm64-v8a-release.apk", path: "/tmp/a.apk", sha256: hash1 },
            { name: "UMA-Auto-Plus-v1.10.1-armeabi-v7a-release.apk", path: "/tmp/b.apk", sha256: hash2 },
            { name: "UMA-Auto-Plus-v1.10.1-x86_64-release.apk", path: "/tmp/c.apk", sha256: hash3 },
        ],
        apiKey: secretKey,
        httpRequest: mockHttp,
        now: () => clockMs,
        sleep: async (ms) => {
            clockMs += ms
        },
        log: (line) => logs.push(line),
        onFileReady: (item) => readyOrder.push(item.name),
    })

    assert.equal(outcome.allReady, true)
    assert.equal(uploadUrlCalls, 3, "existing report must skip upload; 429 on upload must fetch fresh upload_url")
    assert.equal(file1PostChecks, 2, "404 on files/{sha256} must keep polling until 200")
    assert.equal(readyOrder[0], "UMA-Auto-Plus-v1.10.1-x86_64-release.apk", "pre-checked existing report emits ready first")
    assert.equal(readyOrder.length, 3)

    for (let i = 1; i < requestTimes.length; i += 1) {
        const gap = requestTimes[i].at - requestTimes[i - 1].at
        assert.ok(
            gap >= MIN_REQUEST_INTERVAL_MS,
            `Expected >= ${MIN_REQUEST_INTERVAL_MS} ms between requests ${i - 1} and ${i}, got ${gap} ms`,
        )
    }
    const retryGapIndex = requestTimes.findIndex(
        (r, idx) => idx > 0 && requestTimes[idx - 1].url === secretUploadUrl2 && r.url.endsWith("/files/upload_url"),
    )
    assert.ok(retryGapIndex > 0)
    assert.equal(requestTimes[retryGapIndex].at - requestTimes[retryGapIndex - 1].at, 25_000)

    const summary = formatSummaryMarkdown("v1.10.1", outcome.results)
    const linkLines = outcome.results.map((r) => formatVtLinkLine(r.name, r.sha256, r.ready))
    const allOutput = [...logs, summary, ...linkLines].join("\n")
    assert.equal(allOutput.includes(secretKey), false, "API key must never appear in logs or summary")
    assert.equal(allOutput.includes(secretUploadUrl1), false, "upload_url must never appear in logs or summary")
    assert.equal(allOutput.includes(secretUploadUrl2), false, "upload_url must never appear in logs or summary")
})

test("scanReleaseApks caps curl maxTimeSec inside the 15-minute deadline and marks completed+404 incomplete at cutoff", async () => {
    const hash1 = sha256Hex("apk-ready")
    const hash2 = sha256Hex("apk-completed-but-404")
    let clockMs = 5_000_000
    const startMs = clockMs
    const seenMaxTimes = []
    let uploads = 0
    let file1Uploaded = false

    const mockHttp = async ({ url, maxTimeSec }) => {
        seenMaxTimes.push(maxTimeSec)
        if (url.endsWith(`/files/${hash1}`)) {
            return {
                status: file1Uploaded ? 200 : 404,
                headers: new Map(),
                json: file1Uploaded
                    ? { data: { id: hash1, attributes: { last_analysis_stats: { harmless: 0, undetected: 60 } } } }
                    : {},
            }
        }
        if (url.endsWith(`/files/${hash2}`)) {
            // Stays 404 even after analysis completes until timeout cutoff.
            return { status: 404, headers: new Map(), json: {} }
        }
        if (url.endsWith("/files/upload_url")) {
            return { status: 200, headers: new Map(), json: { data: "https://www.virustotal.com/_ah/upload/one" } }
        }
        if (url.startsWith("https://www.virustotal.com/_ah/upload/")) {
            uploads += 1
            if (uploads === 1) {
                file1Uploaded = true
                return { status: 200, headers: new Map(), json: { data: { id: "an-ready" } } }
            }
            return { status: 200, headers: new Map(), json: { data: { id: "an-lagging" } } }
        }
        if (url.endsWith("/analyses/an-ready") || url.endsWith("/analyses/an-lagging")) {
            return { status: 200, headers: new Map(), json: { data: { attributes: { status: "completed" } } } }
        }
        throw new Error(`Unexpected URL: ${url}`)
    }

    const outcome = await scanReleaseApks({
        files: [
            { name: "UMA-Auto-Plus-v1.10.1-arm64-v8a-release.apk", path: "/tmp/a.apk", sha256: hash1 },
            { name: "UMA-Auto-Plus-v1.10.1-armeabi-v7a-release.apk", path: "/tmp/b.apk", sha256: hash2 },
        ],
        apiKey: "vt-test-key",
        httpRequest: mockHttp,
        now: () => clockMs,
        sleep: async (ms) => {
            clockMs += ms
        },
        log: () => {},
    })

    assert.equal(outcome.allReady, false)
    assert.ok(clockMs - startMs <= TOTAL_TIMEOUT_MS, "must not exceed 15-minute total cap")
    assert.ok(seenMaxTimes.some((sec) => sec < 300), "curl maxTimeSec must shrink as the deadline approaches")
    assert.equal(outcome.results[0].ready, true)
    assert.equal(outcome.results[1].ready, false, "completed analysis with 404 file report must stay incomplete")
})

test("scanReleaseApks aborts persistent upload failures without resetting transientErrors on upload_url 200 and fails fast on 413", async () => {
    const hash500 = sha256Hex("apk-500")
    const hash413 = sha256Hex("apk-413")
    let clockMs = 1_000_000
    let upload500Attempts = 0
    let upload413Attempts = 0

    const mockHttp = async ({ url, formFilePath }) => {
        if (url.includes("/files/") && !url.endsWith("/upload_url")) {
            return { status: 404, headers: new Map(), json: {} }
        }
        if (url.endsWith("/files/upload_url")) {
            return { status: 200, headers: new Map(), json: { data: "https://www.virustotal.com/_ah/upload/tok" } }
        }
        if (formFilePath === "/tmp/500.apk") {
            upload500Attempts += 1
            return { status: 500, headers: new Map(), json: null }
        }
        if (formFilePath === "/tmp/413.apk") {
            upload413Attempts += 1
            return { status: 413, headers: new Map(), json: null }
        }
        throw new Error(`Unexpected URL: ${url}`)
    }

    const outcome = await scanReleaseApks({
        files: [
            { name: "UMA-Auto-Plus-v1.10.1-arm64-v8a-release.apk", path: "/tmp/500.apk", sha256: hash500 },
            { name: "UMA-Auto-Plus-v1.10.1-x86_64-release.apk", path: "/tmp/413.apk", sha256: hash413 },
        ],
        apiKey: "vt-test-key",
        httpRequest: mockHttp,
        now: () => clockMs,
        sleep: async (ms) => {
            clockMs += ms
        },
        log: () => {},
    })

    assert.equal(outcome.allReady, false)
    assert.equal(upload500Attempts, 5, "upload_url 200 must not reset transientErrors so persistent upload 500 stops at 5")
    assert.equal(upload413Attempts, 1, "non-retryable 413 must fail fast on attempt 1")
})

test("scanReleaseApks treats an in-flight request that finishes past the 15-minute deadline as timed out", async () => {
    const hash = sha256Hex("apk-overrun")
    let clockMs = 1_000_000
    let calls = 0

    const outcome = await scanReleaseApks({
        files: [{ name: "UMA-Auto-Plus-v1.10.1-arm64-v8a-release.apk", path: "/tmp/a.apk", sha256: hash }],
        apiKey: "vt-test-key",
        httpRequest: async () => {
            calls += 1
            clockMs += TOTAL_TIMEOUT_MS + 5_000
            return {
                status: 200,
                headers: new Map(),
                json: { data: { id: hash, attributes: { last_analysis_stats: { undetected: 60 } } } },
            }
        },
        now: () => clockMs,
        sleep: async (ms) => {
            clockMs += ms
        },
        log: () => {},
    })

    assert.equal(calls, 1)
    assert.equal(outcome.allReady, false)
    assert.equal(outcome.results[0].ready, false)
})

test("scanReleaseApks fails fast on HTTP 401 while attaching partialResults and leaking no API key", async () => {
    const secretKey = "vt-bad-secret-key-401"
    const hashReady = sha256Hex("apk-ready-before-401")
    const hashAuth = sha256Hex("apk-auth-401")
    let calls = 0
    let clockMs = 1_000_000
    await assert.rejects(
        () =>
            scanReleaseApks({
                files: [
                    { name: "UMA-Auto-Plus-v1.10.1-arm64-v8a-release.apk", path: "/tmp/a.apk", sha256: hashReady },
                    { name: "UMA-Auto-Plus-v1.10.1-x86_64-release.apk", path: "/tmp/b.apk", sha256: hashAuth },
                ],
                apiKey: secretKey,
                httpRequest: async ({ url }) => {
                    calls += 1
                    if (url.endsWith(`/files/${hashReady}`)) {
                        return {
                            status: 200,
                            headers: new Map(),
                            json: { data: { id: hashReady, attributes: { last_analysis_stats: { undetected: 50 } } } },
                        }
                    }
                    return { status: 401, headers: new Map(), json: null }
                },
                now: () => clockMs,
                sleep: async (ms) => {
                    clockMs += ms
                },
                log: () => {},
            }),
        (err) => {
            assert.match(err.message, /HTTP 401/)
            assert.equal(err.message.includes(secretKey), false)
            assert.equal(Array.isArray(err.partialResults), true)
            assert.equal(err.partialResults[0].ready, true)
            assert.equal(err.partialResults[1].ready, false)
            return true
        },
    )
    assert.equal(calls, 2)
})

test("buildCurlConfig enforces VirusTotal HTTPS host allowlist and curlRequest leaks no temp dir on invalid config", async () => {
    const cfg = buildCurlConfig({
        url: "https://www.virustotal.com/_ah/upload/token",
        apiKey: "key123",
        formFilePath: "/tmp/app.apk",
    })
    assert.match(cfg, /^url = "https:\/\/www\.virustotal\.com\/_ah\/upload\/token"/m)
    assert.match(cfg, /^header = "x-apikey: key123"/m)
    assert.match(cfg, /^form = "file=@\\"\/tmp\/app\.apk\\""/m)
    assert.throws(() => buildCurlConfig({ url: "http://www.virustotal.com/api/v3", apiKey: "key123" }))
    assert.throws(() => buildCurlConfig({ url: "https://example.com/a", apiKey: "key123" }))
    assert.throws(() => buildCurlConfig({ url: "https://www.virustotal.com/a b", apiKey: "key123" }))

    const before = new Set(fs.readdirSync(os.tmpdir()).filter((n) => n.startsWith("vt-curl-")))
    await assert.rejects(() => curlRequest({ url: "https://example.com/bad", apiKey: "key123" }))
    const after = fs.readdirSync(os.tmpdir()).filter((n) => n.startsWith("vt-curl-") && !before.has(n))
    assert.deepEqual(after, [], "invalid curl config must reject before creating a temp directory")
})

test("scanReleaseApks aborts a never-resolving request at the deadline and rejects empty or malformed HTTP 200 reports", async () => {
    const hash = sha256Hex("apk-hung")
    let hungClockMs = 1_000_000
    const hungOutcome = await scanReleaseApks({
        files: [{ name: "UMA-Auto-Plus-v1.10.1-arm64-v8a-release.apk", path: "/tmp/a.apk", sha256: hash }],
        apiKey: "vt-test-key",
        httpRequest: () => new Promise(() => {}),
        now: () => hungClockMs,
        waitDeadline: async (ms) => {
            hungClockMs += ms
        },
        log: () => {},
    })
    assert.equal(hungOutcome.allReady, false)
    assert.equal(hungOutcome.results[0].ready, false)

    // Strict report validation in both pre-check and post-upload polling.
    assert.equal(hasCompletedFileReport({}, hash), false)
    assert.equal(hasCompletedFileReport({ data: { id: hash, attributes: { last_analysis_stats: [] } } }, hash), false)
    assert.equal(hasCompletedFileReport({ data: { id: hash, attributes: { last_analysis_stats: { undetected: 0 } } } }, hash), false)
    assert.equal(hasCompletedFileReport({ data: { id: sha256Hex("other"), attributes: { last_analysis_stats: { undetected: 50 } } } }, hash), false)
    assert.equal(hasCompletedFileReport({ data: { id: hash, attributes: { last_analysis_stats: { undetected: 50 } } } }, hash), true)

    let clockMs = 1_000_000
    let postReportCalls = 0
    const badBodyOutcome = await scanReleaseApks({
        files: [{ name: "UMA-Auto-Plus-v1.10.1-arm64-v8a-release.apk", path: "/tmp/a.apk", sha256: hash }],
        apiKey: "vt-test-key",
        httpRequest: async ({ url }) => {
            if (url.endsWith(`/files/${hash}`)) {
                postReportCalls += 1
                // Pre-check returns empty 200 (must NOT mark ready), then post-upload returns malformed 200 repeatedly.
                return { status: 200, headers: new Map(), json: {} }
            }
            if (url.endsWith("/files/upload_url")) {
                return { status: 200, headers: new Map(), json: { data: "https://www.virustotal.com/_ah/upload/bad200" } }
            }
            if (url.startsWith("https://www.virustotal.com/_ah/upload/")) {
                return { status: 200, headers: new Map(), json: { data: { id: "an-bad200" } } }
            }
            if (url.endsWith("/analyses/an-bad200")) {
                return { status: 200, headers: new Map(), json: { data: { attributes: { status: "completed" } } } }
            }
            throw new Error(`Unexpected URL: ${url}`)
        },
        now: () => clockMs,
        sleep: async (ms) => {
            clockMs += ms
        },
        log: () => {},
    })
    assert.equal(badBodyOutcome.allReady, false)
    assert.equal(badBodyOutcome.results[0].ready, false)
    assert.ok(postReportCalls >= 2, "empty 200 on pre-check must proceed to upload and never mark ready on empty 200 after analysis")
})

test("validateManifestForTag binds manifest tag and exact 3-ABI APK names to requested release tag", () => {
    const validFiles = [
        { name: "UMA-Auto-Plus-v1.10.2-arm64-v8a-release.apk", path: "/tmp/a.apk", sha256: sha256Hex("a") },
        { name: "UMA-Auto-Plus-v1.10.2-armeabi-v7a-release.apk", path: "/tmp/b.apk", sha256: sha256Hex("b") },
        { name: "UMA-Auto-Plus-v1.10.2-x86_64-release.apk", path: "/tmp/c.apk", sha256: sha256Hex("c") },
    ]
    assert.equal(validateManifestForTag({ tag: "v1.10.2", files: validFiles }, "v1.10.2").length, 3)
    assert.throws(() => validateManifestForTag({ tag: "v1.10.1", files: validFiles }, "v1.10.2"))
    assert.throws(() => validateManifestForTag({ files: validFiles }, "v1.10.2"))
    assert.throws(() => validateManifestForTag({ tag: "v1.10.2", files: validFiles.slice(0, 2) }, "v1.10.2"))
})

test("virustotal.yml workflow matches release scan contract and security rules without external YAML deps", () => {
    const raw = fs.readFileSync(WORKFLOW_PATH, "utf8").replace(/\r\n/g, "\n")

    assert.match(raw, /^permissions:\n  contents: read$/m)
    assert.equal(/^concurrency:/m.test(raw), false, "concurrency must be scoped to jobs.scan, not workflow-level")
    assert.match(
        raw,
        /^  scan:\n[\s\S]*?^    concurrency:\n      group: virustotal-release-scan-\$\{\{ inputs\.tag \|\| github\.event\.workflow_run\.head_branch \}\}\n      cancel-in-progress: false$/m,
    )
    assert.match(raw, /workflow_run:\n\s+workflows:\s*\['Build APK'\]\n\s+types:\s*\[completed\]/m)
    assert.match(raw, /workflow_dispatch:\n\s+inputs:\n\s+tag:[\s\S]*?required:\s*true/m)
    assert.match(raw, /runs-on:\s*ubuntu-latest/)
    assert.match(raw, /github\.event_name == 'workflow_dispatch'/)
    assert.match(raw, /github\.event\.workflow_run\.conclusion == 'success'/)
    assert.match(raw, /startsWith\(github\.event\.workflow_run\.head_branch, 'v'\)/)
    assert.match(raw, /--tag "\$TAG"/)
    assert.match(raw, /\^v\[0-9A-Za-z\._\+-\]\+\$/)
    assert.equal(/tr\s+-d\s+'\[:space:\]'/.test(raw), false, "must trim edges only rather than squashing embedded spaces")

    // Every action reference must be pinned by full 40-char commit SHA.
    const usesMatches = [...raw.matchAll(/^\s+uses:\s*([^\s#]+)/gm)].map((m) => m[1])
    assert.ok(usesMatches.length >= 2)
    for (const ref of usesMatches) {
        assert.match(ref, /@[0-9a-f]{40}$/, `Action must be SHA-pinned: ${ref}`)
    }

    // Security invariants: no set -x, no verbose curl, no release mutation, no ${{ ... }} inside run blocks.
    assert.equal(/\bset\s+-x\b/.test(raw), false, "must never enable bash trace")
    assert.equal(/\bcurl\b[^\n]*(\s-v\b|--verbose\b)/.test(raw), false, "must never use verbose curl")
    assert.equal(/gh\s+release\s+(edit|upload|delete|create)/.test(raw), false, "must never mutate releases")

    const runBlocks = [...raw.matchAll(/^(\s+)run:\s*\|\n((?:\1[ \t]+.*\n|\n)*)/gm)].map((m) => m[2])
    assert.equal(runBlocks.length, 2)
    for (const block of runBlocks) {
        assert.equal(block.includes("${{"), false, "must pass GitHub expressions via env vars, never inline in run:")
    }

    // VT_API_KEY appears only once, scoped inside the scan step's env block.
    const vtKeyLines = [...raw.matchAll(/^\s*VT_API_KEY:\s*\$\{\{\s*secrets\.VT_API_KEY\s*\}\}/gm)]
    assert.equal(vtKeyLines.length, 1, "VT_API_KEY must be declared once in the VirusTotal scan step env")
    assert.equal(/^\s*env:\n(?:[ \t]+.*\n)*?\s+VT_API_KEY:/m.test(raw.split("steps:")[0]), false)
})
