package com.epi.nfctester.emv.decode

/** One field of a decoded value: a bit or bit range with its meaning (04-emv-engine.md section 7). */
data class DecodedField(
    val position: String,
    val raw: String,
    val meaning: String,
    val set: Boolean? = null,
)

/** Result of a decoder. Decoders never throw; data they cannot read shows as raw hex with a note. */
data class Decoded(
    val title: String,
    val summary: String,
    val fields: List<DecodedField> = emptyList(),
    val notes: List<String> = emptyList(),
    val reference: String? = null,
)
