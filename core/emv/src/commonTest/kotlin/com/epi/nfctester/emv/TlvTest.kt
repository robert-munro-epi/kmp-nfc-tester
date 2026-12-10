package com.epi.nfctester.emv

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TlvTest {
    @Test
    fun parsesNestedWithOffsets() {
        val result = TlvParser.parse(h(GoldenEmv.ppse))
        assertTrue(result.isClean)
        val aids = result.findAll(Tags.AID)
        assertEquals(listOf("A0000000426010", "A0000000031010"), aids.map { it.value.toHex() })
        val first = aids.first()
        assertEquals(h(GoldenEmv.ppse).copyOfRange(first.valueOffset, first.valueOffset + 7).toHex(), "A0000000426010")
        assertEquals(2, first.headerLength)
    }

    @Test
    fun longFormLength() {
        val record = TlvParser.parse(h(GoldenEmv.record1)).items.single()
        assertEquals(0x70L, record.tag)
        assertEquals(3, record.headerLength)
        assertEquals(0x99, record.value.size)
    }

    @Test
    fun skipsPadding() {
        val result = TlvParser.parse(h("00FF5A0212340000"))
        assertTrue(result.isClean)
        assertEquals("1234", result.findFirst(0x5A)?.value?.toHex())
    }

    @Test
    fun lengthBeyondDataGivesIssueNotException() {
        val result = TlvParser.parse(h("5A021234 9F2A2A0102".replace(" ", "")))
        assertEquals(1, result.items.size)
        assertEquals(ParseIssue(4, "length 0x2A of tag 9F2A exceeds remaining 2 bytes"), result.issues.single())
    }

    @Test
    fun nestedIssueKeepsOuterObject() {
        val result = TlvParser.parse(h("7004 5A051234".replace(" ", "")))
        assertEquals(1, result.items.size)
        assertEquals(2, result.issues.single().offset)
    }

    @Test
    fun cutOffTagAndLength() {
        assertEquals("tag 9F is cut off", TlvParser.parse(h("9F")).issues.single().reason)
        assertEquals("tag 5A has no length byte", TlvParser.parse(h("5A")).issues.single().reason)
        assertEquals("unsupported length form 0x80 for tag 5A", TlvParser.parse(h("5A80")).issues.single().reason)
    }

    @Test
    fun encodeRoundTrip() {
        val bytes = Tlv.encodeConstructed(0x77, Tlv.encode(0x9F27, h("80")), Tlv.encode(0x9F10, ByteArray(200)))
        val parsed = TlvParser.parse(bytes)
        assertTrue(parsed.isClean)
        assertEquals("80", parsed.findFirst(0x9F27)?.value?.toHex())
        assertEquals(200, parsed.findFirst(0x9F10)?.value?.size)
        assertNull(parsed.findFirst(0x9F26))
    }
}
