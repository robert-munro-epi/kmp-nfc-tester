package com.epi.nfctester.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.epi.nfctester.scenario.BundledScenarios
import com.epi.nfctester.scenario.OutcomeDefinition
import com.epi.nfctester.scenario.Parameter
import com.epi.nfctester.scenario.ParameterType
import com.epi.nfctester.scenario.Scenario
import com.epi.nfctester.scenario.run.RunAssembler
import com.epi.nfctester.scenario.run.RunResult
import com.epi.nfctester.scenario.run.RunnerHost
import com.epi.nfctester.scenario.run.ScenarioRunner
import com.epi.nfctester.trace.DeviceSnapshot
import com.epi.nfctester.trace.MarkdownReport
import com.epi.nfctester.trace.Run
import com.epi.nfctester.trace.RunOutcome
import com.epi.nfctester.trace.RunStatus
import com.epi.nfctester.trace.SessionFile
import com.epi.nfctester.trace.SessionInfo
import com.epi.nfctester.trace.SessionJson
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
import kotlin.time.Instant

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

    val running: Boolean get() = active?.result == null && active != null

    init {
        connect(transportOption)
    }

    fun connect(option: TransportOption = transportOption) {
        if (running) return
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
        if (running) return
        if (t is FakeTransport) t.lift()
        val run = ActiveRun(scenario, now(), RunAssembler.questions(scenario, outcomeDefinitions))
        val runner = ScenarioRunner(t, scenario, parameters, host = run.host, clock = clock)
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
        active?.job?.cancel()
    }

    fun close() {
        if (!running) active = null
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
class ActiveRun(val scenario: Scenario, val startedAt: String, questions: List<RunOutcome>) {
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
    }
}
