package com.epi.nfctester.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.foundation.Image
import com.epi.nfctester.emv.dictionary.CommandNames
import com.epi.nfctester.emv.hexToBytes
import com.epi.nfctester.trace.Snapshot
import com.epi.nfctester.trace.TraceEvent
import com.epi.nfctester.trace.underTestOr

private val A_COLOR = Color(0xFF1565C0)
private val B_COLOR = Color(0xFF6A1B9A)

private enum class CompareTab { FLOW, RESULT, DETAILS, SNAPSHOTS }

/** Picks run B to compare with [a] (06-ui-ux.md section 2.13). */
@Composable
internal fun CompareDialog(controller: TesterController, a: CompareSide, onDismiss: () -> Unit) {
    val all = remember(a) {
        controller.compareCandidates().filter { !(it.run.startedAt == a.run.startedAt && it.run.scenario.id == a.run.scenario.id) }
    }
    var sameScenario by remember { mutableStateOf(true) }
    val shown = if (sameScenario) all.filter { it.run.scenario.id == a.run.scenario.id } else all
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Compare with") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("A: ${a.title}", color = A_COLOR, style = MaterialTheme.typography.bodySmall)
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { sameScenario = !sameScenario }) {
                    Checkbox(sameScenario, { sameScenario = it })
                    Text("Same scenario only")
                }
                HorizontalDivider()
                if (shown.isEmpty()) {
                    Text(
                        if (sameScenario) "No other run of this scenario yet. Run it again, save, then compare."
                        else "No other runs saved yet.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 8.dp),
                    )
                }
                LazyColumn(Modifier.heightIn(max = 420.dp)) {
                    items(shown) { b ->
                        ListItem(
                            headlineContent = { Text(b.title) },
                            supportingContent = b.session?.let { s ->
                                { Text(listOf(s.tester, s.phone, s.appBuild).filter { it.isNotBlank() }.joinToString("  ·  ")) }
                            },
                            modifier = Modifier.clickable { controller.compare(a, b); onDismiss() },
                        )
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { QuietButton("Cancel", onClick = onDismiss) },
    )
}

/** Run A against run B: flow step by step, result, details and snapshots (06-ui-ux.md section 2.13). */
@Composable
internal fun CompareScreen(controller: TesterController, c: RunComparison) {
    val hide = controller.hideChanging
    var onlyDiff by remember(c) { mutableStateOf(false) }
    var tab by remember(c) { mutableStateOf(CompareTab.FLOW) }
    TopBarContent(
        onBack = { controller.comparison = null },
        pageText = { runPageText(c.a.run) + "\n" + runPageText(c.b.run) },
        actions = listOf(
            BarAction("Swap A and B", icon = BarIcons.Swap) { controller.compare(c.b, c.a) },
            BarAction(if (hide) "Show changing values" else "Hide changing values") { controller.hideChanging = !hide },
            BarAction("Close", icon = BarIcons.Close) { controller.comparison = null },
        ),
    )
    fun differs(r: CompareRow) = r.kind == DiffKind.DIFFERENT || r.kind == DiffKind.ONLY_A || r.kind == DiffKind.ONLY_B ||
        (!hide && r.kind == DiffKind.CHANGING)
    val flowDiffs = c.rows.count(::differs)
    Column(Modifier.fillMaxSize()) {
        val resultDiffs = c.result.count { it.differs }
        val identical = flowDiffs == 0 && resultDiffs == 0
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                val ua = c.a.run.underTestOr(c.a.session)
                val ub = c.b.run.underTestOr(c.b.session)
                Text("A  ${c.a.title}", color = A_COLOR, fontWeight = FontWeight.SemiBold)
                Text("    Under test: ${ua.text}", style = MaterialTheme.typography.bodySmall)
                Text("B  ${c.b.title}", color = B_COLOR, fontWeight = FontWeight.SemiBold)
                Text("    Under test: ${ub.text}", style = MaterialTheme.typography.bodySmall)
                if (ua != ub) Text("Different phone, build or environment under test.", color = WARNING_COLOR, style = MaterialTheme.typography.bodySmall)
                if (!c.sameScenario) Text("Different scenarios: steps are matched by name.", color = WARNING_COLOR, style = MaterialTheme.typography.bodySmall)
            }
            // The verdict, top right so it is the first thing seen.
            val color = if (identical) OK_COLOR else MaterialTheme.colorScheme.error
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = color.copy(alpha = 0.1f),
                border = BorderStroke(2.dp, color),
            ) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp).widthIn(max = 280.dp), horizontalAlignment = Alignment.End) {
                    Text(if (identical) "IDENTICAL" else "DIFFERENT", color = color, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.headlineSmall)
                    Text(
                        listOf(
                            if (flowDiffs == 0) "same flow" else "$flowDiffs of ${c.rows.size} steps differ",
                            if (resultDiffs == 0) "same result" else "$resultDiffs result field${if (resultDiffs == 1) "" else "s"} differ",
                        ).joinToString(", ").replaceFirstChar { it.uppercase() },
                        style = MaterialTheme.typography.bodySmall,
                    )
                    if (hide && c.rows.any { it.kind == DiffKind.CHANGING }) {
                        Text("Changing values hidden", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        val tabs = CompareTab.entries.filter { it != CompareTab.SNAPSHOTS || c.snapshots.isNotEmpty() }
        PrimaryTabRow(selectedTabIndex = tabs.indexOf(tab)) {
            tabs.forEach { t ->
                Tab(selected = t == tab, onClick = { tab = t }, text = {
                    Text(
                        when (t) {
                            CompareTab.FLOW -> "Flow ($flowDiffs)"
                            CompareTab.RESULT -> "Result (${c.result.count { it.differs }})"
                            CompareTab.DETAILS -> "Details (${c.details.count { it.differs }})"
                            CompareTab.SNAPSHOTS -> "Snapshots (${c.snapshots.size})"
                        },
                    )
                })
            }
        }
        when (tab) {
            CompareTab.FLOW -> {
                Row(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                    FilterChip(selected = onlyDiff, onClick = { onlyDiff = !onlyDiff }, label = { Text("Only differences") })
                }
                FlowTable(c.rows.filter { !onlyDiff || differs(it) }, hide, ::differs)
            }
            CompareTab.RESULT -> FieldTable(c.result)
            CompareTab.DETAILS -> FieldTable(c.details)
            CompareTab.SNAPSHOTS -> SnapshotPairs(c)
        }
    }
}

@Composable
private fun FlowTable(rows: List<CompareRow>, hide: Boolean, differs: (CompareRow) -> Boolean) {
    val open = remember(rows) { mutableStateMapOf<Int, Boolean>() }
    LazyColumn(Modifier.fillMaxSize()) {
        item {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
                Text("Step", Modifier.weight(1.3f), style = MaterialTheme.typography.labelMedium)
                Text("A", Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, color = A_COLOR)
                Text("B", Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, color = B_COLOR)
            }
            HorizontalDivider()
        }
        items(rows.size) { i ->
            val r = rows[i]
            val d = differs(r)
            val values = r.values.filter { !hide || !it.changing }
            val expanded = open[i] ?: (d && values.isNotEmpty() && values.size <= 6)
            Column(
                Modifier.fillMaxWidth()
                    .background(if (d) MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f) else Color.Transparent)
                    .clickable(enabled = r.values.isNotEmpty()) { open[i] = !expanded }
                    .padding(horizontal = 16.dp, vertical = 6.dp),
            ) {
                Row(verticalAlignment = Alignment.Top) {
                    Column(Modifier.weight(1.3f)) {
                        Text(r.label, fontWeight = if (d) FontWeight.SemiBold else FontWeight.Normal)
                        val note = when (r.kind) {
                            DiffKind.SAME -> "identical"
                            DiffKind.CHANGING -> if (hide) "identical (apart from values that change every time)" else "only values that change every time (${r.values.size})"
                            DiffKind.DIFFERENT -> "${values.size} difference${if (values.size == 1) "" else "s"}"
                            DiffKind.ONLY_A -> "only in A"
                            DiffKind.ONLY_B -> "only in B"
                        }
                        note?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    }
                    StepCell(r.a?.event, r.timeA, Modifier.weight(1f))
                    StepCell(r.b?.event, r.timeB, Modifier.weight(1f))
                }
                if (expanded && r.values.isNotEmpty()) {
                    Column(Modifier.padding(top = 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        (if (hide) values else r.values).forEach { v -> ValueRow(v) }
                        if (hide && values.size < r.values.size) {
                            Text(
                                "${r.values.size - values.size} value(s) that change every time hidden: " +
                                    r.values.filter { it.changing }.joinToString { it.name },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(start = 12.dp),
                            )
                        }
                    }
                }
            }
            HorizontalDivider()
        }
    }
}

@Composable
private fun StepCell(e: TraceEvent?, ms: Double?, modifier: Modifier) {
    val text = when (e) {
        null -> "-"
        is TraceEvent.Apdu -> {
            val name = runCatching { CommandNames.nameOf(e.command.hexToBytes()) }.getOrDefault("")
            "${e.sw.toString(16).padStart(4, '0').uppercase()}  ${name.takeIf { it.isNotBlank() && it != e.label }.orEmpty()}".trim()
        }
        is TraceEvent.ApduFailed -> "failed: ${e.error}"
        is TraceEvent.Lift -> e.result.name.lowercase().replace('_', ' ')
        is TraceEvent.Wait -> if (e.skipped) "skipped" else "waited"
        is TraceEvent.NoPhone -> "no phone"
        is TraceEvent.TapStarted -> "tap"
        else -> ""
    }
    Column(modifier) {
        Text(text, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall)
        ms?.let { Text(timeText(it), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}

private fun timeText(ms: Double): String = if (ms >= 1000) "${(ms / 100).toLong() / 10.0} s" else "${ms.toLong()} ms"

/** Same column weights as the step row above it, so the A and B values sit under the A and B steps. */
@Composable
private fun ValueRow(v: ValueDiff) {
    Row(verticalAlignment = Alignment.Top) {
        Column(Modifier.weight(1.3f).padding(start = 12.dp, end = 8.dp)) {
            v.tag.takeIf { it.isNotBlank() }?.let { Text(it, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.labelMedium) }
            Text(v.name, style = MaterialTheme.typography.labelMedium)
            if (v.changing) Text("changes every time", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        ValueCell(v.a, v.aText, A_COLOR, Modifier.weight(1f).padding(end = 8.dp))
        ValueCell(v.b, v.bText, B_COLOR, Modifier.weight(1f))
    }
}

@Composable
private fun ValueCell(hex: String?, text: String?, color: Color, modifier: Modifier) {
    Column(modifier) {
        if (hex == null && text == null) Text("absent", color = color, style = MaterialTheme.typography.bodySmall)
        hex?.let { Text(it, fontFamily = FontFamily.Monospace, color = color, style = MaterialTheme.typography.bodySmall) }
        text?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
    }
}

@Composable
private fun FieldTable(fields: List<FieldDiff>) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
            Spacer(Modifier.weight(1f))
            Text("A", Modifier.weight(1.2f), color = A_COLOR, style = MaterialTheme.typography.labelMedium)
            Text("B", Modifier.weight(1.2f), color = B_COLOR, style = MaterialTheme.typography.labelMedium)
        }
        HorizontalDivider()
        fields.forEach { f ->
            Row(
                Modifier.fillMaxWidth()
                    .background(if (f.differs) MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f) else Color.Transparent)
                    .padding(horizontal = 16.dp, vertical = 6.dp),
            ) {
                Text(f.label, Modifier.weight(1f), fontWeight = if (f.differs) FontWeight.SemiBold else FontWeight.Normal)
                Text(f.a, Modifier.weight(1.2f))
                Text(f.b, Modifier.weight(1.2f))
            }
            HorizontalDivider()
        }
    }
}

@Composable
private fun SnapshotPairs(c: RunComparison) {
    var zoom by remember { mutableStateOf<ImageBitmap?>(null) }
    val shownA = remember(c) { c.snapshots.map { it.first?.let(c.a.images) } }
    val shownB = remember(c) { c.snapshots.map { it.second?.let(c.b.images) } }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("In time order, paired by position.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        c.snapshots.indices.forEach { i ->
            Surface(tonalElevation = 1.dp, shape = MaterialTheme.shapes.small, modifier = Modifier.fillMaxWidth()) {
                Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    SnapshotCell(shownA[i], A_COLOR, Modifier.weight(1f)) { zoom = it }
                    SnapshotCell(shownB[i], B_COLOR, Modifier.weight(1f)) { zoom = it }
                }
            }
        }
    }
    zoom?.let { bitmap ->
        Dialog(onDismissRequest = { zoom = null }) {
            Surface(shape = MaterialTheme.shapes.medium) {
                Image(bitmap, "Snapshot", Modifier.padding(8.dp).clickable { zoom = null }, contentScale = ContentScale.Fit)
            }
        }
    }
}

@Composable
private fun SnapshotCell(s: ShownSnapshot?, color: Color, modifier: Modifier, onOpen: (ImageBitmap) -> Unit) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (s == null) {
            Text("-", color = color)
            return@Column
        }
        val m: Snapshot = s.meta
        Text(
            listOfNotNull("#${m.number}", m.kindText, m.offsetText, m.lastStep?.let { "after $it" }).joinToString("  ·  "),
            color = color,
            fontWeight = FontWeight.Medium,
        )
        if (m.note.isNotBlank()) Text(m.note, style = MaterialTheme.typography.bodySmall)
        m.state?.let { Text("State: $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            s.camera?.let { Thumb("Camera", it, onOpen) }
            s.phone?.let { Thumb("Phone", it, onOpen) }
            s.tester?.let { Thumb("Tester app", it, onOpen) }
        }
        if (s.camera == null && s.phone == null && s.tester == null && (m.cameraImage != null || m.phoneImage != null || m.testerImage != null)) {
            Text("Images not found", style = MaterialTheme.typography.bodySmall, color = WARNING_COLOR)
        }
    }
}
