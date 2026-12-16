package com.epi.nfctester.ui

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
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
    val who = controller.details.tester.ifBlank { "no tester set" }
    AssistChip(onClick = onClick, label = { Text("$text  ·  $who") })
}

/** Top bar chip: the phone, app build and environment under test, kept with every saved run. */
@Composable
internal fun UnderTestChip(controller: TesterController, onClick: () -> Unit) {
    val u = controller.details.underTest
    AssistChip(
        onClick = onClick,
        label = { Text(if (u.missing) "Under test: ${if (u.text == "not set") "not set" else u.text + ", incomplete"}" else "Under test: ${u.text}", color = if (u.missing) WARNING_COLOR else Color.Unspecified) },
    )
}

/** One line with what is under test and Change, for the start panel and before saving. */
@Composable
internal fun UnderTestLine(controller: TesterController) {
    var open by remember { mutableStateOf(false) }
    if (open) SessionDialog(controller) { open = false }
    val u = controller.details.underTest
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(Modifier.weight(1f, fill = false)) {
            Text("Under test: ${u.text}", fontWeight = FontWeight.Medium)
            if (u.missing) {
                Text("Set the phone and app build: they are saved with each run so reports can be compared.", color = WARNING_COLOR, style = MaterialTheme.typography.bodySmall)
            }
        }
        TextButton(onClick = { open = true }) { Text(if (u.missing) "Set" else "Change") }
    }
}

/** Reader and session details (06-ui-ux.md section 2.1 and 2.2). */
@Composable
internal fun SessionDialog(controller: TesterController, onClose: () -> Unit) {
    val info by (controller.transport?.info ?: NO_DEVICE).collectAsState()
    val caps = controller.transport?.capabilities.orEmpty()
    AlertDialog(
        onDismissRequest = onClose,
        confirmButton = { TextButton(onClick = onClose) { Text("Done") } },
        title = { Text("Reader and session") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Reader", style = MaterialTheme.typography.titleSmall)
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
                    OutlinedButton(enabled = !controller.running, onClick = { controller.connect() }) { Text("Reconnect") }
                    OutlinedButton(enabled = !controller.running && controller.transport != null, onClick = controller::runSelfTest) { Text("Self test") }
                }
                Text("Self test needs a card or phone on the reader.", color = MaterialTheme.colorScheme.onSurfaceVariant)

                Text("Session", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp))
                val d = controller.details
                Input("Tester", d.tester) { controller.details = d.copy(tester = it) }
                Text("Under test (saved with each run)", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("iOS", "Android").forEach { os ->
                        FilterChip(
                            selected = d.phoneOs == os,
                            onClick = { controller.details = d.copy(phoneOs = if (d.phoneOs == os) "" else os) },
                            label = { Text(os) },
                        )
                    }
                }
                Input("Phone (model, OS version)", d.phone) { controller.details = d.copy(phone = it) }
                controller.platform.phoneScreen?.let { screen ->
                    var phones by remember { mutableStateOf<List<PhoneDevice>?>(null) }
                    LaunchedEffect(screen) { phones = runCatching { screen.devices() }.getOrDefault(emptyList()) }
                    val cameraSerials = controller.cameras.orEmpty().mapNotNull { it.adbSerial }.toSet()
                    val usable = phones.orEmpty().filter { it.problem == null && it.serial !in cameraSerials }
                    if (usable.isNotEmpty()) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            usable.forEach { p ->
                                AssistChip(onClick = { controller.details = d.copy(phone = p.name, phoneOs = "Android") }, label = { Text("Use ${p.name} (adb)") })
                            }
                        }
                    }
                }
                Input("App build", d.appBuild) { controller.details = d.copy(appBuild = it) }
                Input("Environment", d.environment) { controller.details = d.copy(environment = it) }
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
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = { onSave(u, allRuns) }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
        title = { Text("Under test") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("iOS", "Android").forEach { os ->
                        FilterChip(selected = u.phoneOs == os, onClick = { u = u.copy(phoneOs = if (u.phoneOs == os) "" else os) }, label = { Text(os) })
                    }
                }
                Input("Phone (model, OS version)", u.phone) { u = u.copy(phone = it) }
                Input("App build", u.appBuild) { u = u.copy(appBuild = it) }
                Input("Environment", u.environment) { u = u.copy(environment = it) }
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

@Composable
private fun Input(label: String, value: String, onChange: (String) -> Unit) {
    OutlinedTextField(value = value, onValueChange = onChange, label = { Text(label) }, singleLine = true, modifier = Modifier.fillMaxWidth())
}

private val NO_DEVICE = MutableStateFlow(DeviceInfo())
