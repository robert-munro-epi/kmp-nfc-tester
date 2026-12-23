package com.epi.nfctester.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.epi.nfctester.scenario.ScenarioStatus
import com.epi.nfctester.scenario.SequenceJoin
import com.epi.nfctester.transport.Capability

/**
 * Builds a sequence (06-ui-ux.md section 2.18): scenarios in order, repeats allowed, run as one run with a gap
 * between them. [onBuilt] after Create, to show the sequence.
 */
@Composable
internal fun SequenceDialog(controller: TesterController, onDismiss: () -> Unit, onBuilt: () -> Unit) {
    val scenarios = controller.catalog.filterIsInstance<CatalogEntry.Valid>().map { it.scenario }.filter { it.status != ScenarioStatus.DISABLED }
    val parts = remember { mutableStateListOf<String>().apply { addAll(controller.sequenceParts) } }
    var gap by remember { mutableStateOf(controller.sequenceGapMs.toString()) }
    var auto by remember { mutableStateOf(controller.sequenceAuto) }
    var join by remember { mutableStateOf(controller.sequenceJoin) }
    var skipLifts by remember { mutableStateOf(controller.sequenceSkipLifts) }
    val fieldControl = Capability.FIELD_CONTROL in controller.platform.capabilities
    val gapMs = gap.trim().toLongOrNull()?.takeIf { it in (if (join == SequenceJoin.FIELD_OFF) 1L else 0L)..600_000 }
    val askAtEnd = auto || join != SequenceJoin.LIFT
    fun name(id: String) = scenarios.firstOrNull { it.id == id }?.let { "${it.number.toString().padStart(2, '0')} ${it.title}" } ?: id

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Sequence") },
        text = {
            Column(Modifier.heightIn(max = 560.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("The scenarios run one after another as one run, in this order.")
                if (parts.isEmpty()) Text("Add scenarios below.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                parts.forEachIndexed { i, id ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("${i + 1}. ${name(id)}", modifier = Modifier.weight(1f))
                        QuietButton("Up", enabled = i > 0, onClick = { parts.add(i - 1, parts.removeAt(i)) })
                        QuietButton("Remove", onClick = { parts.removeAt(i) })
                    }
                }
                Text("Add", style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    scenarios.forEach { s ->
                        FilterChip(selected = false, onClick = { parts += s.id }, label = { Text("${s.number.toString().padStart(2, '0')} ${s.title}") })
                    }
                }
                Text("Between scenarios", style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SequenceJoin.entries.forEach { j ->
                        val usable = j != SequenceJoin.FIELD_OFF || fieldControl
                        FilterChip(selected = join == j, enabled = usable, onClick = { join = j }, label = { Text(j.label + if (usable) "" else " (needs field control)") })
                    }
                }
                if (join != SequenceJoin.LIFT) {
                    Text(
                        "Like an EMV Try Again outcome: the next scenario starts with the phone still on the reader. " +
                            if (join == SequenceJoin.FIELD_OFF) "The field goes off for the gap (Field Off Request hold time), so the phone sees a new reader." else "The phone sees no change, so it may replay its last answer.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                OutlinedTextField(
                    value = gap,
                    onValueChange = { gap = it },
                    label = { Text(if (join == SequenceJoin.FIELD_OFF) "Field off hold time (ms)" else "Gap between scenarios (ms)") },
                    isError = gapMs == null,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(askAtEnd, { auto = it }, enabled = join == SequenceJoin.LIFT)
                    Text("Auto: do not stop between scenarios, ask all the questions at the end")
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(skipLifts, { skipLifts = it })
                    Text("Auto skip lifts: no tap waits for the phone to be lifted")
                }
                if (!askAtEnd) {
                    Text(
                        "Each scenario's questions are asked when it ends, before the next one starts (Answer later skips them).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        confirmButton = {
            MainButton(
                if (controller.sequence == null) "Create" else "Update",
                enabled = parts.isNotEmpty() && gapMs != null && !controller.running,
                onClick = {
                    if (controller.buildSequence(parts.toList(), gapMs!!, auto, join, skipLifts) != null) {
                        onDismiss()
                        onBuilt()
                    }
                },
            )
        },
        dismissButton = { QuietButton("Cancel", onClick = onDismiss) },
    )
}
