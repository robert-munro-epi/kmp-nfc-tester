package com.epi.nfctester.emv

import com.epi.nfctester.emv.decode.Decoders
import com.epi.nfctester.emv.dictionary.CommandNames
import com.epi.nfctester.emv.dictionary.StatusWords
import com.epi.nfctester.emv.dictionary.TagDictionary
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class DictionaryTest {
    /** Responses from the Python reports (python_app/NfcPaymentTesterApp/reports). */
    private val reportResponses = listOf(
        GoldenEmv.ppse,
        GoldenEmv.selectAid,
        GoldenEmv.gpoResponse,
        GoldenEmv.record1,
        "70328F01899F32030100019F470103922388B9402CF98566E344CC48B2802DFFFF3620B48579A57DE9BE0126AC7C596BD93C45AB",
    )

    @Test
    fun everyTagInThePythonReportsIsKnown() {
        fun walk(items: List<Tlv>): List<Tlv> = items.flatMap { listOf(it) + walk(it.children ?: emptyList()) }
        val tags = reportResponses.flatMap { walk(TlvParser.parse(h(it)).items) }.map { it.tagHex }.toSet()
        val dols = listOf(GoldenEmv.pdol, GoldenEmv.cdol1).flatMap { Dol.parse(h(it)) }.map { it.tagHex }
        val missing = (tags + dols).filter { TagDictionary.all[it] == null }
        assertTrue(missing.isEmpty(), "Missing tags: $missing")
    }

    @Test
    fun decoderIdsExist() {
        TagDictionary.all.forEach { (tag, info) ->
            info.decoder?.let { assertTrue(it in Decoders.ids, "Tag $tag uses unknown decoder $it") }
        }
    }

    @Test
    fun unknownTagShowsItsClass() {
        assertEquals("Unknown tag (private)", TagDictionary.nameOf(0xDF7F))
        assertEquals("Cryptogram Information Data", TagDictionary.nameOf(0x9F27))
    }

    @Test
    fun statusWords() {
        assertEquals("success", StatusWords.lookup(0x9000).category)
        assertEquals("Conditions of use not satisfied", StatusWords.lookup(0x6985).meaning)
        assertNotNull(StatusWords.lookup(0x6985, ins = 0xA8).context)
        assertEquals("Warning: verification failed, X tries left", StatusWords.lookup(0x63C2).meaning)
        assertTrue(StatusWords.lookup(0x6110).meaning.startsWith("Success, more data"))
        assertEquals("unknown", StatusWords.lookup(0x9F00).category)
    }

    @Test
    fun commandNames() {
        assertEquals("SELECT", CommandNames.nameOf(Commands.selectPpse()))
        assertEquals("GENERATE AC", CommandNames.nameOf(h("80AE800000")))
        assertEquals("Reader: get firmware version (ACR122U)", CommandNames.nameOf(h("FF00480000")))
        assertEquals("Reader: direct transmit (PN532 command)", CommandNames.nameOf(h("FF00000004D4320100")))
        assertEquals("Unknown command (CLA A0 INS A4)", CommandNames.nameOf(h("A0A4040000")))
    }
}
