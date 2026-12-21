package com.epi.nfctester.ui

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class GlossaryTest {
    @Test
    fun termMatchesComeBeforeMentions() {
        val found = glossaryMatches("cdcvm")
        assertEquals("CDCVM", found.first().term)
        assertTrue(found.any { it.term == "AIP" })
    }

    @Test
    fun termsAreUnique() {
        assertEquals(GLOSSARY.size, GLOSSARY.map { it.term }.toSet().size)
    }
}
