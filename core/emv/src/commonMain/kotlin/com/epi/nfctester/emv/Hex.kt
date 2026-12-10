package com.epi.nfctester.emv

private const val DIGITS = "0123456789ABCDEF"

/** Upper case hex, optionally with a separator between bytes. */
fun ByteArray.toHex(separator: String = ""): String {
    val sb = StringBuilder(size * (2 + separator.length))
    forEachIndexed { i, b ->
        if (i > 0) sb.append(separator)
        val v = b.toInt() and 0xFF
        sb.append(DIGITS[v shr 4]).append(DIGITS[v and 0x0F])
    }
    return sb.toString()
}

/** Parses hex, ignoring spaces. Throws [IllegalArgumentException] on odd length or non hex characters. */
fun String.hexToBytes(): ByteArray {
    val clean = filterNot { it.isWhitespace() }
    require(clean.length % 2 == 0) { "Hex has an odd number of digits: $this" }
    return ByteArray(clean.length / 2) { i ->
        val hi = hexDigit(clean[2 * i])
        val lo = hexDigit(clean[2 * i + 1])
        require(hi >= 0 && lo >= 0) { "Not hex: $this" }
        ((hi shl 4) or lo).toByte()
    }
}

fun String.isHex(): Boolean {
    val clean = filterNot { it.isWhitespace() }
    return clean.length % 2 == 0 && clean.all { hexDigit(it) >= 0 }
}

internal fun ByteArray.u(index: Int): Int = this[index].toInt() and 0xFF

/** Tag number as hex, for example 0x9F27 to "9F27". */
fun tagHex(tag: Long): String = tagBytes(tag).toHex()

fun tagBytes(tag: Long): ByteArray {
    var count = 1
    var t = tag ushr 8
    while (t != 0L) {
        count++
        t = t ushr 8
    }
    return ByteArray(count) { i -> (tag ushr (8 * (count - 1 - i))).toByte() }
}

fun parseTag(hex: String): Long = hex.hexToBytes().fold(0L) { acc, b -> (acc shl 8) or (b.toLong() and 0xFF) }

/** Numeric string to packed BCD of [bytes] length, left padded with zeros (n format, B3 Annex B). */
fun bcd(digits: String, bytes: Int): ByteArray {
    require(digits.all { it.isDigit() }) { "Not numeric: $digits" }
    val padded = digits.padStart(bytes * 2, '0').takeLast(bytes * 2)
    return padded.hexToBytes()
}

internal fun hexDigit(c: Char): Int = when (c) {
    in '0'..'9' -> c - '0'
    in 'a'..'f' -> c - 'a' + 10
    in 'A'..'F' -> c - 'A' + 10
    else -> -1
}

/** One byte as two hex digits. */
fun hex2(value: Int): String = byteArrayOf(value.toByte()).toHex()
