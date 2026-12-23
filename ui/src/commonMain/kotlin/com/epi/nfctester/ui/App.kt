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
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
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
import androidx.compose.material3.Checkbox
import androidx.compose.material3.TextButton
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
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
    // The tester app screen for snapshots, drawn from the app's own layer: no screen recording permission needed.
    val layer = rememberGraphicsLayer()
    DisposableEffect(controller, layer) {
        controller.captureApp = { runCatching { layer.toImageBitmap().encodePng() }.getOrNull() }
        onDispose { controller.captureApp = null }
    }
    WeroTheme {
        Surface(Modifier.fillMaxSize().drawWithContent {
            layer.record { this@drawWithContent.drawContent() }
            drawLayer(layer)
        }) {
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
    var readerOpen by remember { mutableStateOf(false) }
    var sessionOpen by remember { mutableStateOf(false) }
    var glossaryOpen by remember { mutableStateOf(false) }
    var scenario by rememberSaveable { mutableStateOf<String?>(null) }
    val entries = controller.entries

    if (readerOpen) ReaderDialog(controller) { readerOpen = false }
    if (sessionOpen) SessionDetailsDialog(controller) { sessionOpen = false }
    val saveable = rememberSaveableStateHolder()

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
                                // Phones: the open glossary search takes the whole bar.
                                if (compact && glossaryOpen) {
                                    GlossarySearch(controller.glossaryRecent, { content?.pageText?.invoke().orEmpty() }, true, { glossaryOpen = it }, compact = true)
                                } else Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(
                                        if (compact) section.label else "NFC Payment Tester  \u00B7  ${platform.name}",
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(end = 8.dp),
                                    )
                                    if (!compact) {
                                        // Same tabs as inside screens (run, compare); one line each.
                                        PrimaryScrollableTabRow(
                                            selectedTabIndex = section.ordinal,
                                            edgePadding = 0.dp,
                                            containerColor = Color.Transparent,
                                            divider = {},
                                            modifier = Modifier.weight(1f, fill = false),
                                        ) {
                                            Section.entries.forEach { s ->
                                                Tab(selected = s == section, onClick = { section = s }, text = { Text(s.label, maxLines = 1, softWrap = false) })
                                            }
                                        }
                                    }
                                }
                            },
                            actions = {
                                if (!(compact && glossaryOpen)) {
                                    GlossarySearch(controller.glossaryRecent, { content?.pageText?.invoke().orEmpty() }, glossaryOpen, { glossaryOpen = it }, compact = compact)
                                    BarActions(content?.actions.orEmpty(), compact)
                                }
                            },
                            colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                            windowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
                        )
                        Box(Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)).padding(start = 12.dp, end = 12.dp, bottom = 6.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                                DeviceChip(controller) { readerOpen = true }
                                UnderTestChip(controller, short = compact) { sessionOpen = true }
                            }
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
                                label = { Text(s.short, maxLines = 1, softWrap = false) },
                            )
                        }
                    }
                }
            },
        ) { padding ->
            Box(Modifier.padding(padding).fillMaxSize()) {
                CompositionLocalProvider(LocalTopBar provides bar) {
                val comparison = controller.comparison
                if (comparison != null) {
                    CompareScreen(controller, comparison)
                } else {
                    // Keeps each section's selections while a comparison is open.
                    saveable.SaveableStateProvider(section.name) {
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
    }
}

/**
 * Standard top app bar actions: icon buttons with a tooltip, text buttons for actions without an icon. Phones show up to
 * [PHONE_SLOTS] icon actions (primary first); text actions and the rest go in the overflow menu.
 */
@Composable
private fun BarActions(actions: List<BarAction>, compact: Boolean) {
    if (actions.isEmpty()) return
    // Phones: a leading group (before the first action that starts a group) goes to the overflow menu, below a divider.
    val leading = if (compact && actions.any { it.groupStart }) actions.takeWhile { !it.groupStart } else emptyList()
    val main = actions - leading.toSet()
    val shown = if (compact) {
        val icons = main.filter { it.icon != null && !it.menuOnly }.sortedBy { if (it.primary) 0 else 1 }
        val fit = (if (icons.size == main.size && leading.isEmpty() && icons.size <= PHONE_SLOTS) icons else icons.take(PHONE_SLOTS - 1)).toSet()
        main.filter { it in fit }
    } else {
        actions
    }
    val rest = main - shown.toSet()
    val overflow = rest + leading
    shown.forEachIndexed { i, a ->
        if (a.groupStart && i > 0 && !compact) VerticalDivider(Modifier.height(24.dp).padding(horizontal = 8.dp))
        if (a.menuOnly) {
            BarMenuButton(a)
        } else if (a.icon != null && a.menu.isNotEmpty()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BarIconButton(a.label, a.icon, a.enabled, tint = if (a.primary && a.enabled) MaterialTheme.colorScheme.primary else null, onClick = a.onClick)
                var open by remember { mutableStateOf(false) }
                Box {
                    IconButton(onClick = { open = true }, modifier = Modifier.size(width = 20.dp, height = 40.dp)) {
                        Icon(BarIcons.DropDown, contentDescription = "${a.label} options")
                    }
                    DropdownMenu(expanded = open, onDismissRequest = { open = false }) { BarMenuItems(a.menu) { open = false } }
                }
            }
        } else if (a.icon != null && a.primary && !compact) {
            MainButton(a.label, onClick = a.onClick, enabled = a.enabled, icon = a.icon)
        } else if (a.icon != null) {
            BarIconButton(a.label, a.icon, a.enabled, tint = if (a.primary && a.enabled) MaterialTheme.colorScheme.primary else null, onClick = a.onClick)
        } else {
            QuietButton(a.label, onClick = a.onClick, enabled = a.enabled)
        }
    }
    if (overflow.isNotEmpty()) {
        var open by remember { mutableStateOf(false) }
        Box {
            BarIconButton("More", BarIcons.More) { open = true }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                overflow.forEachIndexed { i, a ->
                    if (i > 0 && a === leading.firstOrNull()) HorizontalDivider(Modifier.padding(vertical = 4.dp))
                    if (a.menuOnly) {
                        if (i > 0 && a !== leading.firstOrNull()) HorizontalDivider(Modifier.padding(vertical = 4.dp))
                        BarMenuItems(listOf(BarMenuItem.header(a.label)) + a.menu) { open = false }
                    } else {
                        DropdownMenuItem(
                            text = { Text(a.label) },
                            leadingIcon = a.icon?.let { { Icon(it, contentDescription = null) } },
                            enabled = a.enabled,
                            onClick = { open = false; a.onClick() },
                        )
                        if (a.menu.isNotEmpty()) BarMenuItems(a.menu) { open = false }
                    }
                }
            }
        }
    }
}

@Composable
private fun BarMenuItems(items: List<BarMenuItem>, close: () -> Unit) {
    items.forEachIndexed { i, item ->
        if (item.header) {
            if (i > 0) HorizontalDivider(Modifier.padding(vertical = 4.dp))
            Text(
                item.label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            )
            return@forEachIndexed
        }
        DropdownMenuItem(
            text = { Text(item.label) },
            leadingIcon = item.checked?.let { c -> { Checkbox(checked = c, onCheckedChange = null) } }
                ?: item.icon?.let { { Icon(it, contentDescription = null) } },
            enabled = item.enabled,
            onClick = {
                if (item.checked == null) close()
                item.onClick()
            },
        )
    }
}

/** A top menu (Scenario, Sequence): label and a dropdown arrow, opening [BarAction.menu]. */
@Composable
private fun BarMenuButton(a: BarAction) {
    var open by remember { mutableStateOf(false) }
    Box {
        TextButton(onClick = { open = true }, enabled = a.enabled) {
            a.icon?.let { Icon(it, contentDescription = null, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)) }
            Text(a.label)
            Icon(BarIcons.DropDown, contentDescription = null)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) { BarMenuItems(a.menu) { open = false } }
    }
}

private const val PHONE_SLOTS = 4

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BarIconButton(label: String, icon: ImageVector, enabled: Boolean = true, tint: Color? = null, onClick: () -> Unit) {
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
    controller.editor?.let { ScenarioEditor(controller, it); return }
    val scope = rememberCoroutineScope()
    var importError by remember { mutableStateOf<String?>(null) }
    importError?.let { msg ->
        AlertDialog(
            onDismissRequest = { importError = null },
            title = { Text("Cannot import") },
            text = { Text(msg) },
            confirmButton = { MainButton("OK", onClick = { importError = null }) },
        )
    }
    if (controller.sequenceDialog) SequenceDialog(controller, onDismiss = { controller.sequenceDialog = false }) { onSelect(SEQUENCE_ENTRY) }
    var deleting by remember { mutableStateOf<CatalogEntry.Valid?>(null) }
    var deleteError by remember { mutableStateOf<String?>(null) }
    deleting?.let { entry ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Delete ${entry.fileName}?") },
            text = { Text("The scenario file is removed from ${controller.platform.scenarios?.location}. Saved reports keep their copy.") },
            confirmButton = { DangerButton("Delete", onClick = { deleting = null; deleteError = controller.deleteScenario(entry) }) },
            dismissButton = { QuietButton("Cancel", onClick = { deleting = null }) },
        )
    }
    deleteError?.let { msg ->
        AlertDialog(
            onDismissRequest = { deleteError = null },
            title = { Text("Cannot delete") },
            text = { Text(msg) },
            confirmButton = { MainButton("OK", onClick = { deleteError = null }) },
        )
    }
    val current = entries.firstOrNull { it.fileName == selected }
    val listActions = topMenus(
        controller,
        current as? CatalogEntry.Valid,
        onImport = { scope.launch { importError = controller.importScenario() } },
        onDelete = { deleting = it },
        onClearSequence = {
            if (selected == SEQUENCE_ENTRY) onSelect(null)
            controller.clearSequence()
        },
    )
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
            HorizontalSplit("scenarios", 380.dp, start = { m -> ScenarioList(controller, entries, selected, m) { onSelect(it) } }) { m ->
                Box(m) {
                    if (current != null) {
                        EntryDetail(controller, current, onBack = null, onNext, listActions)
                    } else {
                        TopBarContent(actions = listActions, pageText = { catalogPageText(entries) })
                        Hint("Pick a scenario")
                    }
                }
            }
        } else if (current != null) {
            EntryDetail(controller, current, onBack = { onSelect(null) }, onNext, listActions)
        } else {
            TopBarContent(actions = listActions, pageText = { catalogPageText(entries) })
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
                    leadingContent = {
                        Text(if (entry.fileName == SEQUENCE_ENTRY) "SEQ" else entry.scenario.number.toString().padStart(2, '0'), fontFamily = FontFamily.Monospace)
                    },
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

private fun catalogPageText(entries: List<CatalogEntry>) =
    entries.filterIsInstance<CatalogEntry.Valid>().joinToString("\n") { it.scenario.title + "\n" + it.scenario.summary }

/**
 * The Scenario and Sequence top menus (06-ui-ux.md section 1.2): adding scenarios, then what applies to [entry];
 * building, editing, saving and clearing the sequence.
 */
private fun topMenus(
    controller: TesterController,
    entry: CatalogEntry.Valid?,
    onImport: () -> Unit,
    onDelete: (CatalogEntry.Valid) -> Unit,
    onClearSequence: () -> Unit,
): List<BarAction> {
    val scenario = entry?.takeIf { it.fileName != SEQUENCE_ENTRY }
    val scenarioItems = buildList {
        add(BarMenuItem("New scenario", icon = BarIcons.Add, onClick = controller::newScenario))
        if (controller.platform.scenarios != null) add(BarMenuItem("Import scenario...", icon = BarIcons.Import, onClick = onImport))
        if (scenario != null) {
            add(BarMenuItem.header("${scenario.scenario.number.toString().padStart(2, '0')} ${scenario.scenario.title}"))
            if (scenario.editable) {
                add(BarMenuItem("Edit scenario", icon = BarIcons.Edit) { controller.editScenario(scenario) })
                add(BarMenuItem("Duplicate scenario", icon = BarIcons.Copy) { controller.duplicateScenario(scenario.scenario) })
                add(BarMenuItem("Delete scenario...", icon = BarIcons.Delete) { onDelete(scenario) })
            } else {
                add(BarMenuItem("Duplicate to edit", icon = BarIcons.Copy) { controller.duplicateScenario(scenario.scenario) })
            }
        }
    }
    val seq = controller.sequence
    val seqRunning = seq != null && controller.running && controller.active?.scenario?.id == seq.scenario.id
    val sequenceItems = if (seq == null) {
        listOf(BarMenuItem("New sequence...", icon = BarIcons.Add) { controller.sequenceDialog = true })
    } else {
        listOf(
            BarMenuItem("Edit sequence...", icon = BarIcons.Edit, enabled = !seqRunning) { controller.sequenceDialog = true },
            BarMenuItem("Save as scenario", icon = BarIcons.Copy) { controller.duplicateScenario(seq.scenario) },
            BarMenuItem("Clear sequence", icon = BarIcons.ClearAll, enabled = !seqRunning, onClick = onClearSequence),
        )
    }
    return listOf(
        BarAction("Scenario", icon = BarIcons.Scenario, menu = scenarioItems, menuOnly = true),
        BarAction("Sequence", icon = BarIcons.Sequence, menu = sequenceItems, menuOnly = true),
    )
}

@Composable
private fun EntryDetail(controller: TesterController, entry: CatalogEntry, onBack: (() -> Unit)?, onNext: (() -> Unit)?, listActions: List<BarAction> = emptyList()) {
    val run = controller.active
    if (entry is CatalogEntry.Valid && run != null && run.scenario.id == entry.scenario.id) {
        RunPanel(controller, run, onBack, onNext, scenarioActions = listActions)
        return
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        when (entry) {
            is CatalogEntry.Broken -> {
                TopBarContent(onBack = onBack, actions = listActions + listOfNotNull(onNext?.let { nextAction(onClick = it).startingGroup() }), pageText = { entry.error })
                Text(entry.fileName, style = MaterialTheme.typography.headlineSmall)
                Text(entry.error, color = MaterialTheme.colorScheme.error, fontFamily = FontFamily.Monospace)
            }
            is CatalogEntry.Valid -> ScenarioDetail(controller, entry, onBack, onNext, listActions)
        }
    }
}

@Composable
private fun ScenarioDetail(controller: TesterController, entry: CatalogEntry.Valid, onBack: (() -> Unit)?, onNext: (() -> Unit)?, listActions: List<BarAction>) {
    val s = entry.scenario
    Text("${s.number.toString().padStart(2, '0')}  ${s.title}", style = MaterialTheme.typography.headlineSmall)
    Text(s.summary)
    s.notes?.let { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    Text(
        if (entry.editable) "${entry.fileName} in ${controller.platform.scenarios?.location}" else "Bundled with the app (read only, duplicate to edit)",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    StartPanel(controller, entry, onBack, onNext, before = listActions)
    ScenarioSections(controller, s, entry)
}

/** The scenario as it was run, for the Scenario tab of the run screen (06-ui-ux.md section 2.3). */
@Composable
internal fun ScenarioIntro(controller: TesterController, s: Scenario, modifier: Modifier) {
    val entry = controller.entries.filterIsInstance<CatalogEntry.Valid>().firstOrNull { it.scenario == s }
    Column(modifier.verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(s.summary)
        s.notes?.let { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        if (s.instructions.isNotEmpty()) {
            SectionTitle("Instructions")
            s.instructions.forEachIndexed { i, line -> Text("${i + 1}. $line") }
        }
        if (entry == null) {
            Text("Run from an edited version of the scenario.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        ScenarioSections(controller, s, entry)
    }
}

/** Expected outcome, what the reader needs, validation and the flow. [entry]: null for a draft (no catalog checks). */
@Composable
private fun ScenarioSections(controller: TesterController, s: Scenario, entry: CatalogEntry.Valid?) {
    SectionTitle("Expected")
    s.outcomes.forEach { Text("${it.question}  →  ${it.expected}") }

    if (entry != null) {
        SectionTitle("Needs")
        if (entry.capabilities.isEmpty()) Text("Nothing from the reader: it stays idle")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            entry.capabilities.forEach { c ->
                AssistChip(onClick = {}, label = { Text(c.capability.name + if (c.optional) " (optional)" else "") })
            }
        }
    }

    if (entry != null && entry.issues.isNotEmpty()) {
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
