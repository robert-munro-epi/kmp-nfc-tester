package com.epi.nfctester.ui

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
import com.epi.nfctester.scenario.Scenario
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
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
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
)

/**
 * State of the tester session: the transport, the session details, the run in progress and the saved runs.
 * All calls come from the UI thread. Runs are launched in [scope]; transports switch threads themselves.
 */
class TesterController(val platform: PlatformInfo, private val scope: CoroutineScope, private val clock: Clock = Clock.System) {
    val outcomeDefinitions: List<OutcomeDefinition> = BundledScenarios.outcomes()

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

    private val sessionStartedAt: Instant = clock.now()
    private var reportBaseName: String? = null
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
    var consoleBusy by mutableStateOf(false)
        private set
    var consoleError by mutableStateOf<String?>(null)
        private set

    val running: Boolean get() = active?.result == null && active != null

    val check = HardwareCheck(scope)
    val range = RangeTest(scope)

    /** The hardware check or the range test holds the reader. */
    val checking: Boolean get() = check.running || range.running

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

    init {
        connect(transportOption)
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

    fun start(scenario: Scenario, parameters: Map<String, JsonPrimitive>) {
        val t = transport ?: return
        if (running || checking) return
        if (t is FakeTransport) t.lift()
        val run = ActiveRun(scenario, now(), RunAssembler.questions(scenario, outcomeDefinitions), parameters)
        val runner = ScenarioRunner(t, scenario, parameters, host = run.host, clock = clock, mode = mode)
        runner.breakpoints = breakpoints[scenario.id].orEmpty()
        runner.breakOnDeviation = breakOnDeviation
        run.mode = mode
        run.runner = runner
        active = run
        if (t is FakeTransport) run.demoJob = scope.launch { drivePhone(t, runner) }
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
            run.finishedAt = now()
            run.result = result
        }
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
        start(run.scenario, run.parameters)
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
        run.answers.any { a -> outcomeDefinitions.firstOrNull { it.id == a.answer }?.noteRequired == true }

    fun save(run: ActiveRun) {
        val result = run.result ?: return
        if (run.saved != null) return
        val assembled = RunAssembler.assemble(
            id = "run-${runs.size + 1}",
            scenario = run.scenario,
            result = result,
            outcomes = run.answers.toList(),
            testerNote = run.note.trim(),
            startedAt = run.startedAt,
            finishedAt = run.finishedAt ?: now(),
            mode = run.mode,
        )
        runs += assembled
        run.saved = assembled
        writeReports()
    }

    private fun writeReports() {
        val store = platform.reports ?: return
        val base = reportBaseName ?: baseName().also { reportBaseName = it }
        val file = SessionFile(session = sessionInfo(base), runs = runs.toList())
        try {
            savedTo = store.save(base, SessionJson.encode(file), MarkdownReport.build(file))
            saveError = null
        } catch (e: Exception) {
            saveError = e.message ?: e.toString()
        }
    }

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
        )
    }

    /** `yyyyMMdd-HHmmss-<tester>` (07 section 4). */
    private fun baseName(): String {
        val t = sessionStartedAt.toLocalDateTime(TimeZone.currentSystemDefault())
        fun p(n: Int) = n.toString().padStart(2, '0')
        val stamp = "${t.year}${p(t.month.ordinal + 1)}${p(t.day)}-${p(t.hour)}${p(t.minute)}${p(t.second)}"
        val who = details.tester.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-').ifEmpty { "session" }
        return "$stamp-$who"
    }

    private fun now(): String = clock.now().toString()
}

/** One run on screen: live while [result] is null, then waiting for the tester's answers. */
class ActiveRun(
    val scenario: Scenario,
    val startedAt: String,
    questions: List<RunOutcome>,
    val parameters: Map<String, JsonPrimitive> = emptyMap(),
) {
    lateinit var runner: ScenarioRunner
    internal var job: Job? = null
    internal var demoJob: Job? = null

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

    /** Set while the runner waits before a command in step or breakpoint mode. */
    var pending by mutableStateOf<PendingPause?>(null)
        private set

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
