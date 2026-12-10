package com.epi.nfctester.emv

/** One record read from the card. */
class CardRecord(val sfi: Int, val record: Int, val data: ByteArray)

/**
 * What the card has said so far in the current run (04-emv-engine.md section 6). Updated after every
 * command answered with 9000, like Python `CardState.absorb`.
 */
class CardState {
    var aids: List<PpseEntry> = emptyList()
        private set
    var selectedAid: ByteArray? = null
        private set
    var pdol: ByteArray? = null
        private set
    var applicationLabel: String? = null
        private set
    var aip: ByteArray? = null
        private set
    var afl: ByteArray? = null
        private set
    var cdol1: ByteArray? = null
        private set
    var cdol2: ByteArray? = null
        private set
    var cvmList: ByteArray? = null
        private set
    var cryptogramInGpo: Boolean = false
        private set
    var lastGenerateAc: GenerateAcResponse? = null
        private set
    private val _records = mutableListOf<CardRecord>()
    val records: List<CardRecord> get() = _records

    fun absorb(apdu: ByteArray, data: ByteArray, sw: Int) {
        if (sw != 0x9000 || apdu.size < 4) return
        when (apdu.u(1)) {
            0xA4 -> if (apdu.u(2) == 0x04) absorbSelect(apdu, data)
            0xA8 -> absorbGpo(data)
            0xB2 -> absorbRecord(apdu, data)
            0xAE -> lastGenerateAc = GenerateAcResponse.parse(data)
        }
    }

    private fun absorbSelect(apdu: ByteArray, data: ByteArray) {
        val parsed = TlvParser.parse(data)
        val name = parsed.findFirst(Tags.DF_NAME)?.value
        if (name != null && name.contentEquals(Commands.PPSE_NAME)) {
            aids = AidSelection.parsePpse(data)
        } else {
            selectedAid = name ?: apdu.selectedName()
            pdol = parsed.findFirst(Tags.PDOL)?.value
            applicationLabel = parsed.findFirst(Tags.APPLICATION_LABEL)?.value?.decodeToString()
        }
    }

    private fun absorbGpo(data: ByteArray) {
        if (data.isEmpty()) return
        val parsed = TlvParser.parse(data)
        if (data.u(0) == 0x80) {
            val body = parsed.findFirst(Tags.RESPONSE_FORMAT_1)?.value ?: ByteArray(0)
            aip = if (body.size >= 2) body.copyOfRange(0, 2) else null
            afl = if (body.size >= 2) body.copyOfRange(2, body.size) else ByteArray(0)
        } else {
            aip = parsed.findFirst(Tags.AIP)?.value
            afl = parsed.findFirst(Tags.AFL)?.value
            cryptogramInGpo = parsed.findFirst(Tags.APPLICATION_CRYPTOGRAM) != null
            if (cryptogramInGpo) lastGenerateAc = GenerateAcResponse.parse(data)
        }
    }

    private fun absorbRecord(apdu: ByteArray, data: ByteArray) {
        _records += CardRecord(apdu.u(3) shr 3, apdu.u(2), data)
        val parsed = TlvParser.parse(data)
        parsed.findFirst(Tags.CDOL1)?.let { cdol1 = it.value }
        parsed.findFirst(Tags.CDOL2)?.let { cdol2 = it.value }
        parsed.findFirst(Tags.CVM_LIST)?.let { cvmList = it.value }
    }

    private fun ByteArray.selectedName(): ByteArray? {
        if (size < 5) return null
        val lc = u(4)
        return if (size >= 5 + lc) copyOfRange(5, 5 + lc) else null
    }
}
