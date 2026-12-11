package com.epi.nfctester.ui

import com.epi.nfctester.emv.CardState
import com.epi.nfctester.emv.Dol
import com.epi.nfctester.emv.Tlv
import com.epi.nfctester.emv.TlvParser
import com.epi.nfctester.emv.decode.Decoded
import com.epi.nfctester.emv.decode.Decoders
import com.epi.nfctester.emv.decode.ValueFormat
import com.epi.nfctester.emv.dictionary.CommandNames
import com.epi.nfctester.emv.dictionary.StatusWordMeaning
import com.epi.nfctester.emv.dictionary.StatusWords
import com.epi.nfctester.emv.dictionary.TagDictionary
import com.epi.nfctester.emv.hexToBytes
import com.epi.nfctester.emv.toHex
import com.epi.nfctester.trace.TraceEntry
import com.epi.nfctester.trace.TraceEvent

/** One TLV object for the tree view; [start] and [end] are byte offsets in the response for the hex view. */
class TreeNode(
    val tag: String,
    val name: String,
    val length: Int,
    val text: String?,
    val decoded: Decoded?,
    val start: Int,
    val end: Int,
    val children: List<TreeNode>,
)

/** One DOL entry of a GPO or GENERATE AC command: what the card asked for and what we sent. */
class DolRow(val tag: String, val name: String, val length: Int, val value: String, val text: String?, val decoded: Decoded?, val source: String?)

class DolTable(val title: String, val dol: String, val rows: List<DolRow>)

/** Everything the inspector shows for one APDU (06-ui-ux.md section 2.5), built from the trace alone. */
class Inspection(
    val event: TraceEvent.Apdu,
    val command: ByteArray,
    val response: ByteArray,
    val commandName: String,
    val sw: StatusWordMeaning,
    val tree: List<TreeNode>,
    val parseIssues: List<String>,
    val dol: DolTable?,
    val decoded: List<Pair<String, Decoded>>,
    val cardAfter: CardState,
) {
    companion object {
        /** [entries] is the whole trace; the card state is replayed from the APDUs before [seq]. */
        fun of(entries: List<TraceEntry>, seq: Int): Inspection? {
            val target = entries.firstOrNull { it.seq == seq }?.event as? TraceEvent.Apdu ?: return null
            val state = CardState()
            for (e in entries) {
                if (e.seq >= seq) break
                val apdu = e.event as? TraceEvent.Apdu ?: continue
                val c = apdu.command.bytesOrNull() ?: continue
                state.absorb(c, apdu.response.bytesOrNull() ?: continue, apdu.sw)
            }
            val command = target.command.bytesOrNull() ?: ByteArray(0)
            val response = target.response.bytesOrNull() ?: ByteArray(0)
            val dol = dolTable(command, state, target.dolSources)
            val parsed = TlvParser.parse(response)
            val tree = parsed.items.map { node(it) }
            val after = CardState().also { s ->
                for (e in entries) {
                    if (e.seq > seq) break
                    val apdu = e.event as? TraceEvent.Apdu ?: continue
                    s.absorb(apdu.command.bytesOrNull() ?: continue, apdu.response.bytesOrNull() ?: continue, apdu.sw)
                }
            }
            return Inspection(
                event = target,
                command = command,
                response = response,
                commandName = CommandNames.nameOf(command),
                sw = StatusWords.lookup(target.sw, command.getOrNull(1)?.toInt()?.and(0xFF)),
                tree = tree,
                parseIssues = parsed.issues.map { "Byte ${it.offset}: ${it.reason}" },
                dol = dol,
                decoded = flatten(tree).mapNotNull { n -> n.decoded?.let { n.tag to it } } +
                    (dol?.rows.orEmpty().mapNotNull { r -> r.decoded?.let { "${r.tag} (sent)" to it } }),
                cardAfter = after,
            )
        }

        private fun node(tlv: Tlv): TreeNode {
            val info = TagDictionary[tlv.tag]
            val primitive = tlv.children == null
            return TreeNode(
                tag = tlv.tagHex,
                name = TagDictionary.nameOf(tlv.tag),
                length = tlv.value.size,
                text = if (primitive) ValueFormat.text(tlv.tag, tlv.value) else null,
                decoded = info?.decoder?.let { Decoders.decode(it, tlv.value) },
                start = tlv.offset,
                end = tlv.offset + tlv.totalLength,
                children = tlv.children.orEmpty().map { node(it) },
            )
        }

        private fun dolTable(command: ByteArray, state: CardState, sources: Map<String, String>?): DolTable? {
            if (command.size < 5) return null
            val lc = command[4].toInt() and 0xFF
            val data = command.copyOfRange(5, minOf(5 + lc, command.size))
            val (title, dol, sent) = when (command[1].toInt() and 0xFF) {
                0xA8 -> Triple("PDOL", state.pdol, if (data.size >= 2 && data[0] == 0x83.toByte()) data.copyOfRange(2, data.size) else data)
                0xAE -> Triple("CDOL1", state.cdol1, data)
                else -> return null
            }
            if (dol == null) return DolTable(title, "", emptyList())
            val rows = Dol.split(dol, sent).map { (entry, value) ->
                DolRow(
                    tag = entry.tagHex,
                    name = TagDictionary.nameOf(entry.tag),
                    length = entry.length,
                    value = value.toHex(),
                    text = ValueFormat.text(entry.tag, value),
                    decoded = TagDictionary[entry.tag]?.decoder?.let { Decoders.decode(it, value) },
                    source = sources?.get(entry.tagHex),
                )
            }
            return DolTable(title, dol.toHex(), rows)
        }

        fun flatten(nodes: List<TreeNode>): List<TreeNode> = nodes.flatMap { listOf(it) + flatten(it.children) }

        private fun String.bytesOrNull(): ByteArray? = runCatching { hexToBytes() }.getOrNull()
    }
}

