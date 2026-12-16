package com.epi.nfctester.emv

import com.epi.nfctester.emv.decode.Decoders
import com.epi.nfctester.emv.decode.ValueFormat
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
        assertEquals("File SFI 2: record 1, none signed for offline authentication", decoded.fields.first().meaning)
        assertEquals("File SFI 3: records 2 to 4, the first 1 signed for offline authentication", Decoders.afl(h("1001010018020401")).fields[1].meaning)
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

    @Test
    fun tvrListsSetBits() {
        val decoded = Decoders.decode("tvr", h("8000048000"))!!
        assertEquals("Offline data authentication not performed, Online PIN entered, Amount over floor limit", decoded.summary)
    }

    @Test
    fun cvmListAndResults() {
        val list = Decoders.decode("cvm_list", h("00000000000000004203 1F00".replace(" ", "")))!!
        assertEquals("Enciphered PIN verified online, then No CVM required", list.summary)
        assertTrue(list.fields[2].meaning.endsWith("try the next rule if this fails"))
        assertEquals("No CVM performed: successful", Decoders.decode("cvm_results", h("3F0002"))!!.summary)
    }

    @Test
    fun track2MasksThePan() {
        val decoded = Decoders.decode("track2", h("4761739001010010D2812201123456789F"))!!
        assertEquals("476173******0010, expires 2812", decoded.summary)
    }

    @Test
    fun terminalAndWalletValuesInPlainWords() {
        assertEquals("Merchant terminal, attended, offline with online capability", Decoders.terminalType(h("22")).summary)
        assertEquals("00 Purchase (goods and services)", Decoders.transactionType(h("00")).summary)
        assertEquals("85: Wallet ready", Decoders.epiC5(h("85")).summary)
        assertEquals("00: Wallet locked", Decoders.epiC5(h("00")).summary)
        val caps = Decoders.decode("terminal_capabilities", h("E0B8C8"))!!
        assertTrue("CVM: no CVM required" in caps.summary && "Security: CDA" in caps.summary, caps.summary)
    }

    @Test
    fun valueFormat() {
        assertEquals("2026-12-10", ValueFormat.text(0x9A, h("261210")))
        assertEquals("12.34 (minor units 1234)", ValueFormat.text(0x9F02, h("000000001234")))
        assertEquals("978 EUR", ValueFormat.text(0x5F2A, h("0978")))
        assertEquals("\"VISA\"", ValueFormat.text(0x50, "VISA".encodeToByteArray()))
    }

    @Test
    fun dolSplit() {
        val parts = Dol.split(h("9F02069F1A02"), h("0000000012340978"))
        assertEquals(listOf("000000001234", "0978"), parts.map { it.second.toHex() })
        assertEquals(0, Dol.split(h("9F0206"), h("00")).single().second.size - 1)
    }
}
