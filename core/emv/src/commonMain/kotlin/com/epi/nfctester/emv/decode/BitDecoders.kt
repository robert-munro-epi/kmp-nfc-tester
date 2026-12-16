package com.epi.nfctester.emv.decode

import com.epi.nfctester.emv.toHex

/** Bit tables in our own words (04-emv-engine.md section 7). Null meaning = RFU. */
internal class BitTable(val title: String, val reference: String, val bytes: List<List<String?>>, val note: String? = null) {
    fun decode(value: ByteArray): Decoded {
        val notes = buildList {
            note?.let { add(it) }
            if (value.size != bytes.size) add("Expected ${bytes.size} bytes, got ${value.size}")
        }
        val fields = mutableListOf<DecodedField>()
        value.forEachIndexed { i, b ->
            val byte = b.toInt() and 0xFF
            val meanings = bytes.getOrNull(i) ?: List(8) { null }
            for (bit in 8 downTo 1) {
                val set = byte and (1 shl (bit - 1)) != 0
                val meaning = meanings.getOrNull(8 - bit)
                if (meaning == null && !set) continue
                fields += DecodedField("byte ${i + 1} bit $bit", if (set) "1" else "0", meaning ?: "RFU", set)
            }
        }
        val set = fields.filter { it.set == true }.map { it.meaning }
        return Decoded(title, set.joinToString(", ").ifEmpty { "nothing set" }, fields, notes, reference)
    }
}

internal object Tables {
    val terminalCapabilities = BitTable(
        "Terminal Capabilities", "B4 A2",
        listOf(
            listOf("Card input: manual key entry", "Card input: magnetic stripe", "Card input: IC with contacts", null, null, null, null, null),
            listOf(
                "CVM: plaintext PIN for ICC verification", "CVM: enciphered PIN for online verification", "CVM: signature (paper)",
                "CVM: enciphered PIN for offline verification", "CVM: no CVM required", null, null, null,
            ),
            listOf("Security: SDA", "Security: DDA", "Security: card capture", null, "Security: CDA", null, null, null),
        ),
    )

    val tvr = BitTable(
        "Terminal Verification Results", "B3 C5",
        listOf(
            listOf(
                "Offline data authentication not performed", "SDA failed", "ICC data missing",
                "Card on terminal exception file", "DDA failed", "CDA failed", "SDA selected", null,
            ),
            listOf(
                "Card and terminal application versions differ", "Application expired", "Application not yet effective",
                "Service not allowed for this card product", "New card", null, null, null,
            ),
            listOf(
                "Cardholder verification failed", "Unrecognised CVM", "PIN try limit exceeded",
                "PIN needed but PIN pad missing or broken", "PIN needed, PIN pad present, PIN not entered",
                "Online PIN entered", null, null,
            ),
            listOf(
                "Amount over floor limit", "Lower consecutive offline limit exceeded",
                "Upper consecutive offline limit exceeded", "Randomly selected for online", "Merchant forced online",
                null, null, null,
            ),
            listOf(
                "Default TDOL used", "Issuer authentication failed", "Script failed before final GENERATE AC",
                "Script failed after final GENERATE AC", null, null, null, null,
            ),
        ),
    )

    val tsi = BitTable(
        "Transaction Status Information", "B3 C6",
        listOf(
            listOf(
                "Offline data authentication performed", "Cardholder verification performed",
                "Card risk management performed", "Issuer authentication performed",
                "Terminal risk management performed", "Script processing performed", null, null,
            ),
            List(8) { null },
        ),
    )

    val auc = BitTable(
        "Application Usage Control", "B3 C2",
        listOf(
            listOf(
                "Domestic cash", "International cash", "Domestic goods", "International goods",
                "Domestic services", "International services", "Valid at ATMs", "Valid at terminals other than ATMs",
            ),
            listOf("Domestic cashback", "International cashback", null, null, null, null, null, null),
        ),
    )

    val ttq = BitTable(
        "Terminal Transaction Qualifiers", "Book C-3 (kernel 3)",
        listOf(
            listOf(
                "Mag stripe mode supported", null, "EMV mode supported", "Contact chip supported",
                "Offline-only reader", "Online PIN supported", "Signature supported",
                "Offline data authentication for online authorisations supported",
            ),
            listOf("Online cryptogram required", "CVM required", "Contact chip offline PIN supported", null, null, null, null, null),
            listOf("Issuer update processing supported", "Consumer device CVM supported", null, null, null, null, null, null),
            List(8) { null },
        ),
        note = "Kernel 3 layout; other kernels may read it differently (best effort)",
    )

    val ctq = BitTable(
        "Card Transaction Qualifiers", "Book C-3 (kernel 3)",
        listOf(
            listOf(
                "Online PIN required", "Signature required",
                "Go online if offline data authentication fails", "Switch interface if offline data authentication fails",
                "Go online if application expired", "Switch interface for cash", "Switch interface for cashback", null,
            ),
            listOf("Consumer device CVM performed", "Card supports issuer update processing", null, null, null, null, null, null),
        ),
        note = "Kernel 3 layout; other kernels may read it differently (best effort)",
    )
}

internal object Cvm {
    fun method(code: Int): String = when (code and 0x3F) {
        0x00 -> "Fail CVM processing"
        0x01 -> "Plaintext PIN verified by the card"
        0x02 -> "Enciphered PIN verified online"
        0x03 -> "Plaintext PIN verified by the card, and signature"
        0x04 -> "Enciphered PIN verified by the card"
        0x05 -> "Enciphered PIN verified by the card, and signature"
        0x1E -> "Signature"
        0x1F -> "No CVM required"
        0x3F -> "No CVM performed"
        in 0x20..0x2F -> "Payment system specific method 0x${hex(code and 0x3F)}"
        in 0x30..0x3E -> "Issuer specific method 0x${hex(code and 0x3F)}"
        else -> "RFU method 0x${hex(code and 0x3F)}"
    }

    fun condition(code: Int): String = when (code) {
        0x00 -> "always"
        0x01 -> "if unattended cash"
        0x02 -> "if not unattended cash, manual cash or cashback"
        0x03 -> "if the terminal supports the CVM"
        0x04 -> "if manual cash"
        0x05 -> "if purchase with cashback"
        0x06 -> "if in application currency and under X"
        0x07 -> "if in application currency and over X"
        0x08 -> "if in application currency and under Y"
        0x09 -> "if in application currency and over Y"
        in 0x80..0xFF -> "payment system specific condition 0x${hex(code)}"
        else -> "RFU condition 0x${hex(code)}"
    }

    fun list(value: ByteArray): Decoded {
        if (value.size < 8) return raw("CVM List", value, "expected at least 8 bytes", "B3 C3")
        val x = amount(value, 0)
        val y = amount(value, 4)
        val fields = mutableListOf(
            DecodedField("bytes 1-4", value.copyOfRange(0, 4).toHex(), "Amount X: $x"),
            DecodedField("bytes 5-8", value.copyOfRange(4, 8).toHex(), "Amount Y: $y"),
        )
        val rules = mutableListOf<String>()
        var i = 8
        while (i + 1 < value.size) {
            val code = value[i].toInt() and 0xFF
            val cond = value[i + 1].toInt() and 0xFF
            val next = if (code and 0x40 != 0) "try the next rule if this fails" else "fail cardholder verification if this fails"
            val text = "${method(code)}, ${condition(cond)}; $next"
            fields += DecodedField("rule ${rules.size + 1}", value.copyOfRange(i, i + 2).toHex(" "), text)
            rules += method(code)
            i += 2
        }
        val notes = if (i < value.size) listOf("Odd trailing byte ignored") else emptyList()
        return Decoded("CVM List", rules.joinToString(", then ").ifEmpty { "no rules" }, fields, notes, "B3 C3")
    }

    fun results(value: ByteArray): Decoded {
        if (value.size != 3) return raw("CVM Results", value, "expected 3 bytes", "B3 A")
        val code = value[0].toInt() and 0xFF
        val result = when (value[2].toInt() and 0xFF) {
            0 -> "unknown"
            1 -> "failed"
            2 -> "successful"
            else -> "RFU"
        }
        return Decoded(
            "CVM Results",
            "${method(code)}: $result",
            listOf(
                DecodedField("byte 1", hex(code), "Method: ${method(code)}"),
                DecodedField("byte 2", hex(value[1].toInt() and 0xFF), "Condition: ${condition(value[1].toInt() and 0xFF)}"),
                DecodedField("byte 3", hex(value[2].toInt() and 0xFF), "Result: $result"),
            ),
            reference = "B3 A",
        )
    }

    private fun amount(value: ByteArray, at: Int): Long =
        (0 until 4).fold(0L) { acc, k -> (acc shl 8) or (value[at + k].toLong() and 0xFF) }
}

/** Track 2 Equivalent Data, tag 57. The PAN is masked (first 6 and last 4 digits). */
internal fun track2(value: ByteArray): Decoded {
    val digits = value.toHex().trimEnd('F')
    val sep = digits.indexOf('D')
    if (sep < 0) return raw("Track 2 Equivalent Data", value, "no field separator D", "B3 A")
    val pan = digits.substring(0, sep)
    val rest = digits.substring(sep + 1)
    val expiry = rest.take(4)
    val service = rest.drop(4).take(3)
    val fields = listOf(
        DecodedField("PAN", maskPan(pan), "Primary account number (masked), ${pan.length} digits"),
        DecodedField("expiry", expiry, if (expiry.length == 4) "Expires 20${expiry.take(2)}-${expiry.drop(2)}" else "cut off"),
        DecodedField("service code", service, serviceCode(service)),
        DecodedField("discretionary", "${rest.length - minOf(rest.length, 7)} digits", "Issuer data (not shown)"),
    )
    return Decoded("Track 2 Equivalent Data", "${maskPan(pan)}, expires $expiry", fields, reference = "B3 A")
}

fun maskPan(pan: String): String =
    if (pan.length <= 10) "*".repeat(pan.length) else pan.take(6) + "*".repeat(pan.length - 10) + pan.takeLast(4)

private fun serviceCode(code: String): String {
    if (code.length != 3) return "cut off"
    val first = when (code[0]) {
        '1' -> "international"
        '2' -> "international, use chip"
        '5' -> "national only"
        '6' -> "national only, use chip"
        '7' -> "private"
        else -> "other"
    }
    val second = when (code[1]) {
        '0' -> "normal authorisation"
        '2' -> "online authorisation by issuer"
        '4' -> "online authorisation by issuer, unless bilateral agreement"
        else -> "other"
    }
    return "Service code: $first, $second"
}

/** Issuer Application Data, tag 9F10. The layout is scheme specific (restricted), so only the outline is shown. */
internal fun iad(value: ByteArray): Decoded {
    val fields = mutableListOf<DecodedField>()
    if (value.isNotEmpty()) {
        val first = value[0].toInt() and 0xFF
        if (first == value.size - 1) fields += DecodedField("byte 1", hex(first), "Length of the following issuer data (a common layout)")
    }
    return Decoded(
        "Issuer Application Data",
        "${value.size} bytes, scheme specific",
        fields,
        listOf("The layout depends on the scheme and is described in restricted scheme documents; shown as raw bytes"),
        "B3 A",
    )
}

internal fun raw(title: String, value: ByteArray, problem: String, reference: String?) = Decoded(
    title = title,
    summary = value.toHex(" ").ifEmpty { "empty" },
    notes = listOf("Not decoded: $problem, got ${value.size}"),
    reference = reference,
)

internal fun hex(v: Int): String = v.toString(16).uppercase().padStart(2, '0')
