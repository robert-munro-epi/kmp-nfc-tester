package com.epi.nfctester.emv

import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.random.Random
import kotlin.time.Clock

/**
 * Terminal values for the tags cards commonly ask for (04-emv-engine.md section 3).
 * Clock and random source are injected so tests are deterministic.
 */
class TerminalData(
    val settings: TerminalSettings = TerminalSettings(),
    val clock: () -> LocalDateTime = { Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()) },
    val random: (Int) -> ByteArray = { Random.nextBytes(it) },
) {
    /** Values per tag. Date and time come from the clock at the moment of the call. */
    fun values(): Map<Long, ByteArray> {
        val now = clock()
        val s = settings.withDefaults()
        val values = linkedMapOf(
            Tags.AMOUNT_AUTHORISED to bcd(s.amountMinor!!.toString(), 6),
            Tags.AMOUNT_OTHER to bcd(s.amountOtherMinor!!.toString(), 6),
            Tags.TERMINAL_COUNTRY to bcd(s.country!!, 2),
            Tags.TRANSACTION_CURRENCY to bcd(s.currency!!, 2),
            Tags.TRANSACTION_DATE to bcd(
                two(now.year % 100) + two(now.month.ordinal + 1) + two(now.day),
                3,
            ),
            Tags.TRANSACTION_TIME to bcd(two(now.hour) + two(now.minute) + two(now.second), 3),
            Tags.TRANSACTION_TYPE to s.transactionType!!.hexToBytes(),
            Tags.TERMINAL_TYPE to s.terminalType!!.hexToBytes(),
            Tags.TTQ to s.ttq!!.hexToBytes(),
            Tags.MERCHANT_NAME_LOCATION to s.merchantName!!.encodeToByteArray().copyOf(20),
        )
        s.tags.forEach { (tag, hex) -> values[parseTag(tag)] = hex.hexToBytes() }
        return values
    }

    private fun two(v: Int) = v.toString().padStart(2, '0')
}

/**
 * Terminal configuration. Null means "not set", so scenario settings can be layered over defaults and
 * turned into per command overrides with [overrides].
 */
data class TerminalSettings(
    val amountMinor: Long? = null,
    val amountOtherMinor: Long? = null,
    val currency: String? = null,
    val country: String? = null,
    val transactionType: String? = null,
    val terminalType: String? = null,
    val ttq: String? = null,
    val merchantName: String? = null,
    val tags: Map<String, String> = emptyMap(),
) {
    /** [other] wins where it sets a value. */
    fun mergedWith(other: TerminalSettings?): TerminalSettings = if (other == null) this else TerminalSettings(
        amountMinor = other.amountMinor ?: amountMinor,
        amountOtherMinor = other.amountOtherMinor ?: amountOtherMinor,
        currency = other.currency ?: currency,
        country = other.country ?: country,
        transactionType = other.transactionType ?: transactionType,
        terminalType = other.terminalType ?: terminalType,
        ttq = other.ttq ?: ttq,
        merchantName = other.merchantName ?: merchantName,
        tags = tags + other.tags,
    )

    fun withDefaults(): TerminalSettings = DEFAULTS.mergedWith(this)

    /** Only the values this object sets, as tag values. Used as "scenario override" for a DOL build. */
    fun overrides(): Map<Long, ByteArray> = buildMap {
        amountMinor?.let { put(Tags.AMOUNT_AUTHORISED, bcd(it.toString(), 6)) }
        amountOtherMinor?.let { put(Tags.AMOUNT_OTHER, bcd(it.toString(), 6)) }
        country?.let { put(Tags.TERMINAL_COUNTRY, bcd(it, 2)) }
        currency?.let { put(Tags.TRANSACTION_CURRENCY, bcd(it, 2)) }
        transactionType?.let { put(Tags.TRANSACTION_TYPE, it.hexToBytes()) }
        terminalType?.let { put(Tags.TERMINAL_TYPE, it.hexToBytes()) }
        ttq?.let { put(Tags.TTQ, it.hexToBytes()) }
        merchantName?.let { put(Tags.MERCHANT_NAME_LOCATION, it.encodeToByteArray().copyOf(20)) }
        tags.forEach { (tag, hex) -> put(parseTag(tag), hex.hexToBytes()) }
    }

    companion object {
        val DEFAULTS = TerminalSettings(
            amountMinor = 1000,
            amountOtherMinor = 0,
            currency = "978",
            country = "250",
            transactionType = "00",
            terminalType = "22",
            ttq = "26800000",
            merchantName = "Test Terminal",
        )
    }
}
