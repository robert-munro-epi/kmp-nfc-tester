package com.epi.nfctester.emv

/** The DF4B flags that matter for the CDCVM tests (byte 2 of the proprietary wallet status). */
enum class WalletFlag(val id: String, val mask: Int, val description: String) {
    CDCVM_REQUIRED("cdcvm_required", 0x01, "CDCVM required (missing, older than 60 s or already used)"),
    CONTEXT_CONFLICTING("context_conflicting", 0x08, "context conflicting (2nd tap differs from the 1st)"),
    ;

    companion object {
        fun fromId(id: String): WalletFlag? = entries.firstOrNull { it.id == id }

        fun of(walletStatus: ByteArray?): List<WalletFlag> =
            if (walletStatus == null || walletStatus.size < 2) emptyList()
            else entries.filter { walletStatus.u(1) and it.mask != 0 }

        fun describe(walletStatus: ByteArray?): String =
            of(walletStatus).joinToString(", ") { it.description }.ifEmpty { "no CDCVM flag set" }
    }
}

/** What a GENERATE AC (or a GPO with cryptogram) answer contains (B3 6.5.5.4). */
class GenerateAcResponse(
    val cid: Int?,
    val atc: ByteArray?,
    val cryptogram: ByteArray?,
    val iad: ByteArray?,
    val walletStatus: ByteArray?,
) {
    val cryptogramType: CryptogramType? get() = cid?.let { CryptogramType.fromCid(it) }
    val walletFlags: List<WalletFlag> get() = WalletFlag.of(walletStatus)

    companion object {
        fun parse(response: ByteArray): GenerateAcResponse? {
            if (response.isEmpty()) return null
            val parsed = TlvParser.parse(response)
            val walletStatus = parsed.findFirst(Tags.WALLET_STATUS)?.value
            if (response.u(0) == 0x80) {
                val body = parsed.findFirst(Tags.RESPONSE_FORMAT_1)?.value ?: response.copyOfRange(2.coerceAtMost(response.size), response.size)
                return GenerateAcResponse(
                    cid = if (body.isNotEmpty()) body.u(0) else null,
                    atc = body.slice(1, 3),
                    cryptogram = body.slice(3, 11),
                    iad = if (body.size > 11) body.copyOfRange(11, body.size) else null,
                    walletStatus = walletStatus,
                )
            }
            return GenerateAcResponse(
                cid = parsed.findFirst(Tags.CID)?.value?.firstOrNull()?.let { it.toInt() and 0xFF },
                atc = parsed.findFirst(Tags.ATC)?.value,
                cryptogram = parsed.findFirst(Tags.APPLICATION_CRYPTOGRAM)?.value,
                iad = parsed.findFirst(Tags.IAD)?.value,
                walletStatus = walletStatus,
            )
        }

        private fun ByteArray.slice(from: Int, to: Int): ByteArray? = if (size >= to) copyOfRange(from, to) else null
    }
}
