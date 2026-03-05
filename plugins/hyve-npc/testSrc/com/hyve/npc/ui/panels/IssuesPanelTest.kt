package com.hyve.npc.ui.panels

import com.hyve.npc.state.*
import org.junit.Assert.*
import org.junit.Test

class IssuesPanelTest {

    private val sampleIssues = listOf(
        ValidationIssue("1", IssueSeverity.ERROR, IssueCategory.SCHEMA, "Missing Key",
            InstructionPath(InstructionRoot.MAIN, listOf(0)), attributeName = "Key"),
        ValidationIssue("2", IssueSeverity.WARNING, IssueCategory.STRUCTURAL, "Orphan state",
            null, stateName = "Orphan"),
        ValidationIssue("3", IssueSeverity.ERROR, IssueCategory.COMPUTE, "Syntax error",
            InstructionPath(InstructionRoot.MAIN, listOf(1)), attributeName = "enabled"),
        ValidationIssue("4", IssueSeverity.WARNING, IssueCategory.SCHEMA, "Deprecated type",
            InstructionPath(InstructionRoot.MAIN, listOf(2)))
    )

    @Test
    fun `filterIssues returns all when no filters`() {
        val result = IssuesPanelLogic.filterIssues(sampleIssues, null, false, "")
        assertEquals(4, result.size)
    }

    @Test
    fun `filterIssues by category`() {
        val result = IssuesPanelLogic.filterIssues(sampleIssues, IssueCategory.SCHEMA, false, "")
        assertEquals(2, result.size)
        assertTrue(result.all { it.category == IssueCategory.SCHEMA })
    }

    @Test
    fun `filterIssues errors only`() {
        val result = IssuesPanelLogic.filterIssues(sampleIssues, null, true, "")
        assertEquals(2, result.size)
        assertTrue(result.all { it.severity == IssueSeverity.ERROR })
    }

    @Test
    fun `filterIssues by search text`() {
        val result = IssuesPanelLogic.filterIssues(sampleIssues, null, false, "orphan")
        assertEquals(1, result.size)
        assertEquals("Orphan state", result[0].message)
    }

    @Test
    fun `filterIssues combined filters`() {
        val result = IssuesPanelLogic.filterIssues(sampleIssues, IssueCategory.SCHEMA, true, "")
        assertEquals(1, result.size)
        assertEquals("Missing Key", result[0].message)
    }

    @Test
    fun `formatLocation for instruction path`() {
        val issue = sampleIssues[0]
        val location = IssuesPanelLogic.formatLocation(issue)
        assertTrue(location.contains("Instructions[0]"))
    }

    @Test
    fun `formatLocation for state issue without path`() {
        val issue = sampleIssues[1]
        val location = IssuesPanelLogic.formatLocation(issue)
        assertTrue(location.contains("State"))
    }
}
