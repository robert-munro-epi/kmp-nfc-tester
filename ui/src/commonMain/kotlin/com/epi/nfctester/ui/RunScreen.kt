package com.epi.nfctester.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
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
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.epi.nfctester.emv.decode.ResponseSummary
import com.epi.nfctester.emv.dictionary.StatusWords
import com.epi.nfctester.emv.hexToBytes
import com.epi.nfctester.scenario.run.RunnerStatus
import com.epi.nfctester.trace.LiftResult
import com.epi.nfctester.trace.TraceEntry
import com.epi.nfctester.trace.TraceEvent
import com.epi.nfctester.trace.Verdict
import com.epi.nfctester.transport.fake.FakeTransport
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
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
                if (result == null) {
                    OutlinedButton(enabled = status.skippable, onClick = controller::skip) { Text("Skip") }
                    Spacer(Modifier.width(8.dp))
                    Button(onClick = controller::stop) { Text("Stop") }
                } else {
                    TextButton(onClick = controller::close) { Text("Close") }
                }
            }
            StatusBanner(status)
            DemoControls(controller)
        }
        HorizontalDivider()
        Timeline(events, Modifier.weight(1f))
        if (result != null) {
            HorizontalDivider()
            OutcomePanel(controller, run, Modifier.heightIn(max = 420.dp))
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

/** Live list of trace events, newest at the bottom (06-ui-ux.md section 2.4). */
@Composable
internal fun Timeline(events: List<TraceEntry>, modifier: Modifier = Modifier) {
    val state = rememberLazyListState()
    LaunchedEffect(events.size) { if (events.isNotEmpty()) state.animateScrollToItem(events.size - 1) }
    var expanded by remember { mutableStateOf(setOf<Int>()) }
    if (events.isEmpty()) {
        Text("The communication shows here as it happens.", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = modifier.padding(24.dp))
        return
    }
    SelectionContainer(modifier) {
        LazyColumn(state = state, contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 8.dp)) {
            items(events, key = { it.seq }) { e ->
                val open = e.seq in expanded
                TimelineRow(e, open) { expanded = if (open) expanded - e.seq else expanded + e.seq }
            }
        }
    }
}

@Composable
private fun TimelineRow(entry: TraceEntry, open: Boolean, onToggle: () -> Unit) {
    val event = entry.event
    val time = "${(entry.t * 1000).toLong() / 1000}.${((entry.t * 1000).toLong() % 1000).toString().padStart(3, '0')}"
    val mono = FontFamily.Monospace
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val error = MaterialTheme.colorScheme.error
    val rowMod = Modifier.fillMaxWidth().let { if (event is TraceEvent.Apdu) it.clickable(onClick = onToggle) else it }
    if (event is TraceEvent.TapStarted) {
        Text(
            "${event.label}",
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.secondaryContainer).padding(horizontal = 24.dp, vertical = 6.dp),
        )
        return
    }
    Row(rowMod.padding(horizontal = 24.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(time, fontFamily = mono, color = muted, modifier = Modifier.width(64.dp))
        Column(Modifier.weight(1f)) {
            when (event) {
                is TraceEvent.Apdu -> {
                    val meaning = StatusWords.lookup(event.sw, ins = event.command.hexToBytesOrNull()?.getOrNull(1)?.toInt()?.and(0xFF))
                    val swText = event.sw.toString(16).uppercase().padStart(4, '0')
                    val ok = event.deviation == null
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(event.repeatIndex?.let { "${event.label} #$it" } ?: event.label, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                        Text("SW $swText", fontFamily = mono, color = if (event.sw == 0x9000) OK_COLOR else WARNING_COLOR)
                        Text("${event.durationMs.toLong()} ms", fontFamily = mono, color = muted)
                    }
                    Text(listOfNotNull(meaning.meaning, meaning.context, event.cryptogram?.let { "cryptogram $it" }, event.walletStatus).joinToString("  ·  "), color = muted)
                    summary(event)?.let { Text(it, color = muted) }
                    if (!ok) Text(event.deviation!!, color = error)
                    if (open) {
                        Text("C-APDU  ${event.command.spaced()}", fontFamily = mono)
                        Text("R-APDU  ${(event.response + event.sw.toString(16).uppercase().padStart(4, '0')).spaced()}", fontFamily = mono)
                        event.gapBeforeMs?.let { Text("gap before ${it.toLong()} ms", color = muted) }
                    }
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

private fun secsMs(ms: Double) = "${((ms / 100).toLong() / 10.0)} s"

private fun String.hexToBytesOrNull(): ByteArray? = runCatching { hexToBytes() }.getOrNull()

private fun String.spaced() = chunked(2).joinToString(" ")

private fun summary(e: TraceEvent.Apdu): String? {
    val c = e.command.hexToBytesOrNull() ?: return null
    val r = e.response.hexToBytesOrNull() ?: return null
    return ResponseSummary.of(c, r, e.sw)
}

/** After a run: what the app showed, a note, Save, then the verdict (01-product-spec.md section 5). */
@Composable
private fun OutcomePanel(controller: TesterController, run: ActiveRun, modifier: Modifier) {
    val saved = run.saved
    Column(modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        run.result?.problems?.takeIf { it.isNotEmpty() }?.let { problems ->
            Text("Problems", style = MaterialTheme.typography.titleSmall)
            problems.forEach { Text(it, color = MaterialTheme.colorScheme.error) }
        }
        run.answers.forEachIndexed { i, q ->
            Text(q.question, style = MaterialTheme.typography.titleSmall)
            Text("Expected: ${q.expectedLabel}", color = MaterialTheme.colorScheme.onSurfaceVariant)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                controller.outcomeDefinitions.forEach { d ->
                    FilterChip(
                        selected = q.answer == d.id,
                        enabled = saved == null,
                        onClick = { controller.answer(run, i, d.id) },
                        label = { Text(d.label, maxLines = 2) },
                    )
                }
            }
        }
        val noteNeeded = controller.noteRequired(run)
        OutlinedTextField(
            value = run.note,
            onValueChange = { run.note = it },
            enabled = saved == null,
            label = { Text(if (noteNeeded) "Note (required: describe what the app showed)" else "Note (optional)") },
            isError = noteNeeded && run.note.isBlank(),
            modifier = Modifier.fillMaxWidth(),
        )
        if (saved == null) {
            val ready = run.answers.all { it.answer != null } && !(noteNeeded && run.note.isBlank())
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Button(enabled = ready, onClick = { controller.save(run) }) { Text(if (controller.platform.reports != null) "Save to report" else "Save") }
                if (!ready) Text("Answer every question first", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                VerdictBadge(saved.verdict)
                Text("Run ${controller.runs.size} of this session")
            }
            controller.savedTo?.let { Text("Report: $it", color = MaterialTheme.colorScheme.onSurfaceVariant) }
            controller.saveError?.let { Text("Could not save the report: $it", color = MaterialTheme.colorScheme.error) }
            if (controller.platform.reports == null) Text("Reports are not saved on this platform yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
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
