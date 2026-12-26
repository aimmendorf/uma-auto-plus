import { useState, useContext, useRef } from "react"
import { Alert, NativeModules } from "react-native"
import * as DocumentPicker from "expo-document-picker"
import * as Sharing from "expo-sharing"
import * as FileSystem from "expo-file-system"
import { useNavigation } from "@react-navigation/native"
import { useSettings } from "../context/SettingsContext"
import { BotStateContext, defaultSettings, Settings } from "../context/BotStateContext"
import { logErrorWithTimestamp } from "../lib/logger"
import { formatChange } from "../lib/settingsUtils"
import { compareImportedSettings, CUSTOM_PRESET_IMPORT_MISROUTE_MESSAGE, isCustomPresetMisrouteError, prepareSettingsForImport } from "../lib/settingsImport"
import { EXPORT_FAILED_MESSAGE, SAVE_FAILED_MESSAGE, saveToPhone } from "../lib/saveToPhone"

/**
 * Read a JSON settings file and prepare it with the same migrations, bundled-data preservation,
 * and secret preservation that the actual import applies, without writing to app state.
 * @param fileUri - URI/path to the JSON settings file.
 * @param current - Current live settings used to preserve bundled datasets and secrets.
 */
const loadFromJSONFile = async (fileUri: string, current: Settings): Promise<{ settings: Settings; profileCount: number }> => {
    try {
        const data = await FileSystem.readAsStringAsync(fileUri)
        const parsed: unknown = JSON.parse(data)
        return prepareSettingsForImport(parsed, defaultSettings, current)
    } catch (error) {
        logErrorWithTimestamp(`Error reading settings from JSON file: ${error}`)
        throw error
    }
}

export interface SettingsChange {
    /** The category of the setting that changed. */
    category: string
    /** The key of the setting that changed. */
    key: string
    /** The old value of the setting that changed. */
    oldValue: any
    /** The new value of the setting that changed. */
    newValue: any
    /** The formatted old value of the setting that changed. */
    formattedOldValue: string
    /** The formatted new value of the setting that changed. */
    formattedNewValue: string
}

/**
 * Hook for managing settings file operations (import/export) with file picker and restart prompts.
 * @returns An object containing the state and functions for managing settings file operations.
 */
export const useSettingsFileManager = () => {
    const [showResetDialog, setShowResetDialog] = useState(false)

    const { exportSettings } = useSettings()
    const bsc = useContext(BotStateContext)
    const navigation = useNavigation()

    /**
     * Load the file, diff it against current settings, format the changes, and navigate to the
     * preview screen. Runs when the user picks a file, before anything is applied. The preview screen
     * (not this hook) performs the actual import, so it can show the true result at the point of
     * confirmation instead of here, before the player has committed to anything.
     */
    const compareAndPreviewSettings = async (fileUri: string) => {
        try {
            const { settings: importedSettings, profileCount } = await loadFromJSONFile(fileUri, bsc.settings)
            const changes = compareImportedSettings(bsc.settings, importedSettings)

            const formattedChanges = changes.map((change) => {
                const { oldText, newText } = formatChange(change.oldValue, change.newValue)
                return { ...change, formattedOldValue: oldText, formattedNewValue: newText }
            })

            ;(navigation as any).navigate("ImportSettingsPreview", {
                changes: formattedChanges,
                fileUri: fileUri,
                profileCount,
            })
        } catch (error) {
            logErrorWithTimestamp("Error comparing settings:", error)
            if (isCustomPresetMisrouteError(error)) {
                Alert.alert("Wrong Import Screen", CUSTOM_PRESET_IMPORT_MISROUTE_MESSAGE)
            } else {
                Alert.alert("Could Not Read File", "Could not read that file. Make sure it is a UMA Auto+ settings export.")
            }
        }
    }

    /**
     * Open the system document picker for a JSON settings file, then preview the diff instead of
     * importing immediately.
     */
    const handleImportSettings = async () => {
        try {
            const result = await DocumentPicker.getDocumentAsync({
                type: "application/json",
                copyToCacheDirectory: true,
            })

            if (result.canceled || !result.assets?.[0]) return

            await compareAndPreviewSettings(result.assets[0].uri)
        } catch (error) {
            logErrorWithTimestamp("Error importing settings:", error)
            Alert.alert("Could Not Read File", "Could not read that file. Make sure it is a UMA Auto+ settings export.")
        }
    }

    /** Export current settings to a JSON file and hand it to the system share dialog. */
    const handleExportSettings = async () => {
        try {
            const fileUri = await exportSettings()
            if (fileUri && (await Sharing.isAvailableAsync())) {
                await Sharing.shareAsync(fileUri, {
                    mimeType: "application/json",
                    dialogTitle: "Export Settings",
                })
            }
        } catch (error) {
            logErrorWithTimestamp("Error exporting settings:", error)
        }
    }

    const savingSettings = useRef(false)

    /** Export the same file Share sends, but through the system "Save to" dialog. */
    const handleSaveSettingsToPhone = async () => {
        if (savingSettings.current) return
        savingSettings.current = true
        try {
            const fileUri = await exportSettings()
            if (!fileUri) {
                Alert.alert("Could Not Save File", EXPORT_FAILED_MESSAGE)
                return
            }
            await saveToPhone(fileUri, "application/json", {
                save: (path, fileName, mimeType) => NativeModules.StartModule.saveFileToPhone(path, fileName, mimeType),
                alert: (title, message) => Alert.alert(title, message),
                log: (message, error) => logErrorWithTimestamp(message, error),
            })
        } catch (error) {
            logErrorWithTimestamp("Error saving settings to the phone:", error)
            Alert.alert("Could Not Save File", SAVE_FAILED_MESSAGE)
        } finally {
            savingSettings.current = false
        }
    }

    return {
        handleImportSettings,
        handleExportSettings,
        handleSaveSettingsToPhone,
        showResetDialog,
        setShowResetDialog,
    }
}
