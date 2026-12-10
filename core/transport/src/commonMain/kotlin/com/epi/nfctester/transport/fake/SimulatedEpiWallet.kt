package com.epi.nfctester.transport.fake

import com.epi.nfctester.emv.Commands
import com.epi.nfctester.emv.Dol
import com.epi.nfctester.emv.Tlv
import com.epi.nfctester.emv.hexToBytes

/**
 * A simulated Epi wallet built from the APDUs in the Python reports (03-transport.md section 5).
 * Certificate records 3 and 4 are filler of the recorded size. Rules follow the hardware facts:
 * the session is dead after the first 6985, a second GENERATE AC in one tap replays the first answer.
 */
class SimulatedEpiWallet(var profile: Profile = Profile.HAPPY) : FakeCard {
    enum class Profile {
        /** Accepts a valid flow and returns an ARQC. */
        HAPPY,

        /** Refuses every command with 6A81. */
        REFUSE_ALL,

        /** GENERATE AC answers AAC with DF4B "CDCVM required". */
        CDCVM_REQUIRED,
    }

    private var aidSelected = false
    private var gpoDone = false
    private var dead = false
    private var lastGenerateAc: ByteArray? = null
    private var atc = 0

    override fun newSession() {
        aidSelected = false
        gpoDone = false
        dead = false
        lastGenerateAc = null
    }

    override fun respond(apdu: ByteArray): ByteArray {
        if (profile == Profile.REFUSE_ALL) return sw("6A81")
        if (dead) return sw("6985")
        if (apdu.size < 4) return sw("6700")
        val cla = apdu[0].toInt() and 0xFF
        val ins = apdu[1].toInt() and 0xFF
        if (cla != 0x00 && cla != 0x80) return sw("6E00")
        return when (ins) {
            0xA4 -> select(apdu)
            0xA8 -> gpo(apdu)
            0xB2 -> readRecord(apdu)
            0xAE -> generateAc(apdu)
            else -> sw("6D00")
        }
    }

    private fun select(apdu: ByteArray): ByteArray {
        if (apdu[2].toInt() != 0x04 || apdu[3].toInt() != 0x00) return sw("6A86")
        val name = data(apdu) ?: return sw("6700")
        return when {
            name.contentEquals(Commands.PPSE_NAME) -> PPSE_FCI.hexToBytes() + OK
            name.contentEquals(CB_AID) -> {
                aidSelected = true
                gpoDone = false
                SELECT_AID_FCI.hexToBytes() + OK
            }
            else -> sw("6A82")
        }
    }

    private fun gpo(apdu: ByteArray): ByteArray {
        if (!aidSelected || gpoDone) return die()
        val data = data(apdu) ?: return sw("6700")
        if (data.size < 2 || data[0] != 0x83.toByte() || data[1].toInt() != PDOL_LENGTH || data.size != PDOL_LENGTH + 2) {
            return sw("6700")
        }
        gpoDone = true
        return GPO_RESPONSE.hexToBytes() + OK
    }

    private fun readRecord(apdu: ByteArray): ByteArray {
        if (!gpoDone) return die()
        val record = apdu[2].toInt() and 0xFF
        val sfi = (apdu[3].toInt() and 0xFF) shr 3
        return RECORDS[sfi to record]?.let { it + OK } ?: sw("6A83")
    }

    private fun generateAc(apdu: ByteArray): ByteArray {
        lastGenerateAc?.let { return it }
        if (!gpoDone) return die()
        val data = data(apdu) ?: return sw("6700")
        if (data.size != CDOL1_LENGTH) return sw("6700")
        atc++
        val aac = profile == Profile.CDCVM_REQUIRED
        val response = Tlv.encodeConstructed(
            0x77,
            Tlv.encode(0x9F27, byteArrayOf(if (aac) 0x00 else 0x80.toByte())),
            Tlv.encode(0x9F36, byteArrayOf((atc shr 8).toByte(), atc.toByte())),
            Tlv.encode(0x9F26, "A1B2C3D4E5F60718".hexToBytes()),
            Tlv.encode(0x9F10, "06010A03A00000".hexToBytes()),
            Tlv.encode(0xDF4B, if (aac) "000100".hexToBytes() else "000000".hexToBytes()),
        ) + OK
        lastGenerateAc = response
        return response
    }

    private fun die(): ByteArray {
        dead = true
        return sw("6985")
    }

    private fun data(apdu: ByteArray): ByteArray? {
        if (apdu.size < 5) return null
        val lc = apdu[4].toInt() and 0xFF
        return if (apdu.size >= 5 + lc) apdu.copyOfRange(5, 5 + lc) else null
    }

    private fun sw(hex: String) = hex.hexToBytes()

    companion object {
        private val OK = "9000".hexToBytes()
        val CB_AID: ByteArray = "A0000000426010".hexToBytes()
        const val PPSE_FCI =
            "6F51840E325041592E5359532E4444463031A53FBF0C3C611F4F07A0000000426010500243428701019F2A01029F0A0800010501" +
                "0000000061194F07A0000000031010870102500B5669736120437265646974"
        const val SELECT_AID_FCI =
            "6F548407A0000000426010A549500243428701019F38149F02065F2A029F1A029F35019C019F4E149F15025F2D066672656E" +
                "65739F1101019F12024342BF0C16DF200400000011DF6101049F0A080001050100000000"
        const val GPO_RESPONSE = "771182020B8094081001010118020400C50100"
        private const val RECORD_1 =
            "70819957135607149756981792D29122210000000000000F9F6E0B02500000303110140000005F24032912315F2503261209" +
                "5A0856071497569817925F3401009F0702FF008C219F02069F03069F1A0295055F2A029A039C019F37049F35019F3403" +
                "9F21039F4E149F0D0504606000009F0E05B0100000009F0F0504606000005F280202508E0C000000000000000042011F03" +
                "9F4A01829F08020042"
        private const val RECORD_2 =
            "70328F01899F32030100019F470103922388B9402CF98566E344CC48B2802DFFFF3620B48579A57DE9BE0126AC7C596BD93C45AB"
        private val PDOL_LENGTH = Dol.length("9F02065F2A029F1A029F35019C019F4E149F1502".hexToBytes())
        private val CDOL1_LENGTH =
            Dol.length("9F02069F03069F1A0295055F2A029A039C019F37049F35019F34039F21039F4E14".hexToBytes())
        private val RECORDS: Map<Pair<Int, Int>, ByteArray> = mapOf(
            (2 to 1) to RECORD_1.hexToBytes(),
            (3 to 2) to RECORD_2.hexToBytes(),
            (3 to 3) to Tlv.encodeConstructed(0x70, Tlv.encode(0x90, ByteArray(248) { 0x5A })),
            (3 to 4) to Tlv.encodeConstructed(0x70, Tlv.encode(0x9F46, ByteArray(247) { 0x5A })),
        )
    }
}
