package com.kalai73.lifemapp.widgets.core.presentation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DomainRenamesTest {
    private data class DummyDomain(val position: Int, val name: String?)

    @Test
    fun retiredDomainsAreAlwaysFiltered() {
        assertTrue(DomainRenames.isRetiredLifeDomain("Duty"))
        assertTrue(DomainRenames.isRetiredLifeDomain("  DEBER "))
        assertTrue(DomainRenames.isRetiredLifeDomain("Pflicht"))
        assertFalse(DomainRenames.isRetiredLifeDomain("Efficacy"))

        val list = listOf(DummyDomain(18, "Efficacy"), DummyDomain(9, "Duty"))
        val filtered = DomainRenames.filterActiveLifeDomains(list, { it.name }, { it.position })
        assertEquals(listOf(DummyDomain(18, "Efficacy")), filtered)
    }

    @Test
    fun deprecatedNamesDroppedOnlyWhenActiveOccupiesSamePosition() {
        val withBoth = listOf(
            DummyDomain(11, "Immunity"),
            DummyDomain(11, "Resiliency"),
            DummyDomain(18, "Productivity"),
        )
        val filtered = DomainRenames.filterActiveLifeDomains(withBoth, { it.name }, { it.position })
        assertEquals(listOf(DummyDomain(11, "Resiliency"), DummyDomain(18, "Productivity")), filtered)
    }
}
