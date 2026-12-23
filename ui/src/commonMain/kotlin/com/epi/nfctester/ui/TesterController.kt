package com.epi.nfctester.ui

import com.epi.nfctester.trace.TraceEntry
import com.epi.nfctester.transport.RemovalResult
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.epi.nfctester.emv.dictionary.CommandNames
import com.epi.nfctester.emv.toHex
import com.epi.nfctester.scenario.BundledScenarios
import com.epi.nfctester.scenario.OutcomeDefinition
import com.epi.nfctester.scenario.Parameter
import com.epi.nfctester.scenario.ParameterType
import com.epi.nfctester.scenario.LoadResult
import com.epi.nfctester.scenario.Scenario
import com.epi.nfctester.scenario.ScenarioLoader
import com.epi.nfctester.scenario.ScenarioOutcome
import com.epi.nfctester.scenario.ScenarioSequence
import com.epi.nfctester.scenario.SequenceJoin
import com.epi.nfctester.scenario.ScenarioStatus
import com.epi.nfctester.scenario.ScenarioValidator
import com.epi.nfctester.scenario.Step
import com.epi.nfctester.scenario.StepOp
import com.epi.nfctester.scenario.TapItem
import com.epi.nfctester.scenario.ValidationIssue
import com.epi.nfctester.scenario.errors
import com.epi.nfctester.scenario.requiredCapabilities
import com.epi.nfctester.scenario.run.PauseDecision
import com.epi.nfctester.scenario.run.PausedCommand
import com.epi.nfctester.scenario.run.RunAssembler
import com.epi.nfctester.scenario.run.RunResult
import com.epi.nfctester.scenario.run.RunnerHost
import com.epi.nfctester.scenario.run.ScenarioRunner
import com.epi.nfctester.trace.DeviceSnapshot
import com.epi.nfctester.trace.MarkdownReport
import com.epi.nfctester.trace.Run
import com.epi.nfctester.trace.RunMode
import com.epi.nfctester.trace.RunOutcome
import com.epi.nfctester.trace.RunStatus
import com.epi.nfctester.trace.SessionFile
import com.epi.nfctester.trace.SessionInfo
import com.epi.nfctester.trace.SessionJson
import com.epi.nfctester.trace.Snapshot
import com.epi.nfctester.trace.ScenarioRef
import com.epi.nfctester.trace.ReportImport
import com.epi.nfctester.trace.UnderTest
import com.epi.nfctester.trace.PhoneLog
import com.epi.nfctester.trace.PhoneLogLine
import com.epi.nfctester.trace.WalletLog
import com.epi.nfctester.trace.withPhoneLog
import com.epi.nfctester.trace.LiftResult
import com.epi.nfctester.trace.TraceEvent
import com.epi.nfctester.trace.TraceRecorder
import com.epi.nfctester.transport.CardSession
import com.epi.nfctester.transport.LinkLost
import com.epi.nfctester.transport.NfcTransport
import com.epi.nfctester.transport.ReaderMissing
import com.epi.nfctester.transport.TransportException
import com.epi.nfctester.transport.fake.FakeTransport
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.json.JsonPrimitive
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlin.time.TimeSource

/** Session details the tester types in (07-trace-and-reports.md section 2). */
data class SessionDetails(
    val tester: String = "",
    val phone: String = "",
    val phoneOs: String = "",
    val appBuild: String = "",
    val environment: String = "",
) {
    val underTest: UnderTest get() = UnderTest(phone.trim(), phoneOs, appBuild.trim(), environment.trim())
}

/**
 * State of the tester session: the transport, the session details, the run in progress and the saved runs.
 * All calls come from the UI thread. Runs are launched in [scope]; transports switch threads themselves.
 */
class TesterController(val platform: PlatformInfo, private val scope: CoroutineScope, private val clock: Clock = Clock.System) {
    val outcomeDefinitions: List<OutcomeDefinition> = BundledScenarios.outcomes()

    /** Scenario list: bundled plus [PlatformInfo.scenarios]. */
    var catalog by mutableStateOf(ScenarioCatalog.load(platform, platform.scenarios))
        private set

    fun reloadScenarios() {
        catalog = ScenarioCatalog.load(platform, platform.scenarios)
    }

    // Sequence: several scenarios run one after another as one run (06-ui-ux.md section 2.18).

    /** The sequence built in the sequence dialog, listed first in Scenarios; null until one is built. */
    var sequence by mutableStateOf<CatalogEntry.Valid?>(null)
        private set

    /** Scenario ids of [sequence] in order (repeats allowed), the gap between them and whether questions wait for the end. */
    var sequenceParts by mutableStateOf<List<String>>(emptyList())
        private set
    var sequenceGapMs by mutableStateOf(200L)
        private set
    var sequenceAuto by mutableStateOf(false)
        private set
    var sequenceJoin by mutableStateOf(SequenceJoin.LIFT)
        private set
    var sequenceSkipLifts by mutableStateOf(false)
        private set

    /** The sequence dialog is open. */
    var sequenceDialog by mutableStateOf(false)

    /**
     * Builds [sequence] from catalog scenario ids; [auto]: no questions between the scenarios; [join]: how one
     * scenario hands over to the next; [skipLifts]: no tap waits for the lift.
     */
    fun buildSequence(
        ids: List<String>,
        gapMs: Long,
        auto: Boolean,
        join: SequenceJoin = SequenceJoin.LIFT,
        skipLifts: Boolean = false,
    ): CatalogEntry.Valid? {
        val valid = catalog.filterIsInstance<CatalogEntry.Valid>()
        val parts = ids.mapNotNull { id -> valid.firstOrNull { it.scenario.id == id }?.scenario }
        if (parts.isEmpty() || gapMs < 0) return null
        val s = ScenarioSequence.compose(parts, gapMs, askBetween = !auto, join = join, skipLifts = skipLifts)
        sequenceParts = parts.map { it.id }
        sequenceGapMs = gapMs
        sequenceAuto = auto
        sequenceJoin = join
        sequenceSkipLifts = skipLifts
        return CatalogEntry.Valid(
            SEQUENCE_ENTRY,
            s,
            ScenarioValidator.validate(s, outcomeDefinitions, valid.map { it.scenario }, platform.capabilities),
            s.requiredCapabilities(),
        ).also { sequence = it }
    }

    /** Removes [sequence] from Scenarios; the dialog starts empty next time. Not while the sequence runs. */
    fun clearSequence() {
        val seq = sequence ?: return
        if (running && active?.scenario?.id == seq.scenario.id) return
        sequence = null
        sequenceParts = emptyList()
    }

    /** The sequence (when built) then the catalog, as listed in Scenarios. */
    val entries: List<CatalogEntry> get() = listOfNotNull(sequence) + catalog

    // Scenario editor (06-ui-ux.md section 2.8).

    var editor by mutableStateOf<EditorState?>(null)
        private set

    /** Stored scenarios open in place; bundled ones open as a copy. */
    fun editScenario(entry: CatalogEntry.Valid) {
        editor = if (entry.editable) EditorState(entry.scenario, entry.fileName) else EditorState(copyOf(entry.scenario), null)
    }

    fun duplicateScenario(scenario: Scenario) {
        editor = EditorState(copyOf(scenario), null)
    }

    fun newScenario() {
        val id = uniqueId("new-scenario")
        editor = EditorState(
            Scenario(
                format = Scenario.FORMAT,
                id = id,
                number = nextNumber(),
                title = "New scenario",
                summary = "What this scenario checks",
                outcomes = listOf(ScenarioOutcome("result", "What did the app show?", "success")),
                flow = listOf(TapItem(steps = listOf(Step(StepOp.SELECT_PPSE)))),
            ),
            null,
        )
    }

    /** Opens a picked file in the editor; saving adds it (or replaces the file with the same name). Returns an error. */
    suspend fun importScenario(): String? {
        val store = platform.scenarios ?: return "Scenarios cannot be stored on this platform"
        val (name, text) = try {
            store.pickImport() ?: return null
        } catch (e: Exception) {
            return "Could not read the file: ${e.message ?: e}"
        }
        return when (val r = ScenarioLoader.load(name, text)) {
            is LoadResult.Failed -> "$name: ${r.error}"
            is LoadResult.Loaded -> {
                val file = ScenarioCatalog.fileName(r.scenario.id)
                val existing = catalog.firstOrNull { it.fileName == file }
                editor = EditorState(r.scenario, existing?.takeIf { it.editable }?.fileName).apply {
                    dirty = true
                    message = when {
                        existing == null -> "Imported $name. Save to add it."
                        existing.editable -> "Imported $name. Save replaces the scenario with the same id."
                        else -> "Imported $name. Save puts it in place of the bundled scenario with the same id on this device."
                    }
                }
                null
            }
        }
    }

    /** Validation of the draft against the other scenarios (the file it replaces excluded). */
    fun editorIssues(e: EditorState): List<ValidationIssue> {
        val others = catalog.filterIsInstance<CatalogEntry.Valid>()
            .filter { it.fileName != e.fileName && it.fileName != e.originalFile }
            .map { it.scenario }
        return ScenarioValidator.validate(e.draft, outcomeDefinitions, others, platform.capabilities)
    }

    /** Writes the draft to the store. Returns false (with [EditorState.message]) when it cannot. */
    fun saveEditor(): Boolean {
        val e = editor ?: return false
        val store = platform.scenarios ?: return false.also { e.message = "Scenarios cannot be stored on this platform" }
        if (e.jsonError != null) return false.also { e.message = "Fix the JSON first" }
        val file = e.fileName
        val clash = catalog.firstOrNull { it.fileName == file && it.editable && file != e.originalFile }
        if (clash != null) return false.also { e.message = "$file already exists: change the id" }
        try {
            store.save(file, ScenarioLoader.encode(e.draft))
            e.originalFile?.takeIf { it != file }?.let(store::delete)
        } catch (x: Exception) {
            e.message = "Could not save: ${x.message ?: x}"
            return false
        }
        e.originalFile = file
        e.dirty = false
        reloadScenarios()
        val errors = editorIssues(e).errors.size
        e.message = buildString {
            append("Saved $file")
            if (errors > 0) append(" with $errors error${if (errors > 1) "s" else ""}: it shows as Invalid")
            if (store.replacesBundled) append(". Commit it so the others get it.")
        }
        return true
    }

    /** Deletes a stored scenario file; returns an error message, or null when done. */
    fun deleteScenario(entry: CatalogEntry.Valid): String? {
        if (!entry.editable) return "Bundled scenarios cannot be deleted."
        return try {
            platform.scenarios?.delete(entry.fileName)
            reloadScenarios()
            null
        } catch (x: Exception) {
            "Could not delete: ${x.message ?: x}"
        }
    }

    fun deleteEditorFile() {
        val e = editor ?: return
        val file = e.originalFile ?: return
        try {
            platform.scenarios?.delete(file)
        } catch (x: Exception) {
            e.message = "Could not delete: ${x.message ?: x}"
            return
        }
        editor = null
        reloadScenarios()
    }

    fun exportEditor() {
        val e = editor ?: return
        try {
            platform.scenarios?.export(e.fileName, ScenarioLoader.encode(e.draft))
        } catch (x: Exception) {
            e.message = "Could not export: ${x.message ?: x}"
        }
    }

    fun closeEditor() {
        if (active?.draft == true) {
            if (running) return
            active = null
        }
        editor = null
    }

    private fun copyOf(s: Scenario) = s.copy(
        id = uniqueId("${s.id}-copy"),
        number = nextNumber(),
        title = "${s.title} (copy)",
        status = ScenarioStatus.UNCONFIRMED,
    )

    private fun uniqueId(base: String): String {
        val used = catalog.mapNotNull { (it as? CatalogEntry.Valid)?.scenario?.id }.toSet() + catalog.map { it.fileName.removeSuffix(ScenarioCatalog.SUFFIX) }
        return generateSequence(1) { it + 1 }.map { if (it == 1) base else "$base-$it" }.first { it !in used }
    }

    private fun nextNumber() = (catalog.mapNotNull { (it as? CatalogEntry.Valid)?.scenario?.number }.maxOrNull() ?: 0) + 1

    var transportOption by mutableStateOf(platform.transports.first())
        private set
    var transport by mutableStateOf<NfcTransport?>(null)
        private set
    var deviceError by mutableStateOf<String?>(null)
        private set
    var connecting by mutableStateOf(false)
        private set
    var selfTest by mutableStateOf("not run")
        private set

    var details by mutableStateOf(SessionDetails())

    private var sessionStartedAt: Instant = clock.now()
    private var reportBaseName: String? = null

    /** Name of this session in Reports; empty shows the file name. */
    var sessionTitle by mutableStateOf("")
        private set

    /** Base name of this session's report once a run is saved. */
    val currentReport: String? get() = reportBaseName.takeIf { runs.isNotEmpty() }
    val runs = mutableStateListOf<Run>()
    var savedTo by mutableStateOf<String?>(null)
        private set
    var saveError by mutableStateOf<String?>(null)
        private set

    var active by mutableStateOf<ActiveRun?>(null)
        private set

    /** Demo transport only: place and lift the simulated phone without the tester. */
    var autoPhone by mutableStateOf(true)

    /** Mode for the next run (06-ui-ux.md section 2.6). */
    var mode by mutableStateOf(RunMode.AUTO)

    /** In breakpoint mode, also pause after a deviation. */
    var breakOnDeviation by mutableStateOf(false)

    /** Session breakpoints by scenario id ([ScenarioRunner.stepKey]s); not saved to the scenario file. */
    val breakpoints = mutableStateMapOf<String, Set<String>>()

    /** APDUs sent from the console while no run is going: the "manual session". */
    val manual = ManualSession()

    /** Console history, newest last. */
    val history = mutableStateListOf<String>()

    /** Glossary terms opened last, newest first (kept between starts). */
    val glossaryRecent = mutableStateListOf<String>()
    var consoleBusy by mutableStateOf(false)
        private set
    var consoleError by mutableStateOf<String?>(null)
        private set

    val running: Boolean get() = active?.result == null && active != null

    val check = HardwareCheck(scope)
    val range = RangeTest(scope)

    /** The hardware check or the range test holds the reader. */
    val checking: Boolean get() = check.running || range.running

    /** What a snapshot keeps (06-ui-ux.md section 2.12). */
    var snapshotChoice by mutableStateOf(
        SnapshotChoice(state = true, testerApp = true, phone = platform.phoneScreen != null, camera = false),
    )

    /** Take a snapshot with [snapshotChoice] when each run ends. */
    var snapshotAtEnd by mutableStateOf(true)

    /** Take a snapshot at each scenario item: tap start, phone detected, waits, lift, questions after a tap. */
    var snapshotEachStep by mutableStateOf(false)

    /** Snapshots after each lift (the phone left the reader), to see the wallet result screen as it changes; 0 for none. */
    var snapshotsAfterLift by mutableStateOf(2)

    /** Seconds from the lift to the first of [snapshotsAfterLift], and between them. */
    var afterLiftSeconds by mutableStateOf(3)

    /** Size snapshot images are stored at: smaller ones keep reports light for AI tools that read them. */
    var snapshotSize by mutableStateOf(SnapshotSize.MEDIUM)

    /** Add the photos tapped on the camera phone's screen to the run on screen. */
    var cameraTaps by mutableStateOf(true)

    /** Record the wallet and NFC lines of the phone under test's log with each run (06-ui-ux.md section 2.16). */
    var phoneLog by mutableStateOf(platform.phoneLogs != null)

    /** Android application id of the wallet (or its start) whose lines the phone log keeps. */
    var walletAppId by mutableStateOf(WalletLog.APP_ID)

    /** The run whose phone log is being recorded. */
    private var logging: ActiveRun? = null

    private var tapJob: Job? = null

    /** adb serial of the phone under test when several are connected. */
    var snapshotDevice by mutableStateOf<String?>(null)

    /** Camera phone to use when several are found. */
    var snapshotCamera by mutableStateOf<String?>(null)

    /** "host:port" of a camera phone on Wi-Fi, passed to [PlatformInfo.camera]; empty for none. */
    var cameraAddress: String
        get() = cameraAddressState
        set(value) {
            cameraAddressState = value
            platform.camera?.address = value
        }
    private var cameraAddressState by mutableStateOf(platform.camera?.address.orEmpty())

    /** Camera phones found the last time we looked. */
    var cameras by mutableStateOf<List<CameraDevice>?>(null)
        private set

    /** Renders the tester app screen to PNG; set by the root composable. */
    internal var captureApp: (suspend () -> ByteArray?)? = null

    fun snapshot(run: ActiveRun, note: String = "", choice: SnapshotChoice = snapshotChoice, kind: String = "manual"): Job =
        scope.launch { takeSnapshot(run, note, choice, kind) }

    suspend fun findCameras(): List<CameraDevice> {
        val link = platform.camera ?: return emptyList()
        return try {
            link.cameras().also { cameras = it }
        } catch (e: SnapshotException) {
            cameras = emptyList()
            throw e
        }
    }

    /** At a scenario item: one snapshot at a time, items that come while one is being taken are counted and skipped. */
    private fun stepSnapshot(run: ActiveRun, label: String) {
        if (!snapshotEachStep || !snapshotChoice.any) return
        if (run.stepBusy) {
            run.skippedSteps++
            return
        }
        run.stepBusy = true
        scope.launch {
            try {
                takeSnapshot(run, label, snapshotChoice, "step")
            } finally {
                run.stepBusy = false
            }
        }
    }

    /**
     * After a lift: [snapshotsAfterLift] snapshots, [afterLiftSeconds] apart, while the run is on screen. They go on
     * after the run ends (the wallet shows its result then); a new lift starts the series again.
     */
    private fun afterLift(run: ActiveRun) {
        if (snapshotsAfterLift <= 0 || !snapshotChoice.any) return
        val count = snapshotsAfterLift
        val gapMs = afterLiftSeconds * 1000L
        val liftedAt = clock.now()
        run.liftJob?.cancel()
        run.liftJob = scope.launch {
            for (n in 1..count) {
                delay((liftedAt.toEpochMilliseconds() + n * gapMs - clock.now().toEpochMilliseconds()).coerceAtLeast(0))
                if (active !== run) return@launch
                val seconds = (clock.now() - liftedAt).inWholeMilliseconds / 100 / 10.0
                takeSnapshot(run, "$seconds s after the lift", snapshotChoice, "lift")
            }
        }
    }

    /**
     * At the run end: a lift recorded as the last item that the event watcher missed starts its series now; without a
     * lift the tester lifts the phone after the run, so wait for that (up to [LIFT_WATCH]) on the reader.
     */
    private fun afterRunLift(run: ActiveRun, t: NfcTransport, events: List<TraceEntry>) {
        if (run.liftJob != null || snapshotsAfterLift <= 0 || !snapshotChoice.any) return
        val lift = events.lastOrNull { it.event is TraceEvent.Lift }?.event as? TraceEvent.Lift
        if (lift != null) {
            if (lift.result in PHONE_LEFT) afterLift(run)
            return
        }
        run.liftJob = scope.launch {
            val removal = try {
                t.awaitRemoval(LIFT_WATCH) { active === run }
            } catch (_: TransportException) {
                return@launch
            }
            if (removal == RemovalResult.GONE && active === run) afterLift(run)
        }
    }

    /** Starts recording the phone log for [run]; a previous run's recording ends now. */
    private fun startLog(run: ActiveRun) {
        logging?.let { previous -> scope.launch { finishLog(previous) } }
        logging = null
        val logs = platform.phoneLogs ?: return
        if (!phoneLog) return
        logging = run
        val since = Instant.parse(run.startedAt).toEpochMilliseconds()
        run.logStart = scope.async {
            try {
                val phone = logPhone()
                phone to logs.start(phone, since, walletAppId.trim().ifEmpty { WalletLog.APP_ID })
            } catch (e: SnapshotException) {
                run.phoneLog = PhoneLog("", "", problems = listOf("No phone log: ${e.message}"))
                null
            }
        }
        val start = run.logStart
        scope.launch {
            val (phone, recording) = start?.await() ?: return@launch
            while (run.logStart === start) {
                val live = withContext(Dispatchers.Default) { PhoneLog(phone.text, recording.source, kept(run, recording.peek())) }
                // finishLog may have set the final log meanwhile: only show the live one while recording.
                if (run.logStart !== start) break
                run.phoneLog = live
                delay(LOG_LIVE_MS)
            }
        }
    }

    private fun kept(run: ActiveRun, raw: List<RawLogLine>): List<PhoneLogLine> {
        val runStart = Instant.parse(run.startedAt).toEpochMilliseconds()
        return WalletLog.keep(raw.map { PhoneLogLine((it.atMillis - runStart).toDouble(), it.tag, it.text, it.level) })
    }

    /** Stops the phone log of [run] and keeps its lines with the run (saved again if it was saved). */
    private suspend fun finishLog(run: ActiveRun) {
        val start = run.logStart ?: return
        run.logStart = null
        if (logging === run) logging = null
        val (phone, recording) = start.await() ?: return run.saved.let { saved -> if (saved != null) resave(run, saved) }
        run.phoneLog = try {
            PhoneLog(phone.text, recording.source, kept(run, recording.stop()))
        } catch (e: SnapshotException) {
            PhoneLog(phone.text, recording.source, problems = listOf("Phone log: ${e.message}"))
        }
        run.saved?.let { saved -> resave(run, saved) }
    }

    /**
     * The phone under test on USB for the log: the only phone that is not a camera phone, else the one that matches
     * the phone or the OS set in the session details.
     */
    private suspend fun logPhone(): ConnectedPhone {
        val finder = platform.phoneFinder ?: throw SnapshotException("phones on USB cannot be listed here")
        val cameraIds = if (platform.camera != null) {
            (cameras ?: runCatching { findCameras() }.getOrDefault(emptyList())).map { it.id }.toSet()
        } else emptySet()
        val u = details.underTest
        val all = finder.phones().filter { it.id !in cameraIds }
        // Never log another phone than the one under test: with the OS set, only phones of that OS count.
        val phones = if (u.phoneOs.isBlank()) all else all.filter { it.os.equals(u.phoneOs, ignoreCase = true) }
        if (phones.size == 1) return phones.single()
        if (phones.isEmpty()) {
            val os = u.phoneOs.takeIf { it.isNotBlank() }?.let { "$it " }.orEmpty()
            throw SnapshotException("no ${os}phone under test on USB. Connect it (Android: USB debugging on; iPhone: trusted).")
        }
        phones.filter { u.phone.isNotBlank() && (it.text == u.phone || u.phone.startsWith(it.model)) }.singleOrNull()?.let { return it }
        throw SnapshotException("several phones on USB (${phones.joinToString { it.text }}): set the phone under test in the session details")
    }

    private suspend fun takeSnapshot(run: ActiveRun, note: String, choice: SnapshotChoice, kind: String) {
        if (!choice.any) return
        run.snapshotting++
        try {
            val events = run.result?.events ?: run.runner.recorder.events.value
            val problems = mutableListOf<String>()
            if (run.skippedSteps > 0) {
                problems += "${run.skippedSteps} step snapshot(s) skipped before this one: the previous one was still being taken"
                run.skippedSteps = 0
            }
            val state = if (choice.state) {
                run.result?.let { r -> "Finished: ${r.status.text}, ${r.problems.size} problems, ${r.warnings.size} warnings" }
                    ?: statusText(run.runner.status.value)
            } else null
            val lastStep = events.lastOrNull { it.event is TraceEvent.Apdu }?.let { (it.event as TraceEvent.Apdu).label }
            val shots = coroutineScope {
                val tester = async { if (choice.testerApp) captureApp?.invoke() ?: null.also { problems += "The tester app screen could not be captured" } else null }
                val camera = async { if (choice.camera) cameraShot(problems) else null }
                val phone = async { if (choice.phone) phoneShot(problems) else null }
                Triple(tester.await(), phone.await(), camera.await())
            }
            val number = run.snapshots.size + 1
            val t = (clock.now() - Instant.parse(run.startedAt)).inWholeMilliseconds.toDouble()
            if (run.result == null && kind == "manual") {
                run.runner.recorder.add(TraceEvent.Note("Snapshot $number${note.takeIf { it.isNotBlank() }?.let { ": $it" } ?: ""}"))
            }
            val meta = Snapshot(
                number, now(), kind, events.size, note.trim(), state, lastStep,
                phoneDevice = shots.second?.first, cameraDevice = shots.third?.first, problems = problems, t = t,
            )
            run.snapshots += TakenSnapshot(meta, shots.first, shots.second?.second, shots.third?.second)
            run.saved?.let { saved -> resave(run, saved) }
        } finally {
            run.snapshotting--
        }
    }

    /**
     * While [run] is on screen: every second, fetch the photos tapped on the camera phones and add them at the time
     * they were tapped (the phone clock corrected by its offset to ours).
     */
    private suspend fun collectTaps(run: ActiveRun) {
        val link = platform.camera ?: return
        val offsets = mutableMapOf<String, Long>()
        var lastLook: Long? = null
        var stale = false
        while (active === run) {
            if (cameraTaps) {
                val nowMs = clock.now().toEpochMilliseconds()
                val list = if (cameras.isNullOrEmpty() || stale) {
                    if (lastLook == null || nowMs - lastLook >= 10_000) {
                        lastLook = nowMs
                        stale = false
                        runCatching { findCameras() }.getOrDefault(emptyList())
                    } else emptyList()
                } else cameras.orEmpty()
                for (cam in list) {
                    try {
                        val offset = offsets[cam.id] ?: clockOffset(link, cam.id).also { offsets[cam.id] = it }
                        while (active === run) {
                            val photo = link.next(cam.id) ?: break
                            addTapped(run, cam, photo.atMillis - offset, photo.jpeg)
                        }
                    } catch (_: SnapshotException) {
                        offsets.remove(cam.id)
                        stale = true
                    }
                }
            }
            delay(1_000)
        }
    }

    /** Phone clock minus ours, measured around one request. */
    private suspend fun clockOffset(link: CameraLink, id: String): Long {
        val before = clock.now().toEpochMilliseconds()
        val phone = link.clock(id) ?: return 0
        val after = clock.now().toEpochMilliseconds()
        return phone - (before + after) / 2
    }

    private fun addTapped(run: ActiveRun, cam: CameraDevice, atMillis: Long, jpeg: ByteArray) {
        val start = Instant.parse(run.startedAt).toEpochMilliseconds()
        // Left on the phone from before this run.
        if (atMillis < start - 2_000) return
        val t = (atMillis - start).toDouble()
        val before = (run.result?.events ?: run.runner.recorder.events.value).filter { it.t <= t }
        val lastStep = before.lastOrNull { it.event is TraceEvent.Apdu }?.let { (it.event as TraceEvent.Apdu).label }
        val meta = Snapshot(
            run.snapshots.size + 1, Instant.fromEpochMilliseconds(atMillis).toString(), "camera", before.size,
            "Tapped on the camera phone", lastStep = lastStep, cameraDevice = cam.name, t = t,
        )
        run.snapshots += TakenSnapshot(meta, null, null, jpeg)
        run.saved?.let { saved -> resave(run, saved) }
    }

    /** Device name and PNG of the phone under test, or null with the reason in [problems]. */
    private suspend fun phoneShot(problems: MutableList<String>): Pair<String, ByteArray>? {
        val screen = platform.phoneScreen ?: return null.also { problems += "Phone screenshots need adb, on the desktop app" }
        return try {
            val d = pickDevice(screen)
            val shot = screen.capture(d.serial)
            if (shot.blank) {
                problems += "The phone screenshot is black: the app on screen blocks screenshots (secure window). Use the camera phone, or a build that allows screenshots."
                null
            } else d.name to shot.png
        } catch (e: SnapshotException) {
            problems += "Phone screenshot: ${e.message}"
            null
        }
    }

    private suspend fun cameraShot(problems: MutableList<String>): Pair<String, ByteArray>? {
        val link = platform.camera ?: return null.also { problems += "The camera phone needs the desktop app" }
        return try {
            val list = cameras?.takeIf { it.isNotEmpty() } ?: findCameras()
            val cam = list.firstOrNull { it.id == snapshotCamera } ?: when (list.size) {
                0 -> throw SnapshotException("no camera phone found. Open the camera app on the second phone and connect it with USB (or set its Wi-Fi address).")
                1 -> list.single()
                else -> throw SnapshotException("several camera phones, choose one in the snapshot dialog")
            }
            val jpeg = try {
                link.shoot(cam.id)
            } catch (e: SnapshotException) {
                // The camera app may have restarted: look again once.
                val again = findCameras().firstOrNull { it.name == cam.name } ?: throw e
                link.shoot(again.id)
            }
            cam.name to jpeg
        } catch (e: SnapshotException) {
            problems += "Camera phone: ${e.message}"
            null
        }
    }

    private suspend fun pickDevice(screen: PhoneScreen): PhoneDevice {
        val cameraSerials = if (platform.camera != null) {
            (cameras ?: runCatching { findCameras() }.getOrDefault(emptyList())).mapNotNull { it.adbSerial }.toSet()
        } else emptySet()
        val all = screen.devices().filter { it.serial !in cameraSerials }
        val ready = all.filter { it.problem == null }
        ready.firstOrNull { it.serial == snapshotDevice }?.let { return it }
        return when {
            ready.size == 1 -> ready.single()
            ready.size > 1 -> throw SnapshotException("several phones on ${screen.label}, choose one in the snapshot dialog")
            all.isNotEmpty() -> throw SnapshotException("${all.first().name}: ${all.first().problem}")
            else -> throw SnapshotException("no phone under test on ${screen.label}. Connect it with USB and turn on USB debugging.")
        }
    }

    /** Snapshot as stored in the report: images written next to the session once. */
    private fun stored(runId: String, t: TakenSnapshot): Snapshot {
        t.stored?.let { return it }
        val store = platform.reports
        var m = t.meta
        fun put(bytes: ByteArray, what: String, ext: String): String? {
            val shrunk = snapshotSize.maxSide?.let { shrinkImage(bytes, it) }
            val (data, type) = if (shrunk != null) shrunk to "jpg" else bytes to ext
            return store?.let { s -> runCatching { s.saveImage(base(), "$runId-snapshot-${m.number}-$what.$type", data) }.getOrNull() }
        }
        fun missing(what: String) = "$what image not stored on this platform"
        t.tester?.let { b -> m = put(b, "tester", "png")?.let { m.copy(testerImage = it) } ?: m.copy(problems = m.problems + missing("Tester app")) }
        t.phone?.let { b -> m = put(b, "phone", "png")?.let { m.copy(phoneImage = it) } ?: m.copy(problems = m.problems + missing("Phone")) }
        t.camera?.let { b -> m = put(b, "camera", "jpg")?.let { m.copy(cameraImage = it) } ?: m.copy(problems = m.problems + missing("Camera")) }
        t.stored = m
        return m
    }

    private fun resave(run: ActiveRun, saved: Run) {
        val i = runs.indexOfFirst { it === saved }
        if (i < 0) return
        val updated = saved.copy(snapshots = run.snapshots.map { stored(saved.id, it) }).withPhoneLog(run.phoneLog)
        runs[i] = updated
        run.saved = updated
        writeReports()
    }

    fun startCheck() {
        val t = transport ?: return
        if (running || range.running) return
        check.start(t)
    }

    fun startRange() {
        val t = transport ?: return
        if (running || checking) return
        range.start(t)
    }

    /** Sets the reader to use at start without connecting (settings). */
    internal fun chooseTransport(id: String) {
        platform.transports.firstOrNull { it.id == id }?.let { transportOption = it }
    }

    fun connect(option: TransportOption = transportOption) {
        if (running || checking) return
        transport?.close()
        transportOption = option
        deviceError = null
        selfTest = "not run"
        val t = option.create()
        transport = t
        connecting = true
        scope.launch {
            try {
                option.open(t)
            } catch (e: TransportException) {
                deviceError = e.message
            } finally {
                connecting = false
            }
        }
    }

    fun runSelfTest() {
        val t = transport ?: return
        if (running) return
        scope.launch {
            selfTest = try {
                val r = t.selfTest()
                deviceError = null
                if (r.passed) "passed" else "failed: ${r.message}"
            } catch (e: TransportException) {
                deviceError = e.message
                "failed: ${e.message}"
            }
        }
    }

    /** Parses a parameter typed by the tester. Null when it is not valid. */
    fun parseParameter(p: Parameter, text: String): JsonPrimitive? = when (p.type) {
        ParameterType.STRING -> JsonPrimitive(text)
        else -> text.trim().toLongOrNull()
            ?.takeIf { v -> (p.min == null || v >= p.min!!) && (p.max == null || v <= p.max!!) }
            ?.let { JsonPrimitive(it) }
    }

    /** [draft]: an unsaved version from the editor, marked in the trace (06-ui-ux.md section 2.8). */
    fun start(scenario: Scenario, parameters: Map<String, JsonPrimitive>, draft: Boolean = false) {
        val t = transport ?: return
        if (running || checking) return
        if (t is FakeTransport) t.lift()
        val run = ActiveRun(scenario, now(), RunAssembler.questions(scenario, outcomeDefinitions), parameters, draft)
        val runner = ScenarioRunner(t, scenario, parameters, host = run.host, clock = clock, mode = mode)
        if (draft) runner.recorder.add(TraceEvent.Note("Draft scenario (unsaved), run from the editor"))
        runner.breakpoints = breakpoints[scenario.id].orEmpty()
        runner.breakOnDeviation = breakOnDeviation
        run.mode = mode
        run.runner = runner
        active = run
        startLog(run)
        tapJob?.cancel()
        if (platform.camera != null) tapJob = scope.launch { collectTaps(run) }
        if (t is FakeTransport) run.demoJob = scope.launch { drivePhone(t, runner) }
        run.onStep = { label -> stepSnapshot(run, label) }
        run.stepJob = scope.launch {
            var seen = 0
            runner.recorder.events.collect { list ->
                list.drop(seen).forEach { e ->
                    stepLabel(e.event)?.let(run.onStep)
                    (e.event as? TraceEvent.Lift)?.takeIf { it.result in PHONE_LEFT }?.let { afterLift(run) }
                }
                seen = list.size
            }
        }
        run.job = scope.launch {
            val result = try {
                runner.run()
            } catch (_: CancellationException) {
                runner.result()
            } catch (e: TransportException) {
                if (e is ReaderMissing) deviceError = e.message
                runner.result().let { it.copy(status = RunStatus.LINK_LOST, warnings = it.warnings + (e.message ?: "Reader error")) }
            }
            run.demoJob?.cancel()
            run.stepJob?.cancel()
            run.finishedAt = now()
            run.result = result
            if (run.logStart != null) run.logJob = scope.launch { delay(LOG_MAX_AFTER_MS); finishLog(run) }
            if (result.status != RunStatus.CANCELLED) afterRunLift(run, t, result.events)
            if (snapshotAtEnd && snapshotChoice.any && result.status != RunStatus.CANCELLED) {
                // The wallet shows its result only after the lift; give it a moment before the phone screenshot.
                if (snapshotChoice.phone) delay(1500)
                takeSnapshot(run, "", snapshotChoice, "result")
            }
        }
    }

    /** Scenario items that get a step snapshot, with the snapshot note. */
    private fun stepLabel(e: TraceEvent): String? = when (e) {
        is TraceEvent.TapStarted -> "${e.label} started"
        is TraceEvent.PhoneDetected -> "Phone detected"
        is TraceEvent.NoPhone -> "No phone"
        is TraceEvent.Wait -> "After ${e.label}"
        is TraceEvent.Lift -> "Lift: ${e.result.name.lowercase().replace('_', ' ')}"
        is TraceEvent.Message -> "Message: ${e.text.take(60)}"
        else -> null
    }

    /** Demo mode: put the phone down when asked and lift it when the scenario wants a lift. */
    private suspend fun drivePhone(t: FakeTransport, runner: ScenarioRunner) {
        runner.status.collect { s ->
            if (!autoPhone) return@collect
            when (s) {
                is com.epi.nfctester.scenario.run.RunnerStatus.WaitingForPhone -> { delay(800); t.place() }
                is com.epi.nfctester.scenario.run.RunnerStatus.Lifting,
                is com.epi.nfctester.scenario.run.RunnerStatus.SendingUntilLift -> { delay(1500); t.lift() }
                else -> Unit
            }
        }
    }

    fun skip() = active?.runner?.skip()

    fun stop() {
        active?.pending?.decision?.complete(PauseDecision.Stop)
        active?.job?.cancel()
    }

    fun toggleBreakpoint(scenarioId: String, key: String) {
        val now = breakpoints[scenarioId].orEmpty()
        breakpoints[scenarioId] = if (key in now) now - key else now + key
        active?.takeIf { it.scenario.id == scenarioId && it.result == null }?.runner?.breakpoints = breakpoints[scenarioId].orEmpty()
    }

    /** The tester's choice at a pause. */
    fun decide(decision: PauseDecision) {
        active?.pending?.decision?.complete(decision)
    }

    /**
     * Sends a console command: inside the paused run, or in the manual session when no run is going. A phone
     * must be on the reader; the manual session waits up to 5 s for one.
     */
    fun sendConsole(apdu: ByteArray) {
        val t = transport ?: return
        if (consoleBusy) return
        val hex = apdu.toHex()
        if (history.lastOrNull() != hex) history += hex
        val run = active
        consoleBusy = true
        consoleError = null
        scope.launch {
            try {
                when {
                    run != null && run.pending != null -> run.runner.sendManual(apdu)
                    checking -> consoleError = "The hardware check or range test is running."
                    running -> consoleError = "The run is busy. Pause it (Step or Breakpoints mode) to send commands."
                    else -> manual.send(t, apdu)
                }
            } catch (e: TransportException) {
                consoleError = e.message ?: e.toString()
            } catch (e: IllegalStateException) {
                consoleError = e.message
            } finally {
                consoleBusy = false
            }
        }
    }

    fun close() {
        if (!running) active = null
    }

    /** A new run of the finished one, same scenario and parameters. An unsaved result is dropped. */
    fun runAgain() {
        val run = active ?: return
        if (running) return
        active = null
        // A sequence updated since this run (same parts, other options) runs as updated.
        val scenario = sequence?.scenario?.takeIf { it.id == run.scenario.id && ScenarioSequence.TAG in run.scenario.tags } ?: run.scenario
        start(scenario, run.parameters, run.draft)
    }

    /** Stops the run in progress, drops it and starts the same scenario again. */
    fun restart() {
        val run = active ?: return
        if (!running) return runAgain()
        stop()
        scope.launch {
            run.job?.join()
            if (active === run) runAgain()
        }
    }

    fun answer(run: ActiveRun, index: Int, answer: String) {
        run.answers[index] = RunAssembler.answer(run.answers[index], answer, outcomeDefinitions, now())
    }

    fun noteRequired(run: ActiveRun): Boolean =
        run.relevant.map { run.answers[it] }.any { a -> outcomeDefinitions.firstOrNull { it.id == a.answer }?.noteRequired == true }

    fun save(run: ActiveRun) {
        if (run.result == null || run.saved != null) return
        val assembled = assemble(run, "run-${runs.size + 1}").let { it.copy(snapshots = run.snapshots.map { s -> stored(it.id, s) }) }
        runs += assembled
        run.saved = assembled
        writeReports()
        // The test is finished: the phone log stops now and is saved with the run.
        if (run.logStart != null) {
            run.logJob?.cancel()
            scope.launch { finishLog(run) }
        }
    }

    private fun assemble(run: ActiveRun, id: String): Run = RunAssembler.assemble(
        id = id,
        scenario = run.scenario,
        result = run.result!!,
        outcomes = run.relevant.map { run.answers[it] },
        testerNote = run.note.trim(),
        startedAt = run.startedAt,
        finishedAt = run.finishedAt ?: now(),
        mode = run.mode,
    ).copy(underTest = details.underTest).withPhoneLog(run.phoneLog)

    /** Run A against run B on screen (06-ui-ux.md section 2.13), or null. */
    var comparison by mutableStateOf<RunComparison?>(null)

    /** Hide values that change on every transaction in the comparison. */
    var hideChanging by mutableStateOf(true)

    fun compare(a: CompareSide, b: CompareSide) {
        comparison = RunComparison.of(a, b)
    }

    /**
     * Runs that can be compared: the finished run on screen when not saved, the runs of this session, then the runs of
     * the saved reports (newest first).
     */
    fun compareCandidates(): List<CompareSide> {
        val store = platform.reports
        val out = mutableListOf<CompareSide>()
        active?.takeIf { it.result != null && it.saved == null }?.let { r ->
            val run = assemble(r, "unsaved").copy(snapshots = r.snapshots.map { it.meta })
            out += CompareSide("${runTitle(run)}  ·  on screen, not saved", run, sessionInfo(base())) { s ->
                r.snapshots.firstOrNull { it.meta.number == s.number }?.let { ShownSnapshot(s, it.tester, it.phone, it.camera) } ?: ShownSnapshot(s, null, null)
            }
        }
        val current = reportBaseName
        val info = sessionInfo(current ?: base())
        runs.asReversed().forEach { run -> out += CompareSide("${runTitle(run)}  ·  this session", run, info, images(current)) }
        if (store != null) {
            store.list().filter { it != current }.sortedDescending().forEach { name ->
                val file = runCatching { SessionJson.decode(store.read(name)) }.getOrNull() ?: return@forEach
                val label = file.session.title.ifBlank { name }
                file.runs.asReversed().forEach { run -> out += CompareSide("${runTitle(run)}  ·  $label", run, file.session, images(name)) }
            }
        }
        return out
    }

    /** The finished run on screen as side A, or null while it runs. */
    fun compareSide(run: ActiveRun): CompareSide? {
        if (run.result == null) return null
        val saved = run.saved ?: return compareCandidates().firstOrNull()
        return CompareSide("${runTitle(saved)}  ·  this session", saved, sessionInfo(base()), images(reportBaseName))
    }

    /** Snapshot images of a saved session. */
    internal fun images(session: String?): (Snapshot) -> ShownSnapshot = { s ->
        val store = platform.reports
        fun read(path: String?) = if (store == null || session == null || path == null) null else runCatching { store.readImage(session, path) }.getOrNull()
        ShownSnapshot(s, read(s.testerImage), read(s.phoneImage), read(s.cameraImage))
    }

    private fun runTitle(run: Run): String {
        val at = runCatching { Instant.parse(run.startedAt).toLocalDateTime(TimeZone.currentSystemDefault()) }.getOrNull()
        val time = at?.let { "${it.hour.toString().padStart(2, '0')}:${it.minute.toString().padStart(2, '0')}:${it.second.toString().padStart(2, '0')}" }
        return listOfNotNull("${run.scenario.number.toString().padStart(2, '0')} ${run.scenario.title}", run.verdict.text, time).joinToString("  ·  ")
    }

    /** A new run can start a new report: not while a run is on screen and not saved. */
    val canStartNewReport: Boolean
        get() = active.let { a -> a == null || a.saved != null || (a.result == null && a.job?.isActive != true) }

    /**
     * Starts a new report: later runs go to a new session file. The session details (tester, phone under test) stay.
     * Returns false while a run is on screen and not saved.
     */
    fun newReport(): Boolean {
        if (!canStartNewReport) return false
        active = null
        runs.clear()
        reportBaseName = null
        sessionTitle = ""
        savedTo = null
        saveError = null
        sessionStartedAt = clock.now()
        return true
    }

    /**
     * Gives saved session [baseName] the name [title]; its folder and files are renamed to `<date-time> <title>`
     * (07 section 4). Returns the session's name now and an error message or null.
     */
    fun renameReport(baseName: String, title: String): Pair<String, String?> {
        val store = platform.reports ?: return baseName to "Reports are not saved on this platform"
        val t = title.trim()
        if (baseName == reportBaseName) {
            sessionTitle = t
            if (runs.isEmpty()) return baseName to null
            val name = runCatching { store.rename(baseName, folderName(baseName, t)) }
                .getOrElse { return baseName to "Could not rename: ${it.message ?: it}" }
            reportBaseName = name
            writeReports()
            return name to saveError
        }
        return runCatching {
            val file = SessionJson.decode(store.read(baseName))
            val renamed = file.copy(session = file.session.copy(title = t))
            val name = store.rename(baseName, folderName(baseName, t))
            store.save(name, SessionJson.encode(renamed), MarkdownReport.build(renamed))
            name
        }.fold({ it to null }, { baseName to "Could not rename: ${it.message ?: it}" })
    }

    /**
     * Sets what was under test in a saved report, for the run at [runIndex] or, when null, all runs and the
     * session header. For all runs of the current session the session details change too, so later runs match.
     * Returns an error message or null.
     */
    fun editUnderTest(baseName: String, runIndex: Int?, underTest: UnderTest): String? {
        val store = platform.reports ?: return "Reports are not saved on this platform"
        val u = UnderTest(underTest.phone.trim(), underTest.phoneOs.trim(), underTest.appBuild.trim(), underTest.environment.trim())
        fun List<Run>.edited() = mapIndexed { i, r -> if (runIndex == null || i == runIndex) r.copy(underTest = u) else r }
        if (baseName == reportBaseName) {
            if (runIndex != null && runIndex !in runs.indices) return "No run ${runIndex + 1} in this report"
            val edited = runs.edited()
            runs.clear()
            runs.addAll(edited)
            if (runIndex == null) details = details.copy(phone = u.phone, phoneOs = u.phoneOs, appBuild = u.appBuild, environment = u.environment)
            writeReports()
            return saveError
        }
        return runCatching {
            val file = SessionJson.decode(store.read(baseName))
            require(runIndex == null || runIndex in file.runs.indices) { "no run ${runIndex!! + 1} in this report" }
            val session = if (runIndex == null) {
                file.session.copy(phone = u.phone, phoneOs = u.phoneOs, appBuild = u.appBuild, environment = u.environment)
            } else {
                file.session
            }
            val edited = file.copy(session = session, runs = file.runs.edited())
            store.save(baseName, SessionJson.encode(edited), MarkdownReport.build(edited))
        }.exceptionOrNull()?.let { "Could not save: ${it.message ?: it}" }
    }

    /**
     * Imports a report picked by the tester: a Markdown report of the Python tester or of this app, or a
     * `.nfcsession.json`. Saves it as a session named `imported-<file>` so it can be opened and compared.
     * Returns the base name, or null when nothing was picked.
     */
    suspend fun importReport(): Result<String>? {
        val store = platform.reports ?: return Result.failure(IllegalStateException("Reports are not saved on this platform"))
        val (name, text) = try {
            store.pickImport() ?: return null
        } catch (e: Exception) {
            return Result.failure(IllegalStateException("Could not read the file: ${e.message ?: e}"))
        }
        return runCatching {
            val file = if (name.endsWith(".json")) {
                SessionJson.decode(text).let { it.copy(session = it.session.copy(importedFrom = it.session.importedFrom ?: name)) }
            } else {
                ReportImport.parse(name, text, known = ::knownScenario)
            }
            val stem = "imported-" + name.removeSuffix(".md").removeSuffix(".nfcsession.json").removeSuffix(".json")
                .replace(Regex("[^A-Za-z0-9._-]+"), "-")
            val existing = store.list().toSet()
            val base = generateSequence(1) { it + 1 }.map { if (it == 1) stem else "$stem-$it" }.first { it !in existing }
            store.save(base, SessionJson.encode(file), MarkdownReport.build(file))
            base
        }.recoverCatching { throw IllegalStateException("$name: ${it.message ?: it}") }
    }

    /** A scenario of the catalog with the number and title of an imported run (or the title alone). */
    private fun knownScenario(number: Int, title: String): ReportImport.Known? {
        val all = catalog.filterIsInstance<CatalogEntry.Valid>().map { it.scenario }
        val s = all.firstOrNull { it.number == number && it.title.equals(title, ignoreCase = true) }
            ?: all.singleOrNull { it.title.equals(title, ignoreCase = true) }
            ?: return null
        return ReportImport.Known(
            ScenarioRef(s.id, s.number, s.title),
            RunAssembler.questions(s, outcomeDefinitions),
        ) { label ->
            // Labels were reworded since the Python tester and shortened since: "'Card error', NFC sheet dismissed..." and
            // "Timeout screen shown" are now "Card error" and "Timeout".
            fun lead(l: String) = l.substringBefore(" (").substringBefore(",").lowercase().filter { it.isLetterOrDigit() }
            outcomeDefinitions.firstOrNull { it.label.equals(label, ignoreCase = true) }?.id
                ?: outcomeDefinitions.singleOrNull { lead(it.label) == lead(label) }?.id
                ?: outcomeDefinitions.singleOrNull { lead(label).startsWith(lead(it.label)) }?.id
        }
    }

    private fun writeReports() {
        val store = platform.reports ?: return
        val base = base()
        val file = SessionFile(session = sessionInfo(base), runs = runs.toList())
        try {
            savedTo = store.save(base, SessionJson.encode(file), MarkdownReport.build(file))
            saveError = null
        } catch (e: Exception) {
            saveError = e.message ?: e.toString()
        }
    }

    private fun base(): String = reportBaseName ?: baseName().also { reportBaseName = it }

    private fun sessionInfo(id: String): SessionInfo {
        val info = transport?.info?.value
        return SessionInfo(
            id = id,
            startedAt = sessionStartedAt.toString(),
            tester = details.tester.trim(),
            phone = details.phone.trim(),
            phoneOs = details.phoneOs,
            appBuild = details.appBuild.trim(),
            environment = details.environment.trim(),
            platform = platform.name,
            appVersion = platform.appVersion,
            device = DeviceSnapshot(info?.model, info?.name, info?.firmware, info?.fieldMethod),
            selfTest = selfTest,
            title = sessionTitle,
        )
    }

    /** `yyyyMMdd-HHmmss-<tester>`, or `yyyyMMdd-HHmmss <title>` once named (07 section 4). */
    private fun baseName(): String {
        val t = sessionStartedAt.toLocalDateTime(TimeZone.currentSystemDefault())
        fun p(n: Int) = n.toString().padStart(2, '0')
        val stamp = "${t.year}${p(t.month.ordinal + 1)}${p(t.day)}-${p(t.hour)}${p(t.minute)}${p(t.second)}"
        val who = details.tester.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-').ifEmpty { "session" }
        return folderName("$stamp-$who", sessionTitle)
    }

    private fun now(): String = clock.now().toString()

    /** The folder name for a session named [title]: the date and time of [current] kept in front; [current] if no title. */
    internal fun folderName(current: String, title: String): String {
        val clean = title.replace(Regex("""[/\\:*?"<>|\p{Cntrl}]+"""), "-").replace(Regex("\\s+"), " ").trim().take(60).trim(' ', '.', '-')
        if (clean.isEmpty()) return current
        val stamp = Regex("""^\d{8}-\d{6}""").find(current)?.value
        return if (stamp != null) "$stamp $clean" else clean
    }

    // Last, so every property above is set before kept settings are loaded.
    init {
        platform.settings?.let { s ->
            val kept = TesterSettings(s)
            kept.load(this)
            scope.launch { kept.keepUpdated(this@TesterController) }
        }
        connect(transportOption)
    }
}

/** One run on screen: live while [result] is null, then waiting for the tester's answers. */
class ActiveRun(
    val scenario: Scenario,
    val startedAt: String,
    questions: List<RunOutcome>,
    val parameters: Map<String, JsonPrimitive> = emptyMap(),
    val draft: Boolean = false,
) {
    lateinit var runner: ScenarioRunner
    internal var job: Job? = null
    internal var demoJob: Job? = null
    internal var liftJob: Job? = null

    /** The phone log recording, while it runs (until 10 s after the run ends). */
    internal var logStart by mutableStateOf<Deferred<Pair<ConnectedPhone, PhoneLogRecording>?>?>(null)
    internal var logJob: Job? = null

    /** Wallet and NFC lines of the phone log, once the recording has stopped. */
    var phoneLog by mutableStateOf<PhoneLog?>(null)
        internal set

    val logRecording: Boolean get() = logStart != null

    var result by mutableStateOf<RunResult?>(null)
        internal set
    var finishedAt: String? = null
        internal set

    /** A scenario message the tester must confirm. */
    var pendingAck by mutableStateOf<CompletableDeferred<Unit>?>(null)
        private set

    val answers = mutableStateListOf<RunOutcome>().apply { addAll(questions) }
    var note by mutableStateOf("")
    var saved by mutableStateOf<Run?>(null)
        internal set

    var mode: RunMode = RunMode.AUTO
        internal set

    val snapshots = mutableStateListOf<TakenSnapshot>()

    /** Snapshots being taken. */
    var snapshotting by mutableStateOf(0)
        internal set
    internal var stepBusy = false
    internal var skippedSteps = 0
    internal var stepJob: Job? = null

    /** Called at the scenario items that get a step snapshot. */
    internal var onStep: (String) -> Unit = {}

    /** Set while the runner waits before a command in step or breakpoint mode. */
    var pending by mutableStateOf<PendingPause?>(null)
        private set

    /** Questions asked mid run after a tap (`ask_after`, 05 section 7.1); the run continues once they are answered. */
    var asking by mutableStateOf<PendingQuestions?>(null)
        private set

    private val askAfter: Map<String, String?> = scenario.outcomes.associate { it.id to it.askAfter }
    private val askedTaps = mutableStateListOf<String>()

    /** Whether question [index] applies: always for end of run questions, else once its tap has been asked. */
    fun applies(index: Int): Boolean = askAfter[answers[index].id]?.let { it in askedTaps } ?: true

    val relevant: List<Int> get() = answers.indices.filter(::applies)

    fun continueAfterQuestions() {
        asking?.done?.complete(Unit)
    }

    internal val host = object : RunnerHost {
        override suspend fun acknowledge(text: String) {
            val d = CompletableDeferred<Unit>()
            pendingAck = d
            try {
                d.await()
            } finally {
                pendingAck = null
            }
        }

        override suspend fun askOutcomes(tapId: String, outcomeIds: List<String>) {
            askedTaps += tapId
            if (outcomeIds.isEmpty()) return
            onStep("Questions after $tapId")
            val q = PendingQuestions(tapId, outcomeIds)
            asking = q
            try {
                q.done.await()
            } finally {
                asking = null
            }
        }

        override suspend fun pause(command: PausedCommand): PauseDecision {
            val p = PendingPause(command, TimeSource.Monotonic.markNow())
            pending = p
            try {
                return p.decision.await()
            } finally {
                pending = null
            }
        }
    }
}

data class SnapshotChoice(val state: Boolean, val testerApp: Boolean, val phone: Boolean, val camera: Boolean = false) {
    val any: Boolean get() = state || testerApp || phone || camera
}

/** A snapshot of the run on screen, with its images until they are written with the report. */
class TakenSnapshot(val meta: Snapshot, val tester: ByteArray?, val phone: ByteArray?, val camera: ByteArray? = null) {
    internal var stored: Snapshot? = null
}

class PendingQuestions(val tap: String, val outcomeIds: List<String>) {
    internal val done = CompletableDeferred<Unit>()
}

class PendingPause(val command: PausedCommand, val since: TimeSource.Monotonic.ValueTimeMark) {
    internal val decision = CompletableDeferred<PauseDecision>()
}

/** Commands sent from the console outside a run, with their own trace (06-ui-ux.md section 2.7). */
class ManualSession {
    var recorder by mutableStateOf(TraceRecorder())
        private set
    private var session: CardSession? = null

    suspend fun send(transport: NfcTransport, apdu: ByteArray) {
        val label = "Manual: ${CommandNames.nameOf(apdu)}"
        val current = session ?: transport.awaitCard(5.seconds)?.also {
            session = it
            recorder.add(TraceEvent.PhoneDetected(it.atr?.toHex(), 0.0))
        } ?: throw LinkLost("No phone or card on the reader")
        val response = try {
            current.transmit(apdu)
        } catch (e: LinkLost) {
            session = null
            recorder.add(TraceEvent.ApduFailed(null, label, apdu.toHex(), "link_lost"))
            throw e
        }
        recorder.add(
            TraceEvent.Apdu(
                label = label,
                command = apdu.toHex(),
                response = response.data.toHex(),
                sw = response.sw,
                durationMs = response.duration.inWholeMicroseconds / 1000.0,
                manual = true,
            ),
        )
    }

    fun clear() {
        recorder = TraceRecorder()
        session = null
    }
}

/** How long to wait, after a run without a lift item, for the tester to lift the phone. */
private val LIFT_WATCH = 60.seconds

/** The phone log goes on this long after a run ends: the wallet ends its transaction about 5 s after the phone leaves. */
/** The phone log records until the run is saved or the next run starts; at most this long after the run ends. */
private const val LOG_MAX_AFTER_MS = 5 * 60_000L
private const val LOG_LIVE_MS = 1_000L

/** Lift results where the phone really left the reader. */
private val PHONE_LEFT = setOf(LiftResult.GONE, LiftResult.LEFT_WHILE_SENDING)
