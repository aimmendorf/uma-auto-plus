package com.steve1316.uma_android_automation.bot.campaigns

/** Result text only. The facility comes from each new board, not the gain event. */
internal class PassionObservation {
    private var active: Boolean? = null
    private var epoch: Long? = null

    fun clear() {
        active = null
        epoch = null
    }

    fun read(current: Long): Boolean? {
        val previous = epoch
        if (previous != null && (current < previous || current - previous > 1)) clear()
        epoch = current
        return active
    }

    fun observe(result: String, current: Long): Boolean {
        read(current)
        val text = result.trim().replace(spaces, " ")
        if (text.isEmpty()) {
            clear()
            return false
        }
        var sawGain = false
        var sawLoss = false
        var ambiguous = false
        for (raw in text.split(sentenceBreak)) {
            val sentence = raw.trim()
            if (!purePassion.containsMatchIn(sentence)) continue
            when {
                acquired.matches(sentence) -> sawGain = true
                lost.matches(sentence) -> sawLoss = true
                !isCompleteOtherGroup(sentence) -> ambiguous = true
            }
        }
        if (!sawGain && !sawLoss && !ambiguous) return false
        if (ambiguous || sawGain == sawLoss) {
            clear()
            return false
        }
        active = sawGain
        return true
    }

    private fun isCompleteOtherGroup(sentence: String): Boolean {
        if (uncertain.containsMatchIn(sentence)) return false
        val group = (otherAcquired.matchEntire(sentence) ?: otherLost.matchEntire(sentence))
            ?.groupValues?.get(1)?.trim() ?: return false
        if (group.isEmpty() || group.contains(':') || group.contains('?') || group.contains(" lost", true)) return false
        if (group.contains("Progenitor", true) || group.contains("Guide", true)) return false
        return !GROUP.startsWith(group, ignoreCase = true)
    }

    private companion object {
        const val GROUP = "Progenitors and Guides"
        const val EFFECT = "Pure Passion\\s*:\\s*$GROUP"
        val spaces = Regex("\\s+")
        val sentenceBreak = Regex("[.!]+")
        val purePassion = Regex("\\bPure Passion\\b", RegexOption.IGNORE_CASE)
        val acquired = Regex("Acquired $EFFECT", RegexOption.IGNORE_CASE)
        val lost = Regex("$EFFECT lost", RegexOption.IGNORE_CASE)
        val otherAcquired = Regex("Acquired Pure Passion\\s*:\\s*(.+)", RegexOption.IGNORE_CASE)
        val otherLost = Regex("Pure Passion\\s*:\\s*(.+) lost", RegexOption.IGNORE_CASE)
        val uncertain = Regex("\\b(chance|may|might|possible|if|would|will|probability|random)\\b|%", RegexOption.IGNORE_CASE)
    }
}
