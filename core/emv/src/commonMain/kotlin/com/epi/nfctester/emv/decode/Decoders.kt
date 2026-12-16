package com.epi.nfctester.emv.decode

import com.epi.nfctester.emv.Afl
import com.epi.nfctester.emv.CryptogramType
import com.epi.nfctester.emv.WalletFlag
import com.epi.nfctester.emv.toHex

/**
 * Response decoders by id. The ids are used by the tag dictionary (`decoder` key). Texts are in our own
 * words with a reference to the EMV book section.
 */
object Decoders {
    private val byId: Map<String, (ByteArray) -> Decoded> = mapOf(
        "aip" to ::aip,
        "afl" to ::afl,
        "cid" to ::cid,
        "df4b" to ::walletStatus,
        "tvr" to Tables.tvr::decode,
        "tsi" to Tables.tsi::decode,
        "auc" to Tables.auc::decode,
        "ttq" to Tables.ttq::decode,
        "ctq" to Tables.ctq::decode,
        "cvm_list" to Cvm::list,
        "cvm_results" to Cvm::results,
        "track2" to ::track2,
        "iad" to ::iad,
        "terminal_capabilities" to Tables.terminalCapabilities::decode,
        "transaction_type" to ::transactionType,
        "terminal_type" to ::terminalType,
        "epi_c5" to ::epiC5,
    )

    val ids: Set<String> get() = byId.keys

    fun decode(id: String, value: ByteArray): Decoded? = byId[id]?.invoke(value)

    /** Application Interchange Profile, tag 82 (B3 Annex C1). */
    fun aip(value: ByteArray): Decoded {
        if (value.size != 2) return raw("Application Interchange Profile", value, "expected 2 bytes", "B3 C1")
        val b1 = value[0].toInt() and 0xFF
        val b2 = value[1].toInt() and 0xFF
        val fields = listOf(
            bit(b1, 1, 8, "RFU"),
            bit(b1, 1, 7, "SDA supported"),
            bit(b1, 1, 6, "DDA supported"),
            bit(b1, 1, 5, "Cardholder verification supported"),
            bit(b1, 1, 4, "Terminal risk management to be performed"),
            bit(b1, 1, 3, "Issuer authentication supported"),
            bit(b1, 1, 2, "RFU in Book 3; some contactless kernels use it (kernel specific)"),
            bit(b1, 1, 1, "CDA supported"),
            bit(b2, 2, 8, "Contactless kernels: EMV mode supported (RFU in Book 3)"),
        ) + (7 downTo 1).map { bit(b2, 2, it, "RFU or kernel specific") }
        val set = fields.filter { it.set == true && !it.meaning.startsWith("RFU or") }.map { it.meaning.substringBefore(';').substringBefore(" (") }
        return Decoded(
            title = "Application Interchange Profile",
            summary = set.joinToString(", ").ifEmpty { "nothing set" },
            fields = fields,
            reference = "B3 C1",
        )
    }

    /** Application File Locator, tag 94 (B3 10.2). */
    fun afl(value: ByteArray): Decoded {
        val notes = if (value.size % 4 != 0) listOf("Length ${value.size} is not a multiple of 4; trailing bytes ignored") else emptyList()
        val entries = Afl.parse(value)
        val fields = entries.mapIndexed { i, e ->
            DecodedField(
                position = "entry ${i + 1}",
                raw = value.copyOfRange(i * 4, i * 4 + 4).toHex(" "),
                meaning = "File SFI ${e.sfi}: " +
                    (if (e.firstRecord == e.lastRecord) "record ${e.firstRecord}" else "records ${e.firstRecord} to ${e.lastRecord}") +
                    when (e.offlineAuthRecords) {
                        0 -> ", none signed for offline authentication"
                        else -> ", the first ${e.offlineAuthRecords} signed for offline authentication"
                    },
            )
        }
        val commands = Afl.records(value).map { "READ RECORD SFI ${it.sfi} rec ${it.record}: ${it.command.toHex(" ")}" }
        return Decoded(
            title = "Application File Locator",
            summary = "${entries.size} entries, ${commands.size} records",
            fields = fields,
            notes = notes + "The card asks the terminal to read these records next (one READ RECORD each):" + commands,
            reference = "B3 10.2",
        )
    }

    /** Cryptogram Information Data, tag 9F27 (B3 6.5.5.4). */
    fun cid(value: ByteArray): Decoded {
        if (value.size != 1) return raw("Cryptogram Information Data", value, "expected 1 byte", "B3 6.5.5.4")
        val v = value[0].toInt() and 0xFF
        val type = CryptogramType.fromCid(v)
        val typeText = when (type) {
            CryptogramType.AAC -> "AAC (transaction declined)"
            CryptogramType.TC -> "TC (approved offline)"
            CryptogramType.ARQC -> "ARQC (online authorisation requested)"
            null -> "reserved value 11"
        }
        val reason = when (v and 0x07) {
            0 -> "no information given"
            1 -> "service not allowed"
            2 -> "PIN try limit exceeded"
            3 -> "issuer authentication failed"
            else -> "RFU"
        }
        val fields = listOf(
            DecodedField("bits 8-7", ((v shr 6) and 0x03).toString(2).padStart(2, '0'), "Cryptogram type: $typeText"),
            DecodedField("bits 6-5", ((v shr 4) and 0x03).toString(2).padStart(2, '0'), "Payment system specific"),
            DecodedField("bit 4", ((v shr 3) and 1).toString(), "Advice required", set = v and 0x08 != 0),
            DecodedField("bits 3-1", (v and 0x07).toString(2).padStart(3, '0'), "Reason: $reason"),
        )
        return Decoded(
            title = "Cryptogram Information Data",
            summary = type?.name ?: "reserved",
            fields = fields,
            reference = "B3 6.5.5.4",
        )
    }

    /** Wallet status DF4B (CPACE CHVS). Proprietary: meaning from the Wero spec and the Epi code. */
    fun walletStatus(value: ByteArray): Decoded {
        val notes = listOf("Proprietary (Wero/CPACE). Not yet seen on a phone.")
        if (value.size < 2) return raw("Wallet status (CHVS)", value, "expected 3 bytes", null).copy(notes = notes)
        val b2 = value[1].toInt() and 0xFF
        val fields = WalletFlag.entries.map { flag ->
            DecodedField(
                position = "byte 2 bit ${flag.mask.countTrailingZeroBits() + 1}",
                raw = if (b2 and flag.mask != 0) "1" else "0",
                meaning = flag.description,
                set = b2 and flag.mask != 0,
            )
        } + value.mapIndexed { i, b -> DecodedField("byte ${i + 1}", byteArrayOf(b).toHex(), "raw") }
        return Decoded(
            title = "Wallet status (CHVS)",
            summary = WalletFlag.describe(value),
            fields = fields,
            notes = notes + if (value.size != 3) listOf("Expected 3 bytes, got ${value.size}") else emptyList(),
        )
    }

    /** Transaction Type, tag 9C (first two digits of the ISO 8583 processing code). */
    fun transactionType(value: ByteArray): Decoded {
        val code = value.toHex()
        val meaning = when (code) {
            "00" -> "Purchase (goods and services)"
            "01" -> "Cash withdrawal"
            "09" -> "Purchase with cashback"
            "20" -> "Refund"
            "30" -> "Balance inquiry"
            else -> "Other (ISO 8583 processing code $code)"
        }
        return Decoded("Transaction Type", "$code $meaning", listOf(DecodedField("value", code, meaning)), reference = "B3 Annex A")
    }

    /** Terminal Type, tag 9F35 (B4 Annex A1). Two digits: who operates it, then attendance and online ability. */
    fun terminalType(value: ByteArray): Decoded {
        val code = value.toHex()
        if (code.length != 2) return raw("Terminal Type", value, "expected 1 byte", "B4 A1")
        val operator = when (code[0]) {
            '1' -> "Financial institution"
            '2' -> "Merchant"
            '3' -> "Cardholder"
            else -> "Unknown operator"
        }
        val kind = when (code[1]) {
            '1' -> "attended, online only"
            '2' -> "attended, offline with online capability"
            '3' -> "attended, offline only"
            '4' -> "unattended, online only"
            '5' -> "unattended, offline with online capability"
            '6' -> "unattended, offline only"
            else -> "unknown"
        }
        return Decoded(
            "Terminal Type",
            "$operator terminal, $kind",
            listOf(DecodedField("digit 1", code[0].toString(), "Operated by: $operator"), DecodedField("digit 2", code[1].toString(), kind.replaceFirstChar { it.uppercase() })),
            reference = "B4 A1",
        )
    }

    /** Epi wallet tag C5 in the GPO answer. Proprietary: only what we have seen on phones. */
    fun epiC5(value: ByteArray): Decoded {
        val code = value.toHex()
        val meaning = when (code) {
            "85" -> "Wallet ready: seen when the wallet is unlocked and pays"
            "00" -> "Wallet locked: seen when the wallet needs unlocking (wallet action required)"
            else -> "Not seen before"
        }
        return Decoded(
            "Proprietary data C5",
            "$code: ${meaning.substringBefore(':')}",
            listOf(DecodedField("value", code, meaning)),
            notes = listOf("Observed on the Epi wallet, not from a specification."),
        )
    }

    private fun bit(byte: Int, byteNumber: Int, bit: Int, meaning: String): DecodedField {
        val set = byte and (1 shl (bit - 1)) != 0
        return DecodedField("byte $byteNumber bit $bit", if (set) "1" else "0", meaning, set)
    }
}
