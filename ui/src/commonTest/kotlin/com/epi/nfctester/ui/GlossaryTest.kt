package com.epi.nfctester.ui

import com.epi.nfctester.trace.TraceEntry
import com.epi.nfctester.trace.TraceEvent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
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

    @Test
    fun onThisPageFindsWholeWordAcronymsInOrder() {
        val terms = glossaryOnPage("Run 3: SELECT PPSE, then GPO answered 9000 by the phone (gpo in lower case, GPOX, 6F9F0201).").map { it.term }
        assertEquals(listOf("SELECT", "PPSE", "GPO"), terms)
    }

    @Test
    fun onThisPageListsTheTagsInResponsesAndTheirPdol() {
        // FCI with a PDOL asking for the TTQ (9F66) and the amount (9F02), then SW 9000.
        val response = "6F0EA50C9F38099F66049F02069F1A02" + "9000"
        val event = TraceEvent.Apdu(label = "SELECT AID", command = "00A4040007A000000042601000", response = response, sw = 0x9000, durationMs = 1.0)
        val terms = glossaryOnPage(eventsPageText(listOf(TraceEntry(1, 0.0, "", event = event)))).map { it.term }
        assertTrue("TTQ" in terms, terms.toString())
        assertTrue("9F02 / 9F03" in terms, terms.toString())
        assertTrue("PDOL" in terms, terms.toString())
        assertFalse("UN" in terms)
    }
}
