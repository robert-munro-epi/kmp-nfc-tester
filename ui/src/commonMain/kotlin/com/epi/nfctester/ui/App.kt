package com.epi.nfctester.ui

import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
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
            ScenarioScreen(controller)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ScenarioScreen(controller: TesterController) {
    val platform = controller.platform
    val entries = remember(platform) { ScenarioCatalog.bundled(platform) }
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    var sessionOpen by remember { mutableStateOf(false) }
    val current = entries.firstOrNull { it.fileName == selected }

    if (sessionOpen) SessionDialog(controller) { sessionOpen = false }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("NFC Payment Tester  ·  ${platform.name}") },
                actions = { DeviceChip(controller) { sessionOpen = true } },
            )
        },
    ) { padding ->
        BoxWithConstraints(Modifier.padding(padding).fillMaxSize()) {
            val wide = maxWidth >= 840.dp
            if (wide) {
                Row(Modifier.fillMaxSize()) {
                    ScenarioList(entries, selected, Modifier.width(380.dp).fillMaxHeight()) { selected = it }
                    VerticalDivider()
                    Box(Modifier.weight(1f).fillMaxHeight()) {
                        if (current != null) EntryDetail(controller, current, onBack = null) else Hint("Pick a scenario")
                    }
                }
            } else if (current != null) {
                EntryDetail(controller, current, onBack = { selected = null })
            } else {
                ScenarioList(entries, selected, Modifier.fillMaxSize()) { selected = it }
            }
        }
    }
}

@Composable
private fun Hint(text: String) = Box(Modifier.fillMaxSize().padding(24.dp)) {
    Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun ScenarioList(entries: List<CatalogEntry>, selected: String?, modifier: Modifier, onSelect: (String) -> Unit) {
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
                    trailingContent = { ValidationBadge(entry) },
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

    Section("Expected")
    s.outcomes.forEach { Text("${it.question}  →  ${it.expected}") }

    Section("Needs")
    if (entry.capabilities.isEmpty()) Text("Nothing from the reader: it stays idle")
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        entry.capabilities.forEach { c ->
            AssistChip(onClick = {}, label = { Text(c.capability.name + if (c.optional) " (optional)" else "") })
        }
    }

    if (entry.issues.isNotEmpty()) {
        Section("Validation")
        entry.issues.forEach { issue ->
            Text(
                "${if (issue.severity == Severity.ERROR) "Error" else "Warning"} ${issue.rule}  ${issue.path}: ${issue.message}",
                color = if (issue.severity == Severity.ERROR) MaterialTheme.colorScheme.error else WARNING_COLOR,
            )
        }
    }

    Section("Flow")
    s.flow.forEach { FlowRow(s, it) }
}

@Composable
private fun Section(title: String) {
    Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
}

@Composable
private fun FlowRow(scenario: Scenario, item: FlowItem) {
    when (item) {
        is TapItem -> {
            Text(item.label ?: "Tap ${scenario.taps.indexOf(item) + 1}", fontWeight = FontWeight.SemiBold)
            item.steps.forEach { step ->
                val extra = listOfNotNull(
                    step.repeat?.let { "×$it" },
                    step.delayBeforeMs?.let { "after ${it.text()} ms" },
                    step.expect?.sw?.let { "expect ${it.joinToString("/")}" },
                    step.expect?.cryptogram?.let { "cryptogram $it" },
                    step.expect?.walletFlags?.joinToString(),
                ).joinToString("  ")
                Text("    ${step.displayLabel}  $extra", fontFamily = FontFamily.Monospace, modifier = Modifier.fillMaxWidth())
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
