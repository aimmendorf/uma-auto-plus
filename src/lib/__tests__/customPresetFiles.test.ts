import fs from "fs"
import path from "path"

const mockWriteAsStringAsync = jest.fn(async (_uri: string, _content: string) => {})
const mockSaveFileToPhone = jest.fn(async (_path: string, _fileName: string, _mimeType: string) => "saved" as const)
const mockAlert = jest.fn()
const mockShareAsync = jest.fn(async (_uri: string, _options?: any) => {})
const mockIsAvailableAsync = jest.fn(async () => true)

let mockDocumentDirectory: string | null = "file:///data/user/0/com.steve1316.uma_android_automation/files/"
let mockCacheDirectory: string | null = "file:///data/user/0/com.steve1316.uma_android_automation/cache/"

jest.mock("expo-file-system", () => ({
    get documentDirectory() {
        return mockDocumentDirectory
    },
    get cacheDirectory() {
        return mockCacheDirectory
    },
    writeAsStringAsync: (...args: [string, string]) => mockWriteAsStringAsync(...args),
    readAsStringAsync: jest.fn(async () => "{}"),
    getInfoAsync: jest.fn(async () => ({ exists: true, size: 10 })),
}))

jest.mock("expo-sharing", () => ({
    isAvailableAsync: () => mockIsAvailableAsync(),
    shareAsync: (uri: string, options?: any) => mockShareAsync(uri, options),
}))

jest.mock("expo-document-picker", () => ({
    getDocumentAsync: jest.fn(async () => ({ canceled: true })),
}))

jest.mock("react-native", () => ({
    Alert: { alert: (...args: any[]) => mockAlert(...args) },
    NativeModules: {
        StartModule: {
            saveFileToPhone: (...args: [string, string, string]) => mockSaveFileToPhone(...args),
        },
    },
}))

import {
    saveCustomPresetJsonToPhone,
    shareCustomPresetJson,
    writeCustomPresetExportFile,
} from "../../components/PresetPicker/customPresetFiles"
import { SAVED_MESSAGE } from "../saveToPhone"

describe("customPresetFiles (Save to Phone & Share)", () => {
    beforeEach(() => {
        mockDocumentDirectory = "file:///data/user/0/com.steve1316.uma_android_automation/files/"
        mockCacheDirectory = "file:///data/user/0/com.steve1316.uma_android_automation/cache/"
        jest.clearAllMocks()
    })

    it("writes custom preset export files into FileSystem.documentDirectory (never cacheDirectory) so Save to Phone accepts them", async () => {
        const uri = await writeCustomPresetExportFile('{"ok":true}', "Kitasan CM23")
        expect(uri.startsWith(mockDocumentDirectory!)).toBe(true)
        expect(uri).not.toContain("/cache/")
        expect(mockWriteAsStringAsync).toHaveBeenCalledWith(uri, '{"ok":true}')
    })

    it("saves custom preset JSON to phone from the app documents directory", async () => {
        await saveCustomPresetJsonToPhone('{"kind":"uma-auto-plus.custom-preset"}', "My Ace")
        expect(mockWriteAsStringAsync).toHaveBeenCalledTimes(1)
        const writtenUri = mockWriteAsStringAsync.mock.calls[0][0]
        expect(writtenUri.startsWith(mockDocumentDirectory!)).toBe(true)
        const expectedPath = writtenUri.replace(/^file:\/\//, "")
        const expectedFileName = expectedPath.split("/").pop()!
        expect(mockSaveFileToPhone).toHaveBeenCalledWith(expectedPath, expectedFileName, "application/json")
        expect(mockAlert).toHaveBeenCalledWith("Saved", SAVED_MESSAGE)
    })

    it("shares custom preset JSON from the same documents directory", async () => {
        await shareCustomPresetJson('{"kind":"uma-auto-plus.custom-preset"}', "My Ace", "Export My Ace")
        expect(mockWriteAsStringAsync).toHaveBeenCalledTimes(1)
        const writtenUri = mockWriteAsStringAsync.mock.calls[0][0]
        expect(writtenUri.startsWith(mockDocumentDirectory!)).toBe(true)
        expect(mockShareAsync).toHaveBeenCalledWith(writtenUri, {
            mimeType: "application/json",
            dialogTitle: "Export My Ace",
        })
    })

    it("refuses to fall back to cacheDirectory when documentDirectory is unavailable", async () => {
        mockDocumentDirectory = null
        await expect(writeCustomPresetExportFile('{"ok":true}', "No Docs")).rejects.toThrow("App documents directory is unavailable.")
        expect(mockWriteAsStringAsync).not.toHaveBeenCalled()
    })
})

describe("custom preset UI overwrite and universal-slot wiring", () => {
    const readSrc = (rel: string) => fs.readFileSync(path.join(__dirname, "..", "..", rel), "utf8")

    it("wires previousPresets, scenario/trainee mismatch formatting, and applied Home preset re-apply", () => {
        const picker = readSrc("components/PresetPicker/index.tsx")
        const home = readSrc("pages/Home/index.tsx")
        const snapshots = readSrc("lib/rotationSnapshots.ts")
        expect(picker).toContain("reconcileRotationEntriesForCustomPresets(currentRotation, latestCustom, previousPresets)")
        expect(picker).toContain("reapplyOverwrittenCustomPresetIfApplied")
        expect(picker).toContain("onAppliedPresetOverwritten")
        expect(home).toContain("onAppliedPresetOverwritten={async (preset, reconciledRotation)")
        expect(home).toContain("missing.map(formatMissingRotationPreset)")
        expect(snapshots).toContain('missing.reason === "missing_trainee_name"')
        expect(snapshots).toContain('missing.reason === "scenario_mismatch"')
    })

    it("warns in RunQueueSettings when a universal custom preset lacks an In-Game Name or its scenario changed", () => {
        const runQueue = readSrc("pages/RunQueueSettings/index.tsx")
        expect(runQueue).toContain("isUniversalMissingName")
        expect(runQueue).toContain("needs an In-Game Name for rotation slots")
        expect(runQueue).toContain("isScenarioMismatch")
        expect(runQueue).toContain("Update slot to ")
    })
})
