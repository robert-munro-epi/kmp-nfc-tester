package com.epi.nfctester.ui

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.ui.draw.rotate
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.epi.nfctester.emv.decode.ResponseSummary
import com.epi.nfctester.emv.dictionary.StatusWords
import com.epi.nfctester.emv.hexToBytes
import com.epi.nfctester.trace.LiftResult
import com.epi.nfctester.trace.SessionJson
import com.epi.nfctester.trace.TraceEntry
import com.epi.nfctester.trace.TraceEvent
import kotlinx.serialization.builtins.ListSerializer

/**
 * Timeline (06-ui-ux.md section 2.4) with the inspector (section 2.5): beside it on wide screens, in a bottom
 * sheet on narrow ones. Used for live runs, the manual session and saved reports.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TraceView(events: List<TraceEntry>, modifier: Modifier = Modifier, emptyText: String = "The communication shows here as it happens.") {
    var selected by remember { mutableStateOf<Int?>(null) }
    BoxWithConstraints(modifier) {
        val wide = maxWidth >= 900.dp
        if (wide) {
            HorizontalSplit(
                "trace",
                440.dp,
                min = 280.dp,
                minOther = 360.dp,
                resizeEnd = true,
                start = { m -> Inspector(events, selected ?: -1, m) },
            ) { m -> Timeline(events, selected, { selected = it }, m, emptyText) }
        } else {
            Timeline(events, selected, { selected = it }, Modifier.fillMaxSize(), emptyText)
            selected?.let { seq ->
                ModalBottomSheet(onDismissRequest = { selected = null }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
                    Inspector(events, seq, Modifier.height(560.dp), onClose = { selected = null })
                }
            }
        }
    }
}

@Composable
private fun Timeline(events: List<TraceEntry>, selected: Int?, onSelect: (Int?) -> Unit, modifier: Modifier, emptyText: String) {
    // Kind chips show only the chosen kinds; none chosen shows everything.
    var only by remember { mutableStateOf(emptySet<RowKind>()) }
    val kinds = only.ifEmpty { RowKind.entries.toSet() }
    var problemsOnly by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var openGroups by remember { mutableStateOf(setOf<Int>()) }
    val items = remember(events, kinds, problemsOnly, query) { TimelineModel.items(events, kinds, problemsOnly, query) }
    val state = rememberLazyListState()
    val atEnd by remember { derivedStateOf { !state.canScrollForward } }
    var follow by remember { mutableStateOf(true) }
    var unseen by remember { mutableStateOf(0) }

    LaunchedEffect(atEnd) { if (atEnd) { follow = true; unseen = 0 } else if (state.isScrollInProgress) follow = false }
    LaunchedEffect(items.size) {
        if (items.isEmpty()) return@LaunchedEffect
        if (follow) state.animateScrollToItem(items.size - 1) else unseen++
    }

    Box(modifier) {
    // Filters are collapsed behind a chip so the rows keep the height; the x resets them.
    var showFilters by remember { mutableStateOf(false) }
    val active = (if (only.isNotEmpty()) 1 else 0) + (if (problemsOnly) 1 else 0) + (if (query.isNotBlank()) 1 else 0)
    Column(Modifier.fillMaxSize()) {
        FlowRow(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            FilterChip(
                selected = active > 0,
                onClick = { showFilters = !showFilters },
                label = { Text(if (active > 0) "Filters ($active)" else "Filters") },
                trailingIcon = { Icon(BarIcons.DropDown, contentDescription = null, modifier = Modifier.rotate(if (showFilters) 180f else 0f)) },
            )
            if (active > 0) {
                IconButton(onClick = { only = emptySet(); problemsOnly = false; query = "" }, modifier = Modifier.size(32.dp)) {
                    Icon(BarIcons.Close, contentDescription = "Clear filters")
                }
            }
            if (showFilters) {
                RowKind.entries.forEach { k ->
                    FilterChip(selected = k in only, onClick = { only = if (k in only) only - k else only + k }, label = { Text(k.label) })
                }
                FilterChip(selected = problemsOnly, onClick = { problemsOnly = !problemsOnly }, label = { Text("Problems only") })
                OutlinedTextField(
                    query,
                    { query = it },
                    placeholder = { Text("Search label, hex, SW") },
                    singleLine = true,
                    trailingIcon = if (query.isNotEmpty()) { { IconButton(onClick = { query = "" }) { Icon(BarIcons.Close, contentDescription = "Clear search") } } } else null,
                    modifier = Modifier.width(240.dp),
                )
            }
        }
        HorizontalDivider()
        if (events.isEmpty()) {
            Text(emptyText, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(24.dp))
            return@Column
        }
        Box(Modifier.weight(1f)) {
            LazyColumn(state = state, contentPadding = PaddingValues(vertical = 8.dp), modifier = Modifier.fillMaxSize()) {
                items(items, key = { it.key }) { item ->
                    when (item) {
                        is TimelineItem.Single -> {
                            item.gapMs?.let { GapBar(it) }
                            TimelineRow(item.entry, item.entry.seq == selected) { onSelect(item.entry.seq) }
                        }
                        is TimelineItem.Repeats -> {
                            val open = item.key in openGroups
                            Text(
                                "${if (open) "▾" else "▸"} ${item.label} again ×${item.entries.size}  ·  SW ${item.entries.map { swHex((it.event as TraceEvent.Apdu).sw) }.distinct().joinToString("/")}",
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.fillMaxWidth().clickable { openGroups = if (open) openGroups - item.key else openGroups + item.key }
                                    .padding(horizontal = 24.dp, vertical = 6.dp),
                            )
                            if (open) item.entries.forEach { e -> TimelineRow(e, e.seq == selected) { onSelect(e.seq) } }
                        }
                    }
                }
            }
            if (!follow && unseen > 0) {
                SmallFloatingActionButton(
                    onClick = { follow = true; unseen = 0 },
                    modifier = Modifier.align(Alignment.BottomCenter).padding(12.dp),
                ) { Text("  New events  ") }
            }
        }
    }
    }
}

@Composable
private fun GapBar(ms: Double) {
    val warn = ms > TimelineModel.GAP_WARN_MS
    val color = if (warn) WARNING_COLOR else MaterialTheme.colorScheme.outlineVariant
    Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(64.dp).height(2.dp).background(color))
        Text(
            "  ${(ms / 100).toLong() / 10.0} s silence${if (warn) " (iPhone ends the session after about 3 s of silence)" else ""}",
            color = if (warn) WARNING_COLOR else MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

internal fun swColor(sw: Int): Color = when {
    sw == 0x9000 -> OK_COLOR
    sw shr 8 in setOf(0x61, 0x62, 0x63) -> WARNING_COLOR
    else -> ERROR_COLOR
}

@Composable
private fun TimelineRow(entry: TraceEntry, selected: Boolean, onSelect: () -> Unit) {
    val event = entry.event
    val time = "${entry.t.toLong() / 1000}.${(entry.t.toLong() % 1000).toString().padStart(3, '0')}"
    val mono = FontFamily.Monospace
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val error = MaterialTheme.colorScheme.error
    if (event is TraceEvent.TapStarted) {
        Text(
            event.label,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.secondaryContainer).padding(horizontal = 24.dp, vertical = 6.dp),
        )
        return
    }
    val manual = (event as? TraceEvent.Apdu)?.let { it.manual || it.editedFrom != null } == true
    val bg = when {
        selected -> MaterialTheme.colorScheme.secondaryContainer
        manual -> MANUAL_COLOR.copy(alpha = 0.10f)
        else -> Color.Transparent
    }
    val rowMod = Modifier.fillMaxWidth().background(bg).let { if (event is TraceEvent.Apdu) it.clickable(onClick = onSelect) else it }
    Row(rowMod.padding(horizontal = 24.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(time, fontFamily = mono, color = muted, modifier = Modifier.width(64.dp))
        Column(Modifier.weight(1f)) {
            when (event) {
                is TraceEvent.Apdu -> {
                    val meaning = StatusWords.lookup(event.sw, ins = event.command.hexToBytesOrNull()?.getOrNull(1)?.toInt()?.and(0xFF))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "→ " + (event.repeatIndex?.let { "${event.label} #$it" } ?: event.label),
                            fontWeight = FontWeight.Medium,
                            color = if (manual) MANUAL_COLOR else Color.Unspecified,
                            modifier = Modifier.weight(1f),
                        )
                        if (event.editedFrom != null) Text("edited", color = MANUAL_COLOR)
                        Surface(color = swColor(event.sw).copy(alpha = 0.15f), shape = MaterialTheme.shapes.small) {
                            Text(" SW ${swHex(event.sw)} ", fontFamily = mono, color = swColor(event.sw))
                        }
                        Text("${event.durationMs.toLong()} ms", fontFamily = mono, color = muted)
                    }
                    Text(listOfNotNull(meaning.meaning, meaning.context, event.cryptogram?.let { "cryptogram $it" }, event.walletStatus?.let { "DF4B $it" }).joinToString("  ·  "), color = muted)
                    summary(event)?.let { Text(it, color = muted) }
                    event.deviation?.let { Text(it, color = error) } ?: event.expect?.let { Text("as expected", color = OK_COLOR, style = MaterialTheme.typography.bodySmall) }
                }
                is TraceEvent.ApduFailed -> {
                    Text(event.label, fontWeight = FontWeight.Medium)
                    Text(event.error, color = error)
                    event.deviation?.let { Text(it, color = error) }
                }
                is TraceEvent.PhoneDetected -> Text("Phone detected after ${secsMs(event.waitedMs)}${event.atr?.let { ", ATR $it" } ?: ""}")
                is TraceEvent.NoPhone -> Text(if (event.skipped) "No phone, skipped by the tester" else "No phone within ${secsMs(event.waitedMs)}", color = error)
                is TraceEvent.Wait -> Text("Wait ${event.label}: ${event.plannedMs} ms planned, ${event.actualMs.toLong()} ms actual${if (event.skipped) ", skipped" else ""}${if (event.critical) ", critical" else ""}")
                is TraceEvent.Field -> Text(
                    "Field ${if (event.on) "on" else "off"}${event.method?.let { " ($it)" } ?: ""}${if (event.ok) "" else " failed: ${event.error}"}",
                    color = if (event.ok) Color.Unspecified else error,
                )
                is TraceEvent.Lift -> Text("Lift: ${event.result.text} after ${secsMs(event.afterMs)}${event.commandsSent?.let { ", $it commands sent" } ?: ""}")
                is TraceEvent.Message -> Text("Message: ${event.text}")
                is TraceEvent.Note -> Text(event.text, color = muted)
                is TraceEvent.Warning -> Text(event.text, color = WARNING_COLOR)
                is TraceEvent.OutcomeAsked -> Text("Asked: ${event.question}", color = muted)
                is TraceEvent.Breakpoint -> Text(
                    "Paused before ${event.label} for ${secsMs(event.pausedMs)}: ${event.action.name.lowercase()}",
                    color = MANUAL_COLOR,
                )
                is TraceEvent.TapStarted -> Unit
            }
        }
    }
}

private val LiftResult.text get() = when (this) {
    LiftResult.GONE -> "phone gone"
    LiftResult.STAYED -> "phone stayed on the reader"
    LiftResult.SKIPPED -> "skipped"
    LiftResult.UNKNOWN -> "unknown (reader cannot tell)"
    LiftResult.LEFT_WHILE_SENDING -> "phone left while sending"
    LiftResult.NOT_LIFTED -> "not lifted"
}

internal fun secsMs(ms: Double) = "${((ms / 100).toLong() / 10.0)} s"

internal fun String.hexToBytesOrNull(): ByteArray? = runCatching { hexToBytes() }.getOrNull()

private fun summary(e: TraceEvent.Apdu): String? {
    val c = e.command.hexToBytesOrNull() ?: return null
    val r = e.response.hexToBytesOrNull() ?: return null
    return ResponseSummary.of(c, r, e.sw)
}

internal val ERROR_COLOR = Color(0xFFC62828)
