package com.steve1316.uma_android_automation.bot

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class SkillReceiptTest {
    @Test fun pendingAndCancelledNeverPublish() {
        val owned = mutableSetOf("prior")
        val events = mutableListOf<String>()
        val pending = mapOf("new" to (110 to false), "dead" to (0 to true), "prior" to (60 to false))
        fun finish(ok: Boolean) = publishCommittedSpend(ok,pending,owned) { n,c,g -> events.add("$n:$c:$g") }
        finish(false)
        assertEquals(setOf("prior"),owned)
        assertTrue(events.isEmpty())
        finish(true); finish(true)
        assertEquals(listOf("new:110:false"),events)
        assertEquals(setOf("prior","new"),owned)
    }
}
