package com.epi.nfctester.ui

import com.agenticds.designsystem.components.DS
import com.agenticds.designsystem.components.alert
import com.agenticds.designsystem.components.alert.AlertAction
import com.agenticds.designsystem.components.component
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.epi.nfctester.transport.Capability
import com.epi.nfctester.emv.Dol
import com.epi.nfctester.emv.DolEdit
import com.epi.nfctester.emv.decode.ValueFormat
import com.epi.nfctester.emv.dictionary.CommandNames
import com.epi.nfctester.emv.dictionary.TagDictionary
import com.epi.nfctester.emv.hexToBytes
import com.epi.nfctester.emv.toHex
import com.epi.nfctester.scenario.run.PauseDecision
import com.epi.nfctester.scenario.run.PausedCommand
import com.epi.nfctester.scenario.run.RunnerStatus
import com.epi.nfctester.trace.RunMode
import com.epi.nfctester.trace.TraceEntry
import com.epi.nfctester.trace.Verdict
import com.epi.nfctester.transport.fake.FakeTransport
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.coroutines.delay
import kotlin.time.Duration

/** Before a run: instructions, parameters and Start (06-ui-ux.md section 2.3). */
@Composable
internal fun StartPanel(
    controller: TesterController,
    entry: CatalogEntry.Valid,
    onBack: (() -> Unit)?,
    onNext: (() -> Unit)? = null,
    /** Actions on the left of the run actions (manage the scenario), set apart by a divider. */
    before: List<BarAction> = emptyList(),
    draft: Boolean = false,
    onStarted: () -> Unit = {},
) {
    val s = entry.scenario
    val texts = remember(s.id) { mutableStateMapOf<String, String>().apply { s.parameters.forEach { put(it.id, it.default?.contentOrNull ?: "") } } }
    val values = s.parameters.associate { it.id to controller.parseParameter(it, texts[it.id] ?: "") }
    val transport = controller.transport
    val missing = entry.missingCapabilities(transport)
    val required = missing.filter { !it.optional }
    val blocker = when {
        controller.running -> "Another run is in progress"
        controller.checking -> "The hardware check or range test is running"
        required.isNotEmpty() -> "Not possible on ${controller.platform.name}: this scenario needs the reader to " +
            required.joinToString(" and ") { it.capability.plain } + ", which ${controller.platform.name} does not allow. " +
            "Run it in the desktop app with a USB reader."
        transport == null || controller.connecting -> "Connecting to the reader"
        controller.deviceError != null -> controller.deviceError
        values.values.any { it == null } -> "Check the parameters"
        else -> null
    }

    Surface(tonalElevation = 2.dp, shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Run", style = MaterialTheme.typography.titleMedium)
            s.instructions.forEachIndexed { i, line -> Text("${i + 1}. $line") }
            s.parameters.forEach { p ->
                OutlinedTextField(
                    value = texts[p.id] ?: "",
                    onValueChange = { texts[p.id] = it },
                    label = { Text(p.label + listOfNotNull(p.min?.let { "min $it" }, p.max?.let { "max $it" }).joinToString(", ", " (", ")").takeIf { p.min != null || p.max != null }.orEmpty()) },
                    isError = values[p.id] == null,
                    singleLine = true,
                )
            }
            ModeSelector(controller)
            UnderTestLine(controller)
            val optional = missing.filter { it.optional }
            if (optional.isNotEmpty()) {
                Text(
                    "This reader cannot ${optional.joinToString(" or ") { it.capability.plain }}. The run notes where it falls back.",
                    color = WARNING_COLOR,
                )
            }
            blocker?.let { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            if (controller.checking && !controller.running) {
                SecondButton("Stop it", onClick = { controller.range.stop(); if (controller.check.running) controller.check.cancel() })
            }
        }
    }
    var snapshotSettings by remember { mutableStateOf(false) }
    if (snapshotSettings) SnapshotDialog(controller, null) { snapshotSettings = false }
    TopBarContent(
        onBack = onBack,
        pageText = { scenarioPageText(s) },
        actions = before + listOfNotNull(
            snapshotAction(controller, null) { snapshotSettings = true }.let { if (before.isEmpty()) it else it.startingGroup() },
            onNext?.let { nextAction(onClick = it) },
            BarAction("Start", enabled = blocker == null, primary = true, icon = BarIcons.Play) {
                @Suppress("UNCHECKED_CAST")
                controller.start(s, values as Map<String, JsonPrimitive>, draft)
                onStarted()
            },
        ),
    )
}

internal fun nextAction(primary: Boolean = false, onClick: () -> Unit) =
    BarAction("Next scenario", primary = primary, icon = BarIcons.Next, onClick = onClick)

/** A run in progress or just finished: status, live timeline, then the tester's answers. */
@Composable
internal fun RunPanel(
    controller: TesterController,
    run: ActiveRun,
    onBack: (() -> Unit)?,
    onNext: (() -> Unit)? = null,
    /** Edit, Duplicate, New, Import: shown once the run has finished, as a group before the run actions. */
    scenarioActions: List<BarAction> = emptyList(),
) {
    val status by run.runner.status.collectAsState()
    val events by run.runner.recorder.events.collectAsState()
    val result = run.result
    // Leaving an unsaved result: the action label and what to do after the tester confirms.
    var discard by remember(run) { mutableStateOf<Pair<String, () -> Unit>?>(null) }
    discard?.let { (label, action) ->
        AlertDialog(
            onDismissRequest = { discard = null },
            title = { Text("$label without saving?") },
            text = { Text("This result is not saved and will be lost.") },
            confirmButton = { DangerButton(label, onClick = { discard = null; action() }) },
            dismissButton = { QuietButton("Cancel", onClick = { discard = null }) },
        )
    }
    var snapshotDialog by remember(run) { mutableStateOf(false) }
    if (snapshotDialog) SnapshotDialog(controller, run) { snapshotDialog = false }
    var comparing by remember(run) { mutableStateOf<CompareSide?>(null) }
    comparing?.let { a -> CompareDialog(controller, a) { comparing = null } }
    val compareAction = BarAction("Compare with...", icon = BarIcons.Compare) { comparing = controller.compareSide(run) }
    val snapshotAction = snapshotAction(controller, run) { snapshotDialog = true }
    TopBarContent(
        onBack = onBack,
        backEnabled = result != null,
        pageText = {
            listOfNotNull(
                scenarioPageText(run.scenario),
                eventsPageText(events),
                run.phoneLog?.let { log -> (log.summary + log.problems + log.lines.map { "${it.tag} ${it.text}" }).joinToString("\n") },
            ).joinToString("\n")
        },
        actions = (if (result != null) scenarioActions else emptyList()) +
            listOf(if (result != null && scenarioActions.isNotEmpty()) snapshotAction.startingGroup() else snapshotAction) + when {
            result == null -> listOf(
                BarAction("Stop", primary = true, icon = BarIcons.Stop, onClick = controller::stop),
                BarAction("Restart", icon = BarIcons.Reload, onClick = controller::restart),
                BarAction("Skip", enabled = status.skippable, icon = BarIcons.SkipNext, onClick = controller::skip),
            )
            run.saved == null -> listOfNotNull(
                BarAction(if (controller.platform.reports != null) "Save to report" else "Save", enabled = saveReady(controller, run), primary = true, icon = BarIcons.Save) { controller.save(run) },
                BarAction("Run again", icon = BarIcons.Reload) { discard = "Run again" to controller::runAgain },
                onNext?.let { n -> nextAction { discard = "Next scenario" to n } },
                compareAction,
                BarAction("Close", icon = BarIcons.Close, onClick = controller::close),
            )
            else -> listOfNotNull(
                onNext?.let { nextAction(primary = true, onClick = it) },
                BarAction("Run again", icon = BarIcons.Reload, onClick = controller::runAgain),
                compareAction,
                BarAction("Close", icon = BarIcons.Close, onClick = controller::close),
            )
        },
    )

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= 840.dp && maxHeight >= 600.dp
        Column(Modifier.fillMaxSize()) {
            Column(Modifier.padding(horizontal = if (wide) 24.dp else 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    itemVerticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        "${run.scenario.number.toString().padStart(2, '0')}  ${run.scenario.title}",
                        style = MaterialTheme.typography.titleLarge,
                    )
                    if (run.mode != RunMode.AUTO) Text(run.mode.label, color = MANUAL_COLOR)
                    if (result?.modified == true) Text("modified", color = MANUAL_COLOR, fontWeight = FontWeight.SemiBold)
                }
                val pending = run.pending
                if (pending != null) PauseBar(controller, pending) else StatusBanner(status, onSkip = controller::skip)
                run.phoneLog?.alerts?.takeIf { it.isNotEmpty() }?.let { WalletAlert(it) }
                DemoControls(controller)
            }
            val console = run.mode != RunMode.AUTO && result == null
            // One pane at a time on every screen size, so the timeline gets the full height (06-ui-ux.md section 2.4).
            var tab by remember(run) { mutableStateOf(if (result != null) RunTab.ANSWERS else RunTab.COMMUNICATION) }
            LaunchedEffect(result != null) { if (result != null) tab = RunTab.ANSWERS }
            val apdus = events.count { it.event is com.epi.nfctester.trace.TraceEvent.Apdu }
            val problems = result?.problems.orEmpty()
            val warnings = result?.warnings.orEmpty()
            val tabs = RunTab.entries.filter {
                (it != RunTab.PROBLEMS || problems.isNotEmpty() || warnings.isNotEmpty()) &&
                    (it != RunTab.SNAPSHOTS || run.snapshots.isNotEmpty() || run.snapshotting > 0) &&
                    (it != RunTab.PHONE_LOG || run.phoneLog != null || run.logRecording)
            }
            if (tab !in tabs) tab = RunTab.ANSWERS
            val tabRow: @Composable (@Composable () -> Unit) -> Unit = { content ->
                if (wide) PrimaryTabRow(selectedTabIndex = tabs.indexOf(tab)) { content() }
                else PrimaryScrollableTabRow(selectedTabIndex = tabs.indexOf(tab), edgePadding = 8.dp) { content() }
            }
            tabRow {
                tabs.forEach { t ->
                    Tab(selected = tab == t, onClick = { tab = t }, text = {
                        // Phones get short labels on one line; the row scrolls when they do not fit.
                        Text(
                            when (t) {
                                RunTab.SCENARIO -> "Scenario"
                                RunTab.ANSWERS -> when {
                                    result == null -> "Answers"
                                    run.saved == null -> if (wide) "Answers: to save" else "Answers •"
                                    else -> if (wide) "Answers: saved" else "Saved"
                                }
                                RunTab.COMMUNICATION -> if (wide) "Communication ($apdus)" else "APDUs ($apdus)"
                                RunTab.PROBLEMS -> "Problems (${problems.size + warnings.size})"
                                RunTab.SNAPSHOTS -> "${if (wide) "Snapshots" else "Snaps"} (${run.snapshots.size}${if (run.snapshotting > 0) "+" else ""})"
                                RunTab.PHONE_LOG -> if (run.logRecording) "Phone log (${run.phoneLog?.lines?.size ?: 0})..." else "Phone log (${run.phoneLog?.lines?.size ?: 0})"
                            },
                            maxLines = 1,
                            softWrap = false,
                            color = if (t == RunTab.PROBLEMS && problems.isNotEmpty()) MaterialTheme.colorScheme.error else Color.Unspecified,
                        )
                    })
                }
            }
            when (tab) {
                RunTab.SCENARIO -> ScenarioIntro(controller, run.scenario, Modifier.weight(1f).fillMaxWidth())
                RunTab.ANSWERS -> if (result == null) {
                    Text(
                        "The questions about what the app showed appear here when the run ends.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp),
                    )
                } else {
                    OutcomePanel(controller, run, Modifier.weight(1f).verticalScroll(rememberScrollState()).widthIn(max = 1000.dp), scrollQuestions = false) {
                        tab = RunTab.PROBLEMS
                    }
                }
                RunTab.COMMUNICATION -> {
                    TraceView(events, Modifier.weight(1f))
                    if (console) {
                        HorizontalDivider()
                        ConsolePanel(controller, events, enabled = run.pending != null, hint = "Commands sent here go into this run and mark it modified.")
                    }
                }
                RunTab.PROBLEMS -> Column(
                    Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (problems.isNotEmpty()) {
                        Text("Problems: the run did not go as the scenario expects", style = MaterialTheme.typography.titleSmall)
                        problems.forEach { Text(it, color = MaterialTheme.colorScheme.error) }
                    }
                    if (warnings.isNotEmpty()) {
                        Text("Warnings", style = MaterialTheme.typography.titleSmall)
                        warnings.forEach { Text(it, color = WARNING_COLOR) }
                    }
                    QuietButton("See them in Communication", onClick = { tab = RunTab.COMMUNICATION })
                }
                RunTab.SNAPSHOTS -> SnapshotList(
                    run.snapshots.map { s -> ShownSnapshot(s.meta, s.tester, s.phone, s.camera) },
                    taking = run.snapshotting > 0,
                    modifier = Modifier.weight(1f),
                )
                RunTab.PHONE_LOG -> PhoneLogView(run.phoneLog, run.logRecording, Modifier.weight(1f))
            }
        }
    }

    run.asking?.let { AskingDialog(controller, run, it) }
    run.pendingAck?.let { ack ->
        val text = (status as? RunnerStatus.Message)?.text ?: ""
        AlertDialog(
            onDismissRequest = {},
            confirmButton = { MainButton("Continue", onClick = { ack.complete(Unit) }) },
            text = { Text(text) },
        )
    }
}

/** The wallet could not pay at all (no payment credentials): shown on every tab, the run tests nothing. */
@Composable
private fun WalletAlert(alerts: List<String>) {
    Surface(color = MaterialTheme.colorScheme.errorContainer, shape = MaterialTheme.shapes.small, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Wallet problem: this run does not count", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onErrorContainer)
            alerts.forEach { Text(it, color = MaterialTheme.colorScheme.onErrorContainer) }
        }
    }
}

@Composable
private fun StatusBanner(status: RunnerStatus, onSkip: () -> Unit) {
    val text = statusText(status)
    val progress = when (status) {
        is RunnerStatus.WaitingForPhone -> status.fraction(status.remaining, status.total)
        is RunnerStatus.Waiting -> status.fraction(status.remaining, status.total)
        is RunnerStatus.Lifting -> status.fraction(status.remaining, status.total)
        is RunnerStatus.SendingUntilLift -> status.fraction(status.remaining, status.total)
        else -> null
    }
    val container = when (status) {
        is RunnerStatus.Finished -> MaterialTheme.colorScheme.surfaceVariant
        is RunnerStatus.Lifting, is RunnerStatus.SendingUntilLift -> MaterialTheme.colorScheme.tertiaryContainer
        else -> MaterialTheme.colorScheme.primaryContainer
    }
    Surface(color = container, shape = MaterialTheme.shapes.small, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(text, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                if (status is RunnerStatus.Lifting) SecondButton("Skip lift", onClick = onSkip)
            }
            progress?.let { LinearProgressIndicator(progress = { it }, modifier = Modifier.fillMaxWidth()) }
        }
    }
}

internal fun statusText(status: RunnerStatus): String {
    val (text, _) = when (status) {
        RunnerStatus.Idle -> "Starting" to null
        is RunnerStatus.WaitingForPhone -> "${status.tap}: ${status.prompt ?: "place the phone on the reader"}  (${secs(status.remaining)})" to status.fraction(status.remaining, status.total)
        is RunnerStatus.Talking -> listOfNotNull(status.label, status.message).joinToString(": ") to null
        is RunnerStatus.Waiting -> "${status.label}${status.message?.let { ": $it" } ?: ""}  (${secs(status.remaining)})${if (status.critical) "  critical, keep the phone still" else ""}" to status.fraction(status.remaining, status.total)
        is RunnerStatus.Lifting -> "Lift the phone now  (${secs(status.remaining)})" to status.fraction(status.remaining, status.total)
        is RunnerStatus.SendingUntilLift -> "${status.message ?: "Lift the phone"}  (${status.sent} sent, ${secs(status.remaining)})" to status.fraction(status.remaining, status.total)
        is RunnerStatus.FieldCycle -> "Field cycle: ${status.reason}" to null
        is RunnerStatus.Message -> status.text to null
        is RunnerStatus.Finished -> "Finished: ${status.status.text}" to null
        is RunnerStatus.Paused -> "Paused before ${status.command.label}" to null
        is RunnerStatus.Asking -> "${status.tap}: answer what the app showed, then Continue" to null
    }
    return text
}

@Suppress("UnusedReceiverParameter")
private fun RunnerStatus.fraction(remaining: Duration, total: Duration): Float =
    if (total <= Duration.ZERO) 0f else (remaining / total).toFloat().coerceIn(0f, 1f)

private fun secs(d: Duration) = "${(d.inWholeMilliseconds + 999) / 1000} s"

@Composable
private fun DemoControls(controller: TesterController) {
    val fake = controller.transport as? FakeTransport ?: return
    val present by fake.phonePresent.collectAsState()
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("Demo phone: ${if (present) "on the reader" else "away"}", color = MaterialTheme.colorScheme.onSurfaceVariant)
        SecondButton("Place", onClick = fake::place, enabled = !present)
        SecondButton("Lift", onClick = fake::lift, enabled = present)
        Switch(checked = controller.autoPhone, onCheckedChange = { controller.autoPhone = it })
        Text("Automatic")
    }
}

/**
 * After a run, above the timeline: Save (or the verdict once saved) first, then what the app showed and a note
 * (01-product-spec.md section 5). After saving only the answers stay, so the timeline gets the room.
 */
@Composable
private fun OutcomePanel(controller: TesterController, run: ActiveRun, modifier: Modifier, scrollQuestions: Boolean, onProblems: () -> Unit) {
    val saved = run.saved
    val noteNeeded = controller.noteRequired(run)
    Column(modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(if (saved == null) "Your answer: what did the app show?" else "Result", style = MaterialTheme.typography.titleMedium)
        val shown = run.relevant
        val many = shown.size > 1
        val unanswered = shown.withIndex().filter { run.answers[it.value].answer == null }.map { it.index }
        val ready = saveReady(controller, run)
        val saveRow: @Composable () -> Unit = {
            Text(
                when {
                    unanswered.isNotEmpty() && many ->
                        "Still to answer: question ${unanswered.joinToString(" and ") { "${it + 1}" }} of ${shown.size}, then Save (disk icon) at the top"
                    unanswered.isNotEmpty() -> "Answer what the app showed below, then Save (disk icon) at the top"
                    !ready -> "Add a note describing what the app showed"
                    else -> "Ready: Save (disk icon) at the top"
                },
                color = if (ready) OK_COLOR else WARNING_COLOR,
            )
        }
        if (saved == null) {
            saveRow()
            UnderTestLine(controller)
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                VerdictBadge(saved.verdict)
                Text("Run ${controller.runs.size} of this session", modifier = Modifier.weight(1f))
            }
            shown.map { run.answers[it] }.forEach { q -> Text("${q.question} ${q.answerLabel ?: "-"}  (expected: ${q.expectedLabel})") }
            if (run.note.isNotBlank()) Text("Note: ${run.note}")
            saved.underTest?.let { Text("Under test: ${it.text}") }
            controller.savedTo?.let { Text("Report: $it", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall) }
            controller.saveError?.let { Text("Could not save the report: $it", color = MaterialTheme.colorScheme.error) }
            if (controller.platform.reports == null) Text("Reports are not saved on this platform yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        run.result?.problems?.takeIf { it.isNotEmpty() }?.let { problems ->
            var hidden by remember(run) { mutableStateOf(false) }
            if (!hidden) {
                DS.component.alert.error(
                    "${problems.size} problem${if (problems.size > 1) "s" else ""} in this run.",
                    onClose = { hidden = true },
                    primaryAction = AlertAction("See Problems", onClick = onProblems),
                )
            }
        }
        if (saved == null) {
            Column(if (scrollQuestions) Modifier.verticalScroll(rememberScrollState()) else Modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                shown.forEachIndexed { n, i ->
                    if (n > 0) HorizontalDivider(Modifier.padding(vertical = 4.dp))
                    QuestionRow(controller, run, i, if (many) "Question ${n + 1} of ${shown.size}: " else "", highlight = many)
                }
                OutlinedTextField(
                    value = run.note,
                    onValueChange = { run.note = it },
                    label = { Text(if (noteNeeded) "Note (required: describe what the app showed)" else "Note (optional)") },
                    isError = noteNeeded && run.note.isBlank(),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (!scrollQuestions) saveRow()
            }
        }
    }
}

@Composable
private fun QuestionRow(controller: TesterController, run: ActiveRun, index: Int, prefix: String, highlight: Boolean) {
    val q = run.answers[index]
    Text(
        prefix + q.question,
        style = MaterialTheme.typography.titleSmall,
        color = if (q.answer == null && highlight) WARNING_COLOR else Color.Unspecified,
    )
    Text("Expected: ${q.expectedLabel}", color = MaterialTheme.colorScheme.onSurfaceVariant)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        controller.outcomeDefinitions.forEach { d ->
            FilterChip(
                selected = q.answer == d.id,
                onClick = { controller.answer(run, index, d.id) },
                label = { Text(d.label, maxLines = 2) },
            )
        }
    }
}

/** Mid run questions (`ask_after`): the run waits here, the answers stay editable until Save. */
@Composable
private fun AskingDialog(controller: TesterController, run: ActiveRun, asking: PendingQuestions) {
    val indices = asking.outcomeIds.mapNotNull { id -> run.answers.indexOfFirst { it.id == id }.takeIf { it >= 0 } }
    val done = indices.all { run.answers[it].answer != null }
    AlertDialog(
        onDismissRequest = {},
        title = { Text("After ${run.scenario.taps.firstOrNull { run.scenario.tapId(it) == asking.tap }?.label ?: asking.tap}: what did the app show?") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                indices.forEachIndexed { n, i ->
                    if (n > 0) HorizontalDivider(Modifier.padding(vertical = 4.dp))
                    QuestionRow(controller, run, i, "", highlight = false)
                }
                Text("The run continues after Continue. Answer later continues now; answer in Answers before Save.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = { MainButton("Continue", onClick = run::continueAfterQuestions, enabled = done) },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                QuietButton("Stop run", onClick = controller::stop)
                if (!done) SecondButton("Answer later", onClick = run::continueAfterQuestions)
            }
        },
    )
}

@Composable
internal fun VerdictBadge(verdict: Verdict) {
    val color = when (verdict) {
        Verdict.PASS -> OK_COLOR
        Verdict.FAIL -> MaterialTheme.colorScheme.error
        Verdict.INCONCLUSIVE -> WARNING_COLOR
        Verdict.NOT_RUN -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(color = color, shape = MaterialTheme.shapes.small) {
        Text(verdict.text, color = Color.White, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp))
    }
}

internal val RunMode.label get() = when (this) {
    RunMode.AUTO -> "Auto"
    RunMode.STEP -> "Step"
    RunMode.BREAKPOINTS -> "Breakpoints"
}

/** Auto, Step or Breakpoints (06-ui-ux.md section 2.6). */
@Composable
private fun ModeSelector(controller: TesterController) {
    var hintShown by remember { mutableStateOf(false) }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), itemVerticalAlignment = Alignment.CenterVertically) {
        Text("Mode")
        RunMode.entries.forEach { m ->
            FilterChip(selected = controller.mode == m, onClick = { controller.mode = m; if (m == RunMode.STEP) hintShown = true }, label = { Text(m.label) })
        }
        if (controller.mode == RunMode.BREAKPOINTS) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Switch(checked = controller.breakOnDeviation, onCheckedChange = { controller.breakOnDeviation = it })
                Text("Also pause after a deviation", softWrap = false)
            }
        }
    }
    if (controller.mode == RunMode.BREAKPOINTS) {
        Text("Pauses at the steps marked with a dot in the flow below (click a step to set one).", color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    if (hintShown && controller.mode == RunMode.STEP) {
        Text(
            "Step mode pauses before every command. Some phones end the NFC session after a few seconds of silence " +
                "(the iPhone after about 3 s, an Android phone after about 5 s), so keep pauses short.",
            color = WARNING_COLOR,
        )
    }
}

/** Shown instead of the status banner while the run waits before a command. */
@Composable
private fun PauseBar(controller: TesterController, pending: PendingPause) {
    var pausedMs by remember(pending) { mutableStateOf(0L) }
    var editing by remember(pending) { mutableStateOf(false) }
    LaunchedEffect(pending) {
        while (true) {
            pausedMs = pending.since.elapsedNow().inWholeMilliseconds
            delay(200)
        }
    }
    Surface(color = MANUAL_COLOR.copy(alpha = 0.15f), shape = MaterialTheme.shapes.small, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("PAUSED before ${pending.command.label}", style = MaterialTheme.typography.titleMedium)
            Text(
                "Silence ${pausedMs / 100 / 10.0} s" + if (pausedMs > 2500) "  (an iPhone ends the session after about 3 s)" else "",
                color = if (pausedMs > 2500) WARNING_COLOR else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(pending.command.apdu.toHex().spaced(), fontFamily = FontFamily.Monospace)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MainButton("Send", onClick = { controller.decide(PauseDecision.Send) })
                SecondButton("Edit and send", onClick = { editing = true })
                SecondButton("Skip", onClick = { controller.decide(PauseDecision.Skip) })
                SecondButton("Continue", onClick = { controller.decide(PauseDecision.Continue) })
                QuietButton("Stop", onClick = { controller.decide(PauseDecision.Stop) })
            }
        }
    }
    if (editing) {
        CommandEditor(pending.command, onDismiss = { editing = false }) { apdu ->
            editing = false
            controller.decide(PauseDecision.SendEdited(apdu))
        }
    }
}

/** "Edit and send": the DOL values one by one, or the whole command in hex. Lc is recalculated. */
@Composable
private fun CommandEditor(command: PausedCommand, onDismiss: () -> Unit, onSend: (ByteArray) -> Unit) {
    val dol = command.dol
    val original = DolEdit.data(command.apdu)
    val parts = remember(command) { dol?.let { Dol.split(it, original) }.orEmpty() }
    val values = remember(command) { mutableStateListOf<String>().apply { addAll(parts.map { it.second.toHex() }) } }
    var raw by remember(command) { mutableStateOf<String?>(null) }
    val fromDol: ByteArray? = if (dol == null) null else runCatching {
        var data = original
        parts.forEachIndexed { i, (entry, _) -> data = DolEdit.replace(dol, data, entry.tag, values[i].filterNot { it.isWhitespace() }.hexToBytes()) }
        DolEdit.rebuild(command.apdu, data)
    }.getOrNull()
    val check = ApduInput.check(raw ?: (fromDol ?: command.apdu).toHex())
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit ${command.label}") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (dol != null && raw == null) {
                    Text("Values the card asked for. Amounts are digits: 000000002500 is 25.00.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    parts.forEachIndexed { i, (entry, _) ->
                        val bytes = values[i].filterNot { it.isWhitespace() }.hexToBytesOrNull()
                        OutlinedTextField(
                            value = values[i],
                            onValueChange = { values[i] = it },
                            label = { Text("${entry.tagHex} ${TagDictionary.nameOf(entry.tag)} (${entry.length})") },
                            supportingText = { Text(bytes?.let { ValueFormat.text(entry.tag, it) ?: command.dolSources?.get(entry.tagHex) ?: "" } ?: "not hex") },
                            isError = bytes == null,
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                        )
                    }
                    QuietButton("Edit the whole command in hex instead", onClick = { raw = (fromDol ?: command.apdu).toHex() })
                } else {
                    OutlinedTextField(
                        value = raw ?: command.apdu.toHex(),
                        onValueChange = { raw = it },
                        label = { Text("Command (hex)") },
                        textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                    )
                }
                when (check) {
                    is ApduInput.Check.Ok -> Text("Will send: ${check.apdu.toHex().spaced()}", fontFamily = FontFamily.Monospace)
                    is ApduInput.Check.Bad -> Text(check.reason, color = MaterialTheme.colorScheme.error)
                }
                Text("Sending an edited command marks the run modified (verdict INCONCLUSIVE).", color = MANUAL_COLOR)
            }
        },
        confirmButton = {
            MainButton("Send", enabled = check is ApduInput.Check.Ok, onClick = { (check as? ApduInput.Check.Ok)?.let { onSend(it.apdu) } })
        },
        dismissButton = { QuietButton("Cancel", onClick = onDismiss) },
    )
}

/** APDU console (06-ui-ux.md section 2.7): builders, hex input with checks, history. */
@Composable
internal fun ConsolePanel(controller: TesterController, events: List<TraceEntry>, enabled: Boolean, hint: String) {
    var open by remember { mutableStateOf(true) }
    var text by remember { mutableStateOf("") }
    var historyAt by remember { mutableStateOf<Int?>(null) }
    val builders = remember(events.size) { ConsoleBuilders.all(ConsoleBuilders.card(events)) }
    val check = ApduInput.check(text)
    fun send() {
        (check as? ApduInput.Check.Ok)?.let { controller.sendConsole(it.apdu); historyAt = null }
    }
    fun recall(step: Int) {
        val h = controller.history
        if (h.isEmpty()) return
        val next = ((historyAt ?: h.size) + step).coerceIn(0, h.size)
        historyAt = next.takeIf { it < h.size }
        text = h.getOrNull(next)?.spaced() ?: ""
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("APDU console", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            QuietButton(if (open) "Hide" else "Show", onClick = { open = !open })
        }
        if (!open) return@Column
        Text(hint, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            builders.forEach { b -> AssistChip(onClick = { text = b.apdu.toHex().spaced() }, label = { Text(b.label) }) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                placeholder = { Text("00 A4 04 00 0E 32 50 41 59 ...") },
                isError = text.isNotBlank() && check is ApduInput.Check.Bad,
                supportingText = { Text(if (text.isBlank()) "Up and down arrows recall history" else (check as? ApduInput.Check.Bad)?.reason ?: CommandNames.nameOf((check as ApduInput.Check.Ok).apdu)) },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                modifier = Modifier.weight(1f).onPreviewKeyEvent { e ->
                    if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    when (e.key) {
                        Key.DirectionUp -> { recall(-1); true }
                        Key.DirectionDown -> { recall(1); true }
                        Key.Enter -> { send(); true }
                        else -> false
                    }
                },
            )
            MainButton(if (controller.consoleBusy) "Sending" else "Send", enabled = enabled && !controller.consoleBusy && check is ApduInput.Check.Ok, onClick = ::send)
        }
        controller.consoleError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    }
}

/** Heading above a pane, so each part of the screen says what it is. */
@Composable
internal fun PaneTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(start = 16.dp, top = 8.dp))
}

internal fun saveReady(controller: TesterController, run: ActiveRun): Boolean =
    run.relevant.all { run.answers[it].answer != null } && !(controller.noteRequired(run) && run.note.isBlank())

/** Tester facing wording for a reader capability. */
internal val Capability.plain: String
    get() = when (this) {
        Capability.TRANSMIT -> "send commands"
        Capability.PRESENCE_WITHOUT_APDU -> "see the phone being lifted without sending commands"
        Capability.FIELD_CONTROL -> "switch the NFC field off and on"
        Capability.READER_IDLE -> "stay silent while the phone is on it"
        Capability.FIRMWARE_INFO -> "report its firmware"
        Capability.ESCAPE_COMMANDS -> "accept reader specific commands"
    }

private enum class RunTab { SCENARIO, ANSWERS, COMMUNICATION, PROBLEMS, SNAPSHOTS, PHONE_LOG }
