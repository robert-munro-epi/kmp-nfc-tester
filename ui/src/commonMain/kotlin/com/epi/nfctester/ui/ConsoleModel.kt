package com.epi.nfctester.ui

import com.epi.nfctester.emv.Afl
import com.epi.nfctester.emv.CardState
import com.epi.nfctester.emv.Commands
import com.epi.nfctester.emv.CryptogramType
import com.epi.nfctester.emv.Dol
import com.epi.nfctester.emv.TerminalData
import com.epi.nfctester.emv.TerminalSettings
import com.epi.nfctester.emv.hexToBytes
import com.epi.nfctester.emv.toHex
import com.epi.nfctester.trace.TraceEntry
import com.epi.nfctester.trace.TraceEvent

/** Hex input check for the APDU console (06-ui-ux.md section 2.7): spaces optional, header complete, Lc consistent. */
object ApduInput {
    sealed interface Check {
        class Ok(val apdu: ByteArray) : Check
        class Bad(val reason: String) : Check
    }

    fun check(text: String): Check {
        val hex = text.filterNot { it.isWhitespace() }.removePrefix("0x")
        if (hex.isEmpty()) return Check.Bad("Type a command in hex")
        if (hex.any { it !in "0123456789abcdefABCDEF" }) return Check.Bad("Only hex digits and spaces")
        if (hex.length % 2 != 0) return Check.Bad("Odd number of hex digits")
        val bytes = hex.hexToBytes()
        if (bytes.size < 4) return Check.Bad("Needs at least CLA INS P1 P2")
        if (bytes.size <= 5) return Check.Ok(bytes)
        val lc = bytes[4].toInt() and 0xFF
        return when (bytes.size) {
            5 + lc, 6 + lc -> Check.Ok(bytes)
            else -> Check.Bad("Lc says $lc data bytes but ${bytes.size - 5} follow")
        }
    }
}

/** A ready made command for the console. */
class Builder(val label: String, val apdu: ByteArray)

/** Builders from what the card said so far (06-ui-ux.md section 2.7). */
object ConsoleBuilders {
    private val GET_DATA_TAGS = listOf(0x9F36 to "ATC", 0x9F17 to "PIN try counter", 0x9F13 to "Last online ATC", 0x9F4F to "Log format")

    fun card(entries: List<TraceEntry>): CardState = CardState().also { s ->
        for (e in entries) {
            val a = e.event as? TraceEvent.Apdu ?: continue
            val c = runCatching { a.command.hexToBytes() }.getOrNull() ?: continue
            val r = runCatching { a.response.hexToBytes() }.getOrNull() ?: continue
            s.absorb(c, r, a.sw)
        }
    }

    fun all(card: CardState, terminal: TerminalData = TerminalData(TerminalSettings())): List<Builder> = buildList {
        add(Builder("SELECT PPSE", Commands.selectPpse()))
        card.aids.forEach { add(Builder("SELECT ${it.label ?: it.aid.toHex()}", Commands.select(it.aid))) }
        add(Builder(if (card.pdol != null) "GPO (from PDOL)" else "GPO (empty PDOL)", Commands.gpo(card.pdol?.let { Dol.build(it, terminal).data } ?: ByteArray(0))))
        card.afl?.let { afl -> Afl.records(afl).forEach { add(Builder("READ RECORD SFI ${it.sfi} rec ${it.record}", it.command)) } }
        GET_DATA_TAGS.forEach { (tag, name) -> add(Builder("GET DATA $name", Commands.getData(tag))) }
        card.cdol1?.let { cdol ->
            CryptogramType.entries.forEach { add(Builder("GENERATE AC ${it.name}", Commands.generateAc(Dol.build(cdol, terminal).data, it))) }
        }
    }
}
