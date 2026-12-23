package com.epi.nfctester.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.epi.nfctester.emv.CryptogramType
import com.epi.nfctester.scenario.Expect
import com.epi.nfctester.scenario.FlowItem
import com.epi.nfctester.scenario.IntOrParam
import com.epi.nfctester.scenario.MessageItem
import com.epi.nfctester.scenario.Parameter
import com.epi.nfctester.scenario.ParameterType
import com.epi.nfctester.scenario.Scenario
import com.epi.nfctester.scenario.ScenarioOutcome
import com.epi.nfctester.scenario.ScenarioStatus
import com.epi.nfctester.scenario.Severity
import com.epi.nfctester.scenario.Step
import com.epi.nfctester.scenario.StepOp
import com.epi.nfctester.scenario.TapEnd
import com.epi.nfctester.scenario.TapFallback
import com.epi.nfctester.scenario.TapItem
import com.epi.nfctester.scenario.TerminalConfig
import com.epi.nfctester.scenario.WaitItem
import com.epi.nfctester.scenario.errors
import com.epi.nfctester.scenario.requiredCapabilities
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** Scenario editor: outline, form or JSON, problems and platforms (06-ui-ux.md section 2.8). */
@Composable
internal fun ScenarioEditor(controller: TesterController, e: EditorState) {
    val run = controller.active?.takeIf { it.draft }
    if (run != null) {
        RunPanel(controller, run, onBack = controller::close)
        return
    }
    val issues = controller.editorIssues(e)
    if (e.starting) {
        val entry = CatalogEntry.Valid(e.fileName, e.draft, issues, e.draft.requiredCapabilities(), editable = false)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Run draft: ${e.draft.title}", style = MaterialTheme.typography.headlineSmall)
            Text("Runs the unsaved version. The trace marks it as a draft scenario.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            StartPanel(controller, entry, onBack = { e.starting = false }, draft = true, onStarted = { e.starting = false })
        }
        return
    }

    var confirm by remember(e) { mutableStateOf<Pair<String, () -> Unit>?>(null) }
    confirm?.let { (label, action) ->
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text("$label?") },
            text = { Text(if (label.startsWith("Delete")) "The file is removed from ${controller.platform.scenarios?.location}." else "Your changes are not saved and will be lost.") },
            confirmButton = { DangerButton(label, onClick = { confirm = null; action() }) },
            dismissButton = { QuietButton("Cancel", onClick = { confirm = null }) },
        )
    }
    val store = controller.platform.scenarios
    val errors = issues.errors
    val close = { if (e.dirty) confirm = "Close without saving" to controller::closeEditor else controller.closeEditor() }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= 840.dp
        // Phones show the outline or one item's form; Back goes from the form to the outline, then closes.
        var showForm by remember(e) { mutableStateOf(false) }
        TopBarContent(
            onBack = if (!wide && showForm) ({ showForm = false }) else close,
            pageText = { scenarioPageText(e.draft) },
            actions = listOfNotNull(
                BarAction("Save", enabled = store != null && e.dirty && e.jsonError == null, primary = true, icon = BarIcons.Save) { controller.saveEditor() },
                BarAction("Run draft", enabled = e.jsonError == null && errors.isEmpty() && !controller.running, icon = BarIcons.Play) { e.starting = true },
                BarAction("Duplicate", enabled = e.jsonError == null, icon = BarIcons.Copy) { controller.duplicateScenario(e.draft) },
                store?.let { st -> BarAction(st.exportLabel, enabled = e.jsonError == null, icon = if (st.exportLabel == "Share") BarIcons.Share else BarIcons.Export, onClick = controller::exportEditor) },
                e.originalFile?.let { f -> BarAction("Delete", icon = BarIcons.Delete) { confirm = "Delete $f" to controller::deleteEditorFile } },
                BarAction("Close", icon = BarIcons.Close, onClick = close),
            ),
        )
        Column(Modifier.fillMaxSize()) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        (if (e.originalFile == null) "New: " else "Edit: ") + e.draft.title + if (e.dirty) "  (not saved)" else "",
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    FilterChip(selected = e.json == null, onClick = { e.showForm() }, label = { Text("Form") })
                    FilterChip(selected = e.json != null, onClick = { if (e.json == null) e.showJson() }, label = { Text("JSON") })
                }
                Text(
                    e.fileName + (store?.let { "  in ${it.location}" } ?: "  (cannot be stored on this platform)"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                e.message?.let { Text(it, color = if (it.startsWith("Saved")) OK_COLOR else WARNING_COLOR) }
            }
            HorizontalDivider()
            val json = e.json
            when {
                json != null -> JsonView(e, json, Modifier.weight(1f).fillMaxWidth())
                wide -> HorizontalSplit("editor", 340.dp, Modifier.weight(1f), start = { m -> Outline(e, m) {} }) { m ->
                    FormPane(controller, e, issues, m)
                }
                showForm -> FormPane(controller, e, issues, Modifier.weight(1f).fillMaxWidth())
                else -> Outline(e, Modifier.weight(1f).fillMaxWidth()) { showForm = true }
            }
        }
    }
}

@Composable
private fun JsonView(e: EditorState, json: String, modifier: Modifier) {
    Column(modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        e.jsonError?.let { Text("Invalid JSON, fix it to go back to the form: $it", color = MaterialTheme.colorScheme.error) }
        OutlinedTextField(
            value = json,
            onValueChange = e::editJson,
            textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
            isError = e.jsonError != null,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

// Outline -------------------------------------------------------------------------------------------------------

@Composable
private fun Outline(e: EditorState, modifier: Modifier, onOpen: () -> Unit) {
    val s = e.draft
    fun pick(sel: EditorSelection) {
        e.selection = sel
        onOpen()
    }
    Column(modifier.verticalScroll(rememberScrollState()).padding(vertical = 8.dp)) {
        OutlineRow("General", e.selection == EditorSelection.General, 0) { pick(EditorSelection.General) }
        OutlineRow("Instructions (${s.instructions.size})", e.selection == EditorSelection.Instructions, 0) { pick(EditorSelection.Instructions) }
        OutlineRow("Terminal", e.selection == EditorSelection.Terminal, 0) { pick(EditorSelection.Terminal) }

        OutlineHeader("Parameters") {
            AddButton("parameter") {
                e.update { it.copy(parameters = it.parameters + Parameter("param${it.parameters.size + 1}", "Parameter", ParameterType.INT)) }
                pick(EditorSelection.Param(s.parameters.size))
            }
        }
        s.parameters.forEachIndexed { i, p ->
            val sel = EditorSelection.Param(i)
            OutlineRow(p.label, e.selection == sel, 1, mover(e, sel, s.parameters.size, i) { d -> e.update { it.copy(parameters = it.parameters.moved(i, d)) }; EditorSelection.Param(i + d) }, {
                e.update { it.copy(parameters = it.parameters.removedAt(i)) }; e.selection = EditorSelection.General
            }) { pick(sel) }
        }

        OutlineHeader("Outcomes") {
            AddButton("outcome") {
                e.update { it.copy(outcomes = it.outcomes + ScenarioOutcome("outcome${it.outcomes.size + 1}", "What did the app show?", "success")) }
                pick(EditorSelection.Outcome(s.outcomes.size))
            }
        }
        s.outcomes.forEachIndexed { i, o ->
            val sel = EditorSelection.Outcome(i)
            OutlineRow(o.question, e.selection == sel, 1, mover(e, sel, s.outcomes.size, i) { d -> e.update { it.copy(outcomes = it.outcomes.moved(i, d)) }; EditorSelection.Outcome(i + d) }, {
                e.update { it.copy(outcomes = it.outcomes.removedAt(i)) }; e.selection = EditorSelection.General
            }) { pick(sel) }
        }

        OutlineHeader("Flow") {}
        s.flow.forEachIndexed { i, item ->
            val sel = EditorSelection.Item(i)
            OutlineRow(item.title(s), e.selection == sel, 1, mover(e, sel, s.flow.size, i) { d -> e.update { it.copy(flow = it.flow.moved(i, d)) }; EditorSelection.Item(i + d) }, {
                e.update { it.copy(flow = it.flow.removedAt(i)) }; e.selection = EditorSelection.General
            }) { pick(sel) }
            if (item is TapItem) {
                item.steps.forEachIndexed { j, step ->
                    val ss = EditorSelection.StepAt(i, j)
                    fun setSteps(steps: List<Step>) = e.update { it.copy(flow = it.flow.replacedAt(i, item.copy(steps = steps))) }
                    OutlineRow("${j + 1}  ${step.displayLabel}", e.selection == ss, 2, mover(e, ss, item.steps.size, j) { d -> setSteps(item.steps.moved(j, d)); EditorSelection.StepAt(i, j + d) }, {
                        setSteps(item.steps.removedAt(j)); e.selection = EditorSelection.Item(i)
                    }) { pick(ss) }
                }
                Row(Modifier.padding(start = 48.dp)) {
                    AddButton("step") {
                        e.update { it.copy(flow = it.flow.replacedAt(i, item.copy(steps = item.steps + Step(StepOp.APDU, hex = "00A404000E325041592E5359532E444446303100")))) }
                        pick(EditorSelection.StepAt(i, item.steps.size))
                    }
                }
            }
        }
        @OptIn(ExperimentalLayoutApi::class)
        FlowRow(Modifier.padding(start = 24.dp, top = 4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            fun add(item: FlowItem) {
                e.update { it.copy(flow = it.flow + item) }
                pick(EditorSelection.Item(s.flow.size))
            }
            AddButton("tap") { add(TapItem(steps = listOf(Step(StepOp.SELECT_PPSE)))) }
            AddButton("wait") { add(WaitItem(durationMs = IntOrParam.Value(1000))) }
            AddButton("message") { add(MessageItem("Tell the tester what to do")) }
        }
    }
}

private fun FlowItem.title(s: Scenario): String = when (this) {
    is TapItem -> "Tap: ${label ?: s.tapId(this)}"
    is WaitItem -> "Wait ${durationMs.text()} ms" + (label?.let { ": $it" } ?: "")
    is MessageItem -> "Message: $text"
}

/** Up and down for the selected row: [move] applies the change and returns the new selection. */
private class Mover(val up: Boolean, val down: Boolean, val move: (Int) -> Unit)

private fun mover(e: EditorState, sel: EditorSelection, size: Int, i: Int, move: (Int) -> EditorSelection) =
    Mover(i > 0, i < size - 1) { d -> e.selection = move(d) }.takeIf { e.selection == sel }

@Composable
private fun OutlineHeader(title: String, actions: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
        actions()
    }
}

@Composable
private fun OutlineRow(
    text: String,
    selected: Boolean,
    depth: Int,
    mover: Mover? = null,
    onDelete: (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    Surface(
        color = if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surface,
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
    ) {
        Row(Modifier.padding(start = (16 + depth * 16).dp, end = 4.dp).heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(text, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            if (selected) {
                mover?.let { m ->
                    SmallIcon("Move up", BarIcons.Up, m.up) { m.move(-1) }
                    SmallIcon("Move down", BarIcons.Down, m.down) { m.move(1) }
                }
                onDelete?.let { SmallIcon("Delete", BarIcons.Delete, true, it) }
            }
        }
    }
}

@Composable
private fun SmallIcon(label: String, icon: ImageVector, enabled: Boolean, onClick: () -> Unit) {
    IconButton(onClick = onClick, enabled = enabled, modifier = Modifier.size(36.dp)) {
        Icon(icon, contentDescription = label, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun AddButton(what: String, onClick: () -> Unit) {
    QuietButton("+ $what", onClick = onClick)
}

// Forms ---------------------------------------------------------------------------------------------------------

@Composable
private fun FormPane(controller: TesterController, e: EditorState, issues: List<com.epi.nfctester.scenario.ValidationIssue>, modifier: Modifier) {
    val s = e.draft
    Column(modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        when (val sel = e.selection) {
            EditorSelection.General -> GeneralForm(e)
            EditorSelection.Instructions -> InstructionsForm(e)
            EditorSelection.Terminal -> {
                Text("Terminal", style = MaterialTheme.typography.titleMedium)
                Text("Defaults for every command of this scenario. Empty fields use the reader's defaults.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                TerminalForm("terminal", s.terminal) { t -> e.update { it.copy(terminal = t) } }
            }
            is EditorSelection.Param -> s.parameters.getOrNull(sel.index)?.let { p ->
                ParameterForm(sel.index, p) { n -> e.update { it.copy(parameters = it.parameters.replacedAt(sel.index, n)) } }
            }
            is EditorSelection.Outcome -> s.outcomes.getOrNull(sel.index)?.let { o ->
                OutcomeForm(controller, s, sel.index, o) { n -> e.update { it.copy(outcomes = it.outcomes.replacedAt(sel.index, n)) } }
            }
            is EditorSelection.Item -> s.flow.getOrNull(sel.index)?.let { item ->
                val set: (FlowItem) -> Unit = { n -> e.update { it.copy(flow = it.flow.replacedAt(sel.index, n)) } }
                when (item) {
                    is TapItem -> TapForm(sel.index, s, item, set)
                    is WaitItem -> WaitForm(sel.index, item, set)
                    is MessageItem -> MessageForm(sel.index, item, set)
                }
            }
            is EditorSelection.StepAt -> (s.flow.getOrNull(sel.item) as? TapItem)?.let { tap ->
                tap.steps.getOrNull(sel.step)?.let { step ->
                    StepForm("${sel.item}.${sel.step}", step) { n ->
                        e.update { it.copy(flow = it.flow.replacedAt(sel.item, tap.copy(steps = tap.steps.replacedAt(sel.step, n)))) }
                    }
                }
            }
        }
        HorizontalDivider(Modifier.padding(vertical = 8.dp))
        ProblemsPanel(e, issues)
        PlatformsPanel(s)
    }
}

@Composable
private fun GeneralForm(e: EditorState) {
    val s = e.draft
    Text("General", style = MaterialTheme.typography.titleMedium)
    TextIn("Title", s.title) { v -> e.update { it.copy(title = v) } }
    ParsedIn("Id (file name)", s.id, { it }, { t -> if (ID.matches(t)) Result.success(t) else null }, "lower case letters, digits and -", key = "id") { v -> e.update { it.copy(id = v) } }
    ParsedIn("Number", s.number, { it.toString() }, { t -> t.trim().toIntOrNull()?.takeIf { it > 0 }?.let { Result.success(it) } }, key = "number") { v -> e.update { it.copy(number = v) } }
    TextIn("Summary", s.summary, singleLine = false) { v -> e.update { it.copy(summary = v) } }
    TextIn("Notes", s.notes.orEmpty(), singleLine = false) { v -> e.update { it.copy(notes = v.ifEmpty { null }) } }
    Choice("Status", ScenarioStatus.entries, s.status, { it.name.lowercase() }) { v -> e.update { it.copy(status = v) } }
    ListIn("Tags", s.tags, key = "tags") { v -> e.update { it.copy(tags = v.orEmpty()) } }
    ListIn("Environments", s.environments, key = "environments") { v -> e.update { it.copy(environments = v.orEmpty()) } }
}

private val ID = Regex("^[a-z0-9][a-z0-9-]*$")

@Composable
private fun InstructionsForm(e: EditorState) {
    Text("Instructions", style = MaterialTheme.typography.titleMedium)
    Text("Shown before Start, one per line.", color = MaterialTheme.colorScheme.onSurfaceVariant)
    ParsedIn(
        "Instructions",
        e.draft.instructions,
        { it.joinToString("\n") },
        { t -> Result.success(t.lines().map { it.trim() }.filter { it.isNotEmpty() }) },
        key = "instructions",
        singleLine = false,
    ) { v -> e.update { it.copy(instructions = v) } }
}

@Composable
private fun ParameterForm(index: Int, p: Parameter, set: (Parameter) -> Unit) {
    val key = "param$index"
    Text("Parameter", style = MaterialTheme.typography.titleMedium)
    Text("The tester can change it before Start. Use it in a number field as \${${p.id}}.", color = MaterialTheme.colorScheme.onSurfaceVariant)
    ParsedIn("Id", p.id, { it }, { t -> if (PARAM_ID.matches(t)) Result.success(t) else null }, "letters, digits and _", key = "$key.id") { set(p.copy(id = it)) }
    TextIn("Label", p.label) { set(p.copy(label = it)) }
    Choice("Type", ParameterType.entries, p.type, { it.name.lowercase() }) { set(p.copy(type = it)) }
    ParsedIn(
        "Default",
        p.default,
        { it?.contentOrNull.orEmpty() },
        { t ->
            when {
                t.isEmpty() -> Result.success(null)
                p.type == ParameterType.STRING -> Result.success(JsonPrimitive(t))
                else -> t.trim().toLongOrNull()?.let { Result.success(JsonPrimitive(it)) }
            }
        },
        key = "$key.default.${p.type}",
    ) { set(p.copy(default = it)) }
    if (p.type != ParameterType.STRING) {
        ParsedIn("Min", p.min, { it?.toString().orEmpty() }, ::optLong, key = "$key.min") { set(p.copy(min = it)) }
        ParsedIn("Max", p.max, { it?.toString().orEmpty() }, ::optLong, key = "$key.max") { set(p.copy(max = it)) }
    }
}

private val PARAM_ID = Regex("^[A-Za-z0-9_]+$")

@Composable
private fun OutcomeForm(controller: TesterController, s: Scenario, index: Int, o: ScenarioOutcome, set: (ScenarioOutcome) -> Unit) {
    Text("Outcome question", style = MaterialTheme.typography.titleMedium)
    ParsedIn("Id", o.id, { it }, { t -> if (PARAM_ID.matches(t)) Result.success(t) else null }, key = "outcome$index.id") { set(o.copy(id = it)) }
    TextIn("Question", o.question) { set(o.copy(question = it)) }
    Choice("Expected", controller.outcomeDefinitions.filter { it.expectable }.map { it.id }, o.expected, { id -> controller.outcomeDefinitions.first { it.id == id }.label }) {
        set(o.copy(expected = it))
    }
    Choice("Ask", listOf<String?>(null) + s.taps.map { s.tapId(it) }, o.askAfter, { it?.let { t -> "after $t" } ?: "at the end" }) {
        set(o.copy(askAfter = it))
    }
    Text("\"After\" a tap asks mid run, once that tap ends; the run continues after the answer.", color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun TapForm(index: Int, s: Scenario, t: TapItem, set: (FlowItem) -> Unit) {
    val key = "tap$index"
    Text("Tap  (${s.tapId(t)})", style = MaterialTheme.typography.titleMedium)
    OptTextIn("Id", t.id) { set(t.copy(id = it)) }
    OptTextIn("Label", t.label) { set(t.copy(label = it)) }
    OptTextIn("Prompt", t.prompt) { set(t.copy(prompt = it)) }
    ParsedIn("Wait for the phone (s)", t.waitForPhoneS, { it?.toString().orEmpty() }, ::optInt, key = "$key.wait") { set(t.copy(waitForPhoneS = it)) }
    Choice("End", TapEnd.entries, t.end, { if (it == TapEnd.LIFT) "wait for the lift" else "none" }) { set(t.copy(end = it)) }
    ParsedIn("Lift timeout (s)", t.liftTimeoutS, { it.toString() }, { x -> x.trim().toIntOrNull()?.let { Result.success(it) } }, key = "$key.lift") { set(t.copy(liftTimeoutS = it)) }
    Choice("Fallback", TapFallback.entries, t.fallback, { it.name.lowercase() }) { set(t.copy(fallback = it)) }
}

@Composable
private fun WaitForm(index: Int, w: WaitItem, set: (FlowItem) -> Unit) {
    Text("Wait", style = MaterialTheme.typography.titleMedium)
    OptTextIn("Label", w.label) { set(w.copy(label = it)) }
    ParsedIn("Duration (ms)", w.durationMs, { it.text() }, { t -> parseIntOrParam(t, optional = false)?.map { it!! } }, "number or \${param}", key = "wait$index.duration") {
        set(w.copy(durationMs = it))
    }
    Check("Critical (keep the phone still)", w.critical) { set(w.copy(critical = it)) }
    OptTextIn("Message", w.message) { set(w.copy(message = it)) }
}

@Composable
private fun MessageForm(index: Int, m: MessageItem, set: (FlowItem) -> Unit) {
    Text("Message", style = MaterialTheme.typography.titleMedium)
    TextIn("Text", m.text, singleLine = false) { set(m.copy(text = it)) }
    Check("Tester must confirm (Continue)", m.requireAck) { set(m.copy(requireAck = it)) }
}

@Composable
private fun StepForm(key: String, st: Step, set: (Step) -> Unit) {
    Text("Step: ${st.displayLabel}", style = MaterialTheme.typography.titleMedium)
    Choice("Operation", StepOp.entries, st.op, { it.defaultLabel }) { op -> set(st.withOp(op)) }
    OptTextIn("Label", st.label) { set(st.copy(label = it)) }
    OptTextIn("Id", st.id) { set(st.copy(id = it)) }
    OptTextIn("Status message", st.message) { set(st.copy(message = it)) }
    when (st.op) {
        StepOp.APDU -> HexIn("Command (hex)", st.hex, "$key.hex") { set(st.copy(hex = it)) }
        StepOp.SELECT_AID -> {
            HexIn("AID (empty: from the PPSE answer)", st.aid, "$key.aid") { set(st.copy(aid = it)) }
            HexIn("Fallback AID", st.fallbackAid, "$key.faid") { set(st.copy(fallbackAid = it)) }
        }
        StepOp.GPO -> {
            HexIn("Fallback PDOL data", st.fallbackData, "$key.fdata") { set(st.copy(fallbackData = it)) }
            StepTerminal(key, st, set)
        }
        StepOp.READ_RECORDS -> HexIn("Fallback AFL", st.fallbackAfl, "$key.afl") { set(st.copy(fallbackAfl = it)) }
        StepOp.GENERATE_AC -> {
            Choice("Request", listOf<CryptogramType?>(null) + CryptogramType.entries, st.request, { it?.name ?: "default (ARQC)" }) { set(st.copy(request = it)) }
            Check("Ask for CDA (P1 bit 10, ARQC 80 becomes 90)", st.cda == true) { set(st.copy(cda = it.takeIf { v -> v })) }
            HexIn("Fallback CDOL data", st.fallbackData, "$key.fdata") { set(st.copy(fallbackData = it)) }
            StepTerminal(key, st, set)
        }
        StepOp.FIELD_OFF -> ParsedIn("Field back on after (ms)", st.onAfterMs, { it?.text().orEmpty() }, { parseIntOrParam(it, optional = true) }, key = "$key.on") {
            set(st.copy(onAfterMs = it))
        }
        StepOp.SEND_UNTIL_LIFT -> {
            HexIn("Command (hex, empty: SELECT PPSE)", st.hex, "$key.hex") { set(st.copy(hex = it)) }
            ParsedIn("Interval (ms)", st.intervalMs, { it?.toString().orEmpty() }, ::optInt, key = "$key.interval") { set(st.copy(intervalMs = it)) }
            ParsedIn("Timeout (s)", st.timeoutS, { it?.toString().orEmpty() }, ::optInt, key = "$key.timeout") { set(st.copy(timeoutS = it)) }
        }
        StepOp.SELECT_PPSE -> Unit
    }
    ParsedIn("Repeat", st.repeat, { it?.toString().orEmpty() }, ::optInt, key = "$key.repeat") { set(st.copy(repeat = it)) }
    ParsedIn("Delay before (ms)", st.delayBeforeMs, { it?.text().orEmpty() }, { parseIntOrParam(it, optional = true) }, "number or \${param}", key = "$key.delay") {
        set(st.copy(delayBeforeMs = it))
    }
    Check("Critical delay (keep the phone still)", st.criticalDelay == true) { set(st.copy(criticalDelay = it.takeIf { v -> v })) }
    Check("Breakpoint (pause here in Breakpoints mode)", st.breakpoint == true) { set(st.copy(breakpoint = it.takeIf { v -> v })) }

    Text("Expect", style = MaterialTheme.typography.titleSmall)
    Text("Preconditions the reader must provoke. A miss makes the run inconclusive.", color = MaterialTheme.colorScheme.onSurfaceVariant)
    val ex = st.expect ?: Expect()
    fun setExpect(n: Expect) = set(st.copy(expect = n.takeIf { it != Expect() }))
    ListIn("Status words (e.g. 9000, 61XX)", ex.sw, key = "$key.sw", upper = true) { setExpect(ex.copy(sw = it)) }
    Choice("Cryptogram", listOf<CryptogramType?>(null) + CryptogramType.entries, ex.cryptogram, { it?.name ?: "any" }) { setExpect(ex.copy(cryptogram = it)) }
    ListIn("Wallet flags", ex.walletFlags, key = "$key.flags") { setExpect(ex.copy(walletFlags = it)) }
    ListIn("Tags present (hex)", ex.tagsPresent, key = "$key.tags", upper = true) { setExpect(ex.copy(tagsPresent = it)) }
}

/** Keeps only the fields that belong to [op] (05 section 4.2), so switching ops gives a valid step. */
private fun Step.withOp(op: StepOp): Step {
    if (op == this.op) return this
    val common = Step(op, id, label, message, repeat, expect, breakpoint, delayBeforeMs, criticalDelay)
    return when (op) {
        StepOp.APDU -> common.copy(hex = hex ?: "00A404000E325041592E5359532E444446303100")
        StepOp.SEND_UNTIL_LIFT -> common.copy(hex = hex)
        StepOp.SELECT_AID -> common.copy(aid = aid, fallbackAid = fallbackAid)
        StepOp.GPO -> common.copy(fallbackData = fallbackData, terminal = terminal)
        StepOp.GENERATE_AC -> common.copy(fallbackData = fallbackData, terminal = terminal, request = request, cda = cda)
        StepOp.READ_RECORDS -> common.copy(fallbackAfl = fallbackAfl)
        StepOp.FIELD_OFF -> common.copy(onAfterMs = onAfterMs)
        StepOp.SELECT_PPSE -> common
    }
}

@Composable
private fun StepTerminal(key: String, st: Step, set: (Step) -> Unit) {
    Text("Terminal overrides", style = MaterialTheme.typography.titleSmall)
    TerminalForm("$key.terminal", st.terminal) { set(st.copy(terminal = it)) }
}

@Composable
private fun TerminalForm(key: String, t: TerminalConfig?, set: (TerminalConfig?) -> Unit) {
    val c = t ?: TerminalConfig()
    fun put(n: TerminalConfig) = set(n.takeIf { it != TerminalConfig() })
    ParsedIn("Amount", c.amountMinor, { it?.money().orEmpty() }, ::parseMoney, "e.g. 10.00 or \${param}", key = "$key.amount") { put(c.copy(amountMinor = it)) }
    ParsedIn("Amount other", c.amountOtherMinor, { it?.money().orEmpty() }, ::parseMoney, key = "$key.other") { put(c.copy(amountOtherMinor = it)) }
    HexIn("Currency (ISO 4217 numeric, e.g. 0978)", c.currency, "$key.currency") { put(c.copy(currency = it)) }
    HexIn("Country (e.g. 0372)", c.country, "$key.country") { put(c.copy(country = it)) }
    HexIn("Transaction type (9C)", c.transactionType, "$key.type") { put(c.copy(transactionType = it)) }
    HexIn("Terminal type (9F35)", c.terminalType, "$key.ttype") { put(c.copy(terminalType = it)) }
    HexIn("TTQ (9F66)", c.ttq, "$key.ttq") { put(c.copy(ttq = it)) }
    OptTextIn("Merchant name", c.merchantName) { put(c.copy(merchantName = it)) }
    ParsedIn(
        "Other tags (TAG=hex, one per line)",
        c.tags,
        { m -> m?.entries?.joinToString("\n") { "${it.key}=${it.value}" }.orEmpty() },
        ::parseTags,
        key = "$key.tags",
        singleLine = false,
    ) { put(c.copy(tags = it)) }
}

// Problems and platforms --------------------------------------------------------------------------------------

@Composable
private fun ProblemsPanel(e: EditorState, issues: List<com.epi.nfctester.scenario.ValidationIssue>) {
    Text("Problems", style = MaterialTheme.typography.titleSmall)
    if (issues.isEmpty()) Text("None", color = OK_COLOR)
    issues.forEach { issue ->
        val error = issue.severity == Severity.ERROR
        Text(
            "${if (error) "Error" else "Warning"}  ${issue.path}: ${issue.message}",
            color = if (error) MaterialTheme.colorScheme.error else WARNING_COLOR,
            modifier = Modifier.fillMaxWidth().clickable { e.selection = EditorSelection.of(issue.path) }.padding(vertical = 2.dp),
        )
    }
}

@Composable
private fun PlatformsPanel(s: Scenario) {
    Text("Platforms", style = MaterialTheme.typography.titleSmall)
    val needs = s.requiredCapabilities().filter { !it.optional }
    listOf("macOS" to PlatformInfo.DESKTOP_CAPABILITIES, "Android" to PlatformInfo.ANDROID.capabilities).forEach { (name, caps) ->
        val missing = needs.filter { it.capability !in caps }
        if (missing.isEmpty()) {
            Text("$name: OK", color = OK_COLOR)
        } else {
            Text("$name: cannot ${missing.joinToString(" or ") { it.capability.plain }}", color = WARNING_COLOR)
        }
    }
}

// Fields ------------------------------------------------------------------------------------------------------

@Composable
private fun TextIn(label: String, value: String, singleLine: Boolean = true, onChange: (String) -> Unit) {
    OutlinedTextField(value = value, onValueChange = onChange, label = { Text(label) }, singleLine = singleLine, modifier = Modifier.fillMaxWidth())
}

@Composable
private fun OptTextIn(label: String, value: String?, onChange: (String?) -> Unit) =
    TextIn(label, value.orEmpty()) { onChange(it.ifEmpty { null }) }

/**
 * A field whose text is parsed: the model changes only when [parse] accepts the text, so partial input (such as
 * "10." for an amount) stays on screen. The text follows the model when it changes elsewhere (JSON view, undo).
 */
@Composable
private fun <T> ParsedIn(
    label: String,
    value: T,
    format: (T) -> String,
    parse: (String) -> Result<T>?,
    help: String? = null,
    key: String,
    singleLine: Boolean = true,
    onChange: (T) -> Unit,
) {
    var text by remember(key) { mutableStateOf(format(value)) }
    LaunchedEffect(value) {
        if (parse(text)?.getOrNull() != value) text = format(value)
    }
    val bad = parse(text) == null
    OutlinedTextField(
        value = text,
        onValueChange = { t ->
            text = t
            parse(t)?.let { onChange(it.getOrThrow()) }
        },
        label = { Text(label) },
        supportingText = (if (bad) "Not valid" + (help?.let { ": $it" } ?: "") else help)?.let { { Text(it) } },
        isError = bad,
        singleLine = singleLine,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun HexIn(label: String, value: String?, key: String, onChange: (String?) -> Unit) =
    ParsedIn(label, value, { it.orEmpty() }, ::parseHex, "even number of hex digits", key = key, onChange = onChange)

@Composable
private fun ListIn(label: String, value: List<String>?, key: String, upper: Boolean = false, onChange: (List<String>?) -> Unit) =
    ParsedIn(
        label,
        value,
        { it.orEmpty().joinToString(", ") },
        { t -> Result.success(t.split(',').map { it.trim().let { s -> if (upper) s.uppercase() else s } }.filter { it.isNotEmpty() }.ifEmpty { null }) },
        "comma separated",
        key = key,
        onChange = onChange,
    )

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> Choice(label: String, options: List<T>, value: T, name: (T) -> String, onChange: (T) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            options.forEach { o -> FilterChip(selected = o == value, onClick = { onChange(o) }, label = { Text(name(o)) }) }
        }
    }
}

@Composable
private fun Check(label: String, value: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { onChange(!value) }) {
        Checkbox(checked = value, onCheckedChange = onChange)
        Text(label)
    }
}

// Parsing -----------------------------------------------------------------------------------------------------

private fun optInt(t: String): Result<Int?>? = if (t.isBlank()) Result.success(null) else t.trim().toIntOrNull()?.let { Result.success(it) }

private fun optLong(t: String): Result<Long?>? = if (t.isBlank()) Result.success(null) else t.trim().toLongOrNull()?.let { Result.success(it) }

internal fun parseIntOrParam(t: String, optional: Boolean): Result<IntOrParam?>? {
    val s = t.trim()
    if (s.isEmpty()) return if (optional) Result.success(null) else null
    IntOrParam.parse(s)?.let { return Result.success(it) }
    return s.toLongOrNull()?.takeIf { it >= 0 }?.let { Result.success(IntOrParam.Value(it)) }
}

/** Money as typed ("10", "10.5", "10.50") to minor units, assuming 2 decimals; or a `${param}`. */
internal fun parseMoney(t: String): Result<IntOrParam?>? {
    val s = t.trim()
    if (s.isEmpty()) return Result.success(null)
    IntOrParam.parse(s)?.let { return Result.success(it) }
    val m = Regex("""^(\d+)(?:\.(\d{0,2}))?$""").matchEntire(s) ?: return null
    val minor = m.groupValues[1].toLong() * 100 + m.groupValues[2].padEnd(2, '0').toLong()
    return Result.success(IntOrParam.Value(minor))
}

internal fun IntOrParam.money(): String = when (this) {
    is IntOrParam.Ref -> "\${$paramId}"
    is IntOrParam.Value -> "${value / 100}.${(value % 100).toString().padStart(2, '0')}"
}

private fun IntOrParam.text(): String = when (this) {
    is IntOrParam.Ref -> "\${$paramId}"
    is IntOrParam.Value -> value.toString()
}

internal fun parseHex(t: String): Result<String?>? {
    val s = t.filterNot { it.isWhitespace() }.uppercase()
    if (s.isEmpty()) return Result.success(null)
    return if (s.length % 2 == 0 && s.all { it in '0'..'9' || it in 'A'..'F' }) Result.success(s) else null
}

private fun parseTags(t: String): Result<Map<String, String>?>? {
    val lines = t.lines().map { it.trim() }.filter { it.isNotEmpty() }
    if (lines.isEmpty()) return Result.success(null)
    val map = lines.map { line ->
        val (k, v) = line.split('=', limit = 2).takeIf { it.size == 2 } ?: return null
        val tag = parseHex(k)?.getOrNull() ?: return null
        val hex = parseHex(v)?.getOrNull() ?: ""
        tag to hex
    }
    return Result.success(map.toMap())
}
