package com.epi.nfctester.scenario.run

import com.epi.nfctester.emv.GenerateAcResponse
import com.epi.nfctester.emv.TlvParser
import com.epi.nfctester.emv.WalletFlag
import com.epi.nfctester.emv.parseTag
import com.epi.nfctester.emv.toHex
import com.epi.nfctester.scenario.Expect
import com.epi.nfctester.trace.TraceExpect
import com.epi.nfctester.transport.ApduResponse

internal fun Expect.toTrace() = TraceExpect(sw, cryptogram?.name, walletFlags, tagsPresent)

/** Checks a response against the step's expectations (05 section 4.3). Texts follow the Python report. */
object Expectations {
    /** `"9000"`, `"61XX"`: X matches any hex digit. */
    fun swMatches(pattern: String, sw: Int): Boolean {
        val hex = sw.toString(16).uppercase().padStart(4, '0')
        return pattern.length == 4 && pattern.uppercase().zip(hex).all { (p, h) -> p == 'X' || p == h }
    }

    fun noAnswer(expect: TraceExpect?): String? =
        if (expect == null) null else "got no answer" + (expect.sw?.let { ", expected ${it.joinToString(" or ")}" } ?: "")

    fun deviation(expect: TraceExpect?, response: ApduResponse, gac: GenerateAcResponse?, checkCryptogram: Boolean): String? {
        if (expect == null) return null
        val parts = mutableListOf<String>()
        expect.sw?.let { patterns ->
            if (patterns.none { swMatches(it, response.sw) }) {
                parts += "returned ${response.sw.toString(16).uppercase().padStart(4, '0')}, expected ${patterns.joinToString(" or ")}"
            }
        }
        if (checkCryptogram) {
            expect.cryptogram?.let { wanted ->
                val got = gac?.cryptogramType?.name
                if (got != wanted) parts += "returned cryptogram ${got ?: "none"}, expected $wanted"
            }
        }
        expect.walletFlags?.let { flags ->
            val have = WalletFlag.of(gac?.walletStatus).map { it.id }
            val missing = flags.filter { it !in have }
            if (missing.isNotEmpty()) {
                val shown = gac?.walletStatus?.toHex() ?: "missing"
                parts += "wallet status DF4B $shown, expected: " + missing.joinToString(", ") { WalletFlag.fromId(it)?.description ?: it }
            }
        }
        expect.tagsPresent?.let { tags ->
            val parsed = runCatching { TlvParser.parse(response.data) }.getOrNull()
            val missing = tags.filter { parsed?.findFirst(parseTag(it)) == null }
            if (missing.isNotEmpty()) parts += "missing tags ${missing.joinToString(", ")}"
        }
        return parts.joinToString(" and ").ifEmpty { null }
    }
}
