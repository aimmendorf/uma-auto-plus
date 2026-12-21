package com.steve1316.uma_android_automation.bot

import android.graphics.Bitmap
import com.steve1316.automation_library.utils.MessageLog
import com.steve1316.automation_library.utils.TextUtils
import com.steve1316.uma_android_automation.MainActivity
import com.steve1316.uma_android_automation.components.ButtonNext
import com.steve1316.uma_android_automation.components.Region
import com.steve1316.uma_android_automation.utils.CustomImageUtils

internal const val RESEARCH_GAUGE_UP_TITLE: String = "Research Gauge UP!"
internal const val RESEARCH_GAUGE_UP_X_START: Double = 0.05
internal const val RESEARCH_GAUGE_UP_X_WIDTH: Double = 0.90
internal const val RESEARCH_GAUGE_UP_Y_START: Double = 0.25
internal const val RESEARCH_GAUGE_UP_Y_HEIGHT: Double = 0.12

private val TAG: String = "[${MainActivity.loggerTag}]ResearchGaugeUpPopup"

/** OCR-tolerant match for the "Research Gauge UP!" event popup title. */
internal fun isResearchGaugeUpTitle(text: String): Boolean {
    val candidates =
        (text.lines() + text)
            .map { it.replace(Regex("[^A-Za-z0-9\\s!]"), " ").replace(Regex("\\s+"), " ").trim() }
            .filter { it.isNotEmpty() }
    return candidates.any { TextUtils.matchStringInList(it, listOf(RESEARCH_GAUGE_UP_TITLE), threshold = 0.85) != null }
}

/** Recognises the popup by its Next button plus "Research Gauge UP!" title, then taps Next only. */
internal fun dismissResearchGaugeUpPopup(
    hasNext: () -> Boolean,
    readTitle: () -> String,
    tapNext: () -> Boolean,
): Boolean {
    if (!hasNext() || !isResearchGaugeUpTitle(readTitle())) return false
    if (!tapNext()) return false
    MessageLog.i(TAG, "[EVENT] Research Gauge UP! popup; tapped Next.")
    return true
}

internal fun dismissResearchGaugeUpPopup(imageUtils: CustomImageUtils, bitmap: Bitmap): Boolean =
    dismissResearchGaugeUpPopup(
        hasNext = { ButtonNext.check(imageUtils, sourceBitmap = bitmap, region = Region.bottomHalf) },
        readTitle = {
            imageUtils.performOCROnRegion(
                bitmap,
                (bitmap.width * RESEARCH_GAUGE_UP_X_START).toInt(),
                (bitmap.height * RESEARCH_GAUGE_UP_Y_START).toInt(),
                (bitmap.width * RESEARCH_GAUGE_UP_X_WIDTH).toInt(),
                (bitmap.height * RESEARCH_GAUGE_UP_Y_HEIGHT).toInt(),
                useThreshold = false,
                useGrayscale = true,
                scale = 1.0,
                ocrEngine = "mlkit",
                debugName = "research_gauge_up_title",
            )
        },
        tapNext = { ButtonNext.click(imageUtils, sourceBitmap = bitmap, region = Region.bottomHalf) },
    )
