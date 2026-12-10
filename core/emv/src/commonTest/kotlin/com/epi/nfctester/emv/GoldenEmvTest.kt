package com.epi.nfctester.emv

import kotlin.test.Test
import kotlin.test.assertEquals

/** Parity with the Python reference for the same inputs (08-roadmap.md section 2, golden tests). */
class GoldenEmvTest {
    private val g = GoldenEmv

    @Test
    fun dolParsing() {
        assertEquals(g.pdolEntries, Dol.parse(h(g.pdol)).map { "${it.tagHex}:${it.length}" })
        assertEquals(g.cdol1Length, Dol.length(h(g.cdol1)))
    }

    @Test
    fun dolData() {
        assertEquals(g.pdolData, Dol.build(h(g.pdol), fixedTerminal()).data.toHex())
        assertEquals(g.cdol1Data, Dol.build(h(g.cdol1), fixedTerminal()).data.toHex())
        val overridden = Dol.build(h(g.cdol1), fixedTerminal(), TerminalSettings(amountMinor = 150000).overrides())
        assertEquals(g.cdol1DataAmount150000, overridden.data.toHex())
    }

    @Test
    fun commandBuilders() {
        val pdolData = Dol.build(h(g.pdol), fixedTerminal()).data
        val cdolData = Dol.build(h(g.cdol1), fixedTerminal()).data
        assertEquals(g.gpoApdu, Commands.gpo(pdolData).toHex())
        assertEquals(g.generateAcApdu, Commands.generateAc(cdolData).toHex())
        assertEquals(g.aflReadRecords, Afl.records(h(g.afl)).map { it.command.toHex() })
    }

    @Test
    fun aidChoice() {
        val entries = AidSelection.parsePpse(h(g.ppse))
        assertEquals(g.ppseAids, entries.map { "${it.aidHex}:${it.priority}" })
        assertEquals(g.chosenAid, AidSelection.choose(entries)?.aidHex)
        val noCb = listOf("A0000000041010" to 3, "A0000000031010" to 1, "A0000000043060" to 99)
            .map { (aid, p) -> PpseEntry(h(aid), null, p, null) }
        assertEquals(g.chosenAidNoCb, AidSelection.choose(noCb)?.aidHex)
    }

    @Test
    fun generateAcParsing() {
        val aac = GenerateAcResponse.parse(h(g.gacFormat2Aac))!!
        assertEquals(g.gacFormat2AacType, aac.cryptogramType?.name)
        assertEquals(g.gacFormat2AacChvs, aac.walletStatus?.toHex())
        assertEquals(g.gacFormat2AacFlags, aac.walletFlags.map { it.id })
        val arqc = GenerateAcResponse.parse(h(g.gacFormat2ArqcFlags))!!
        assertEquals(g.gacFormat2ArqcFlagsType, arqc.cryptogramType?.name)
        assertEquals(g.gacFormat2ArqcFlagsFlags, arqc.walletFlags.map { it.id })
        assertEquals(g.gacFormat1Type, GenerateAcResponse.parse(h(g.gacFormat1))?.cryptogramType?.name)
    }

    @Test
    fun cardState() {
        val state = CardState()
        state.absorb(Commands.selectPpse(), h(g.ppse), 0x9000)
        state.absorb(h("00A4040007A000000042601000"), h(g.selectAid), 0x9000)
        state.absorb(h("80A8000002830000"), h(g.gpoResponse), 0x9000)
        state.absorb(h("00B2011400"), h(g.record1), 0x9000)
        assertEquals(g.stateAids, state.aids.map { "${it.aidHex}:${it.priority}" })
        assertEquals(g.statePdol, state.pdol?.toHex())
        assertEquals(g.stateAfl, state.afl?.toHex())
        assertEquals(g.stateCdol1, state.cdol1?.toHex())
        assertEquals(g.stateCryptogramInGpo, state.cryptogramInGpo)
    }

    @Test
    fun recordTags() {
        val record = TlvParser.parse(h(g.record1))
        assertEquals(g.record1Tags, record.items.single().children!!.map { it.tagHex })
    }
}
