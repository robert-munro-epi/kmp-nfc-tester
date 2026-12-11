package com.epi.nfctester.ui

import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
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
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenu
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.backhandler.BackHandler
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
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBar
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
import androidx.compose.runtime.LaunchedEffect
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
    val busy = controller.running || controller.checking
    LaunchedEffect(busy) { platform.keepScreenOn(busy) }
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme()) {
        Surface(Modifier.fillMaxSize()) {
            MainScreen(controller)
        }
    }
}

private enum class Section(val label: String, val short: String, val glyph: String) {
    SCENARIOS("Scenarios", "Scenarios", "\u25B6"),
    CHECK("Hardware check", "Check", "\u2713"),
    CONSOLE("Console", "Console", ">_"),
    REPORTS("Reports", "Reports", "\u2630"),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MainScreen(controller: TesterController) {
    val platform = controller.platform
    var section by rememberSaveable { mutableStateOf(Section.SCENARIOS) }
    var sessionOpen by remember { mutableStateOf(false) }
    var scenario by rememberSaveable { mutableStateOf<String?>(null) }
    val entries = remember(platform) { ScenarioCatalog.bundled(platform) }

    if (sessionOpen) SessionDialog(controller) { sessionOpen = false }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        // Phones: sections in a bottom bar (06-ui-ux.md section 1.2); wider windows: chips in the top bar.
        val compact = maxWidth < 600.dp
        val bar = remember { TopBarState() }
        val content = bar.content
        @OptIn(ExperimentalComposeUiApi::class)
        BackHandler(enabled = content?.onBack != null && content.backEnabled) { content?.onBack?.invoke() }
        Scaffold(
            topBar = {
                Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
                    Column {
                        TopAppBar(
                            navigationIcon = {
                                content?.onBack?.let { onBack ->
                                    BarIconButton("Back", BarIcons.Back, enabled = content.backEnabled, onClick = onBack)
                                }
                            },
                            title = {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(
                                        if (compact) section.label else "NFC Payment Tester  \u00B7  ${platform.name}",
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(end = 8.dp),
                                    )
                                    if (!compact) {
                                        Section.entries.forEach { s ->
                                            FilterChip(selected = s == section, onClick = { section = s }, label = { Text(s.label) })
                                        }
                                    }
                                }
                            },
                            actions = { BarActions(content?.actions.orEmpty(), compact) },
                            colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                            windowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
                        )
                        Box(Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)).padding(start = 12.dp, end = 12.dp, bottom = 6.dp)) {
                            DeviceChip(controller) { sessionOpen = true }
                        }
                    }
                }
            },
            bottomBar = {
                if (compact) {
                    NavigationBar {
                        Section.entries.forEach { s ->
                            NavigationBarItem(
                                selected = s == section,
                                onClick = { section = s },
                                icon = { Text(s.glyph, fontWeight = FontWeight.Bold) },
                                label = { Text(s.short) },
                            )
                        }
                    }
                }
            },
        ) { padding ->
            Box(Modifier.padding(padding).fillMaxSize()) {
                CompositionLocalProvider(LocalTopBar provides bar) {
                when (section) {
                    Section.SCENARIOS -> ScenarioScreen(controller, entries, scenario) { scenario = it }
                    Section.CHECK -> HardwareCheckScreen(controller)
                    Section.CONSOLE -> ConsoleScreen(controller)
                    Section.REPORTS -> ReportsScreen(controller)
                }
                }
            }
        }
    }
}

/**
 * Standard top app bar actions: icon buttons with a tooltip, text buttons for actions without an icon. Phones show up to
 * [PHONE_SLOTS] icon actions (primary first); text actions and the rest go in the overflow menu.
 */
@Composable
private fun BarActions(actions: List<BarAction>, compact: Boolean) {
    if (actions.isEmpty()) return
    val shown = if (compact) {
        val icons = actions.filter { it.icon != null }.sortedBy { if (it.primary) 0 else 1 }
        val fit = (if (icons.size == actions.size && icons.size <= PHONE_SLOTS) icons else icons.take(PHONE_SLOTS - 1)).toSet()
        actions.filter { it in fit }
    } else {
        actions
    }
    val overflow = actions - shown.toSet()
    shown.forEach { a ->
        if (a.icon != null) {
            BarIconButton(a.label, a.icon, a.enabled, tint = if (a.primary && a.enabled) MaterialTheme.colorScheme.primary else null, onClick = a.onClick)
        } else {
            TextButton(onClick = a.onClick, enabled = a.enabled) { Text(a.label, maxLines = 1) }
        }
    }
    if (overflow.isNotEmpty()) {
        var open by remember { mutableStateOf(false) }
        Box {
            BarIconButton("More", BarIcons.More) { open = true }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                overflow.forEach { a ->
                    DropdownMenuItem(
                        text = { Text(a.label) },
                        leadingIcon = a.icon?.let { { Icon(it, contentDescription = null) } },
                        enabled = a.enabled,
                        onClick = { open = false; a.onClick() },
                    )
                }
            }
        }
    }
}

private const val PHONE_SLOTS = 4

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BarIconButton(label: String, icon: ImageVector, enabled: Boolean = true, tint: Color? = null, onClick: () -> Unit) {
    TooltipBox(
        positionProvider = TooltipDefaults.rememberPlainTooltipPositionProvider(),
        tooltip = { PlainTooltip { Text(label) } },
        state = rememberTooltipState(),
    ) {
        IconButton(onClick = onClick, enabled = enabled) {
            Icon(icon, contentDescription = label, tint = tint ?: LocalContentColor.current)
        }
    }
}

@Composable
private fun ScenarioScreen(controller: TesterController, entries: List<CatalogEntry>, selected: String?, onSelect: (String?) -> Unit) {
    val current = entries.firstOrNull { it.fileName == selected }
    val next = current?.let { c -> entries.getOrNull(entries.indexOf(c) + 1) }
    val onNext = next?.let { n ->
        {
            if ((current as? CatalogEntry.Valid)?.scenario?.id == controller.active?.scenario?.id) controller.close()
            onSelect(n.fileName)
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= 840.dp
        if (wide) {
            Row(Modifier.fillMaxSize()) {
                ScenarioList(controller, entries, selected, Modifier.width(380.dp).fillMaxHeight()) { onSelect(it) }
                VerticalDivider()
                Box(Modifier.weight(1f).fillMaxHeight()) {
                    if (current != null) EntryDetail(controller, current, onBack = null, onNext) else Hint("Pick a scenario")
                }
            }
        } else if (current != null) {
            EntryDetail(controller, current, onBack = { onSelect(null) }, onNext)
        } else {
            ScenarioList(controller, entries, selected, Modifier.fillMaxSize()) { onSelect(it) }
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
        if (entry.missingCapabilities(controller.transport).any { !it.optional }) {
            Text("Desktop only", color = WARNING_COLOR, fontWeight = FontWeight.SemiBold)
        } else {
            ValidationBadge(entry)
        }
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
private fun EntryDetail(controller: TesterController, entry: CatalogEntry, onBack: (() -> Unit)?, onNext: (() -> Unit)?) {
    val run = controller.active
    if (entry is CatalogEntry.Valid && run != null && run.scenario.id == entry.scenario.id) {
        RunPanel(controller, run, onBack, onNext)
        return
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        when (entry) {
            is CatalogEntry.Broken -> {
                TopBarContent(onBack = onBack, actions = listOfNotNull(onNext?.let { nextAction(onClick = it) }))
                Text(entry.fileName, style = MaterialTheme.typography.headlineSmall)
                Text(entry.error, color = MaterialTheme.colorScheme.error, fontFamily = FontFamily.Monospace)
            }
            is CatalogEntry.Valid -> ScenarioDetail(controller, entry, onBack, onNext)
        }
    }
}

@Composable
private fun ScenarioDetail(controller: TesterController, entry: CatalogEntry.Valid, onBack: (() -> Unit)?, onNext: (() -> Unit)?) {
    val s = entry.scenario
    Text("${s.number.toString().padStart(2, '0')}  ${s.title}", style = MaterialTheme.typography.headlineSmall)
    Text(s.summary)
    s.notes?.let { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    StartPanel(controller, entry, onBack, onNext)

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
