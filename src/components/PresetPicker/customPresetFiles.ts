import { Alert, NativeModules } from "react-native"
import * as DocumentPicker from "expo-document-picker"
import * as FileSystem from "expo-file-system"
import * as Sharing from "expo-sharing"
import { MAX_IMPORT_FILE_BYTES, utf8ByteLength } from "../../lib/customPresets"
import { logErrorWithTimestamp } from "../../lib/logger"
import { SAVE_FAILED_MESSAGE, saveToPhone } from "../../lib/saveToPhone"

const sanitizeFileSegment = (raw: string): string =>
    raw
        .trim()
        .toLowerCase()
        .replace(/[^a-z0-9_-]+/g, "-")
        .replace(/^-+|-+$/g, "")
        .slice(0, 48) || "preset"

export interface PickedPresetFile {
    canceled: boolean
    rawJson?: string
    fileName?: string
    error?: string
}

/** Opens the system JSON document picker and reads the chosen custom preset file as UTF-8 text. */
export async function pickCustomPresetJsonFile(): Promise<PickedPresetFile> {
    const result = await DocumentPicker.getDocumentAsync({
        type: "*/*",
        copyToCacheDirectory: true,
    })
    if (result.canceled || !result.assets?.[0]) {
        return { canceled: true }
    }
    const asset = result.assets[0]
    let byteSize = typeof asset.size === "number" ? asset.size : null
    if (byteSize === null) {
        const info = await FileSystem.getInfoAsync(asset.uri)
        byteSize = info.exists && "size" in info && typeof info.size === "number" ? info.size : null
    }
    if (byteSize !== null && byteSize > MAX_IMPORT_FILE_BYTES) {
        return {
            canceled: false,
            fileName: asset.name,
            error: `File is too large (${byteSize} bytes). Maximum custom preset import size is ${MAX_IMPORT_FILE_BYTES} bytes (2 MB).`,
        }
    }
    const rawJson = await FileSystem.readAsStringAsync(asset.uri)
    if (byteSize === null) {
        const actualBytes = utf8ByteLength(rawJson)
        if (actualBytes > MAX_IMPORT_FILE_BYTES) {
            return {
                canceled: false,
                fileName: asset.name,
                error: `File is too large (${actualBytes} bytes). Maximum custom preset import size is ${MAX_IMPORT_FILE_BYTES} bytes (2 MB).`,
            }
        }
    }
    return {
        canceled: false,
        rawJson,
        fileName: asset.name,
    }
}

/** Writes an exported custom preset JSON string into the app's documents folder and returns its file:// URI. */
export async function writeCustomPresetExportFile(jsonContent: string, label: string): Promise<string> {
    // Save to Phone (StartModule.saveFileToPhone -> SaveToPhone.isAppFile) only permits files inside
    // context.filesDir (FileSystem.documentDirectory); cacheDirectory is rejected on Android.
    const dir = FileSystem.documentDirectory
    if (!dir) {
        throw new Error("App documents directory is unavailable.")
    }
    const timestamp = new Date().toISOString().replace(/[:.]/g, "-")
    const fileName = `UAA-custom-preset-${sanitizeFileSegment(label)}-${timestamp}.json`
    const fileUri = dir + fileName
    await FileSystem.writeAsStringAsync(fileUri, jsonContent)
    return fileUri
}

/** Shares a written custom preset JSON file through the Android share sheet. */
export async function shareCustomPresetJson(jsonContent: string, label: string, dialogTitle: string): Promise<void> {
    try {
        const fileUri = await writeCustomPresetExportFile(jsonContent, label)
        if (!(await Sharing.isAvailableAsync())) {
            Alert.alert("Share Unavailable", "Sharing is not available on this device. Try Save to Phone instead.")
            return
        }
        await Sharing.shareAsync(fileUri, {
            mimeType: "application/json",
            dialogTitle,
        })
    } catch (error) {
        logErrorWithTimestamp("[CustomPresets] Error sharing custom preset:", error)
        Alert.alert("Could Not Share Preset", "Could not create or share the custom preset file. Try again.")
    }
}

/** Saves a written custom preset JSON file through the system Save-to-Phone dialog. */
export async function saveCustomPresetJsonToPhone(jsonContent: string, label: string): Promise<void> {
    try {
        const fileUri = await writeCustomPresetExportFile(jsonContent, label)
        await saveToPhone(fileUri, "application/json", {
            save: (path, fileName, mimeType) => NativeModules.StartModule.saveFileToPhone(path, fileName, mimeType),
            alert: (title, message) => Alert.alert(title, message),
            log: (message, error) => logErrorWithTimestamp(message, error),
        })
    } catch (error) {
        logErrorWithTimestamp("[CustomPresets] Error saving custom preset to phone:", error)
        Alert.alert("Could Not Save File", SAVE_FAILED_MESSAGE)
    }
}

/** Prompts the player to choose between Share and Save to Phone for a custom preset export. */
export function promptCustomPresetExport(title: string, jsonContent: string, label: string): void {
    Alert.alert(title, "Choose how you want to export this custom preset file.", [
        { text: "Cancel", style: "cancel" },
        {
            text: "Save to Phone",
            onPress: () => {
                void saveCustomPresetJsonToPhone(jsonContent, label)
            },
        },
        {
            text: "Share",
            onPress: () => {
                void shareCustomPresetJson(jsonContent, label, title)
            },
        },
    ])
}
