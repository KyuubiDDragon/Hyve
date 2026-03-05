package com.hyve.npc.ui.panels

import com.hyve.npc.state.*
import org.junit.Assert.*
import org.junit.Test

class StatesPanelTest {

    @Test
    fun `groupStates groups sub-states under parent`() {
        val states = listOf(
            DiscoveredState("Combat", hasGetter = true, hasSetter = true, isStartState = false, isBusyState = true),
            DiscoveredState("Combat.Attack", hasGetter = true, hasSetter = true, isStartState = false, isBusyState = false),
            DiscoveredState("Combat.Chase", hasGetter = true, hasSetter = true, isStartState = false, isBusyState = false),
            DiscoveredState("Idle", hasGetter = true, hasSetter = true, isStartState = true, isBusyState = false),
            DiscoveredState("Sleep", hasGetter = true, hasSetter = false, isStartState = false, isBusyState = false)
        )
        val grouped = StatesPanelLogic.groupStates(states)
        // Start state should be first
        assertEquals("Idle", grouped[0].state.name)
        assertFalse(grouped[0].isSubState)
        // Combat group
        val combatIndex = grouped.indexOfFirst { it.state.name == "Combat" }
        assertTrue(combatIndex > 0)
        // Sub-states follow their parent
        val attackIndex = grouped.indexOfFirst { it.state.name == "Combat.Attack" }
        val chaseIndex = grouped.indexOfFirst { it.state.name == "Combat.Chase" }
        assertTrue(attackIndex > combatIndex)
        assertTrue(chaseIndex > combatIndex)
        assertTrue(grouped[attackIndex].isSubState)
        assertTrue(grouped[chaseIndex].isSubState)
    }

    @Test
    fun `validationStatusForState returns error when errors exist`() {
        val issues = listOf(
            ValidationIssue("s:1", IssueSeverity.ERROR, IssueCategory.STRUCTURAL, "bad", null, stateName = "Combat"),
            ValidationIssue("s:2", IssueSeverity.WARNING, IssueCategory.STRUCTURAL, "warn", null, stateName = "Idle")
        )
        assertEquals(IssueSeverity.ERROR, StatesPanelLogic.validationStatusForState("Combat", issues))
        assertEquals(IssueSeverity.WARNING, StatesPanelLogic.validationStatusForState("Idle", issues))
        assertNull(StatesPanelLogic.validationStatusForState("Sleep", issues))
    }
}
