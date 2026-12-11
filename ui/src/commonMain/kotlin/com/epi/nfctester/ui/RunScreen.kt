package com.epi.nfctester.ui

import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
internal fun StartPanel(controller: TesterController, entry: CatalogEntry.Valid) {
    val s = entry.scenario
    val texts = remember(s.id) { mutableStateMapOf<String, String>().apply { s.parameters.forEach { put(it.id, it.default?.contentOrNull ?: "") } } }
    val values = s.parameters.associate { it.id to controller.parseParameter(it, texts[it.id] ?: "") }
    val transport = controller.transport
    val missing = entry.capabilities.filter { !it.optional && transport != null && it.capability !in transport.capabilities }
    val blocker = when {
        controller.running -> "Another run is in progress"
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
            if (missing.isNotEmpty()) {
                Text(
                    "This reader cannot do ${missing.joinToString { it.capability.name }}. The run notes where it falls back.",
                    color = WARNING_COLOR,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Button(enabled = blocker == null, onClick = {
                    @Suppress("UNCHECKED_CAST")
                    controller.start(s, values as Map<String, JsonPrimitive>)
                }) { Text("Start") }
                blocker?.let { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
        }
    }
}

/** A run in progress or just finished: status, live timeline, then the tester's answers. */
@Composable
internal fun RunPanel(controller: TesterController, run: ActiveRun, onBack: (() -> Unit)?) {
    val status by run.runner.status.collectAsState()
    val events by run.runner.recorder.events.collectAsState()
    val result = run.result

    Column(Modifier.fillMaxSize()) {
        Column(Modifier.padding(horizontal = 24.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (onBack != null && result != null) TextButton(onClick = onBack) { Text("Back") }
                Text(
                    "${run.scenario.number.toString().padStart(2, '0')}  ${run.scenario.title}",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f),
                )
                if (run.mode != RunMode.AUTO) Text(run.mode.label + "  ", color = MANUAL_COLOR)
                if (result?.modified == true) Text("modified  ", color = MANUAL_COLOR, fontWeight = FontWeight.SemiBold)
                if (result == null) {
                    OutlinedButton(enabled = status.skippable, onClick = controller::skip) { Text("Skip") }
                    Spacer(Modifier.width(8.dp))
                    Button(onClick = controller::stop) { Text("Stop") }
                } else {
                    TextButton(onClick = controller::close) { Text("Close") }
                }
            }
            val pending = run.pending
            if (pending != null) PauseBar(controller, pending) else StatusBanner(status)
            DemoControls(controller)
        }
        if (result != null) {
            HorizontalDivider()
            OutcomePanel(controller, run, Modifier.heightIn(max = 420.dp))
        }
        HorizontalDivider()
        TraceView(events, Modifier.weight(1f))
        if (run.mode != RunMode.AUTO && result == null) {
            HorizontalDivider()
            ConsolePanel(controller, events, enabled = run.pending != null, hint = "Commands sent here go into this run and mark it modified.")
        }
    }

    run.pendingAck?.let { ack ->
        val text = (status as? RunnerStatus.Message)?.text ?: ""
        AlertDialog(
            onDismissRequest = {},
            confirmButton = { Button(onClick = { ack.complete(Unit) }) { Text("Continue") } },
            text = { Text(text) },
        )
    }
}

@Composable
private fun StatusBanner(status: RunnerStatus) {
    val (text, progress) = when (status) {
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
    }
    val container = when (status) {
        is RunnerStatus.Finished -> MaterialTheme.colorScheme.surfaceVariant
        is RunnerStatus.Lifting, is RunnerStatus.SendingUntilLift -> MaterialTheme.colorScheme.tertiaryContainer
        else -> MaterialTheme.colorScheme.primaryContainer
    }
    Surface(color = container, shape = MaterialTheme.shapes.small, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(text, style = MaterialTheme.typography.titleMedium)
            progress?.let { LinearProgressIndicator(progress = { it }, modifier = Modifier.fillMaxWidth()) }
        }
    }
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
        OutlinedButton(onClick = fake::place, enabled = !present) { Text("Place") }
        OutlinedButton(onClick = fake::lift, enabled = present) { Text("Lift") }
        Switch(checked = controller.autoPhone, onCheckedChange = { controller.autoPhone = it })
        Text("Automatic")
    }
}

/**
 * After a run, above the timeline: Save (or the verdict once saved) first, then what the app showed and a note
 * (01-product-spec.md section 5). After saving only the answers stay, so the timeline gets the room.
 */
@Composable
private fun OutcomePanel(controller: TesterController, run: ActiveRun, modifier: Modifier) {
    val saved = run.saved
    val noteNeeded = controller.noteRequired(run)
    Column(modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (saved == null) {
            val ready = run.answers.all { it.answer != null } && !(noteNeeded && run.note.isBlank())
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Button(enabled = ready, onClick = { controller.save(run) }) { Text(if (controller.platform.reports != null) "Save to report" else "Save") }
                Text(
                    when {
                        run.answers.any { it.answer == null } -> "Answer what the app showed below, then save"
                        !ready -> "Add a note describing what the app showed"
                        else -> "Ready to save"
                    },
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                VerdictBadge(saved.verdict)
                Text("Run ${controller.runs.size} of this session", modifier = Modifier.weight(1f))
            }
            run.answers.forEach { q -> Text("${q.question} ${q.answerLabel ?: "-"}  (expected: ${q.expectedLabel})") }
            if (run.note.isNotBlank()) Text("Note: ${run.note}")
            controller.savedTo?.let { Text("Report: $it", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall) }
            controller.saveError?.let { Text("Could not save the report: $it", color = MaterialTheme.colorScheme.error) }
            if (controller.platform.reports == null) Text("Reports are not saved on this platform yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        run.result?.problems?.takeIf { it.isNotEmpty() }?.let { problems ->
            Text("Problems", style = MaterialTheme.typography.titleSmall)
            problems.forEach { Text(it, color = MaterialTheme.colorScheme.error) }
        }
        if (saved == null) {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                run.answers.forEachIndexed { i, q ->
                    Text(q.question, style = MaterialTheme.typography.titleSmall)
                    Text("Expected: ${q.expectedLabel}", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        controller.outcomeDefinitions.forEach { d ->
                            FilterChip(
                                selected = q.answer == d.id,
                                onClick = { controller.answer(run, i, d.id) },
                                label = { Text(d.label, maxLines = 2) },
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = run.note,
                    onValueChange = { run.note = it },
                    label = { Text(if (noteNeeded) "Note (required: describe what the app showed)" else "Note (optional)") },
                    isError = noteNeeded && run.note.isBlank(),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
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
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("Mode")
        RunMode.entries.forEach { m ->
            FilterChip(selected = controller.mode == m, onClick = { controller.mode = m; if (m == RunMode.STEP) hintShown = true }, label = { Text(m.label) })
        }
        if (controller.mode == RunMode.BREAKPOINTS) {
            Switch(checked = controller.breakOnDeviation, onCheckedChange = { controller.breakOnDeviation = it })
            Text("also after a deviation")
        }
    }
    if (controller.mode == RunMode.BREAKPOINTS) {
        Text("Pauses at the steps marked with a dot in the flow below (click a step to set one).", color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    if (hintShown && controller.mode == RunMode.STEP) {
        Text(
            "Step mode pauses before every command. Some phones end the NFC session after a few seconds of silence " +
                "(the iPhone after about 3 s), so this suits cards and Android phones best.",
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
                Button(onClick = { controller.decide(PauseDecision.Send) }) { Text("Send") }
                OutlinedButton(onClick = { editing = true }) { Text("Edit and send") }
                OutlinedButton(onClick = { controller.decide(PauseDecision.Skip) }) { Text("Skip") }
                OutlinedButton(onClick = { controller.decide(PauseDecision.Continue) }) { Text("Continue") }
                TextButton(onClick = { controller.decide(PauseDecision.Stop) }) { Text("Stop") }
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
                    TextButton(onClick = { raw = (fromDol ?: command.apdu).toHex() }) { Text("Edit the whole command in hex instead") }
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
            Button(enabled = check is ApduInput.Check.Ok, onClick = { (check as? ApduInput.Check.Ok)?.let { onSend(it.apdu) } }) { Text("Send") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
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
            TextButton(onClick = { open = !open }) { Text(if (open) "Hide" else "Show") }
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
            Button(enabled = enabled && !controller.consoleBusy && check is ApduInput.Check.Ok, onClick = ::send) { Text(if (controller.consoleBusy) "Sending" else "Send") }
        }
        controller.consoleError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    }
}
