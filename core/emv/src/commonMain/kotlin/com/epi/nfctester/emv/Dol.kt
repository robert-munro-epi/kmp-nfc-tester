package com.epi.nfctester.emv

/** One entry of a data object list (PDOL, CDOL1, CDOL2, DDOL; B3 5.4). */
data class DolEntry(val tag: Long, val length: Int) {
    val tagHex: String get() = tagHex(tag)
}

enum class DolValueSource(val label: String) {
    TERMINAL_DEFAULT("terminal default"),
    SCENARIO_OVERRIDE("scenario override"),
    RANDOM("random"),
    CLOCK("clock"),
    UNKNOWN_TAG("unknown tag, zero filled"),
}

class DolBuildEntry(val tag: Long, val length: Int, val value: ByteArray, val source: DolValueSource) {
    val tagHex: String get() = tagHex(tag)
}

/**
 * DOL data plus how each value was chosen. [unusedOverrides] are scenario terminal values the card's DOL did
 * not ask for, so they were not sent.
 */
class DolBuild(val data: ByteArray, val entries: List<DolBuildEntry>, val unusedOverrides: List<Long>)

object Dol {
    fun parse(dol: ByteArray): List<DolEntry> {
        val entries = mutableListOf<DolEntry>()
        var i = 0
        while (i < dol.size) {
            var tag = dol.u(i).toLong()
            i++
            if (tag and 0x1F == 0x1FL) {
                while (i < dol.size) {
                    val b = dol.u(i)
                    tag = (tag shl 8) or b.toLong()
                    i++
                    if (b and 0x80 == 0) break
                }
            }
            if (i >= dol.size) break
            entries += DolEntry(tag, dol.u(i))
            i++
        }
        return entries
    }

    fun length(dol: ByteArray): Int = parse(dol).sumOf { it.length }

    /** Splits sent DOL data back into its entries; a short buffer gives cut off values (never throws). */
    fun split(dol: ByteArray, data: ByteArray): List<Pair<DolEntry, ByteArray>> {
        var at = 0
        return parse(dol).map { entry ->
            val end = minOf(at + entry.length, data.size)
            val value = if (at < end) data.copyOfRange(at, end) else ByteArray(0)
            at += entry.length
            entry to value
        }
    }

    /** Builds the data the card asked for, with fresh date, time and unpredictable number (B3 5.4). */
    fun build(dol: ByteArray, terminal: TerminalData, overrides: Map<Long, ByteArray> = emptyMap()): DolBuild {
        val entries = parse(dol)
        val defaults = terminal.values()
        val built = entries.map { entry ->
            val (raw, source) = when {
                entry.tag in overrides -> overrides.getValue(entry.tag) to DolValueSource.SCENARIO_OVERRIDE
                entry.tag == Tags.UNPREDICTABLE_NUMBER -> terminal.random(4) to DolValueSource.RANDOM
                entry.tag == Tags.TRANSACTION_DATE || entry.tag == Tags.TRANSACTION_TIME ->
                    defaults.getValue(entry.tag) to DolValueSource.CLOCK
                entry.tag in defaults -> defaults.getValue(entry.tag) to DolValueSource.TERMINAL_DEFAULT
                else -> null to DolValueSource.UNKNOWN_TAG
            }
            val value = if (raw == null) ByteArray(entry.length) else fit(entry.tag, raw, entry.length)
            DolBuildEntry(entry.tag, entry.length, value, source)
        }
        val asked = entries.map { it.tag }.toSet()
        return DolBuild(
            data = built.fold(ByteArray(0)) { acc, e -> acc + e.value },
            entries = built,
            unusedOverrides = overrides.keys.filter { it !in asked },
        )
    }

    /** Text (an, ans) values are left aligned and right padded; everything else right aligned (as Python). */
    internal fun fit(tag: Long, value: ByteArray, length: Int): ByteArray =
        if (tag in LEFT_ALIGNED) {
            value.copyOf(length)
        } else if (value.size >= length) {
            value.copyOfRange(value.size - length, value.size)
        } else {
            ByteArray(length - value.size) + value
        }

    private val LEFT_ALIGNED = setOf(Tags.MERCHANT_NAME_LOCATION, 0x9F16L, 0x9F1CL, 0x9F1EL)
}
