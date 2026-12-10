package com.epi.nfctester.transport.fake

import com.epi.nfctester.emv.hexToBytes

/** A scripted card for [FakeTransport]. */
interface FakeCard {
    /** Called when a new tap starts (phone placed, or field back on). */
    fun newSession()

    /** Returns the raw response: data followed by SW1 SW2. */
    fun respond(apdu: ByteArray): ByteArray
}

/**
 * One rule: [pattern] is hex where `XX` matches any byte; a pattern shorter than the command matches as a
 * prefix. First matching rule wins.
 */
data class FakeRule(val pattern: String, val response: String)

class ScriptedCard(private val rules: List<FakeRule>, private val defaultSw: String = "6D00") : FakeCard {
    override fun newSession() = Unit

    override fun respond(apdu: ByteArray): ByteArray {
        val rule = rules.firstOrNull { matches(it.pattern, apdu) }
        return (rule?.response ?: defaultSw).hexToBytes()
    }

    private fun matches(pattern: String, apdu: ByteArray): Boolean {
        val clean = pattern.filterNot { it.isWhitespace() }.uppercase()
        val count = clean.length / 2
        if (count > apdu.size) return false
        return (0 until count).all { i ->
            val p = clean.substring(2 * i, 2 * i + 2)
            p == "XX" || p.hexToBytes()[0] == apdu[i]
        }
    }
}
