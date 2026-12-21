package com.epi.nfctester.emv

enum class CryptogramType(val bits: Int) {
    AAC(0x00),
    TC(0x40),
    ARQC(0x80),
    ;

    companion object {
        /** From the CID's top two bits (B3 6.5.5.4). Null for the reserved value 11. */
        fun fromCid(cid: Int): CryptogramType? = entries.firstOrNull { it.bits == cid and 0xC0 }
    }
}

/** Command APDU builders (04-emv-engine.md section 4). */
object Commands {
    val PPSE_NAME: ByteArray = "2PAY.SYS.DDF01".encodeToByteArray()

    /** SELECT by name (B1 11.3). */
    fun select(name: ByteArray): ByteArray = withData(byteArrayOf(0x00, 0xA4.toByte(), 0x04, 0x00), name)

    fun selectPpse(): ByteArray = select(PPSE_NAME)

    /** GET PROCESSING OPTIONS with the PDOL data wrapped in tag 83 (B3 6.5.8). */
    fun gpo(pdolData: ByteArray): ByteArray =
        withData(byteArrayOf(0x80.toByte(), 0xA8.toByte(), 0x00, 0x00), byteArrayOf(0x83.toByte(), pdolData.size.toByte()) + pdolData)

    /** READ RECORD (B3 6.5.11). */
    fun readRecord(sfi: Int, record: Int): ByteArray =
        byteArrayOf(0x00, 0xB2.toByte(), record.toByte(), ((sfi shl 3) or 0x04).toByte(), 0x00)

    /** GENERATE AC (B3 6.5.5). ARQC by default, as the Python tool. [cda] sets P1 bit 5 (CDA signature requested). */
    fun generateAc(cdolData: ByteArray, type: CryptogramType = CryptogramType.ARQC, cda: Boolean = false): ByteArray =
        withData(byteArrayOf(0x80.toByte(), 0xAE.toByte(), (type.bits or if (cda) 0x10 else 0).toByte(), 0x00), cdolData)

    /** GET DATA for a 2 byte tag (B3 6.5.7). */
    fun getData(tag: Int): ByteArray =
        byteArrayOf(0x80.toByte(), 0xCA.toByte(), (tag shr 8).toByte(), tag.toByte(), 0x00)

    /** GET RESPONSE (B1 9.3.1.3). */
    fun getResponse(length: Int): ByteArray = byteArrayOf(0x00, 0xC0.toByte(), 0x00, 0x00, length.toByte())

    fun withData(header: ByteArray, data: ByteArray): ByteArray =
        header + byteArrayOf(data.size.toByte()) + data + byteArrayOf(0x00)
}

/** Hand edits of a built GPO or GENERATE AC command (06-ui-ux.md section 2.6). Lc is recalculated. */
object DolEdit {
    /** The DOL data inside the command: for GPO without the tag 83 wrapper. Empty if the command has none. */
    fun data(apdu: ByteArray): ByteArray {
        if (apdu.size < 5) return ByteArray(0)
        val lc = apdu.u(4)
        val body = apdu.copyOfRange(5, minOf(5 + lc, apdu.size))
        return if (apdu.u(1) == 0xA8 && body.size >= 2 && body.u(0) == 0x83) body.copyOfRange(2, body.size) else body
    }

    /** The same command with new DOL data. */
    fun rebuild(apdu: ByteArray, dolData: ByteArray): ByteArray {
        val header = apdu.copyOfRange(0, 4)
        return if (apdu.u(1) == 0xA8) Commands.gpo(dolData).let { header + it.copyOfRange(4, it.size) } else Commands.withData(header, dolData)
    }

    /** Replaces one entry's value; the value is fitted to the DOL length like a built value. */
    fun replace(dol: ByteArray, dolData: ByteArray, tag: Long, value: ByteArray): ByteArray =
        Dol.split(dol, dolData).fold(ByteArray(0)) { acc, (entry, old) ->
            acc + if (entry.tag == tag) Dol.fit(entry.tag, value, entry.length) else old.copyOf(entry.length)
        }
}
