package com.epi.nfctester.emv

import com.epi.nfctester.emv.decode.Decoders
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DecodersTest {
    @Test
    fun aipFromTheEpiWallet() {
        val decoded = Decoders.aip(h("0B80"))
        val set = decoded.fields.filter { it.set == true }.map { it.position }
        assertEquals(listOf("byte 1 bit 4", "byte 1 bit 2", "byte 1 bit 1", "byte 2 bit 8"), set)
        assertTrue(decoded.summary.startsWith("Terminal risk management to be performed"))
    }

    @Test
    fun cid() {
        assertEquals("ARQC", Decoders.cid(h("80")).summary)
        assertEquals("AAC", Decoders.cid(h("00")).summary)
        val tcWithAdvice = Decoders.cid(h("4A"))
        assertEquals("TC", tcWithAdvice.summary)
        assertEquals(true, tcWithAdvice.fields.single { it.position == "bit 4" }.set)
        assertEquals("Reason: PIN try limit exceeded", tcWithAdvice.fields.last().meaning)
    }

    @Test
    fun aflListsCommands() {
        val decoded = Decoders.afl(h("1001010018020400"))
        assertEquals("2 entries, 4 records", decoded.summary)
        assertEquals("SFI 2, records 1 to 1, 0 used for offline data authentication", decoded.fields.first().meaning)
        assertTrue(decoded.notes.contains("READ RECORD SFI 3 rec 4: 00 B2 04 1C 00"))
    }

    @Test
    fun walletStatus() {
        assertEquals("no CDCVM flag set", Decoders.walletStatus(h("000000")).summary)
        assertEquals(
            "CDCVM required (missing, older than 60 s or already used), context conflicting (2nd tap differs from the 1st)",
            Decoders.walletStatus(h("000900")).summary,
        )
    }

    @Test
    fun badLengthsDoNotThrow() {
        assertTrue(Decoders.aip(h("01")).notes.single().startsWith("Not decoded"))
        assertTrue(Decoders.cid(ByteArray(0)).notes.single().startsWith("Not decoded"))
        assertEquals("empty", Decoders.walletStatus(ByteArray(0)).summary)
        assertEquals("0 entries, 0 records", Decoders.afl(h("10")).summary)
    }
}
