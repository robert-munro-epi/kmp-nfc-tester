package com.epi.nfctester.emv

/** One directory entry (tag 61) of a PPSE reply (BB 3.3). [priority] is 99 when the card gave none. */
class PpseEntry(
    val aid: ByteArray,
    val label: String?,
    val priority: Int,
    val kernelIdentifier: ByteArray?,
) {
    val aidHex: String get() = aid.toHex()
}

object AidSelection {
    val CB_AID_PREFIX: ByteArray = "A000000042".hexToBytes()

    fun parsePpse(response: ByteArray): List<PpseEntry> =
        TlvParser.parse(response).findAll(Tags.DIRECTORY_ENTRY).mapNotNull { entry ->
            val aid = entry.findAll(Tags.AID).firstOrNull()?.value ?: return@mapNotNull null
            if (aid.isEmpty()) return@mapNotNull null
            PpseEntry(
                aid = aid,
                label = entry.findAll(Tags.APPLICATION_LABEL).firstOrNull()?.value?.decodeToString(),
                priority = entry.findAll(Tags.PRIORITY_INDICATOR).firstOrNull()?.value?.firstOrNull()
                    ?.let { it.toInt() and 0x0F } ?: 99,
                kernelIdentifier = entry.findAll(Tags.KERNEL_IDENTIFIER).firstOrNull()?.value,
            )
        }

    /** CB first, then the best priority, then the first listed (as Python `choose_aid`). */
    fun choose(entries: List<PpseEntry>): PpseEntry? =
        entries.firstOrNull { it.aid.startsWith(CB_AID_PREFIX) } ?: entries.minByOrNull { it.priority }

    private fun ByteArray.startsWith(prefix: ByteArray): Boolean =
        size >= prefix.size && prefix.indices.all { this[it] == prefix[it] }
}
