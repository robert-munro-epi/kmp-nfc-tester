package com.epi.nfctester.emv.dictionary

import com.epi.nfctester.emv.Tlv
import com.epi.nfctester.emv.hex2
import com.epi.nfctester.emv.tagBytes
import com.epi.nfctester.emv.tagHex
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class TagInfo(
    val name: String,
    val short: String? = null,
    val source: String,
    val format: String,
    val length: String? = null,
    val templates: List<String> = emptyList(),
    val decoder: String? = null,
    val description: String,
    val ref: String? = null,
)

@Serializable
data class StatusWordInfo(val meaning: String, val category: String)

@Serializable
internal data class StatusWordFile(
    val exact: Map<String, StatusWordInfo>,
    val patterns: Map<String, StatusWordInfo>,
    val context: Map<String, String>,
)

@Serializable
data class CommandInfo(val cla: String, val ins: String, val p1: String? = null, val name: String, val ref: String? = null)

/** Status word lookup result. [context] is the note for this command and SW, if any. */
data class StatusWordMeaning(val sw: Int, val meaning: String, val category: String, val context: String?)

private val json = Json { ignoreUnknownKeys = false }

private fun file(name: String): String =
    EmbeddedDictionaryFiles.files[name] ?: error("Dictionary $name is not embedded")

/** EMV tag dictionary (`emv-tags.json`, 04-emv-engine.md section 8.1). */
object TagDictionary {
    val all: Map<String, TagInfo> by lazy { json.decodeFromString<Map<String, TagInfo>>(file("emv-tags.json")) }

    operator fun get(tag: Long): TagInfo? = all[tagHex(tag)]

    /** Name, or "Unknown tag" with its class from the tag bits. */
    fun nameOf(tag: Long): String = get(tag)?.name ?: "Unknown tag (${tagClass(tag)}${if (Tlv.isConstructed(tag)) ", constructed" else ""})"

    fun tagClass(tag: Long): String = when ((tagBytes(tag)[0].toInt() and 0xC0) shr 6) {
        0 -> "universal"
        1 -> "application"
        2 -> "context specific"
        else -> "private"
    }
}

/** Status word dictionary (`status-words.json`, section 8.2). */
object StatusWords {
    private val data: StatusWordFile by lazy { json.decodeFromString<StatusWordFile>(file("status-words.json")) }

    fun lookup(sw: Int, ins: Int? = null): StatusWordMeaning {
        val hex = hex2(sw shr 8) + hex2(sw)
        val info = data.exact[hex] ?: data.patterns.entries.firstOrNull { (pattern, _) -> matches(pattern, hex) }?.value
        val context = ins?.let { data.context["${hex2(it)}:$hex"] }
        return StatusWordMeaning(
            sw = sw,
            meaning = info?.meaning ?: "Unknown status word",
            category = info?.category ?: "unknown",
            context = context,
        )
    }

    private fun matches(pattern: String, hex: String) =
        pattern.length == 4 && pattern.indices.all { pattern[it] == 'X' || pattern[it] == hex[it] }
}

/** Command names by CLA and INS (`commands.json`, section 8.3). */
object CommandNames {
    val all: List<CommandInfo> by lazy { json.decodeFromString<List<CommandInfo>>(file("commands.json")) }

    fun nameOf(apdu: ByteArray): String {
        if (apdu.size < 2) return "Too short"
        val cla = hex2(apdu[0].toInt())
        val ins = hex2(apdu[1].toInt())
        val p1 = if (apdu.size > 2) hex2(apdu[2].toInt()) else null
        val candidates = all.filter { (it.cla == cla || it.cla == "*") && it.ins == ins }
        val match = candidates.firstOrNull { it.p1 != null && it.p1 == p1 }
            ?: candidates.firstOrNull { it.p1 == null && it.cla != "*" }
            ?: candidates.firstOrNull { it.p1 == null }
        return match?.name ?: "Unknown command (CLA $cla INS $ins)"
    }
}
