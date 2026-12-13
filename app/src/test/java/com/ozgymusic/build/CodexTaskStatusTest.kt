package com.ozgymusic.build

import org.junit.Assert.*
import org.junit.Test

class CodexTaskStatusTest {
    @Test fun successfulPreviousRunDoesNotMasqueradeAsUpcomingSuccess() {
        assertEquals("Scheduled · 2026-12-14 03:00", codexTaskStatus("Ready", "2026-12-14 03:00", "2026-12-13 23:00", "2026-12-12 03:00", 0))
    }
    @Test fun executionNeverClaimsConversationResumed() {
        assertEquals("Command executed · resume unverified", codexTaskStatus("Ready", "", "2026-12-14 03:01", "2026-12-14 03:00", 0))
        assertEquals("Awaiting Windows execution", codexTaskStatus("Ready", "2026-12-14 03:00", "2026-12-14 03:01", "", 267011))
        assertEquals("Awaiting Windows execution", codexTaskStatus("Ready", "2026-12-14 03:00", "2026-12-14 03:01", "2026-12-13 03:00", 0))
        assertEquals("Command running · resume unverified", codexTaskStatus("Running", "", "", "", 0))
        assertEquals("No upcoming execution", codexTaskStatus("Ready", "", "", "", 0))
    }
    @Test fun refreshAcceleratesNearExecutionIncludingShortlyAfterDueTime() {
        assertEquals(10_000L, codexRefreshDelay("2026-12-14 02:58", listOf("2026-12-14 03:00")))
        assertEquals(10_000L, codexRefreshDelay("2026-12-14 03:01", listOf("2026-12-14 03:00")))
        assertEquals(60_000L, codexRefreshDelay("2026-12-14 02:00", listOf("2026-12-14 03:00")))
        assertEquals(60_000L, codexRefreshDelay("invalid", listOf("invalid")))
    }
}
