package com.epi.nfctester.ui

import com.epi.nfctester.emv.TlvParser
import com.epi.nfctester.emv.hexToBytes
import com.epi.nfctester.emv.toHex
import com.epi.nfctester.trace.SessionFile
import com.epi.nfctester.trace.TraceEvent

/**
 * Export masking (06-ui-ux.md section 2.9, 07 section 6): in PAN (5A) and track 2 (57, 9F6B) only the first 6
 * and last 4 PAN digits stay; the rest of the PAN and the discretionary data become 0, so the hex stays valid.
 */
object Masking {
    private val TAGS = setOf(0x5AL, 0x57L, 0x9F6BL)

    fun mask(file: SessionFile): SessionFile = file.copy(
        runs = file.runs.map { run ->
            run.copy(
                events = run.events.map { e ->
                    val ev = e.event
                    if (ev is TraceEvent.Apdu) e.copy(event = ev.copy(response = maskResponse(ev.response))) else e
                },
            )
        },
    )

    fun maskResponse(hex: String): String {
        val bytes = runCatching { hex.hexToBytes() }.getOrNull() ?: return hex
        val out = bytes.copyOf()
        val parsed = TlvParser.parse(bytes)
        for (tag in TAGS) {
            for (tlv in parsed.findAll(tag)) {
                val masked = maskDigits(tlv.value.toHex(), track = tag != 0x5AL).hexToBytes()
                masked.copyInto(out, tlv.valueOffset)
            }
        }
        return out.toHex()
    }

    private fun maskDigits(digits: String, track: Boolean): String {
        val sep = if (track) digits.indexOf('D') else -1
        val panEnd = if (sep >= 0) sep else digits.indexOfFirst { it == 'F' }.takeIf { it >= 0 } ?: digits.length
        val pan = digits.substring(0, panEnd)
        val keptPan = if (pan.length <= 10) "0".repeat(pan.length) else pan.take(6) + "0".repeat(pan.length - 10) + pan.takeLast(4)
        if (sep < 0) return keptPan + digits.substring(panEnd)
        val rest = digits.substring(sep + 1)
        val kept = rest.take(7)
        val discretionary = rest.drop(7).map { if (it == 'F') 'F' else '0' }.joinToString("")
        return keptPan + "D" + kept + discretionary
    }
}
