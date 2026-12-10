package com.epi.nfctester.emv

/**
 * One BER-TLV data object (B3 Annex B). [offset] is where the tag starts in the parsed buffer and
 * [headerLength] is the size of tag plus length, so the UI can highlight bytes in a hex view.
 */
class Tlv(
    val tag: Long,
    val value: ByteArray,
    val children: List<Tlv>?,
    val offset: Int,
    val headerLength: Int,
) {
    val tagHex: String get() = tagHex(tag)
    val isConstructed: Boolean get() = isConstructed(tag)
    val totalLength: Int get() = headerLength + value.size
    val valueOffset: Int get() = offset + headerLength

    fun findAll(wanted: Long): List<Tlv> = children?.findAll(wanted) ?: emptyList()

    override fun toString(): String = "$tagHex=${value.toHex()}"

    companion object {
        fun isConstructed(tag: Long): Boolean {
            var first = tag
            while (first > 0xFF) first = first ushr 8
            return first and 0x20L != 0L
        }

        fun encode(tag: Long, value: ByteArray): ByteArray = tagBytes(tag) + encodeLength(value.size) + value

        fun encodeConstructed(tag: Long, vararg children: ByteArray): ByteArray =
            encode(tag, children.fold(ByteArray(0)) { acc, c -> acc + c })

        fun encodeLength(length: Int): ByteArray = when {
            length < 0x80 -> byteArrayOf(length.toByte())
            length <= 0xFF -> byteArrayOf(0x81.toByte(), length.toByte())
            length <= 0xFFFF -> byteArrayOf(0x82.toByte(), (length shr 8).toByte(), length.toByte())
            else -> byteArrayOf(0x83.toByte(), (length shr 16).toByte(), (length shr 8).toByte(), length.toByte())
        }
    }
}

/** Where and why parsing stopped. Malformed data never throws; it gives what could be parsed plus issues. */
data class ParseIssue(val offset: Int, val reason: String)

class TlvParseResult(val items: List<Tlv>, val issues: List<ParseIssue>) {
    val isClean: Boolean get() = issues.isEmpty()

    fun findAll(tag: Long): List<Tlv> = items.findAll(tag)

    fun findFirst(tag: Long): Tlv? = findAll(tag).firstOrNull()
}

object TlvParser {
    /** Parses a buffer, descending into constructed objects. Offsets are relative to [data] plus [baseOffset]. */
    fun parse(data: ByteArray, baseOffset: Int = 0): TlvParseResult {
        val issues = mutableListOf<ParseIssue>()
        val items = parseLevel(data, 0, data.size, baseOffset, issues)
        return TlvParseResult(items, issues)
    }

    private fun parseLevel(data: ByteArray, from: Int, to: Int, base: Int, issues: MutableList<ParseIssue>): List<Tlv> {
        val items = mutableListOf<Tlv>()
        var i = from
        while (i < to) {
            val first = data.u(i)
            if (first == 0x00 || first == 0xFF) {
                i++
                continue
            }
            val start = i
            var tag = first.toLong()
            i++
            if (first and 0x1F == 0x1F) {
                var more = true
                while (more) {
                    if (i >= to) {
                        issues += ParseIssue(base + start, "tag ${data.copyOfRange(start, i).toHex()} is cut off")
                        return items
                    }
                    val b = data.u(i)
                    tag = (tag shl 8) or b.toLong()
                    i++
                    more = b and 0x80 != 0
                }
            }
            if (i >= to) {
                issues += ParseIssue(base + start, "tag ${tagHex(tag)} has no length byte")
                return items
            }
            var length = data.u(i)
            i++
            if (length and 0x80 != 0) {
                val count = length and 0x7F
                if (count == 0 || count > 3) {
                    issues += ParseIssue(base + i - 1, "unsupported length form 0x${hex2(length)} for tag ${tagHex(tag)}")
                    return items
                }
                if (i + count > to) {
                    issues += ParseIssue(base + i - 1, "length of tag ${tagHex(tag)} is cut off")
                    return items
                }
                length = 0
                repeat(count) {
                    length = (length shl 8) or data.u(i)
                    i++
                }
            }
            if (i + length > to) {
                issues += ParseIssue(
                    base + start,
                    "length 0x${length.toString(16).uppercase()} of tag ${tagHex(tag)} exceeds remaining ${to - i} bytes",
                )
                return items
            }
            val value = data.copyOfRange(i, i + length)
            val children = if (Tlv.isConstructed(tag)) parseLevel(data, i, i + length, base, issues) else null
            items += Tlv(tag, value, children, base + start, i - start)
            i += length
        }
        return items
    }
}

/** Every object with this tag, searching nested templates (as Python `find_all`). */
fun List<Tlv>.findAll(wanted: Long): List<Tlv> = flatMap { tlv ->
    when {
        tlv.tag == wanted -> listOf(tlv)
        tlv.children != null -> tlv.children.findAll(wanted)
        else -> emptyList()
    }
}

fun List<Tlv>.findFirst(wanted: Long): Tlv? = findAll(wanted).firstOrNull()

/** Shortcut: value of the first object with this tag anywhere in [data], or null. */
fun findValue(data: ByteArray, tag: Long): ByteArray? = TlvParser.parse(data).findFirst(tag)?.value
