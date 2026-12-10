package com.epi.nfctester.emv.decode

import com.epi.nfctester.emv.AidSelection
import com.epi.nfctester.emv.GenerateAcResponse
import com.epi.nfctester.emv.Tags
import com.epi.nfctester.emv.TlvParser
import com.epi.nfctester.emv.WalletFlag
import com.epi.nfctester.emv.toHex

/** One line summaries of key responses, for the timeline and the report's "Decoded" list. Never throws. */
object ResponseSummary {
    fun of(command: ByteArray, response: ByteArray, sw: Int): String? = runCatching {
        if (sw != 0x9000 || response.isEmpty() || command.size < 2) return null
        val cla = command[0].toInt() and 0xFF
        val ins = command[1].toInt() and 0xFF
        when {
            ins == 0xA4 -> select(response)
            cla == 0x80 && ins == 0xA8 -> gpo(response)
            cla == 0x80 && ins == 0xAE -> generateAc(response)
            else -> null
        }
    }.getOrNull()

    private fun select(response: ByteArray): String? {
        val entries = AidSelection.parsePpse(response)
        if (entries.isNotEmpty()) {
            return "AIDs " + entries.joinToString(", ") { e ->
                e.aidHex + listOfNotNull(e.label, "priority ${e.priority}".takeIf { e.priority != 99 }).joinToString(", ").let { if (it.isEmpty()) "" else " ($it)" }
            }
        }
        val parsed = TlvParser.parse(response)
        val name = parsed.findFirst(Tags.DF_NAME)?.value?.toHex() ?: return null
        val label = parsed.findFirst(Tags.APPLICATION_LABEL)?.value?.decodeToString()
        val pdol = parsed.findFirst(Tags.PDOL)?.value?.toHex()
        return "Selected $name" + (label?.let { " ($it)" } ?: "") + (pdol?.let { ", PDOL $it" } ?: "")
    }

    private fun gpo(response: ByteArray): String? {
        val parsed = TlvParser.parse(response)
        val f1 = parsed.findFirst(Tags.RESPONSE_FORMAT_1)?.value
        val aip = parsed.findFirst(Tags.AIP)?.value ?: f1?.copyOfRange(0, 2.coerceAtMost(f1.size))
        val afl = parsed.findFirst(Tags.AFL)?.value ?: f1?.takeIf { it.size > 2 }?.copyOfRange(2, f1.size)
        return listOfNotNull(aip?.let { "AIP ${it.toHex()}" }, afl?.let { "AFL ${it.toHex()}" }).joinToString(", ").ifEmpty { null }
    }

    private fun generateAc(response: ByteArray): String? {
        val gac = GenerateAcResponse.parse(response) ?: return null
        return listOfNotNull(
            gac.cryptogramType?.name ?: "no cryptogram",
            gac.atc?.let { "ATC ${it.toHex()}" },
            gac.walletStatus?.let { "DF4B ${it.toHex()} (${WalletFlag.describe(it)})" },
        ).joinToString(", ")
    }
}
