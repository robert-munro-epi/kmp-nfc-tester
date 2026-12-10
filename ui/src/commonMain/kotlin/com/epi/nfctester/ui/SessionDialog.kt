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
                Input("App build", d.appBuild) { controller.details = d.copy(appBuild = it) }
                Input("Environment", d.environment) { controller.details = d.copy(environment = it) }
                controller.platform.reports?.let { Text("Reports go to ${it.location}", color = MaterialTheme.colorScheme.onSurfaceVariant) }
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
