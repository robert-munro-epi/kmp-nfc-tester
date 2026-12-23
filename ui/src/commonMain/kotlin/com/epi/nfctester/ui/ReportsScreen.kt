package com.epi.nfctester.ui

import androidx.compose.foundation.clickable
import kotlinx.coroutines.launch
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.material3.OutlinedTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.epi.nfctester.trace.MarkdownReport
import com.epi.nfctester.trace.SessionFile
import com.epi.nfctester.trace.SessionJson
import com.epi.nfctester.trace.Verdict
import com.epi.nfctester.trace.underTestOr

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
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    val current = sessions.firstOrNull { it.name == selected }
    val scope = rememberCoroutineScope()
    var listMessage by remember { mutableStateOf<String?>(null) }
    var confirmNew by remember { mutableStateOf(false) }

    if (confirmNew) {
        AlertDialog(
            onDismissRequest = { confirmNew = false },
            title = { Text("Start a new report?") },
            text = { Text("The next saved run goes to a new report. ${controller.currentReport?.let { "The runs so far stay in $it." } ?: ""} The session details (tester, phone under test) stay.") },
            confirmButton = {
                MainButton("New report", onClick = {
                    confirmNew = false
                    listMessage = if (controller.newReport()) "New report started: it appears here when a run is saved." else "Save or close the run on screen first."
                    refresh++
                })
            },
            dismissButton = { QuietButton("Cancel", onClick = { confirmNew = false }) },
        )
    }

    val listActions = listOfNotNull(
        BarAction("New report", icon = BarIcons.Add) {
            if (!controller.canStartNewReport) listMessage = "Save or close the run on screen first."
            else if (controller.runs.isEmpty()) listMessage = "This session has no saved runs yet: the next saved run starts a report."
            else confirmNew = true
        },
        BarAction("Import report", icon = BarIcons.Import) {
            scope.launch {
                when (val r = controller.importReport()) {
                    null -> Unit
                    else -> r.onSuccess { name -> refresh++; selected = name; listMessage = "Imported as $name" }.onFailure { listMessage = it.message }
                }
            }
        }.takeIf { store.canImport },
        BarAction("Refresh", icon = BarIcons.Reload) { refresh++ },
    )

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= 840.dp
        if (current == null) TopBarContent(actions = listActions)
        val list = @Composable { modifier: Modifier ->
            Column(modifier) {
                Text(store.location, style = MaterialTheme.typography.bodySmall, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp))
                listMessage?.let { Text(it, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 16.dp).padding(bottom = 8.dp)) }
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
                            headlineContent = {
                                val title = s.file?.session?.title.orEmpty()
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    if (title.isNotBlank()) Text(title, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f, fill = false))
                                    else Text(s.name, fontFamily = FontFamily.Monospace, modifier = Modifier.weight(1f, fill = false))
                                    if (s.name == controller.currentReport) Tag("current")
                                    if (s.file?.session?.importedFrom != null) Tag("imported")
                                }
                            },
                            supportingContent = { Text(s.summary(), color = if (s.file == null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant) },
                        )
                        HorizontalDivider()
                    }
                }
            }
        }
        if (wide) {
            HorizontalSplit("reports", 380.dp, start = { m -> list(m) }) { m ->
                Box(m) {
                    if (current != null) {
                        SessionView(controller, store, current, onBack = null, onDeleted = { selected = null; refresh++ }, onExported = { refresh++ }, onRenamed = { selected = it; refresh++ }, listActions = listActions)
                    } else {
                        Text("Pick a session", Modifier.padding(24.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        } else if (current != null) {
            SessionView(controller, store, current, onBack = { selected = null }, onDeleted = { selected = null; refresh++ }, onExported = { refresh++ }, onRenamed = { selected = it; refresh++ })
        } else {
            list(Modifier.fillMaxSize())
        }
    }
}

@Composable
private fun Tag(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSecondaryContainer,
        modifier = Modifier.background(MaterialTheme.colorScheme.secondaryContainer, RoundedCornerShape(4.dp)).padding(horizontal = 6.dp, vertical = 1.dp),
    )
}

/** The report's name; click it to rename in place (Enter saves, Escape cancels). The file keeps its name. */
@Composable
private fun ReportTitle(session: SavedSession, enabled: Boolean, onRename: (String) -> Unit) {
    val title = session.file?.session?.title.orEmpty()
    var editing by remember(session.name) { mutableStateOf(false) }
    if (editing) {
        var text by remember(session.name) { mutableStateOf(TextFieldValue(title.ifBlank { session.name }, TextRange(0, title.ifBlank { session.name }.length))) }
        val focus = remember { FocusRequester() }
        fun done(save: Boolean) {
            editing = false
            if (save && text.text.trim() != title) onRename(if (text.text.trim() == session.name) "" else text.text)
        }
        OutlinedTextField(
            value = text,
            onValueChange = { text = it },
            singleLine = true,
            label = { Text("Report name") },
            textStyle = MaterialTheme.typography.titleLarge,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { done(true) }),
            trailingIcon = {
                Row {
                    BarIconButton("Save", BarIcons.Check, tint = OK_COLOR) { done(true) }
                    BarIconButton("Cancel", BarIcons.Close) { done(false) }
                }
            },
            modifier = Modifier.fillMaxWidth().focusRequester(focus).onPreviewKeyEvent {
                if (it.type == KeyEventType.KeyDown && it.key == Key.Escape) { done(false); true }
                else if (it.type == KeyEventType.KeyDown && it.key == Key.Enter) { done(true); true }
                else false
            },
        )
        LaunchedEffect(Unit) { focus.requestFocus() }
    } else {
        Column(Modifier.clickable(enabled = enabled) { editing = true }) {
            Text(title.ifBlank { session.name }, style = MaterialTheme.typography.titleLarge)
            Text(
                if (title.isNotBlank()) "${session.name}  ·  click the name to rename" else "Click the name to rename",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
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
private fun SessionView(
    controller: TesterController,
    store: ReportStore,
    session: SavedSession,
    onBack: (() -> Unit)?,
    onDeleted: () -> Unit,
    onExported: () -> Unit,
    onRenamed: (String) -> Unit,
    listActions: List<BarAction> = emptyList(),
) {
    val file = session.file
    var runIndex by rememberSaveable(session.name) { mutableStateOf(0) }
    var comparing by remember(session.name) { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var message by remember(session.name) { mutableStateOf<String?>(null) }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete ${session.name}?") },
            text = { Text("Deletes the session folder: JSON, Markdown and snapshot images.") },
            confirmButton = { DangerButton("Delete", onClick = { confirmDelete = false; store.delete(session.name); onDeleted() }) },
            dismissButton = { QuietButton("Cancel", onClick = { confirmDelete = false }) },
        )
    }

    Column(Modifier.fillMaxSize()) {
        Column(Modifier.padding(horizontal = 24.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            ReportTitle(session, enabled = file != null) { title ->
                val (name, error) = controller.renameReport(session.name, title)
                message = error
                onRenamed(name)
            }
            file?.session?.importedFrom?.let {
                Text("Imported from $it${if (file.session.appVersion == "NfcPaymentTesterApp") " (Python tester): steps, times, bytes and answers only" else ""}", style = MaterialTheme.typography.bodySmall)
            }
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
            TopBarContent(
                onBack = onBack,
                pageText = { file?.runs?.joinToString("\n") { runPageText(it) }.orEmpty() },
                actions = listActions + listOfNotNull(
                    BarAction(store.revealLabel, icon = BarIcons.Share.takeIf { store.revealLabel == "Share" }) { store.reveal(session.name) }.takeIf { store.canReveal },
                    file?.let {
                        BarAction("Export masked") {
                            val masked = Masking.mask(file)
                            val maskedName = session.name + "-masked"
                            message = runCatching {
                                // The masked session has its own folder: its snapshot images go with it.
                                masked.runs.flatMap { r -> r.snapshots.flatMap { listOfNotNull(it.testerImage, it.phoneImage, it.cameraImage) } }.forEach { path ->
                                    store.readImage(session.name, path)?.let { store.saveImage(maskedName, path.substringAfterLast('/'), it) }
                                }
                                "Saved " + store.save(maskedName, SessionJson.encode(masked), MarkdownReport.build(masked)).substringAfterLast('/') +
                                    " and its JSON (PAN and track 2 masked)"
                            }.getOrElse { "Export failed: ${it.message}" }
                            onExported()
                        }
                    },
                    file?.takeIf { it.runs.isNotEmpty() }?.let { BarAction("Compare with...", icon = BarIcons.Compare) { comparing = true } },
                    BarAction("Delete", icon = BarIcons.Delete) { confirmDelete = true },
                ),
            )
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
        if (comparing) {
            val side = remember(session.name, run) {
                CompareSide("${run.scenario.number.toString().padStart(2, '0')} ${run.scenario.title}  ·  ${run.verdict.text}  ·  ${file.session.title.ifBlank { session.name }}", run, file.session, controller.images(session.name))
            }
            CompareDialog(controller, side) { comparing = false }
        }
        Column(Modifier.padding(horizontal = 24.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("${run.scenario.number.toString().padStart(2, '0')}  ${run.scenario.title}", style = MaterialTheme.typography.titleMedium)
            var editUnderTest by remember(session.name) { mutableStateOf(false) }
            val underTest = run.underTestOr(file.session)
            val runLabel = "${runIndex.coerceIn(0, file.runs.lastIndex) + 1}: ${run.scenario.number.toString().padStart(2, '0')} ${run.verdict.text}"
            if (editUnderTest) {
                EditUnderTestDialog(underTest, runLabel, file.runs.size, onDismiss = { editUnderTest = false }) { u, all ->
                    editUnderTest = false
                    message = controller.editUnderTest(session.name, if (all) null else runIndex.coerceIn(0, file.runs.lastIndex), u)
                        ?: "Under test saved for ${if (all) "all runs" else "run $runLabel"}"
                    onRenamed(session.name)
                }
            }
            UnderTestTags(underTest) { editUnderTest = true }
            Text(
                "Status ${run.status.text}  ·  mode ${run.mode.label}  ·  expected ${MarkdownReport.expected(run)}  ·  observed ${MarkdownReport.observed(run)}",
                style = MaterialTheme.typography.bodySmall,
            )
            run.phoneLog?.alerts?.forEach { Text(it, color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.SemiBold) }
            (run.problems + run.warnings).forEach { Text(it, style = MaterialTheme.typography.bodySmall, color = WARNING_COLOR) }
            if (run.testerNote.isNotBlank()) Text("Note: ${run.testerNote}", style = MaterialTheme.typography.bodySmall)
            run.phoneLog?.summary?.takeIf { it.isNotEmpty() }?.let { Text("Phone log: ${it.joinToString("  ·  ")}", style = MaterialTheme.typography.bodySmall) }
        }
        // 0 communication, 1 snapshots, 2 phone log
        var pane by remember(session.name, runIndex) { mutableStateOf(0) }
        if (run.snapshots.isNotEmpty() || run.phoneLog != null) {
            Row(Modifier.padding(horizontal = 16.dp)) {
                FilterChip(selected = pane == 0, onClick = { pane = 0 }, label = { Text("Communication") })
                if (run.snapshots.isNotEmpty()) {
                    Spacer(Modifier.width(8.dp))
                    FilterChip(selected = pane == 1, onClick = { pane = 1 }, label = { Text("Snapshots (${run.snapshots.size})") })
                }
                run.phoneLog?.let { log ->
                    Spacer(Modifier.width(8.dp))
                    FilterChip(selected = pane == 2, onClick = { pane = 2 }, label = { Text("Phone log (${log.lines.size})") })
                }
            }
        }
        if (pane == 1 && run.snapshots.isNotEmpty()) {
            val shown = remember(session.name, run) {
                run.snapshots.map { s ->
                    fun read(path: String?) = path?.let { runCatching { store.readImage(session.name, it) }.getOrNull() }
                    ShownSnapshot(s, read(s.testerImage), read(s.phoneImage), read(s.cameraImage))
                }
            }
            SnapshotList(shown, modifier = Modifier.weight(1f))
        } else if (pane == 2 && run.phoneLog != null) {
            PhoneLogView(run.phoneLog, modifier = Modifier.weight(1f))
        } else {
            TraceView(run.events, Modifier.weight(1f).fillMaxWidth(), emptyText = "This run has no events.")
        }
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
        TopBarContent(
            actions = listOf(BarAction("Clear", icon = BarIcons.Delete, enabled = events.isNotEmpty()) { controller.manual.clear() }),
            pageText = { eventsPageText(events) },
        )
        Text(
            if (controller.transport == null) "Connect a reader first (device chip at the top)." else "Hold a phone or card on the reader, then send commands.",
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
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
