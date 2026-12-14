#!/usr/bin/env node
/**
 * Release APK digest verification and VirusTotal v3 scanning helper.
 *
 * Contract:
 * - Verifies the expected 3 ABI release APKs against the GitHub Release API `digest` field before uploading.
 * - Pre-checks `GET /api/v3/files/{sha256}` so already-analyzed releases mark ready without re-uploading.
 * - Uploads unindexed APKs through VirusTotal's single-use upload_url (for files over 32 MB).
 * - Enforces at least 16 s between any two VirusTotal requests across all files, respects HTTP 429
 *   Retry-After, caps per-request curl timeout inside the 15-minute deadline, and emits each ready
 *   `VT_LINK` line immediately.
 * - Marks a file `ready` only after its analysis status is `completed` and `GET /api/v3/files/{sha256}`
 *   returns HTTP 200 (or an existing completed file report is already present on pre-check).
 * - Never prints VT_API_KEY or any upload_url; passes both to curl via stdin (`-K -`) without verbose
 *   output or raw curl stderr echo, and restricts outbound requests to virustotal.com HTTPS hosts.
 */

import { spawn } from "node:child_process"
import crypto from "node:crypto"
import fs from "node:fs"
import os from "node:os"
import path from "node:path"
import { fileURLToPath } from "node:url"

export const VT_API_BASE = "https://www.virustotal.com/api/v3"
export const VT_GUI_FILE_PREFIX = "https://www.virustotal.com/gui/file/"
export const MIN_REQUEST_INTERVAL_MS = 16_000
export const MAX_BACKOFF_MS = 300_000
export const TOTAL_TIMEOUT_MS = 15 * 60 * 1000
export const MAX_TRANSIENT_ERRORS_PER_FILE = 5
export const DEADLINE_SAFETY_MARGIN_MS = 10_000
export const EXPECTED_RELEASE_APK_ABIS = ["arm64-v8a", "armeabi-v7a", "x86_64"]

const SHA256_HEX_RE = /^[0-9a-f]{64}$/i
const TAG_RE = /^v[0-9A-Za-z._+-]+$/

export function validateReleaseTag(tag) {
    if (typeof tag !== "string") {
        throw new Error("Release tag must be a non-empty string.")
    }
    const trimmed = tag.trim()
    if (!TAG_RE.test(trimmed) || trimmed.includes("..")) {
        throw new Error(`Invalid release tag: ${trimmed}`)
    }
    return trimmed
}

export function expectedReleaseApkNames(tag) {
    const validTag = validateReleaseTag(tag)
    return EXPECTED_RELEASE_APK_ABIS.map((abi) => `UMA-Auto-Plus-${validTag}-${abi}-release.apk`).sort((a, b) =>
        a.localeCompare(b),
    )
}

export function isAllowedVirusTotalUrl(url) {
    if (typeof url !== "string" || !url || /[\r\n\s]/.test(url)) return false
    let parsed
    try {
        parsed = new URL(url)
    } catch {
        return false
    }
    if (parsed.protocol !== "https:") return false
    if (parsed.username || parsed.password) return false
    const host = parsed.hostname.toLowerCase()
    return host === "virustotal.com" || host.endsWith(".virustotal.com")
}

export function normalizeSha256Digest(digest) {
    if (typeof digest !== "string") return null
    const trimmed = digest.trim()
    const match = /^(?:sha256:)?([0-9a-f]{64})$/i.exec(trimmed)
    return match ? match[1].toLowerCase() : null
}

export function buildVirusTotalGuiUrl(sha256) {
    const normalized = normalizeSha256Digest(sha256)
    if (!normalized) {
        throw new Error("Invalid SHA-256 digest for VirusTotal link.")
    }
    return `${VT_GUI_FILE_PREFIX}${normalized}`
}

export function formatVtLinkLine(assetName, sha256, ready) {
    if (typeof assetName !== "string" || !assetName.trim() || /\s/.test(assetName)) {
        throw new Error(`Invalid asset name for VT_LINK output: ${assetName}`)
    }
    const status = ready ? "ready" : "incomplete"
    return `VT_LINK ${assetName} ${buildVirusTotalGuiUrl(sha256)} ${status}`
}

export function formatSummaryMarkdown(tag, results) {
    const lines = [
        `## VirusTotal Release Scan (\`${tag}\`)`,
        "",
        "| Asset | SHA-256 | Status | Report |",
        "| --- | --- | --- | --- |",
    ]
    for (const item of results) {
        const status = item.ready ? "ready" : "incomplete"
        const url = buildVirusTotalGuiUrl(item.sha256)
        lines.push(`| \`${item.name}\` | \`${item.sha256}\` | ${status} | [VirusTotal](${url}) |`)
    }
    const incomplete = results.filter((r) => !r.ready)
    if (incomplete.length > 0) {
        lines.push("")
        lines.push(
            `Incomplete files at cutoff: ${incomplete.map((r) => `\`${r.name}\``).join(", ")}.`,
        )
    }
    lines.push("")
    return lines.join("\n")
}

export function parseRetryAfterMs(headerValue, nowMs = Date.now(), attempt = 1, maxRetryAfterMs = TOTAL_TIMEOUT_MS) {
    const boundedFallback = Math.min(
        MAX_BACKOFF_MS,
        MIN_REQUEST_INTERVAL_MS * Math.pow(2, Math.max(1, attempt)),
    )
    if (typeof headerValue !== "string" || !headerValue.trim()) {
        return boundedFallback
    }
    const trimmed = headerValue.trim()
    if (/^\d+$/.test(trimmed)) {
        const seconds = Number.parseInt(trimmed, 10)
        const ms = seconds * 1000
        return Math.min(maxRetryAfterMs, Math.max(MIN_REQUEST_INTERVAL_MS, ms))
    }
    const parsedDateMs = Date.parse(trimmed)
    if (Number.isFinite(parsedDateMs)) {
        const deltaMs = parsedDateMs - nowMs
        return Math.min(maxRetryAfterMs, Math.max(MIN_REQUEST_INTERVAL_MS, deltaMs))
    }
    return boundedFallback
}

export function computeFileSha256(filePath) {
    return new Promise((resolve, reject) => {
        const hash = crypto.createHash("sha256")
        const stream = fs.createReadStream(filePath)
        stream.on("data", (chunk) => hash.update(chunk))
        stream.on("error", reject)
        stream.on("end", () => resolve(hash.digest("hex").toLowerCase()))
    })
}

export async function verifyDownloadedApkDigests({
    releaseData,
    apksDir,
    tag = null,
    hashFile = computeFileSha256,
}) {
    const assets = Array.isArray(releaseData?.assets) ? releaseData.assets : []
    const releaseApks = assets
        .filter((a) => typeof a?.name === "string" && a.name.toLowerCase().endsWith(".apk"))
        .sort((a, b) => a.name.localeCompare(b.name))

    if (releaseApks.length === 0) {
        throw new Error("Release has no *.apk assets to verify.")
    }

    const releaseNames = releaseApks.map((a) => a.name)
    if (tag !== null) {
        const expectedForTag = expectedReleaseApkNames(tag)
        if (
            releaseNames.length !== expectedForTag.length ||
            releaseNames.some((name, idx) => name !== expectedForTag[idx])
        ) {
            throw new Error(
                `Release APK set [${releaseNames.join(", ")}] does not match expected ABI APKs [${expectedForTag.join(", ")}].`,
            )
        }
    }

    const downloadedFiles = fs
        .readdirSync(apksDir, { withFileTypes: true })
        .filter((d) => d.isFile() && d.name.toLowerCase().endsWith(".apk"))
        .map((d) => d.name)
        .sort((a, b) => a.localeCompare(b))

    if (
        downloadedFiles.length !== releaseNames.length ||
        downloadedFiles.some((name, idx) => name !== releaseNames[idx])
    ) {
        throw new Error(
            `Downloaded APK set [${downloadedFiles.join(", ")}] does not match release APK assets [${releaseNames.join(", ")}].`,
        )
    }

    const verified = []
    for (const asset of releaseApks) {
        const expectedDigest = normalizeSha256Digest(asset.digest)
        if (!expectedDigest) {
            throw new Error(`Release asset ${asset.name} is missing a valid sha256 digest in GitHub API metadata.`)
        }
        const filePath = path.join(apksDir, asset.name)
        const actualDigest = (await hashFile(filePath)).toLowerCase()
        if (!SHA256_HEX_RE.test(actualDigest) || actualDigest !== expectedDigest) {
            throw new Error(
                `SHA-256 digest mismatch for ${asset.name}: expected ${expectedDigest}, computed ${actualDigest}.`,
            )
        }
        verified.push({
            name: asset.name,
            path: filePath,
            sha256: actualDigest,
        })
    }
    return verified
}

function escapeCurlConfigValue(value) {
    return value.replace(/\\/g, "\\\\").replace(/"/g, '\\"')
}

export function buildCurlConfig({ url, apiKey, formFilePath = null }) {
    if (!isAllowedVirusTotalUrl(url)) {
        throw new Error("Refusing to call non-VirusTotal, non-HTTPS, or malformed URL.")
    }
    if (typeof apiKey !== "string" || !apiKey.trim() || /[\r\n]/.test(apiKey)) {
        throw new Error("Invalid VirusTotal API key format.")
    }
    const lines = [
        `url = "${escapeCurlConfigValue(url)}"`,
        `header = "x-apikey: ${escapeCurlConfigValue(apiKey.trim())}"`,
        'header = "accept: application/json"',
    ]
    if (formFilePath) {
        if (/[\r\n]/.test(formFilePath)) {
            throw new Error("Invalid APK file path for upload.")
        }
        lines.push(`form = "file=@\\"${escapeCurlConfigValue(formFilePath)}\\""`)
    }
    return `${lines.join("\n")}\n`
}

export function parseResponseHeaders(rawHeaders) {
    const headers = new Map()
    if (typeof rawHeaders !== "string" || !rawHeaders) return headers
    const blocks = rawHeaders.split(/\r?\n\r?\n/).filter((b) => b.trim().length > 0)
    const lastBlock = blocks[blocks.length - 1] || ""
    for (const line of lastBlock.split(/\r?\n/)) {
        const colonIdx = line.indexOf(":")
        if (colonIdx <= 0) continue
        const key = line.slice(0, colonIdx).trim().toLowerCase()
        const value = line.slice(colonIdx + 1).trim()
        headers.set(key, value)
    }
    return headers
}

export async function curlRequest({ url, apiKey, formFilePath = null, maxTimeSec = 300 }) {
    const config = buildCurlConfig({ url, apiKey, formFilePath })
    const boundedMaxTime = Math.max(1, Math.min(300, Math.floor(Number(maxTimeSec) || 300)))
    const tmpDir = fs.mkdtempSync(path.join(os.tmpdir(), "vt-curl-"))
    const headersPath = path.join(tmpDir, "headers.txt")
    const bodyPath = path.join(tmpDir, "body.json")
    try {
        const result = await new Promise((resolve, reject) => {
            let settled = false
            const finishResolve = (value) => {
                if (settled) return
                settled = true
                resolve(value)
            }
            const finishReject = (err) => {
                if (settled) return
                settled = true
                reject(err)
            }
            // Never pass -v/--verbose or -S/--show-error, and pass URL + x-apikey only over stdin (-K -).
            const args = [
                "--silent",
                "--max-time",
                String(boundedMaxTime),
                "--dump-header",
                headersPath,
                "--output",
                bodyPath,
                "--write-out",
                "%{http_code}",
                "-K",
                "-",
            ]
            const child = spawn("curl", args, { stdio: ["pipe", "pipe", "pipe"] })
            const hardKillTimer = setTimeout(() => {
                try {
                    child.kill("SIGKILL")
                } catch {
                    // Best-effort cleanup if the process already exited.
                }
                finishReject(new Error(`curl exceeded hard timeout (${boundedMaxTime}s)`))
            }, (boundedMaxTime + 5) * 1000)
            hardKillTimer.unref?.()
            const clearKillTimer = () => clearTimeout(hardKillTimer)
            let stdout = ""
            child.stdout.on("data", (chunk) => {
                stdout += chunk.toString("utf8")
            })
            // Discard raw curl stderr so an upload URL can never be echoed on transport errors.
            child.stderr.resume()
            child.stdin.on("error", () => {})
            child.on("error", () => {
                clearKillTimer()
                finishReject(new Error("Failed to invoke curl."))
            })
            child.on("close", (code) => {
                clearKillTimer()
                if (code !== 0) {
                    finishReject(new Error(`curl exited with status ${code}`))
                    return
                }
                try {
                    const status = Number.parseInt(stdout.trim(), 10)
                    const rawHeaders = fs.existsSync(headersPath) ? fs.readFileSync(headersPath, "utf8") : ""
                    const bodyText = fs.existsSync(bodyPath) ? fs.readFileSync(bodyPath, "utf8") : ""
                    let json = null
                    if (bodyText.trim()) {
                        try {
                            json = JSON.parse(bodyText)
                        } catch {
                            json = null
                        }
                    }
                    finishResolve({
                        status: Number.isFinite(status) ? status : 0,
                        headers: parseResponseHeaders(rawHeaders),
                        json,
                    })
                } catch {
                    finishReject(new Error("Failed to read curl response files."))
                }
            })
            child.stdin.end(config)
        })
        return result
    } finally {
        fs.rmSync(tmpDir, { recursive: true, force: true })
    }
}

function isPlainObject(value) {
    return Boolean(value) && typeof value === "object" && !Array.isArray(value)
}

export function hasCompletedFileReport(json, expectedSha256) {
    if (!isPlainObject(json) || !isPlainObject(json.data)) return false
    const expected = normalizeSha256Digest(expectedSha256)
    const reportId = normalizeSha256Digest(json.data.id)
    if (!expected || reportId !== expected) return false
    const stats = json.data.attributes?.last_analysis_stats
    if (!isPlainObject(stats)) return false
    const values = Object.values(stats)
    if (values.length === 0) return false
    let totalEngines = 0
    for (const v of values) {
        if (typeof v !== "number" || !Number.isFinite(v) || v < 0) return false
        totalEngines += v
    }
    return totalEngines > 0
}

export function validateManifestForTag(manifest, tag) {
    const validTag = validateReleaseTag(tag)
    if (!isPlainObject(manifest)) {
        throw new Error("Invalid scan manifest.")
    }
    if (validateReleaseTag(manifest.tag || "") !== validTag) {
        throw new Error(`Manifest tag does not match requested release tag ${validTag}.`)
    }
    if (!Array.isArray(manifest.files) || manifest.files.length === 0) {
        throw new Error("Manifest contains no APK entries.")
    }
    const expectedNames = new Set(expectedReleaseApkNames(validTag))
    const seenNames = new Set()
    for (const item of manifest.files) {
        if (!isPlainObject(item) || typeof item.name !== "string" || typeof item.path !== "string") {
            throw new Error("Manifest contains a malformed APK entry.")
        }
        if (!normalizeSha256Digest(item.sha256)) {
            throw new Error(`Manifest entry ${item.name} has an invalid SHA-256 digest.`)
        }
        if (seenNames.has(item.name)) {
            throw new Error(`Duplicate manifest APK entry: ${item.name}`)
        }
        seenNames.add(item.name)
    }
    if (seenNames.size !== expectedNames.size || [...expectedNames].some((name) => !seenNames.has(name))) {
        throw new Error(`Manifest APK set does not match expected ABIs for ${validTag}.`)
    }
    return manifest.files
}

function defaultWaitDeadline(ms, signal) {
    return new Promise((resolve) => {
        if (signal?.aborted) {
            resolve()
            return
        }
        const timer = setTimeout(resolve, Math.max(1, ms))
        timer.unref?.()
        signal?.addEventListener(
            "abort",
            () => {
                clearTimeout(timer)
                resolve()
            },
            { once: true },
        )
    })
}

function isNonRetryableClientError(status) {
    return status >= 400 && status < 500 && status !== 408 && status !== 429
}

export async function scanReleaseApks({
    files,
    apiKey,
    httpRequest = curlRequest,
    now = () => Date.now(),
    sleep = (ms) => new Promise((resolve) => setTimeout(resolve, ms)),
    waitDeadline = defaultWaitDeadline,
    minIntervalMs = MIN_REQUEST_INTERVAL_MS,
    totalTimeoutMs = TOTAL_TIMEOUT_MS,
    log = (line) => console.log(line),
    onFileReady = null,
}) {
    if (!Array.isArray(files) || files.length === 0) {
        throw new Error("No verified APK files supplied to scan.")
    }
    if (typeof apiKey !== "string" || !apiKey.trim()) {
        throw new Error("VT_API_KEY is required.")
    }

    const startMs = now()
    const deadlineMs = startMs + totalTimeoutMs
    let lastRequestAtMs = null
    let rateLimitUntilMs = 0
    let rateLimitAttempt = 0

    const states = files.map((file) => ({
        name: file.name,
        path: file.path,
        sha256: normalizeSha256Digest(file.sha256),
        preChecked: false,
        uploadUrl: null,
        analysisId: null,
        analysisCompleted: false,
        fileReportReady: false,
        readyEmitted: false,
        transientErrors: 0,
        aborted: false,
    }))
    for (const st of states) {
        if (!st.sha256) {
            throw new Error(`Invalid SHA-256 digest in manifest for ${st.name}.`)
        }
    }

    function buildResults() {
        return states.map((st) => ({
            name: st.name,
            sha256: st.sha256,
            url: buildVirusTotalGuiUrl(st.sha256),
            ready: st.analysisCompleted && st.fileReportReady,
        }))
    }

    function markReady(st) {
        st.analysisCompleted = true
        st.fileReportReady = true
        st.transientErrors = 0
        if (!st.readyEmitted) {
            st.readyEmitted = true
            onFileReady?.({
                name: st.name,
                sha256: st.sha256,
                url: buildVirusTotalGuiUrl(st.sha256),
                ready: true,
            })
        }
    }

    async function waitForNextSlot() {
        const currentMs = now()
        const intervalDueMs = lastRequestAtMs === null ? currentMs : lastRequestAtMs + minIntervalMs
        const nextAllowedMs = Math.max(currentMs, intervalDueMs, rateLimitUntilMs)
        if (nextAllowedMs + DEADLINE_SAFETY_MARGIN_MS >= deadlineMs) {
            return false
        }
        const waitMs = nextAllowedMs - currentMs
        if (waitMs > 0) {
            await sleep(waitMs)
        }
        return now() + DEADLINE_SAFETY_MARGIN_MS < deadlineMs
    }

    async function callVt({ url, formFilePath = null, label }) {
        const okToRun = await waitForNextSlot()
        if (!okToRun) {
            return { timedOut: true }
        }
        const remainingBeforeMs = deadlineMs - now()
        if (remainingBeforeMs <= DEADLINE_SAFETY_MARGIN_MS) {
            return { timedOut: true }
        }
        const maxTimeSec = Math.max(
            1,
            Math.min(300, Math.floor((remainingBeforeMs - DEADLINE_SAFETY_MARGIN_MS) / 1000)),
        )
        const deadlineController = new AbortController()
        try {
            const raceOutcome = await Promise.race([
                httpRequest({ url, apiKey, formFilePath, maxTimeSec }).then((response) => ({
                    kind: "response",
                    response,
                })),
                waitDeadline(remainingBeforeMs, deadlineController.signal).then(() => ({
                    kind: "deadline",
                })),
            ])
            deadlineController.abort()
            if (raceOutcome.kind === "deadline") {
                lastRequestAtMs = Math.max(now(), deadlineMs)
                return { timedOut: true }
            }
            const { response } = raceOutcome
            lastRequestAtMs = now()
            if (response.status === 401 || response.status === 403) {
                const authErr = new Error(
                    `VirusTotal rejected authentication (HTTP ${response.status}) during ${label}.`,
                )
                authErr.partialResults = buildResults()
                throw authErr
            }
            if (lastRequestAtMs >= deadlineMs) {
                return { timedOut: true }
            }
            if (response.status === 429) {
                rateLimitAttempt += 1
                const retryHeader = response.headers?.get?.("retry-after") ?? ""
                const backoffMs = parseRetryAfterMs(retryHeader, lastRequestAtMs, rateLimitAttempt, totalTimeoutMs)
                rateLimitUntilMs = Math.max(rateLimitUntilMs, lastRequestAtMs + backoffMs)
                log(`VirusTotal rate limit (HTTP 429) during ${label}; backing off ${Math.ceil(backoffMs / 1000)}s.`)
                return { rateLimited: true, response }
            }
            rateLimitAttempt = 0
            return { response }
        } catch (err) {
            deadlineController.abort()
            lastRequestAtMs = now()
            if (err instanceof Error && err.message.startsWith("VirusTotal rejected authentication")) {
                throw err
            }
            if (lastRequestAtMs >= deadlineMs) {
                return { timedOut: true }
            }
            log(`VirusTotal transport error during ${label}: ${err instanceof Error ? err.message : "request failed"}`)
            return { transportError: true }
        }
    }

    function recordTransientError(st, label, status) {
        st.transientErrors += 1
        if (status !== undefined) {
            log(`VirusTotal HTTP ${status} during ${label} for ${st.name} (attempt ${st.transientErrors}/${MAX_TRANSIENT_ERRORS_PER_FILE}).`)
        }
        if (
            (status !== undefined && isNonRetryableClientError(status)) ||
            st.transientErrors >= MAX_TRANSIENT_ERRORS_PER_FILE
        ) {
            st.aborted = true
            log(`Giving up on ${st.name} after ${st.transientErrors} failed request(s).`)
        }
    }

    // Phase 0: pre-check whether VirusTotal already holds a completed file report for this SHA-256.
    while (now() < deadlineMs) {
        const pendingPreChecks = states.filter((st) => !st.preChecked && !st.aborted)
        if (pendingPreChecks.length === 0) break
        let timedOut = false
        for (const st of pendingPreChecks) {
            const res = await callVt({
                url: `${VT_API_BASE}/files/${st.sha256}`,
                label: `pre-check (${st.name})`,
            })
            if (res.timedOut) {
                timedOut = true
                break
            }
            if (res.rateLimited) continue
            if (res.transportError) {
                recordTransientError(st, "pre-check")
                continue
            }
            const { status, json } = res.response
            if (status === 200) {
                st.preChecked = true
                if (hasCompletedFileReport(json, st.sha256)) {
                    markReady(st)
                    log(`Existing VirusTotal report already ready for ${st.name}; skipping upload.`)
                }
            } else if (status === 404) {
                st.preChecked = true
            } else {
                recordTransientError(st, "pre-check", status)
            }
        }
        if (timedOut) break
    }

    // Phase 1: upload all remaining APKs first so VirusTotal analyzes them concurrently while we pace requests.
    while (now() < deadlineMs) {
        const pendingUploads = states.filter(
            (st) => !(st.analysisCompleted && st.fileReportReady) && !st.analysisId && !st.aborted,
        )
        if (pendingUploads.length === 0) break
        let timedOut = false
        for (const st of pendingUploads) {
            if (!st.uploadUrl) {
                const res = await callVt({
                    url: `${VT_API_BASE}/files/upload_url`,
                    label: `upload_url (${st.name})`,
                })
                if (res.timedOut) {
                    timedOut = true
                    break
                }
                if (res.rateLimited) continue
                if (res.transportError) {
                    recordTransientError(st, "upload_url")
                    continue
                }
                const { status, json } = res.response
                const candidateUrl = typeof json?.data === "string" ? json.data.trim() : ""
                if (status === 200 && isAllowedVirusTotalUrl(candidateUrl)) {
                    st.uploadUrl = candidateUrl
                } else {
                    recordTransientError(st, "upload_url", status)
                    continue
                }
            }

            if (st.uploadUrl && !st.analysisId) {
                const uploadUrl = st.uploadUrl
                // Single-use upload URL: clear before using so any retry requests a fresh URL.
                st.uploadUrl = null
                const res = await callVt({
                    url: uploadUrl,
                    formFilePath: st.path,
                    label: `upload (${st.name})`,
                })
                if (res.timedOut) {
                    timedOut = true
                    break
                }
                if (res.rateLimited) continue
                if (res.transportError) {
                    recordTransientError(st, "upload")
                    continue
                }
                const { status, json } = res.response
                const analysisId = typeof json?.data?.id === "string" ? json.data.id.trim() : ""
                if ((status === 200 || status === 201) && analysisId) {
                    st.analysisId = analysisId
                    st.transientErrors = 0
                    log(`Uploaded ${st.name} to VirusTotal.`)
                } else {
                    recordTransientError(st, "upload", status)
                }
            }
        }
        if (timedOut) break
    }

    // Phase 2: poll analysis completion and verify GET /files/{sha256} returns 200.
    while (now() < deadlineMs) {
        const remaining = states.filter(
            (st) => st.analysisId && !(st.analysisCompleted && st.fileReportReady) && !st.aborted,
        )
        if (remaining.length === 0) break
        let timedOut = false
        for (const st of remaining) {
            if (!st.analysisCompleted) {
                const res = await callVt({
                    url: `${VT_API_BASE}/analyses/${encodeURIComponent(st.analysisId)}`,
                    label: `analysis poll (${st.name})`,
                })
                if (res.timedOut) {
                    timedOut = true
                    break
                }
                if (res.rateLimited) continue
                if (res.transportError) {
                    recordTransientError(st, "analysis poll")
                    continue
                }
                const { status, json } = res.response
                if (status === 200) {
                    st.transientErrors = 0
                    const analysisStatus = json?.data?.attributes?.status
                    if (analysisStatus === "completed") {
                        st.analysisCompleted = true
                        log(`Analysis completed for ${st.name}; verifying file report.`)
                    }
                } else {
                    recordTransientError(st, "analysis poll", status)
                    continue
                }
            }

            if (st.analysisCompleted && !st.fileReportReady) {
                const res = await callVt({
                    url: `${VT_API_BASE}/files/${st.sha256}`,
                    label: `file report (${st.name})`,
                })
                if (res.timedOut) {
                    timedOut = true
                    break
                }
                if (res.rateLimited) continue
                if (res.transportError) {
                    recordTransientError(st, "file report")
                    continue
                }
                const { status, json } = res.response
                if (status === 200 && hasCompletedFileReport(json, st.sha256)) {
                    markReady(st)
                } else if (status === 200) {
                    recordTransientError(st, "file report (incomplete body)", status)
                } else if (status === 404) {
                    // File index can lag briefly behind analysis completion; retry on next pass.
                    st.transientErrors = 0
                } else {
                    recordTransientError(st, "file report", status)
                }
            }
        }
        if (timedOut) break
    }

    const results = buildResults()
    return {
        allReady: results.every((r) => r.ready),
        results,
    }
}

function parseCliArgs(argv) {
    const flags = {}
    for (let i = 0; i < argv.length; i += 1) {
        const arg = argv[i]
        if (arg.startsWith("--")) {
            const key = arg.slice(2)
            const value = argv[i + 1]
            if (value === undefined || value.startsWith("--")) {
                throw new Error(`Missing value for --${key}`)
            }
            flags[key] = value
            i += 1
        }
    }
    return flags
}

function emitSummaryAndRemainingLinks(tag, results, printedNames) {
    const summary = formatSummaryMarkdown(tag, results)
    const summaryPath = process.env.GITHUB_STEP_SUMMARY
    if (summaryPath) {
        fs.appendFileSync(summaryPath, summary, "utf8")
    }
    for (const item of results) {
        if (!printedNames.has(item.name)) {
            printedNames.add(item.name)
            console.log(formatVtLinkLine(item.name, item.sha256, item.ready))
        }
    }
}

async function runCli(argv) {
    const [command, ...rest] = argv
    const flags = parseCliArgs(rest)

    if (command === "verify-digests") {
        const releaseJsonPath = flags["release-json"]
        const apksDir = flags["apks-dir"]
        const manifestOut = flags["manifest-out"]
        if (!releaseJsonPath || !apksDir || !manifestOut || !flags.tag) {
            throw new Error(
                "Usage: verify-digests --tag <vX.Y.Z> --release-json <path> --apks-dir <dir> --manifest-out <path>",
            )
        }
        const tag = validateReleaseTag(flags.tag)
        const releaseData = JSON.parse(fs.readFileSync(releaseJsonPath, "utf8"))
        const verified = await verifyDownloadedApkDigests({ releaseData, apksDir, tag })
        fs.writeFileSync(manifestOut, `${JSON.stringify({ tag, files: verified }, null, 2)}\n`, { mode: 0o600 })
        for (const item of verified) {
            console.log(`Verified SHA-256 for ${item.name}: ${item.sha256}`)
        }
        return
    }

    if (command === "scan") {
        const tag = validateReleaseTag(flags.tag || "")
        const manifestPath = flags.manifest
        if (!manifestPath) {
            throw new Error("Usage: scan --tag <vX.Y.Z> --manifest <path>")
        }
        const manifest = JSON.parse(fs.readFileSync(manifestPath, "utf8"))
        const manifestFiles = validateManifestForTag(manifest, tag)
        const apiKey = process.env.VT_API_KEY || ""
        const printedNames = new Set()
        try {
            const outcome = await scanReleaseApks({
                files: manifestFiles,
                apiKey,
                onFileReady: (item) => {
                    if (!printedNames.has(item.name)) {
                        printedNames.add(item.name)
                        console.log(formatVtLinkLine(item.name, item.sha256, true))
                    }
                },
            })

            emitSummaryAndRemainingLinks(tag, outcome.results, printedNames)
            if (!outcome.allReady) {
                const incompleteNames = outcome.results.filter((r) => !r.ready).map((r) => r.name)
                console.error(`VirusTotal scan incomplete before timeout: ${incompleteNames.join(", ")}`)
                process.exitCode = 1
            }
            return
        } catch (err) {
            if (Array.isArray(err?.partialResults)) {
                emitSummaryAndRemainingLinks(tag, err.partialResults, printedNames)
            }
            throw err
        }
    }

    throw new Error(`Unknown command: ${command || "(none)"}`)
}

const isDirectExecution =
    process.argv[1] && path.resolve(process.argv[1]) === path.resolve(fileURLToPath(import.meta.url))

if (isDirectExecution) {
    runCli(process.argv.slice(2)).catch((err) => {
        console.error(err instanceof Error ? err.message : String(err))
        process.exit(1)
    })
}
