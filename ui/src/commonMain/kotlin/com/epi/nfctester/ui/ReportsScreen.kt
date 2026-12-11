package com.epi.nfctester.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.epi.nfctester.trace.MarkdownReport
import com.epi.nfctester.trace.SessionFile
import com.epi.nfctester.trace.SessionJson
import com.epi.nfctester.trace.Verdict

/** A saved session in the reports folder; [file] is null when it cannot be read. */
internal class SavedSession(val name: String, val file: SessionFile?, val error: String?)

/** Reports (06-ui-ux.md section 2.9): saved sessions, read only timelines, masked export. */
@Composable
internal fun ReportsScreen(controller: TesterController) {
    val store = controller.platform.reports
    if (store == null) {
        Box(Modifier.fillMaxSize().padding(24.dp)) { Text("Reports are not saved on this platform yet.") }
        return
    }
    var refresh by remember { mutableIntStateOf(0) }
    val sessions = remember(refresh, controller.savedTo) {
        store.list().map { name ->
            runCatching { SavedSession(name, SessionJson.decode(store.read(name)), null) }
                .getOrElse { SavedSession(name, null, it.message ?: it.toString()) }
        }
    }
    var selected by remember { mutableStateOf<String?>(null) }
    val current = sessions.firstOrNull { it.name == selected }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= 840.dp
        val list = @Composable { modifier: Modifier ->
            Column(modifier) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(store.location, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                    TextButton(onClick = { refresh++ }) { Text("Refresh") }
                }
                HorizontalDivider()
                if (sessions.isEmpty()) Text("No saved sessions yet.", Modifier.padding(16.dp))
                LazyColumn {
                    items(sessions, key = { it.name }) { s ->
                        ListItem(
                            colors = if (s.name == selected) {
                                ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
                            } else {
                                ListItemDefaults.colors()
                            },
                            modifier = Modifier.clickable { selected = s.name },
                            headlineContent = { Text(s.name, fontFamily = FontFamily.Monospace) },
                            supportingContent = { Text(s.summary(), color = if (s.file == null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant) },
                        )
                        HorizontalDivider()
                    }
                }
            }
        }
        if (wide) {
            Row(Modifier.fillMaxSize()) {
                list(Modifier.width(380.dp).fillMaxHeight())
                VerticalDivider()
                Box(Modifier.weight(1f).fillMaxHeight()) {
                    if (current != null) {
                        SessionView(store, current, onBack = null, onDeleted = { selected = null; refresh++ }, onExported = { refresh++ })
                    } else {
                        Text("Pick a session", Modifier.padding(24.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        } else if (current != null) {
            SessionView(store, current, onBack = { selected = null }, onDeleted = { selected = null; refresh++ }, onExported = { refresh++ })
        } else {
            list(Modifier.fillMaxSize())
        }
    }
}

private fun SavedSession.summary(): String {
    val f = file ?: return "Cannot be read: $error"
    val s = f.session
    val counts = Verdict.entries.filter { it != Verdict.NOT_RUN }
        .mapNotNull { v -> f.runs.count { it.verdict == v }.takeIf { it > 0 }?.let { "$it ${v.text}" } }
    val phone = listOf(s.phone, s.phoneOs.takeIf { it.isNotBlank() }?.let { "($it)" }).filterNotNull().filter { it.isNotBlank() }.joinToString(" ")
    return listOf(s.startedAt.take(16).replace('T', ' '), s.tester, phone, s.appBuild, counts.joinToString(", ").ifEmpty { "no runs" })
        .filter { it.isNotBlank() }.joinToString("  ·  ")
}

@Composable
private fun SessionView(store: ReportStore, session: SavedSession, onBack: (() -> Unit)?, onDeleted: () -> Unit, onExported: () -> Unit) {
    val file = session.file
    var runIndex by remember(session.name) { mutableStateOf(0) }
    var confirmDelete by remember { mutableStateOf(false) }
    var message by remember(session.name) { mutableStateOf<String?>(null) }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete ${session.name}?") },
            text = { Text("Deletes the JSON and Markdown files.") },
            confirmButton = { TextButton(onClick = { confirmDelete = false; store.delete(session.name); onDeleted() }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }

    Column(Modifier.fillMaxSize()) {
        Column(Modifier.padding(horizontal = 24.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (onBack != null) TextButton(onClick = onBack) { Text("Back") }
            Text(session.name, style = MaterialTheme.typography.titleLarge)
            if (file == null) {
                Text(session.error ?: "Cannot be read", color = MaterialTheme.colorScheme.error)
            } else {
                val s = file.session
                Text(
                    listOf(
                        "Tester" to s.tester, "Phone" to listOf(s.phone, s.phoneOs).filter { it.isNotBlank() }.joinToString(" "),
                        "App build" to s.appBuild, "Environment" to s.environment, "Reader" to (s.device.model ?: s.device.name ?: ""),
                    ).filter { it.second.isNotBlank() }.joinToString("    ") { "${it.first}: ${it.second}" },
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (file != null) {
                    OutlinedButton(onClick = {
                        val masked = Masking.mask(file)
                        message = runCatching {
                            "Saved " + store.save(session.name + "-masked", SessionJson.encode(masked), MarkdownReport.build(masked)).substringAfterLast('/') +
                                " and its JSON (PAN and track 2 masked)"
                        }.getOrElse { "Export failed: ${it.message}" }
                        onExported()
                    }) { Text("Export masked") }
                }
                if (store.canReveal) OutlinedButton(onClick = { store.reveal(session.name) }) { Text("Show in Finder") }
                OutlinedButton(onClick = { confirmDelete = true }) { Text("Delete") }
            }
            message?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
        }
        if (file == null || file.runs.isEmpty()) return
        HorizontalDivider()
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            file.runs.forEachIndexed { i, run ->
                FilterChip(
                    selected = i == runIndex,
                    onClick = { runIndex = i },
                    label = {
                        Text(
                            "${run.scenario.number.toString().padStart(2, '0')} ${run.verdict.text}${if (run.modified) " (modified)" else ""}",
                            color = verdictColor(run.verdict),
                            fontWeight = FontWeight.SemiBold,
                        )
                    },
                )
            }
        }
        val run = file.runs[runIndex.coerceIn(0, file.runs.lastIndex)]
        Column(Modifier.padding(horizontal = 24.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(run.scenario.title, style = MaterialTheme.typography.titleMedium)
            Text(
                "Status ${run.status.text}  ·  mode ${run.mode.label}  ·  expected ${MarkdownReport.expected(run)}  ·  observed ${MarkdownReport.observed(run)}",
                style = MaterialTheme.typography.bodySmall,
            )
            (run.problems + run.warnings).forEach { Text(it, style = MaterialTheme.typography.bodySmall, color = WARNING_COLOR) }
            if (run.testerNote.isNotBlank()) Text("Note: ${run.testerNote}", style = MaterialTheme.typography.bodySmall)
        }
        TraceView(run.events, Modifier.weight(1f).fillMaxWidth(), emptyText = "This run has no events.")
    }
}

@Composable
private fun verdictColor(v: Verdict) = when (v) {
    Verdict.PASS -> OK_COLOR
    Verdict.FAIL -> MaterialTheme.colorScheme.error
    Verdict.INCONCLUSIVE -> WARNING_COLOR
    Verdict.NOT_RUN -> MaterialTheme.colorScheme.onSurfaceVariant
}

/** Console outside a run (06-ui-ux.md section 2.7): its own trace, not saved. */
@Composable
internal fun ConsoleScreen(controller: TesterController) {
    val events by controller.manual.recorder.events.collectAsState()
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (controller.transport == null) "Connect a reader first (device chip, top right)." else "Hold a phone or card on the reader, then send commands.",
                modifier = Modifier.weight(1f),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            TextButton(onClick = { controller.manual.clear() }, enabled = events.isNotEmpty()) { Text("Clear") }
        }
        HorizontalDivider()
        TraceView(events, Modifier.weight(1f).fillMaxWidth(), emptyText = "Commands you send show here.")
        HorizontalDivider()
        ConsolePanel(
            controller,
            events,
            enabled = controller.transport != null && !controller.running,
            hint = if (controller.running) "A scenario is running. Pause it and use the console in the run view." else "Not saved to reports.",
        )
    }
}
