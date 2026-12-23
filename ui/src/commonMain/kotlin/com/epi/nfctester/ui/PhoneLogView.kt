package com.epi.nfctester.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.epi.nfctester.trace.PhoneLog

/** The wallet and NFC lines of the phone under test's log for a run (06-ui-ux.md section 2.16). */
@Composable
internal fun PhoneLogView(log: PhoneLog?, recording: Boolean = false, modifier: Modifier = Modifier) {
    SelectionContainer(modifier) {
        LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            if (recording) item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                    Text("Recording the phone log until the run is saved (at most 5 min after it ends)...")
                }
            }
            if (log == null) {
                if (!recording) item { Text("No phone log for this run.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
                return@LazyColumn
            }
            if (log.device.isNotBlank()) item {
                Text("${log.device}  ·  ${log.source}  ·  ${log.lines.size} lines", style = MaterialTheme.typography.titleSmall)
            }
            items(log.summary) { Text(it, fontWeight = FontWeight.SemiBold) }
            items(log.problems) { Text(it, color = WARNING_COLOR) }
            if (log.lines.isEmpty() && log.problems.isEmpty()) item {
                Text("No wallet or NFC lines in the log during the run.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            item { Text("") }
            items(log.lines) { l ->
                val tenths = kotlin.math.round(l.t / 100).toLong()
                val time = "${if (tenths < 0) "-" else "+"}${kotlin.math.abs(tenths) / 10}.${kotlin.math.abs(tenths) % 10} s"
                Text(
                    "${time.padStart(8)}  ${l.level.ifEmpty { "-" }} ${l.tag}: ${l.text}",
                    fontFamily = FontFamily.Monospace,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (l.level == "E" || l.level == "F") MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                )
            }
            if (log.dropped > 0) item { Text("... ${log.dropped} more lines not kept", color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    }
}
