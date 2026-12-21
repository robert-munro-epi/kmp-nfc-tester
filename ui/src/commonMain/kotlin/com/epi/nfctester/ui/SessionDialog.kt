package com.epi.nfctester.ui

import androidx.compose.ui.draw.clip
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.epi.nfctester.trace.UnderTest
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.unit.dp
import com.epi.nfctester.transport.DeviceInfo
import kotlinx.coroutines.flow.MutableStateFlow

/** Top bar chip: which reader is in use and whether it works. */
@Composable
internal fun DeviceChip(controller: TesterController, onClick: () -> Unit) {
    val info by (controller.transport?.info ?: NO_DEVICE).collectAsState()
    val text = when {
        controller.connecting -> "Connecting..."
        controller.deviceError != null -> "Reader problem"
        else -> info.name ?: info.model ?: controller.transportOption.label
    }
    AssistChip(onClick = onClick, label = { Text(text, maxLines = 1, softWrap = false) })
}

/** Top bar chip: the phone, app build and environment under test, kept with every saved run. */
@Composable
internal fun UnderTestChip(controller: TesterController, short: Boolean = false, onClick: () -> Unit) {
    val u = controller.details.underTest
    val who = controller.details.tester.ifBlank { if (short) "No tester" else "no tester set" }
    val label = if (short) {
        "$who  ·  ${if (u.text == "not set") "Nothing under test" else u.text}${if (u.missing) "  ·  incomplete" else ""}"
    } else {
        "$who  ·  " + if (u.missing) "Under test: ${if (u.text == "not set") "not set" else u.text + ", incomplete"}" else "Under test: ${u.text}"
    }
    AssistChip(
        onClick = onClick,
        label = { Text(label, maxLines = 1, softWrap = false, color = if (u.missing) WARNING_COLOR else Color.Unspecified) },
    )
}

/** One line with what is under test and Change, for the start panel and before saving. */
@Composable
internal fun UnderTestLine(controller: TesterController) {
    var open by remember { mutableStateOf(false) }
    if (open) SessionDetailsDialog(controller) { open = false }
    val u = controller.details.underTest
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        UnderTestTags(u) { open = true }
        if (u.missing) {
            Text("Set the phone and app build: they are saved with each run so reports can be compared.", color = WARNING_COLOR, style = MaterialTheme.typography.bodySmall)
        }
    }
}

/** "Under test" with one tag per field (a missing phone or build is an amber tag that opens the editor) and an Update button. */
@Composable
internal fun UnderTestTags(u: UnderTest, onEdit: () -> Unit) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Text("Under test", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(end = 2.dp))
        if (u.phoneOs.isNotBlank()) Tag(u.phoneOs)
        if (u.phone.isNotBlank()) Tag(u.phone) else Tag("Add phone model", onClick = onEdit)
        if (u.appBuild.isNotBlank()) Tag("Build ${u.appBuild}") else Tag("Add app build", onClick = onEdit)
        if (u.environment.isNotBlank()) Tag(u.environment.uppercase())
        SecondButton("Update", onClick = onEdit, modifier = Modifier.padding(start = 4.dp))
    }
}

@Composable
private fun Tag(text: String, onClick: (() -> Unit)? = null) {
    val warning = onClick != null
    val color = if (warning) WARNING_COLOR else MaterialTheme.colorScheme.onSurface
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        color = color,
        maxLines = 1,
        modifier = Modifier
            .border(1.dp, if (warning) WARNING_COLOR else MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(50))
            .background(if (warning) Color.Transparent else MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(50))
            .then(if (onClick != null) Modifier.clip(RoundedCornerShape(50)).clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 10.dp, vertical = 4.dp),
    )
}

/** The reader: choice, details, Reconnect and Self test, all acting at once (06-ui-ux.md section 2.2). */
@Composable
internal fun ReaderDialog(controller: TesterController, onClose: () -> Unit) {
    val info by (controller.transport?.info ?: NO_DEVICE).collectAsState()
    val caps = controller.transport?.capabilities.orEmpty()
    AlertDialog(
        onDismissRequest = onClose,
        confirmButton = { MainButton("Done", onClick = onClose) },
        title = { Text("Reader") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    controller.platform.transports.forEach { o ->
                        FilterChip(
                            selected = o.id == controller.transportOption.id,
                            enabled = !controller.running,
                            onClick = { controller.connect(o) },
                            label = { Text(o.label) },
                        )
                    }
                }
                Field("Name", info.name)
                Field("Model", info.model)
                Field("Firmware", info.firmware)
                Field("Field control", info.fieldMethod)
                Field("Can do", caps.joinToString { it.name.lowercase().replace('_', ' ') }.ifEmpty { null })
                Field("Self test", controller.selfTest)
                controller.deviceError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    SecondButton("Reconnect", enabled = !controller.running, onClick = { controller.connect() })
                    SecondButton("Self test", enabled = !controller.running && controller.transport != null, onClick = controller::runSelfTest)
                }
                Text("Self test needs a card or phone on the reader.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
    )
}

/** Session details: tester and what is under test, a draft until Save (06-ui-ux.md section 2.1). */
@Composable
internal fun SessionDetailsDialog(controller: TesterController, onClose: () -> Unit) {
    // A draft until Save, so a stray tap does not change what is saved with the next runs.
    var d by remember { mutableStateOf(controller.details) }
    val changed = d != controller.details
    AlertDialog(
        onDismissRequest = { if (!changed) onClose() },
        confirmButton = {
            if (changed) MainButton("Save", onClick = { controller.details = d; onClose() }) else MainButton("Done", onClick = onClose)
        },
        dismissButton = { if (changed) QuietButton("Cancel", onClick = onClose) },
        title = { Text("Session") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Input("Tester", d.tester) { d = d.copy(tester = it) }
                Text("Under test (saved with each run)", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("iOS", "Android").forEach { os ->
                        FilterChip(
                            selected = d.phoneOs == os,
                            onClick = { d = d.copy(phoneOs = if (d.phoneOs == os) "" else os) },
                            label = { Text(os) },
                        )
                    }
                }
                Input("Phone (model, OS version)", d.phone) { d = d.copy(phone = it) }
                controller.platform.phoneFinder?.let { finder ->
                    var phones by remember { mutableStateOf<List<ConnectedPhone>?>(null) }
                    var looking by remember { mutableStateOf(0) }
                    LaunchedEffect(finder, looking) { phones = null; phones = runCatching { finder.phones() }.getOrDefault(emptyList()) }
                    val cameraIds = controller.cameras.orEmpty().map { it.id }.toSet()
                    val usable = phones.orEmpty().filter { it.id !in cameraIds }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        itemVerticalAlignment = Alignment.CenterVertically,
                    ) {
                        usable.forEach { p ->
                            FilterChip(
                                selected = d.phone == p.text,
                                onClick = { d = d.copy(phone = p.text, phoneOs = p.os) },
                                label = { Text(p.text) },
                            )
                        }
                        when {
                            phones == null -> Text("Looking for phones on USB...", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                            usable.isEmpty() -> Text("No phone found on USB (adb with USB debugging, or an unlocked iPhone).", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                        }
                        if (phones != null) SecondButton("Rescan", onClick = { looking++ })
                    }
                }
                EnvironmentInput(d.environment) { d = d.copy(environment = it) }
                Input("App build", d.appBuild) { d = d.copy(appBuild = it) }
                if (changed) Text("Not saved yet: Save to use these for the next runs.", color = WARNING_COLOR, style = MaterialTheme.typography.bodySmall)
                controller.platform.reports?.let { Text("Reports go to ${it.location}", color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
        },
    )
}

/**
 * Edits what was under test in a saved report (06-ui-ux.md section 2.9): for the shown run or all runs.
 * [onSave] gets the new values and whether they apply to all runs.
 */
@Composable
internal fun EditUnderTestDialog(initial: UnderTest, runLabel: String, runCount: Int, onDismiss: () -> Unit, onSave: (UnderTest, Boolean) -> Unit) {
    var u by remember { mutableStateOf(initial) }
    var allRuns by remember { mutableStateOf(runCount == 1) }
    AlertDialog(
        onDismissRequest = { if (u == initial) onDismiss() },
        confirmButton = { MainButton("Save", onClick = { onSave(u, allRuns) }) },
        dismissButton = { QuietButton("Cancel", onClick = onDismiss) },
        title = { Text("Under test") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("iOS", "Android").forEach { os ->
                        FilterChip(selected = u.phoneOs == os, onClick = { u = u.copy(phoneOs = if (u.phoneOs == os) "" else os) }, label = { Text(os) })
                    }
                }
                Input("Phone (model, OS version)", u.phone) { u = u.copy(phone = it) }
                EnvironmentInput(u.environment) { u = u.copy(environment = it) }
                Input("App build", u.appBuild) { u = u.copy(appBuild = it) }
                if (runCount > 1) {
                    Text("Apply to", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = !allRuns, onClick = { allRuns = false }, label = { Text("This run ($runLabel)") })
                        FilterChip(selected = allRuns, onClick = { allRuns = true }, label = { Text("All $runCount runs") })
                    }
                }
                Text("Saved in the report's JSON and Markdown.", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            }
        },
    )
}

@Composable
private fun Field(label: String, value: String?) {
    Row(Modifier.fillMaxWidth()) {
        Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(0.35f))
        Text(value ?: "-", modifier = Modifier.weight(0.65f))
    }
}

/** Epi environments offered as chips; any other name can be typed. */
internal val EPI_ENVIRONMENTS = listOf("DEV", "INT", "UAT", "PROD")

@Composable
private fun EnvironmentInput(value: String, onChange: (String) -> Unit) {
    Text("Environment", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    // A value from an older report that is not one of the chips stays shown, so it can be cleared.
    val other = value.takeIf { v -> v.isNotBlank() && EPI_ENVIRONMENTS.none { it.equals(v, ignoreCase = true) } }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        (EPI_ENVIRONMENTS + listOfNotNull(other)).forEach { env ->
            val on = value.equals(env, ignoreCase = true)
            FilterChip(selected = on, onClick = { onChange(if (on) "" else env) }, label = { Text(env) })
        }
    }
}

@Composable
private fun Input(label: String, value: String, onChange: (String) -> Unit) {
    OutlinedTextField(value = value, onValueChange = onChange, label = { Text(label) }, singleLine = true, modifier = Modifier.fillMaxWidth())
}

private val NO_DEVICE = MutableStateFlow(DeviceInfo())
