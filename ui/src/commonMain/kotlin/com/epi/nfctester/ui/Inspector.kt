package com.epi.nfctester.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.epi.nfctester.emv.CardState
import com.epi.nfctester.emv.decode.Decoded
import com.epi.nfctester.emv.decode.Decoders
import com.epi.nfctester.emv.dictionary.TagDictionary
import com.epi.nfctester.emv.toHex
import com.epi.nfctester.trace.SessionJson
import com.epi.nfctester.trace.TraceEntry

private enum class InspectorTab(val label: String) { EXPLAIN("Explain"), TREE("Tree"), HEX("Hex"), CARD("Card"), RAW("Raw") }

/** Inspector for one APDU of a trace (06-ui-ux.md section 2.5). */
@Composable
internal fun Inspector(entries: List<TraceEntry>, seq: Int, modifier: Modifier = Modifier, onClose: (() -> Unit)? = null) {
    val inspection = remember(entries.size, seq) { Inspection.of(entries, seq) }
    var tab by rememberSaveable { mutableStateOf(InspectorTab.EXPLAIN) }
    var selected by remember(seq) { mutableStateOf<TreeNode?>(null) }
    @Suppress("DEPRECATION") val clipboard = LocalClipboardManager.current

    Column(modifier.fillMaxSize()) {
        if (inspection == null) {
            Text("Pick an APDU row to inspect it.", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(16.dp))
            return@Column
        }
        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row {
                Text(inspection.event.label, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                onClose?.let { TextButton(onClick = it) { Text("Close") } }
            }
            Text("${inspection.commandName}  ·  SW ${swHex(inspection.event.sw)} ${inspection.sw.meaning}", color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                InspectorTab.entries.forEach { t -> FilterChip(selected = tab == t, onClick = { tab = t }, label = { Text(t.label) }) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = { clipboard.setText(AnnotatedString(inspection.event.command)) }) { Text("Copy command") }
                TextButton(onClick = { clipboard.setText(AnnotatedString(inspection.event.response + swHex(inspection.event.sw))) }) { Text("Copy response") }
                TextButton(onClick = { clipboard.setText(AnnotatedString(rawJson(entries, seq))) }) { Text("Copy JSON") }
            }
        }
        HorizontalDivider()
        SelectionContainer(Modifier.weight(1f)) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                when (tab) {
                    InspectorTab.EXPLAIN -> ExplainTab(inspection)
                    InspectorTab.TREE -> TreeTab(inspection, selected) { selected = it; }
                    InspectorTab.HEX -> HexTab(inspection, selected)
                    InspectorTab.CARD -> CardTab(inspection.cardAfter)
                    InspectorTab.RAW -> Text(rawJson(entries, seq), fontFamily = FontFamily.Monospace)
                }
            }
        }
    }
}

private fun rawJson(entries: List<TraceEntry>, seq: Int): String =
    entries.firstOrNull { it.seq == seq }?.let { SessionJson.json.encodeToString(TraceEntry.serializer(), it) } ?: ""

@Composable
private fun ExplainTab(i: Inspection) {
    i.sw.context?.let { Text(it) }
    i.event.deviation?.let { Text("Deviation: $it", color = MaterialTheme.colorScheme.error) }
    i.event.editedFrom?.let { Text("Edited by hand; the built command was ${it.spaced()}", color = MANUAL_COLOR) }
    i.dol?.let { DolTableView(it) }
    if (i.decoded.isEmpty() && i.dol == null) Text("Nothing in this exchange has a decoder. See the Tree tab.", color = MaterialTheme.colorScheme.onSurfaceVariant)
    i.decoded.forEach { (tag, d) -> DecodedView(tag, d) }
    i.parseIssues.forEach { Text(it, color = MaterialTheme.colorScheme.error) }
}

@Composable
private fun DolTableView(t: DolTable) {
    Text("${t.title}: data sent", style = MaterialTheme.typography.titleSmall)
    if (t.rows.isEmpty()) {
        Text("The card did not list a ${t.title} before this command, so the recorded data was sent as is.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        return
    }
    Text("Asked for: ${t.dol.spaced()}", fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.onSurfaceVariant)
    t.rows.forEach { r ->
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(r.tag, fontFamily = FontFamily.Monospace, modifier = Modifier.width(48.dp))
            Column(Modifier.weight(1f)) {
                Text("${r.name} (${r.length})", fontWeight = FontWeight.Medium)
                Text(
                    listOfNotNull(r.value.spaced(), r.text ?: r.decoded?.summary, r.source).joinToString("  ·  "),
                    fontFamily = FontFamily.Monospace,
                    color = if (r.source == "scenario override") MANUAL_COLOR else Color.Unspecified,
                )
            }
        }
    }
}

@Composable
internal fun DecodedView(tag: String, d: Decoded) {
    Surface(tonalElevation = 1.dp, shape = MaterialTheme.shapes.small, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("$tag  ${d.title}${d.reference?.let { "  ($it)" } ?: ""}", fontWeight = FontWeight.Medium)
            Text(d.summary)
            d.fields.forEach { f ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(f.position, fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(120.dp))
                    Text(f.raw, fontFamily = FontFamily.Monospace, modifier = Modifier.width(48.dp))
                    Text(f.meaning, fontWeight = if (f.set == true) FontWeight.SemiBold else FontWeight.Normal, color = if (f.set == false) MaterialTheme.colorScheme.onSurfaceVariant else Color.Unspecified)
                }
            }
            d.notes.forEach { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    }
}

@Composable
private fun TreeTab(i: Inspection, selected: TreeNode?, onSelect: (TreeNode) -> Unit) {
    if (i.tree.isEmpty()) Text("No TLV data in the response.", color = MaterialTheme.colorScheme.onSurfaceVariant)
    fun flat(nodes: List<TreeNode>, depth: Int): List<Pair<TreeNode, Int>> = nodes.flatMap { listOf(it to depth) + flat(it.children, depth + 1) }
    flat(i.tree, 0).forEach { (n, depth) ->
        val isSel = n === selected
        Column(
            Modifier.fillMaxWidth().clickable { onSelect(n) }
                .background(if (isSel) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
                .padding(start = (depth * 16).dp, top = 2.dp, bottom = 2.dp),
        ) {
            Text("${n.tag}  ${n.name}  (${n.length})", fontWeight = FontWeight.Medium)
            (n.text ?: n.decoded?.summary)?.let { Text(it) }
            if (n.text == null && n.decoded == null && n.children.isEmpty()) {
                Text(i.response.copyOfRange(n.start, n.end).toHex().drop(2 * (n.end - n.start - n.length)).spaced(), fontFamily = FontFamily.Monospace)
            }
            if (isSel) {
                TagDictionary.all[n.tag]?.let { info -> Text(info.description, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                n.decoded?.let { DecodedView(n.tag, it) }
                TagDictionary.all[n.tag]?.let { info ->
                    Text(
                        "Format ${info.format}, from the ${info.source}${info.ref?.takeIf { it != "none" }?.let { ". Book: $it" } ?: ""}.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text("Selected: the Hex tab highlights it.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
    i.parseIssues.forEach { Text(it, color = MaterialTheme.colorScheme.error) }
}

@Composable
private fun HexTab(i: Inspection, selected: TreeNode?) {
    Text("Command", style = MaterialTheme.typography.titleSmall)
    HexDump(i.command, null)
    Text("Response (data, then SW ${swHex(i.event.sw)})", style = MaterialTheme.typography.titleSmall)
    HexDump(i.response, selected)
    if (selected == null) Text("Pick a node in the Tree tab to highlight its bytes.", color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** 16 bytes per line with offset and ASCII. The selected node's tag and length are dark, its value light. */
@Composable
private fun HexDump(bytes: ByteArray, node: TreeNode?) {
    val header = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
    val value = MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
    val valueStart = node?.let { it.end - it.length } ?: -1
    val text = buildAnnotatedString {
        for (line in bytes.indices step 16) {
            append(line.toString(16).uppercase().padStart(4, '0'))
            append("  ")
            for (k in 0 until 16) {
                val at = line + k
                if (at >= bytes.size) {
                    append("   ")
                    continue
                }
                val style = when {
                    node == null || at < node.start || at >= node.end -> null
                    at < valueStart -> SpanStyle(background = header)
                    else -> SpanStyle(background = value)
                }
                val hex = (bytes[at].toInt() and 0xFF).toString(16).uppercase().padStart(2, '0')
                if (style != null) withStyle(style) { append(hex) } else append(hex)
                append(' ')
            }
            append(' ')
            for (k in 0 until minOf(16, bytes.size - line)) {
                val c = bytes[line + k].toInt() and 0xFF
                append(if (c in 0x20..0x7E) c.toChar() else '.')
            }
            append('\n')
        }
    }
    Text(text, fontFamily = FontFamily.Monospace, modifier = Modifier.horizontalScroll(rememberScrollState()))
}

@Composable
private fun CardTab(card: CardState) {
    @Composable
    fun line(label: String, value: String?) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(140.dp))
            Text(value ?: "not seen", fontFamily = FontFamily.Monospace)
        }
    }
    Text("What the card has said up to and including this exchange.", color = MaterialTheme.colorScheme.onSurfaceVariant)
    line("Payment apps", card.aids.joinToString("\n") { "${it.aid.toHex()} ${it.label ?: ""} (priority ${it.priority})" }.ifEmpty { null })
    line("Selected AID", card.selectedAid?.toHex())
    line("Label", card.applicationLabel)
    line("PDOL", card.pdol?.toHex()?.spaced())
    line("AIP", card.aip?.let { "${it.toHex()}  ${Decoders.aip(it).summary}" })
    line("AFL", card.afl?.let { "${it.toHex().spaced()}  ${Decoders.afl(it).summary}" })
    line("CDOL1", card.cdol1?.toHex()?.spaced())
    line("CVM list", card.cvmList?.let { Decoders.decode("cvm_list", it)?.summary })
    line("Records read", card.records.size.toString())
    line("Cryptogram in GPO", if (card.cryptogramInGpo) "yes" else "no")
    card.lastGenerateAc?.let { gac ->
        line("Last cryptogram", "${gac.cryptogramType?.name ?: "?"}, ATC ${gac.atc?.toHex() ?: "?"}")
        line("DF4B", gac.walletStatus?.let { "${it.toHex()}  ${Decoders.walletStatus(it).summary}" })
    } ?: line("Last cryptogram", null)
}

internal fun swHex(sw: Int) = sw.toString(16).uppercase().padStart(4, '0')

internal fun String.spaced() = chunked(2).joinToString(" ")

internal val MANUAL_COLOR = Color(0xFF8E44AD)
