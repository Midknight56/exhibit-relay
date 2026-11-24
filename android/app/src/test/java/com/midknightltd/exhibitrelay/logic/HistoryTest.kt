package com.midknightltd.exhibitrelay.logic

import kotlin.test.*

class HistoryTest {
    @BeforeTest fun install() = TestShared.install()

    @Test fun approvalAppendsAndInvalidRowsAreRefused() {
        val first = TestShared.fixture("logic/domain_records.json").getValue("history").decode<HistoryRecord>()
        val before = listOf(first)
        val approval = first.copy(id = "hist-2", old = "reviewed", new = "approved")
        assertEquals(listOf(first, approval), appendHistory(before, approval))
        assertEquals(listOf(first), before)
        assertFails { appendHistory(before, first) }
        assertFails { appendHistory(before, approval.copy(at = "yesterday")) }
        assertFails { appendHistory(before, approval.copy(old = "x".repeat(2001))) }
        assertFails { appendHistory(before, approval.copy(new = "x".repeat(2001))) }
    }
}
