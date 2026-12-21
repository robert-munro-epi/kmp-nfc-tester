package com.epi.nfctester.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.epi.nfctester.trace.Snapshot
import com.epi.nfctester.trace.inTimeOrder

/**
 * The camera button group in the top bar (06-ui-ux.md section 2.12): the button takes a snapshot now with the current
 * choices; the attached menu has the sources and when to take them. Without a run the button opens the settings.
 */
@Composable
internal fun snapshotAction(controller: TesterController, run: ActiveRun?, openDialog: () -> Unit): BarAction {
    val c = controller.snapshotChoice
    val p = controller.platform
    fun set(choice: SnapshotChoice) { controller.snapshotChoice = choice }
    val menu = buildList {
        if (run != null) add(BarMenuItem("Snapshot with a note...", onClick = openDialog))
        add(BarMenuItem.header("Record data"))
        add(BarMenuItem("Run state", c.state) { set(c.copy(state = !c.state)) })
        add(BarMenuItem("Tester app screen", c.testerApp) { set(c.copy(testerApp = !c.testerApp)) })
        if (p.phoneScreen != null) add(BarMenuItem("Phone screenshot (${p.phoneScreen.label})", c.phone) { set(c.copy(phone = !c.phone)) })
        if (p.camera != null) add(BarMenuItem("Camera phone photo", c.camera) { set(c.copy(camera = !c.camera)) })
        if (p.phoneLogs != null) add(BarMenuItem("Phone log (wallet app lines)", controller.phoneLog) { controller.phoneLog = !controller.phoneLog })
        add(BarMenuItem.header("Record events"))
        if (p.camera != null) add(BarMenuItem("Taps on the camera phone screen", controller.cameraTaps) { controller.cameraTaps = !controller.cameraTaps })
        add(BarMenuItem("At each step", controller.snapshotEachStep) { controller.snapshotEachStep = !controller.snapshotEachStep })
        add(BarMenuItem("When the run ends", controller.snapshotAtEnd) { controller.snapshotAtEnd = !controller.snapshotAtEnd })
        add(BarMenuItem("After the lift (${controller.snapshotsAfterLift.takeIf { it > 0 } ?: 2})", controller.snapshotsAfterLift > 0) {
            controller.snapshotsAfterLift = if (controller.snapshotsAfterLift > 0) 0 else 2
        })
        add(BarMenuItem.header("Settings"))
        add(BarMenuItem("Phones and cameras...", onClick = openDialog))
    }
    val auto = listOfNotNull(
        "each step".takeIf { controller.snapshotEachStep },
        "lift".takeIf { controller.snapshotsAfterLift > 0 },
        "end".takeIf { controller.snapshotAtEnd },
    )
    val label = when {
        run == null -> "Snapshot settings"
        run.snapshotting > 0 && !run.stepBusy -> "Taking snapshot"
        else -> "Snapshot now"
    } + if (auto.isNotEmpty()) " (auto: ${auto.joinToString(", ")})" else ""
    return BarAction(
        label,
        enabled = run == null || run.snapshotting == 0 || run.stepBusy,
        primary = controller.snapshotEachStep,
        icon = BarIcons.Camera,
        menu = menu,
    ) { if (run != null) controller.snapshot(run) else openDialog() }
}

/**
 * Snapshot with a note, or (no [run]) the snapshot settings: what to keep, the phone when several are on adb,
 * the camera phone, and when to take them.
 */
@Composable
internal fun SnapshotDialog(controller: TesterController, run: ActiveRun?, onDismiss: () -> Unit) {
    var choice by remember { mutableStateOf(controller.snapshotChoice) }
    var note by remember { mutableStateOf("") }
    val screen = controller.platform.phoneScreen
    val link = controller.platform.camera
    var devices by remember { mutableStateOf<List<PhoneDevice>?>(null) }
    var devicesError by remember { mutableStateOf<String?>(null) }
    var cameraError by remember { mutableStateOf<String?>(null) }
    var looking by remember { mutableStateOf(0) }
    var address by remember { mutableStateOf(controller.cameraAddress) }
    LaunchedEffect(screen, choice.phone, looking) {
        if (screen != null && choice.phone) {
            devicesError = null
            try {
                val cameraSerials = controller.cameras.orEmpty().mapNotNull { it.adbSerial }.toSet()
                devices = screen.devices().filter { it.serial !in cameraSerials }
            } catch (e: SnapshotException) {
                devicesError = e.message
            }
        }
    }
    LaunchedEffect(link, choice.camera, looking) {
        if (link != null && choice.camera) {
            cameraError = null
            try {
                controller.findCameras()
            } catch (e: SnapshotException) {
                cameraError = e.message
            }
        }
    }
    fun keep() {
        controller.snapshotChoice = choice
        controller.cameraAddress = address.trim()
    }
    AlertDialog(
        onDismissRequest = { keep(); onDismiss() },
        title = { Text(if (run != null) "Snapshot" else "Snapshot settings") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    "Snapshots are kept with the run in the report, at their point of the trace.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                CheckRow("Run state (status and last step)", choice.state) { choice = choice.copy(state = it) }
                CheckRow("Tester app screen", choice.testerApp) { choice = choice.copy(testerApp = it) }
                CheckRow(
                    if (screen != null) "Phone under test: screenshot (${screen.label})" else "Phone under test: screenshot (needs adb, desktop only)",
                    choice.phone && screen != null,
                    enabled = screen != null,
                ) { choice = choice.copy(phone = it) }
                if (screen != null && choice.phone) {
                    val list = devices
                    when {
                        devicesError != null -> Text(devicesError!!, color = MaterialTheme.colorScheme.error)
                        list == null -> Text("Looking for phones...", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        list.isEmpty() -> Text("No phone under test on ${screen.label}. Connect it with USB and turn on USB debugging.", color = WARNING_COLOR)
                        else -> list.forEach { d ->
                            Choice(d.name + (d.problem?.let { "  ($it)" } ?: ""), d.serial == controller.snapshotDevice || (list.size == 1 && controller.snapshotDevice == null), d.problem == null) {
                                controller.snapshotDevice = d.serial
                            }
                        }
                    }
                }
                CheckRow(
                    if (link != null) "Phone under test: photo from the camera phone" else "Phone under test: photo from the camera phone (desktop only)",
                    choice.camera && link != null,
                    enabled = link != null,
                ) { choice = choice.copy(camera = it) }
                if (link != null && choice.camera) {
                    val list = controller.cameras
                    when {
                        cameraError != null -> Text(cameraError!!, color = MaterialTheme.colorScheme.error)
                        list == null -> Text("Looking for camera phones...", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        list.isEmpty() -> Text(
                            "No camera phone found. Open the NFC Tester Camera app on the second phone, point it at the phone under test, and connect it with USB (or enter its Wi-Fi address).",
                            color = WARNING_COLOR,
                        )
                        else -> list.forEach { cam ->
                            Choice("${cam.name}  (${cam.via})", cam.id == controller.snapshotCamera || (list.size == 1 && controller.snapshotCamera == null)) {
                                controller.snapshotCamera = cam.id
                            }
                        }
                    }
                    OutlinedTextField(
                        address, { address = it },
                        label = { Text("Camera phone Wi-Fi address (optional, host:port)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (link != null) {
                    CheckRow("Add photos tapped on the camera phone screen to the run, at the time of the tap", controller.cameraTaps) {
                        controller.cameraTaps = it
                    }
                }
                if ((screen != null && choice.phone) || (link != null && choice.camera)) {
                    QuietButton("Look again", onClick = { controller.cameraAddress = address.trim(); devices = null; looking++ })
                }
                if (run != null) OutlinedTextField(note, { note = it }, label = { Text("Note (optional)") }, modifier = Modifier.fillMaxWidth())
                if (controller.platform.phoneLogs != null) {
                    CheckRow("Record the wallet app's log on the phone under test (adb logcat, or idevicesyslog on iPhone)", controller.phoneLog) {
                        controller.phoneLog = it
                    }
                    if (controller.phoneLog) OutlinedTextField(
                        controller.walletAppId, { controller.walletAppId = it.trim() },
                        label = { Text("Wallet app id (Android packages starting with it)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                CheckRow("Also at each step (tap start, phone detected, waits, lift, questions)", controller.snapshotEachStep) { controller.snapshotEachStep = it }
                CheckRow("Also when each run ends", controller.snapshotAtEnd) { controller.snapshotAtEnd = it }
                Text("After the phone is lifted", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf(0, 1, 2, 3, 5).forEach { n ->
                        FilterChip(
                            selected = controller.snapshotsAfterLift == n,
                            onClick = { controller.snapshotsAfterLift = n },
                            label = { Text(if (n == 0) "None" else "$n") },
                        )
                    }
                }
                if (controller.snapshotsAfterLift > 0) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf(1, 2, 3, 5, 10).forEach { s ->
                            FilterChip(
                                selected = controller.afterLiftSeconds == s,
                                onClick = { controller.afterLiftSeconds = s },
                                label = { Text("every $s s") },
                            )
                        }
                    }
                    Text(
                        "The wallet result screen often changes after the lift: snapshots at " +
                            (1..controller.snapshotsAfterLift).joinToString(", ") { "${it * controller.afterLiftSeconds}" } + " s after it.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                Text("Image size in the report", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SnapshotSize.entries.forEach { size ->
                        FilterChip(selected = controller.snapshotSize == size, onClick = { controller.snapshotSize = size }, label = { Text(size.label) })
                    }
                }
                Text(
                    "Images are scaled to this longest side and saved as JPEG, so reports stay small and cost fewer tokens when an AI tool reads them.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        },
        confirmButton = {
            if (run != null) {
                MainButton("Take snapshot", enabled = choice.copy(phone = choice.phone && screen != null, camera = choice.camera && link != null).any, onClick = {
                    keep()
                    onDismiss()
                    controller.snapshot(run, note, choice)
                })
            } else {
                MainButton("Done", onClick = { keep(); onDismiss() })
            }
        },
        dismissButton = { if (run != null) QuietButton("Cancel", onClick = onDismiss) },
    )
}

@Composable
private fun Choice(label: String, selected: Boolean, enabled: Boolean = true, onSelect: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(enabled = enabled, onClick = onSelect), verticalAlignment = Alignment.CenterVertically) {
        RadioButton(selected = selected, onClick = onSelect, enabled = enabled)
        Text(label)
    }
}

@Composable
private fun CheckRow(label: String, checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(enabled = enabled) { onChange(!checked) }, verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked, onChange, enabled = enabled)
        Text(label, color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** A snapshot to show, with its image bytes (in memory for the run on screen, read from the store for saved sessions). */
internal class ShownSnapshot(val meta: Snapshot, val tester: ByteArray?, val phone: ByteArray?, val camera: ByteArray? = null)

@Composable
internal fun SnapshotList(snapshots: List<ShownSnapshot>, taking: Boolean = false, modifier: Modifier = Modifier) {
    var zoom by remember { mutableStateOf<ImageBitmap?>(null) }
    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (taking) Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(Modifier.width(20.dp))
            Text("Taking snapshot...")
        }
        if (snapshots.isEmpty() && !taking) Text("No snapshots.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        val order = snapshots.map { it.meta }.inTimeOrder()
        snapshots.sortedBy { order.indexOf(it.meta) }.asReversed().forEach { s ->
            val m = s.meta
            Surface(tonalElevation = 1.dp, shape = MaterialTheme.shapes.small, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        listOfNotNull(
                            "#${m.number}",
                            m.kindText,
                            m.offsetText ?: m.at.substringAfter('T').take(8),
                            m.lastStep?.let { "after $it" },
                            "${m.eventCount} events",
                        ).joinToString("  ·  "),
                        fontWeight = FontWeight.Medium,
                    )
                    if (m.note.isNotBlank()) Text(m.note)
                    m.state?.let { Text("State: $it", color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    m.problems.forEach { Text(it, color = WARNING_COLOR) }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        s.tester?.let { Thumb("Tester app", it) { b -> zoom = b } }
                        s.phone?.let { Thumb("Phone${m.phoneDevice?.let { d -> " ($d)" } ?: ""}", it) { b -> zoom = b } }
                        s.camera?.let { Thumb("Camera${m.cameraDevice?.let { d -> " ($d)" } ?: ""}", it) { b -> zoom = b } }
                    }
                }
            }
        }
    }
    zoom?.let { bitmap ->
        Dialog(onDismissRequest = { zoom = null }) {
            Surface(shape = MaterialTheme.shapes.medium) {
                Image(bitmap, "Snapshot", Modifier.padding(8.dp).clickable { zoom = null }, contentScale = ContentScale.Fit)
            }
        }
    }
}

@Composable
internal fun Thumb(label: String, png: ByteArray, onOpen: (ImageBitmap) -> Unit) {
    val bitmap = remember(png) { decodeImage(png) }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium)
        if (bitmap == null) {
            Text("Image cannot be shown", color = MaterialTheme.colorScheme.error)
        } else {
            Image(
                bitmap, label,
                Modifier.heightIn(max = 360.dp).width(if (bitmap.width > bitmap.height) 480.dp else 200.dp).clickable { onOpen(bitmap) },
                contentScale = ContentScale.Fit,
            )
        }
    }
}
