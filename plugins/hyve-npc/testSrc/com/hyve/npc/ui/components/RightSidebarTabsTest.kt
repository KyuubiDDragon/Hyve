package com.hyve.npc.ui.components

import com.hyve.npc.state.*
import org.junit.Assert.*
import org.junit.Test

class RightSidebarTabsTest {

    @Test
    fun `all four tabs are defined`() {
        val tabs = RightTab.entries
        assertEquals(4, tabs.size)
        assertNotNull(RightTab.PROPERTIES)
        assertNotNull(RightTab.PALETTE)
        assertNotNull(RightTab.STATES)
        assertNotNull(RightTab.ISSUES)
    }

    @Test
    fun `tab labels are abbreviated`() {
        assertEquals("Props", RightTab.PROPERTIES.label)
        assertEquals("Palette", RightTab.PALETTE.label)
        assertEquals("States", RightTab.STATES.label)
        assertEquals("Issues", RightTab.ISSUES.label)
    }

    @Test
    fun `issueBadgeSeverity returns error when errors exist`() {
        val issues = listOf(
            ValidationIssue("1", IssueSeverity.ERROR, IssueCategory.SCHEMA, "err", null),
            ValidationIssue("2", IssueSeverity.WARNING, IssueCategory.STRUCTURAL, "warn", null)
        )
        assertEquals(IssueSeverity.ERROR, RightSidebarTabsLogic.issueBadgeSeverity(issues))
    }

    @Test
    fun `issueBadgeSeverity returns warning when only warnings`() {
        val issues = listOf(
            ValidationIssue("1", IssueSeverity.WARNING, IssueCategory.STRUCTURAL, "warn", null)
        )
        assertEquals(IssueSeverity.WARNING, RightSidebarTabsLogic.issueBadgeSeverity(issues))
    }

    @Test
    fun `issueBadgeSeverity returns null when no issues`() {
        assertNull(RightSidebarTabsLogic.issueBadgeSeverity(emptyList()))
    }
}
