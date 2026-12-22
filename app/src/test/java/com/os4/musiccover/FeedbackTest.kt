package com.os4.musiccover

import org.junit.Assert.*
import org.junit.Test

class FeedbackTest {
    @Test fun cooldownRoundsUpAndEndsAtOneMinute() {
        assertEquals(60, LogSender.secondsLeft(60_000, 0))
        assertEquals(1, LogSender.secondsLeft(60_000, 59_999))
        assertEquals(0, LogSender.secondsLeft(60_000, 60_000))
        assertEquals(0, LogSender.secondsLeft(60_000, 65_000))
    }

    @Test fun onlyFinalVerdictsStopWatching() {
        val item = SentReports.Item("a", 1, true, 0, "", "", "", emptyList())
        assertTrue(item.pending)
        assertTrue(item.copy(state = "again").pending)
        assertFalse(item.copy(state = "ok").pending)
        assertFalse(item.copy(state = "no").pending)
    }
}
