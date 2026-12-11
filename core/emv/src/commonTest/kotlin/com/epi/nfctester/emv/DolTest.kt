package com.epi.nfctester.emv

import kotlin.test.Test
import kotlin.test.assertEquals

class DolTest {
    @Test
    fun breakdownNamesTheSourceOfEachValue() {
        val build = Dol.build(h("9F0206 9A03 9F3704 9F4E05 DF0102".replace(" ", "")), fixedTerminal(), TerminalSettings(amountMinor = 1).overrides())
        assertEquals(
            listOf(
                DolValueSource.SCENARIO_OVERRIDE,
                DolValueSource.CLOCK,
                DolValueSource.RANDOM,
                DolValueSource.TERMINAL_DEFAULT,
                DolValueSource.UNKNOWN_TAG,
            ),
            build.entries.map { it.source },
        )
        assertEquals("000000000001" + "261210" + "11223344" + "5465737420" + "0000", build.data.toHex())
    }

    @Test
    fun overridesNotAskedForAreReported() {
        val build = Dol.build(h("9F0206"), fixedTerminal(), TerminalSettings(amountMinor = 5, currency = "826").overrides())
        assertEquals(listOf(Tags.TRANSACTION_CURRENCY), build.unusedOverrides)
    }

    @Test
    fun numericValuesAreRightAligned() {
        assertEquals("0978", Dol.fit(Tags.TRANSACTION_CURRENCY, h("0978"), 2).toHex())
        assertEquals("000978", Dol.fit(Tags.TRANSACTION_CURRENCY, h("0978"), 3).toHex())
        assertEquals("78", Dol.fit(Tags.TRANSACTION_CURRENCY, h("0978"), 1).toHex())
    }

    @Test
    fun editingTheAmountRebuildsTheCommand() {
        val cdol = h("9F02069F1A02")
        val gac = Commands.generateAc(h("0000000001000250"))
        val data = DolEdit.replace(cdol, DolEdit.data(gac), 0x9F02, h("2500"))
        assertEquals("000000002500" + "0250", data.toHex())
        assertEquals("80AE8000080000000025000250" + "00", DolEdit.rebuild(gac, data).toHex())
        val gpo = Commands.gpo(h("0000000001"))
        assertEquals("0000000001", DolEdit.data(gpo).toHex())
        assertEquals(Commands.gpo(h("01020304")).toHex(), DolEdit.rebuild(gpo, h("01020304")).toHex())
    }
}
