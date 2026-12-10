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
}
