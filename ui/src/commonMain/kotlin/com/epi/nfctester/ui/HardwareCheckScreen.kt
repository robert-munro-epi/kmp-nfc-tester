package com.epi.nfctester.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.epi.nfctester.transport.TunableReader
import com.epi.nfctester.transport.fake.FakeTransport

/** Hardware check screen: run before testing a new phone, reader or position. Also hosts the range test. */
@Composable
internal fun HardwareCheckScreen(controller: TesterController) {
    var rangeMode by rememberSaveable { mutableStateOf(false) }
    val transport = controller.transport
    // Leaving the section frees the reader for scenarios.
    DisposableEffect(controller) {
        onDispose {
            controller.range.stop()
            if (controller.check.running) controller.check.cancel()
        }
    }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp).widthIn(max = 900.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Hardware check", style = MaterialTheme.typography.headlineSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = !rangeMode, enabled = !controller.checking,
                onClick = { rangeMode = false }, label = { Text("Step-by-step check") },
            )
            FilterChip(
                selected = rangeMode, enabled = !controller.checking,
                onClick = { rangeMode = true }, label = { Text("Range test") },
            )
        }
        val blocker = when {
            controller.running -> "A scenario is running"
            transport == null || controller.connecting -> "Connecting to the reader"
            controller.deviceError != null -> controller.deviceError
            else -> null
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp), itemVerticalAlignment = Alignment.CenterVertically) {
            if (transport is FakeTransport && controller.checking) {
                SecondButton("Place phone", onClick = transport::place)
                SecondButton("Lift phone", onClick = transport::lift)
            }
            blocker?.let { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        if (rangeMode) RangeView(controller, blocker) else StepCheck(controller, blocker)
    }
}

@Composable
private fun StepCheck(controller: TesterController, blocker: String?) {
    val check = controller.check
    val transport = controller.transport
    @Suppress("DEPRECATION") val clipboard = LocalClipboardManager.current
    Text(
        "Checks the link with the phone under test: detection, $COMMANDS_TEXT, a few seconds of silence, lift detection without commands and a second tap. " +
            "Run it with each new phone, reader or position. Unlock the phone and open the wallet first.",
    )
    TopBarContent(
        pageText = { "$COMMANDS_TEXT\n" + check.lines.joinToString("\n") { "${it.title} ${it.detail}" } },
        actions = if (check.running) {
            listOf(
                BarAction("Skip wait", enabled = check.remaining != null, icon = BarIcons.SkipNext, onClick = check::skip),
                BarAction("Stop", primary = true, icon = BarIcons.Stop, onClick = check::cancel),
            )
        } else {
            listOfNotNull(
                BarAction(if (check.lines.isEmpty()) "Start" else "Run again", enabled = blocker == null, primary = true, icon = if (check.lines.isEmpty()) BarIcons.Play else BarIcons.Reload) { transport?.let { controller.startCheck() } },
                BarAction("Copy result", icon = BarIcons.Copy) { clipboard.setText(AnnotatedString(check.report(controller.platform, transport))) }.takeIf { check.lines.isNotEmpty() },
                controller.platform.share?.let { share ->
                    BarAction("Share", icon = BarIcons.Share) { share("Hardware check", check.report(controller.platform, transport)) }
                }?.takeIf { check.lines.isNotEmpty() },
            )
        },
    )
    check.prompt?.let { p ->
        Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                Text(p, style = MaterialTheme.typography.titleMedium)
                check.remaining?.let { Text("${it.inWholeSeconds} s left") }
            }
        }
    }
    check.lines.forEach { line ->
        FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(line.status.name, color = line.status.color(), fontWeight = FontWeight.SemiBold, modifier = Modifier.width(56.dp))
            Text(line.title, fontWeight = FontWeight.SemiBold, modifier = Modifier.width(200.dp))
            Text(line.detail)
        }
    }
}

@Composable
private fun RangeView(controller: TesterController, blocker: String?) {
    val range = controller.range
    val transport = controller.transport
    val s = range.stats
    Text(
        "Sends SELECT PPSE in a loop and shows how well the link holds. The field strength itself cannot be read, so the meter combines " +
            "the share of answered commands and the response time. Move the phone further away or off-centre to find the edge of the range, " +
            "then change a setting and compare.",
    )
    TopBarContent(
        pageText = { "SELECT PPSE" },
        actions = if (range.running) {
            listOf(
                BarAction("Reset numbers", icon = BarIcons.Reload, onClick = range::reset),
                BarAction("Stop", primary = true, icon = BarIcons.Stop, onClick = range::stop),
            )
        } else {
            listOf(BarAction("Start", enabled = blocker == null && !controller.check.running, primary = true, icon = BarIcons.Play) { controller.startRange() })
        },
    )
    val color = when (s.level) {
        RangeTest.Level.STRONG -> OK_COLOR
        RangeTest.Level.OK -> MaterialTheme.colorScheme.primary
        RangeTest.Level.WEAK -> WARNING_COLOR
        RangeTest.Level.NONE -> MaterialTheme.colorScheme.error
    }
    Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(if (range.running) s.level.label else "Not running", style = MaterialTheme.typography.headlineMedium, color = if (range.running) color else MaterialTheme.colorScheme.onSurfaceVariant)
                if (range.running && s.linkUp) Text("${(s.score * 100).toInt()} %", style = MaterialTheme.typography.titleMedium)
            }
            LinearProgressIndicator(
                progress = { s.score.toFloat() },
                color = color,
                modifier = Modifier.fillMaxWidth().height(16.dp),
                drawStopIndicator = {},
            )
            range.message?.let { Text(it) }
        }
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(24.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Stat("Answered (last ${RangeTest.WINDOW})", "${(s.recentRate * 100).toInt()} %")
        Stat("Response", s.lastMs?.let { "$it ms (average ${s.averageMs ?: "-"} ms)" } ?: "-")
        Stat("Sent / answered", "${s.sent} / ${s.answered}")
        Stat("Drops", s.drops.toString())
        Stat("Link up for", seconds(s.uptimeMs))
        Stat("Longest", seconds(s.longestUptimeMs))
        Stat("Found again after", s.lastReconnectMs?.let(::seconds) ?: "-")
        Stat("Last SW", s.lastSw ?: "-")
    }
    Text("Pause between commands", style = MaterialTheme.typography.titleSmall)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        RangeTest.INTERVALS.forEach { ms ->
            FilterChip(selected = range.intervalMs == ms, onClick = { range.intervalMs = ms }, label = { Text(if (ms == 0L) "None" else "$ms ms") })
        }
    }
    (transport as? TunableReader)?.tunings?.forEach { tuning ->
        var current by remember(tuning) { mutableStateOf(tuning.current()) }
        Text(tuning.label, style = MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            tuning.options.forEach { (id, label) ->
                FilterChip(
                    selected = current == id,
                    onClick = {
                        tuning.set(id)
                        current = tuning.current()
                        range.reset()
                    },
                    label = { Text(label) },
                )
            }
        }
    }
    if (transport is TunableReader) {
        Text(
            "Changing a reader setting restarts polling, so the phone is found again. Settings last until the app restarts and also apply to scenarios.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun Stat(label: String, value: String) {
    Column {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.titleMedium)
    }
}

private fun seconds(ms: Long) = "${ms / 100 / 10.0} s"

private const val COMMANDS_TEXT = "10 SELECT PPSE in a row"

@Composable
private fun HardwareCheck.Status.color() = when (this) {
    HardwareCheck.Status.OK -> OK_COLOR
    HardwareCheck.Status.WARN -> WARNING_COLOR
    HardwareCheck.Status.FAIL -> MaterialTheme.colorScheme.error
    else -> MaterialTheme.colorScheme.onSurfaceVariant
}
