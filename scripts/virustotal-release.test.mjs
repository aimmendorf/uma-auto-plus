import assert from "node:assert/strict"
import crypto from "node:crypto"
import fs from "node:fs"
import os from "node:os"
import path from "node:path"
import test from "node:test"
import { fileURLToPath } from "node:url"
import { load as parseYaml } from "js-yaml"
import {
    MAX_BACKOFF_MS,
    MIN_REQUEST_INTERVAL_MS,
    TOTAL_TIMEOUT_MS,
    buildCurlConfig,
    buildVirusTotalGuiUrl,
    formatSummaryMarkdown,
    formatVtLinkLine,
    normalizeSha256Digest,
    parseResponseHeaders,
    parseRetryAfterMs,
    scanReleaseApks,
    validateReleaseTag,
    verifyDownloadedApkDigests,
} from "./virustotal-release.mjs"

const REPO_ROOT = path.resolve(path.dirname(fileURLToPath(import.meta.url)), "..")
const WORKFLOW_PATH = path.join(REPO_ROOT, ".github", "workflows", "virustotal.yml")

function sha256Hex(text) {
    return crypto.createHash("sha256").update(text).digest("hex")
}

test("digest normalization, tag validation, and VT link formatting", () => {
    const sampleHash = sha256Hex("arm64-apk")
    assert.equal(normalizeSha256Digest(`sha256:${sampleHash.toUpperCase()}`), sampleHash)
    assert.equal(normalizeSha256Digest(sampleHash), sampleHash)
    assert.equal(normalizeSha256Digest("sha256:not-a-hash"), null)
    assert.equal(normalizeSha256Digest(null), null)

    assert.equal(validateReleaseTag("v1.10.1"), "v1.10.1")
    assert.throws(() => validateReleaseTag("1.10.1"))
    assert.throws(() => validateReleaseTag("v1.10.1; rm -rf /"))
    assert.throws(() => validateReleaseTag("v1..2"))

    assert.equal(
        buildVirusTotalGuiUrl(sampleHash),
        `https://www.virustotal.com/gui/file/${sampleHash}`,
    )
    assert.equal(
        formatVtLinkLine("app-arm64-v8a-release.apk", sampleHash, true),
        `VT_LINK app-arm64-v8a-release.apk https://www.virustotal.com/gui/file/${sampleHash} ready`,
    )
    assert.equal(
        formatVtLinkLine("app-x86_64-release.apk", sampleHash, false),
        `VT_LINK app-x86_64-release.apk https://www.virustotal.com/gui/file/${sampleHash} incomplete`,
    )
})

test("verifyDownloadedApkDigests passes on matching digests and fails closed on mismatch or missing digest", async () => {
    const tmpDir = fs.mkdtempSync(path.join(os.tmpdir(), "vt-digest-test-"))
    try {
        const apkA = path.join(tmpDir, "app-arm64-v8a-release.apk")
        const apkB = path.join(tmpDir, "app-x86_64-release.apk")
        fs.writeFileSync(apkA, "payload-arm64")
        fs.writeFileSync(apkB, "payload-x86")
        const hashA = sha256Hex("payload-arm64")
        const hashB = sha256Hex("payload-x86")

        const okRelease = {
            assets: [
                { name: "UMA-Auto-Plus-Open-Dashboard.zip", digest: `sha256:${sha256Hex("zip")}` },
                { name: "app-x86_64-release.apk", digest: `sha256:${hashB}` },
                { name: "app-arm64-v8a-release.apk", digest: `sha256:${hashA}` },
            ],
        }
        const verified = await verifyDownloadedApkDigests({ releaseData: okRelease, apksDir: tmpDir })
        assert.deepEqual(
            verified.map((v) => ({ name: v.name, sha256: v.sha256 })),
            [
                { name: "app-arm64-v8a-release.apk", sha256: hashA },
                { name: "app-x86_64-release.apk", sha256: hashB },
            ],
        )

        const badDigestRelease = {
            assets: [
                { name: "app-arm64-v8a-release.apk", digest: `sha256:${"0".repeat(64)}` },
                { name: "app-x86_64-release.apk", digest: `sha256:${hashB}` },
            ],
        }
        await assert.rejects(
            () => verifyDownloadedApkDigests({ releaseData: badDigestRelease, apksDir: tmpDir }),
            /SHA-256 digest mismatch/,
        )

        const missingDigestRelease = {
            assets: [
                { name: "app-arm64-v8a-release.apk", digest: null },
                { name: "app-x86_64-release.apk", digest: `sha256:${hashB}` },
            ],
        }
        await assert.rejects(
            () => verifyDownloadedApkDigests({ releaseData: missingDigestRelease, apksDir: tmpDir }),
            /missing a valid sha256 digest/,
        )
    } finally {
        fs.rmSync(tmpDir, { recursive: true, force: true })
    }
})

test("parseRetryAfterMs handles delta-seconds, HTTP dates, bounds, and exponential fallback", () => {
    const now = Date.UTC(2026, 11, 13, 2, 0, 0)
    assert.equal(parseRetryAfterMs("45", now, 1), 45_000)
    assert.equal(parseRetryAfterMs("5", now, 1), MIN_REQUEST_INTERVAL_MS)
    assert.equal(parseRetryAfterMs("9999", now, 1), MAX_BACKOFF_MS)
    assert.equal(parseRetryAfterMs("Sun, 13 Dec 2026 02:01:30 GMT", now, 1), 90_000)
    assert.equal(parseRetryAfterMs("Sun, 13 Dec 2026 01:59:00 GMT", now, 1), MIN_REQUEST_INTERVAL_MS)
    assert.equal(parseRetryAfterMs("", now, 1), 32_000)
    assert.equal(parseRetryAfterMs("garbage", now, 2), 64_000)
    assert.equal(parseRetryAfterMs("", now, 10), MAX_BACKOFF_MS)

    const headers = parseResponseHeaders("HTTP/2 429\r\nRetry-After: 42\r\nContent-Type: application/json\r\n\r\n")
    assert.equal(headers.get("retry-after"), "42")
})

test("scanReleaseApks paces all VT requests >= 16 s apart, honors 429 Retry-After, requires completed + files 200, and leaks no key or upload URL", async () => {
    const secretKey = "vt-super-secret-key-99999"
    const secretUploadUrl1 = "https://www.virustotal.com/_ah/upload/secret-token-one"
    const secretUploadUrl2 = "https://www.virustotal.com/_ah/upload/secret-token-two"
    const hash1 = sha256Hex("apk1")
    const hash2 = sha256Hex("apk2")

    let clockMs = 1_000_000
    const requestTimes = []
    const logs = []
    let uploadUrlCalls = 0
    let file1ReportCalls = 0
    let analysis2Calls = 0

    const mockHttp = async ({ url, apiKey, formFilePath }) => {
        assert.equal(apiKey, secretKey)
        requestTimes.push({ at: clockMs, url, hasFile: Boolean(formFilePath) })

        if (url.endsWith("/files/upload_url")) {
            uploadUrlCalls += 1
            if (uploadUrlCalls === 1) return { status: 200, headers: new Map(), json: { data: secretUploadUrl1 } }
            return { status: 200, headers: new Map(), json: { data: secretUploadUrl2 } }
        }
        if (url === secretUploadUrl1) {
            return { status: 200, headers: new Map(), json: { data: { id: "an-1" } } }
        }
        if (url === secretUploadUrl2) {
            // Return 429 once so a fresh single-use upload_url must be requested after Retry-After.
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
        if (url.endsWith(`/files/${hash1}`)) {
            file1ReportCalls += 1
            // First check lags with 404, second returns 200: must not become ready until 200.
            return { status: file1ReportCalls === 1 ? 404 : 200, headers: new Map(), json: {} }
        }
        if (url.endsWith("/analyses/an-2")) {
            analysis2Calls += 1
            const status = analysis2Calls === 1 ? "queued" : "completed"
            return { status: 200, headers: new Map(), json: { data: { attributes: { status } } } }
        }
        if (url.endsWith(`/files/${hash2}`)) {
            return { status: 200, headers: new Map(), json: { data: { id: hash2 } } }
        }
        throw new Error(`Unexpected mock URL: ${url}`)
    }

    const outcome = await scanReleaseApks({
        files: [
            { name: "app-arm64-v8a-release.apk", path: "/tmp/a.apk", sha256: hash1 },
            { name: "app-x86_64-release.apk", path: "/tmp/b.apk", sha256: hash2 },
        ],
        apiKey: secretKey,
        httpRequest: mockHttp,
        now: () => clockMs,
        sleep: async (ms) => {
            clockMs += ms
        },
        log: (line) => logs.push(line),
    })

    assert.equal(outcome.allReady, true)
    assert.equal(uploadUrlCalls, 3, "429 on single-use upload URL must fetch a fresh upload_url")
    assert.equal(file1ReportCalls, 2, "404 on files/{sha256} must keep polling until 200")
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

test("scanReleaseApks enforces 15-minute total timeout and reports incomplete files", async () => {
    const hash1 = sha256Hex("apk-ready")
    const hash2 = sha256Hex("apk-slow")
    let clockMs = 5_000_000
    const startMs = clockMs

    const mockHttp = async ({ url }) => {
        if (url.endsWith("/files/upload_url")) {
            return { status: 200, headers: new Map(), json: { data: "https://www.virustotal.com/_ah/upload/one" } }
        }
        if (url.startsWith("https://www.virustotal.com/_ah/upload/")) {
            return {
                status: 200,
                headers: new Map(),
                json: { data: { id: clockMs < startMs + 30_000 ? "an-ready" : "an-slow" } },
            }
        }
        if (url.endsWith("/analyses/an-ready")) {
            return { status: 200, headers: new Map(), json: { data: { attributes: { status: "completed" } } } }
        }
        if (url.endsWith(`/files/${hash1}`)) {
            return { status: 200, headers: new Map(), json: {} }
        }
        if (url.endsWith("/analyses/an-slow")) {
            return { status: 200, headers: new Map(), json: { data: { attributes: { status: "queued" } } } }
        }
        throw new Error(`Unexpected URL: ${url}`)
    }

    const outcome = await scanReleaseApks({
        files: [
            { name: "app-arm64-v8a-release.apk", path: "/tmp/a.apk", sha256: hash1 },
            { name: "app-armeabi-v7a-release.apk", path: "/tmp/b.apk", sha256: hash2 },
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
    assert.equal(outcome.results[0].ready, true)
    assert.equal(outcome.results[1].ready, false)

    const summary = formatSummaryMarkdown("v1.10.1", outcome.results)
    assert.match(summary, /Incomplete files at cutoff: `app-armeabi-v7a-release\.apk`\./)
})

test("buildCurlConfig refuses non-HTTPS URLs and passes credentials only via config stdin", () => {
    const cfg = buildCurlConfig({
        url: "https://www.virustotal.com/_ah/upload/token",
        apiKey: "key123",
        formFilePath: "/tmp/app.apk",
    })
    assert.match(cfg, /^url = "https:\/\/www\.virustotal\.com\/_ah\/upload\/token"/m)
    assert.match(cfg, /^header = "x-apikey: key123"/m)
    assert.match(cfg, /^form = "file=@\\"\/tmp\/app\.apk\\""/m)
    assert.throws(() => buildCurlConfig({ url: "http://example.com", apiKey: "key123" }))
    assert.throws(() => buildCurlConfig({ url: "https://example.com/a b", apiKey: "key123" }))
})

test("scanReleaseApks fails fast on HTTP 401 without leaking API key", async () => {
    const secretKey = "vt-bad-secret-key-401"
    const hash1 = sha256Hex("apk-auth")
    let calls = 0
    await assert.rejects(
        () =>
            scanReleaseApks({
                files: [{ name: "app-arm64-v8a-release.apk", path: "/tmp/a.apk", sha256: hash1 }],
                apiKey: secretKey,
                httpRequest: async () => {
                    calls += 1
                    return { status: 401, headers: new Map(), json: null }
                },
                now: () => 1_000_000,
                sleep: async () => {},
                log: () => {},
            }),
        (err) => {
            assert.match(err.message, /HTTP 401/)
            assert.equal(err.message.includes(secretKey), false)
            return true
        },
    )
    assert.equal(calls, 1)
})

test("virustotal.yml workflow matches release scan YAML contract and security rules", () => {
    const raw = fs.readFileSync(WORKFLOW_PATH, "utf8")
    const doc = parseYaml(raw)

    assert.equal(doc.permissions?.contents, "read")
    assert.deepEqual(doc.on?.workflow_run?.workflows, ["Build APK"])
    assert.deepEqual(doc.on?.workflow_run?.types, ["completed"])
    assert.equal(doc.on?.workflow_dispatch?.inputs?.tag?.required, true)

    const scanJob = doc.jobs?.scan
    assert.ok(scanJob, "scan job must exist")
    assert.equal(scanJob["runs-on"], "ubuntu-latest")
    assert.match(scanJob.if, /workflow_dispatch/)
    assert.match(scanJob.if, /workflow_run\.conclusion == 'success'/)
    assert.match(scanJob.if, /startsWith\(github\.event\.workflow_run\.head_branch, 'v'\)/)

    // Every action reference must be pinned by full 40-char commit SHA.
    for (const step of scanJob.steps || []) {
        if (step.uses) {
            assert.match(step.uses, /@[0-9a-f]{40}$/, `Action must be SHA-pinned: ${step.uses}`)
        }
    }

    // Security invariants: no set -x, no verbose curl, VT_API_KEY only in the scan step env, never edit releases.
    assert.equal(/\bset\s+-x\b/.test(raw), false, "must never enable bash trace")
    assert.equal(/\bcurl\b[^\n]*(\s-v\b|--verbose\b)/.test(raw), false, "must never use verbose curl")
    assert.equal(/gh\s+release\s+(edit|upload|delete|create)/.test(raw), false, "must never mutate releases")

    const stepsWithVtKey = (scanJob.steps || []).filter((s) => s.env && "VT_API_KEY" in s.env)
    assert.equal(stepsWithVtKey.length, 1, "VT_API_KEY must be scoped to the VirusTotal step env only")
    assert.equal("VT_API_KEY" in (doc.env || {}), false)
    assert.equal("VT_API_KEY" in (scanJob.env || {}), false)
})
