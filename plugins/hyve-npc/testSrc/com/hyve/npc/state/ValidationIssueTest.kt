package com.hyve.npc.state

import org.junit.Assert.*
import org.junit.Test

class ValidationIssueTest {

    @Test
    fun `issue severity ordering`() {
        assertTrue(IssueSeverity.ERROR.ordinal < IssueSeverity.WARNING.ordinal)
    }

    @Test
    fun `issue category values`() {
        assertEquals(3, IssueCategory.entries.size)
        assertNotNull(IssueCategory.SCHEMA)
        assertNotNull(IssueCategory.STRUCTURAL)
        assertNotNull(IssueCategory.COMPUTE)
    }

    @Test
    fun `issue equality by id`() {
        val a = ValidationIssue(
            id = "schema:MAIN/0:missing-required:Key",
            severity = IssueSeverity.ERROR,
            category = IssueCategory.SCHEMA,
            message = "Missing required attribute \"Key\"",
            path = InstructionPath(InstructionRoot.MAIN, listOf(0))
        )
        val b = a.copy()
        assertEquals(a, b)
    }

    @Test
    fun `issue with state name`() {
        val issue = ValidationIssue(
            id = "structural:orphan-getter:Combat",
            severity = IssueSeverity.WARNING,
            category = IssueCategory.STRUCTURAL,
            message = "State \"Combat\" has sensor but no setter",
            path = null,
            stateName = "Combat"
        )
        assertEquals("Combat", issue.stateName)
        assertNull(issue.path)
    }

    @Test
    fun `issue with attribute name`() {
        val issue = ValidationIssue(
            id = "schema:MAIN/2:out-of-range:Range",
            severity = IssueSeverity.ERROR,
            category = IssueCategory.SCHEMA,
            message = "Attribute \"Range\" value 200.0 exceeds maximum 100.0",
            path = InstructionPath(InstructionRoot.MAIN, listOf(2)),
            attributeName = "Range"
        )
        assertEquals("Range", issue.attributeName)
    }
}
