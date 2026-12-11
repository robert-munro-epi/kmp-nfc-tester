package com.epi.nfctester.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FilterChip
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import com.epi.nfctester.scenario.StepOp
import com.epi.nfctester.scenario.run.ScenarioRunner
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.epi.nfctester.scenario.FlowItem
import com.epi.nfctester.scenario.IntOrParam
import com.epi.nfctester.scenario.MessageItem
import com.epi.nfctester.scenario.Scenario
import com.epi.nfctester.scenario.ScenarioStatus
import com.epi.nfctester.scenario.Severity
import com.epi.nfctester.scenario.TapItem
import com.epi.nfctester.scenario.WaitItem
import com.epi.nfctester.scenario.errors
import com.epi.nfctester.scenario.warnings

/** Root composable shared by the desktop and Android apps: scenario list, detail and run view. */
@Composable
fun NfcTesterApp(platform: PlatformInfo) {
    val scope = rememberCoroutineScope()
    val controller = remember(platform) { TesterController(platform, scope) }
    DisposableEffect(controller) { onDispose { controller.transport?.close() } }
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme()) {
        Surface(Modifier.fillMaxSize()) {
            MainScreen(controller)
        }
    }
}

private enum class Section(val label: String) { SCENARIOS("Scenarios"), CONSOLE("Console"), REPORTS("Reports") }

@Composable
private fun MainScreen(controller: TesterController) {
    val platform = controller.platform
    var section by rememberSaveable { mutableStateOf(Section.SCENARIOS) }
    var sessionOpen by remember { mutableStateOf(false) }

    if (sessionOpen) SessionDialog(controller) { sessionOpen = false }

    Scaffold(
        topBar = {
            Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
                FlowRow(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "NFC Payment Tester  ·  ${platform.name}",
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.padding(end = 8.dp),
                    )
                    Section.entries.forEach { s ->
                        FilterChip(selected = s == section, onClick = { section = s }, label = { Text(s.label) })
                    }
                    Spacer(Modifier.weight(1f))
                    DeviceChip(controller) { sessionOpen = true }
                }
            }
        },
    ) { padding ->
        Box(Modifier.padding(padding).fillMaxSize()) {
            when (section) {
                Section.SCENARIOS -> ScenarioScreen(controller)
                Section.CONSOLE -> ConsoleScreen(controller)
                Section.REPORTS -> ReportsScreen(controller)
            }
        }
    }
}

@Composable
private fun ScenarioScreen(controller: TesterController) {
    val platform = controller.platform
    val entries = remember(platform) { ScenarioCatalog.bundled(platform) }
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    val current = entries.firstOrNull { it.fileName == selected }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= 840.dp
        if (wide) {
            Row(Modifier.fillMaxSize()) {
                ScenarioList(controller, entries, selected, Modifier.width(380.dp).fillMaxHeight()) { selected = it }
                VerticalDivider()
                Box(Modifier.weight(1f).fillMaxHeight()) {
                    if (current != null) EntryDetail(controller, current, onBack = null) else Hint("Pick a scenario")
                }
            }
        } else if (current != null) {
            EntryDetail(controller, current, onBack = { selected = null })
        } else {
            ScenarioList(controller, entries, selected, Modifier.fillMaxSize()) { selected = it }
        }
    }
}

@Composable
private fun Hint(text: String) = Box(Modifier.fillMaxSize().padding(24.dp)) {
    Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun ScenarioList(controller: TesterController, entries: List<CatalogEntry>, selected: String?, modifier: Modifier, onSelect: (String) -> Unit) {
    LazyColumn(modifier) {
        items(entries, key = { it.fileName }) { entry ->
            val colors = if (entry.fileName == selected) {
                ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
            } else {
                ListItemDefaults.colors()
            }
            when (entry) {
                is CatalogEntry.Valid -> ListItem(
                    colors = colors,
                    modifier = Modifier.clickable { onSelect(entry.fileName) },
                    leadingContent = { Text(entry.scenario.number.toString().padStart(2, '0'), fontFamily = FontFamily.Monospace) },
                    headlineContent = { Text(entry.scenario.title) },
                    supportingContent = { Text(listOfNotNull(entry.scenario.status.label, entry.findingSummary()).joinToString("  ·  ")) },
                    trailingContent = { ScenarioBadges(controller, entry) },
                )
                is CatalogEntry.Broken -> ListItem(
                    colors = colors,
                    modifier = Modifier.clickable { onSelect(entry.fileName) },
                    headlineContent = { Text(entry.fileName) },
                    supportingContent = { Text("Cannot be loaded", color = MaterialTheme.colorScheme.error) },
                )
            }
            HorizontalDivider()
        }
    }
}

private val ScenarioStatus.label get() = when (this) {
    ScenarioStatus.CONFIRMED -> "Seen on a phone"
    ScenarioStatus.UNCONFIRMED -> "Not yet confirmed"
    ScenarioStatus.DISABLED -> "Disabled"
}

private fun CatalogEntry.Valid.findingSummary(): String? {
    val e = issues.errors.size
    val w = issues.warnings.size
    return listOfNotNull(
        if (e > 0) "$e error${if (e > 1) "s" else ""}" else null,
        if (w > 0) "$w warning${if (w > 1) "s" else ""}" else null,
    ).joinToString(", ").ifEmpty { null }
}

/** Validation, plus this session's latest verdict (or "running") for the scenario. */
@Composable
private fun ScenarioBadges(controller: TesterController, entry: CatalogEntry.Valid) {
    val id = entry.scenario.id
    val active = controller.active?.takeIf { it.scenario.id == id }
    val last = controller.runs.lastOrNull { it.scenario.id == id }
    Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        when {
            active != null && active.result == null -> Text("RUNNING", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
            active != null && active.saved == null -> Text("TO SAVE", color = WARNING_COLOR, fontWeight = FontWeight.SemiBold)
            last != null -> VerdictBadge(last.verdict)
        }
        ValidationBadge(entry)
    }
}

@Composable
private fun ValidationBadge(entry: CatalogEntry.Valid) {
    val (text, color) = when {
        entry.issues.errors.isNotEmpty() -> "Invalid" to MaterialTheme.colorScheme.error
        entry.issues.warnings.isNotEmpty() -> "Check" to WARNING_COLOR
        else -> "OK" to OK_COLOR
    }
    Text(text, color = color, fontWeight = FontWeight.SemiBold)
}

internal val OK_COLOR = Color(0xFF2E7D32)
internal val WARNING_COLOR = Color(0xFFB26A00)

@Composable
private fun EntryDetail(controller: TesterController, entry: CatalogEntry, onBack: (() -> Unit)?) {
    val run = controller.active
    if (entry is CatalogEntry.Valid && run != null && run.scenario.id == entry.scenario.id) {
        RunPanel(controller, run, onBack)
        return
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (onBack != null) TextButton(onClick = onBack) { Text("Back") }
        when (entry) {
            is CatalogEntry.Broken -> {
                Text(entry.fileName, style = MaterialTheme.typography.headlineSmall)
                Text(entry.error, color = MaterialTheme.colorScheme.error, fontFamily = FontFamily.Monospace)
            }
            is CatalogEntry.Valid -> ScenarioDetail(controller, entry)
        }
    }
}

@Composable
private fun ScenarioDetail(controller: TesterController, entry: CatalogEntry.Valid) {
    val s = entry.scenario
    Text("${s.number.toString().padStart(2, '0')}  ${s.title}", style = MaterialTheme.typography.headlineSmall)
    Text(s.summary)
    s.notes?.let { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    StartPanel(controller, entry)

    SectionTitle("Expected")
    s.outcomes.forEach { Text("${it.question}  →  ${it.expected}") }

    SectionTitle("Needs")
    if (entry.capabilities.isEmpty()) Text("Nothing from the reader: it stays idle")
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        entry.capabilities.forEach { c ->
            AssistChip(onClick = {}, label = { Text(c.capability.name + if (c.optional) " (optional)" else "") })
        }
    }

    if (entry.issues.isNotEmpty()) {
        SectionTitle("Validation")
        entry.issues.forEach { issue ->
            Text(
                "${if (issue.severity == Severity.ERROR) "Error" else "Warning"} ${issue.rule}  ${issue.path}: ${issue.message}",
                color = if (issue.severity == Severity.ERROR) MaterialTheme.colorScheme.error else WARNING_COLOR,
            )
        }
    }

    SectionTitle("Flow")
    Text(
        "Click the dot before a command to pause there in Breakpoints mode (for this session only).",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    s.flow.forEach { FlowItemRow(controller, s, it) }
}

@Composable
private fun SectionTitle(title: String) {
    Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
}

@Composable
private fun FlowItemRow(controller: TesterController, scenario: Scenario, item: FlowItem) {
    when (item) {
        is TapItem -> {
            val tapIndex = scenario.taps.indexOf(item)
            Text(item.label ?: "Tap ${tapIndex + 1}", fontWeight = FontWeight.SemiBold)
            item.steps.forEachIndexed { stepIndex, step ->
                val extra = listOfNotNull(
                    step.repeat?.let { "×$it" },
                    step.delayBeforeMs?.let { "after ${it.text()} ms" },
                    step.expect?.sw?.let { "expect ${it.joinToString("/")}" },
                    step.expect?.cryptogram?.let { "cryptogram $it" },
                    step.expect?.walletFlags?.joinToString(),
                ).joinToString("  ")
                val key = ScenarioRunner.stepKey(tapIndex, stepIndex, step)
                val canBreak = step.op != StepOp.FIELD_OFF && step.op != StepOp.SEND_UNTIL_LIFT
                val set = step.breakpoint == true || key in controller.breakpoints[scenario.id].orEmpty()
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(20.dp).then(
                            if (canBreak) Modifier.clickable { controller.toggleBreakpoint(scenario.id, key) } else Modifier,
                        ),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (canBreak) {
                            Box(
                                Modifier.size(10.dp).clip(CircleShape).background(
                                    if (set) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outlineVariant,
                                ),
                            )
                        }
                    }
                    Text("  ${step.displayLabel}  $extra", fontFamily = FontFamily.Monospace, modifier = Modifier.fillMaxWidth())
                }
            }
            Text("    then: ${item.end.name.lowercase()}", fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        is WaitItem -> Text("Wait ${item.durationMs.text()} ms${if (item.critical) " (critical)" else ""}  ${item.label ?: ""}")
        is MessageItem -> Text("Message: ${item.text}")
    }
}

private fun IntOrParam.text() = when (this) {
    is IntOrParam.Value -> value.toString()
    is IntOrParam.Ref -> "\${$paramId}"
}
