package com.epi.nfctester.emv

/** One 4 byte AFL entry (B3 10.2). */
data class AflEntry(val sfi: Int, val firstRecord: Int, val lastRecord: Int, val offlineAuthRecords: Int) {
    val records: List<Int> get() = if (lastRecord >= firstRecord) (firstRecord..lastRecord).toList() else emptyList()
}

data class RecordRef(val sfi: Int, val record: Int) {
    val command: ByteArray get() = Commands.readRecord(sfi, record)
}

object Afl {
    fun parse(afl: ByteArray): List<AflEntry> = (0..afl.size - 4 step 4).map { i ->
        AflEntry(afl.u(i) shr 3, afl.u(i + 1), afl.u(i + 2), afl.u(i + 3))
    }

    /** Every (SFI, record) the AFL lists, in order. */
    fun records(afl: ByteArray): List<RecordRef> = parse(afl).flatMap { e -> e.records.map { RecordRef(e.sfi, it) } }
}
