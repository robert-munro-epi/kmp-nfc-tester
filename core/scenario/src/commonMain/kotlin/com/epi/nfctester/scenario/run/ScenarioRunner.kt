package com.epi.nfctester.scenario.run

import com.epi.nfctester.emv.AidSelection
import com.epi.nfctester.emv.CardState
import com.epi.nfctester.emv.Commands
import com.epi.nfctester.emv.CryptogramType
import com.epi.nfctester.emv.Dol
import com.epi.nfctester.emv.GenerateAcResponse
import com.epi.nfctester.emv.Afl
import com.epi.nfctester.emv.TerminalData
import com.epi.nfctester.emv.TerminalSettings
import com.epi.nfctester.emv.hexToBytes
import com.epi.nfctester.emv.tagHex
import com.epi.nfctester.emv.toHex
import com.epi.nfctester.scenario.FlowItem
import com.epi.nfctester.scenario.IntOrParam
import com.epi.nfctester.scenario.MessageItem
import com.epi.nfctester.scenario.Scenario
import com.epi.nfctester.scenario.Step
import com.epi.nfctester.scenario.StepOp
import com.epi.nfctester.scenario.TapEnd
import com.epi.nfctester.scenario.TapFallback
import com.epi.nfctester.scenario.TapItem
import com.epi.nfctester.scenario.TerminalConfig
import com.epi.nfctester.scenario.WaitItem
import com.epi.nfctester.emv.dictionary.CommandNames
import com.epi.nfctester.trace.BreakpointAction
import com.epi.nfctester.trace.FieldReason
import com.epi.nfctester.trace.LiftResult
import com.epi.nfctester.trace.RunMode
import com.epi.nfctester.trace.RunStatus
import com.epi.nfctester.trace.TraceEvent
import com.epi.nfctester.trace.TraceExpect
import com.epi.nfctester.trace.TraceRecorder
import com.epi.nfctester.transport.ApduResponse
import com.epi.nfctester.transport.CardSession
import com.epi.nfctester.transport.Capability
import com.epi.nfctester.transport.FieldControlRefused
import com.epi.nfctester.transport.LinkLost
import com.epi.nfctester.transport.NfcTransport
import com.epi.nfctester.transport.RemovalResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

/** What the runner needs from the person at the reader. Defaults suit automated runs. */
interface RunnerHost {
    /** A message with `require_ack`: return when the tester pressed Continue. */
    suspend fun acknowledge(text: String) {}

    /** Step or breakpoint mode: the runner waits here before sending [command] (06-ui-ux.md section 2.6). */
    suspend fun pause(command: PausedCommand): PauseDecision = PauseDecision.Send

    /** Outcomes with `ask_after` [tapId] (05-scenario-format.md section 7.1): return when the tester answered them. */
    suspend fun askOutcomes(tapId: String, outcomeIds: List<String>) {}
}

/** A built command waiting to be sent. [dol] is the card's DOL the data was built from, for the editor. */
class PausedCommand(
    /** [ScenarioRunner.stepKey] of the step. */
    val stepKey: String,
    val label: String,
    val apdu: ByteArray,
    val dol: ByteArray?,
    val dolSources: Map<String, String>?,
)

sealed interface PauseDecision {
    data object Send : PauseDecision

    class SendEdited(val apdu: ByteArray) : PauseDecision

    data object Skip : PauseDecision

    /** Send, then run on to the next breakpoint. */
    data object Continue : PauseDecision

    data object Stop : PauseDecision
}

/** What the status banner shows (06-ui-ux.md section 2.3). */
sealed interface RunnerStatus {
    data object Idle : RunnerStatus
    data class WaitingForPhone(val tap: String, val prompt: String?, val remaining: Duration, val total: Duration) : RunnerStatus
    data class Talking(val label: String, val message: String?) : RunnerStatus
    data class Waiting(val label: String, val message: String?, val remaining: Duration, val total: Duration, val critical: Boolean) : RunnerStatus
    data class Lifting(val remaining: Duration, val total: Duration) : RunnerStatus
    data class SendingUntilLift(val message: String?, val remaining: Duration, val total: Duration, val sent: Int) : RunnerStatus
    data class FieldCycle(val reason: String) : RunnerStatus
    data class Message(val text: String, val needsAck: Boolean) : RunnerStatus
    data class Finished(val status: RunStatus) : RunnerStatus
    data class Paused(val command: PausedCommand) : RunnerStatus
    data class Asking(val tap: String, val outcomeIds: List<String>) : RunnerStatus

    /** Whether a Skip button makes sense. */
    val skippable: Boolean get() = this is WaitingForPhone || this is Waiting || this is Lifting || this is SendingUntilLift
}

/** What the reader did. Combined with the tester's answers into a trace [com.epi.nfctester.trace.Run] by [RunAssembler]. */
data class RunResult(
    val status: RunStatus,
    val events: List<com.epi.nfctester.trace.TraceEntry>,
    val warnings: List<String>,
    val parameters: Map<String, JsonPrimitive>,
    val modified: Boolean = false,
) {
    val problems: List<String> get() = Problems.of(this)
}

/**
 * Runs one scenario against a transport, with the behaviour of the Python tool (03-transport.md section 3.2,
 * 05-scenario-format.md section 4). Call [run] from the transport's coroutine context. [skip] may be called
 * from any thread.
 */
class ScenarioRunner(
    private val transport: NfcTransport,
    private val scenario: Scenario,
    parameters: Map<String, JsonPrimitive> = emptyMap(),
    private val host: RunnerHost = object : RunnerHost {},
    private val timeSource: TimeSource = TimeSource.Monotonic,
    clock: Clock = Clock.System,
    private val terminalData: (TerminalSettings) -> TerminalData = { TerminalData(it) },
    mode: RunMode = RunMode.AUTO,
) {
    /** Can change during the run (Continue switches Step to Breakpoints). */
    var mode: RunMode = mode

    /** [stepKey]s to pause at in breakpoint mode, on top of the steps marked `breakpoint` in the file. */
    var breakpoints: Set<String> = emptySet()

    /** In breakpoint mode, also pause before the command after any deviation. */
    var breakOnDeviation: Boolean = false

    val recorder = TraceRecorder(timeSource, clock)

    private val _status = MutableStateFlow<RunnerStatus>(RunnerStatus.Idle)
    val status: StateFlow<RunnerStatus> = _status.asStateFlow()

    /** Parameter values used: given values over defaults. */
    val parameters: Map<String, JsonPrimitive> =
        scenario.parameters.mapNotNull { p -> (parameters[p.id] ?: p.default)?.let { p.id to it } }.toMap()

    private val skipRequested = MutableStateFlow(false)
    private val warnings = mutableListOf<String>()
    private var runStatus = RunStatus.COMPLETED
    private val state = CardState()
    private var session: CardSession? = null
    private var afterFieldCycle = true
    private var modified = false
    private var deviationPending = false

    /** Skips the current countdown (phone wait, wait, lift wait, send until lift). */
    fun skip() {
        if (_status.value.skippable) skipRequested.value = true
    }

    fun result(): RunResult = RunResult(runStatus, recorder.events.value, warnings.toList(), parameters, modified)

    suspend fun run(): RunResult {
        try {
            execute()
        } catch (e: CancellationException) {
            runStatus = RunStatus.CANCELLED
            recorder.add(TraceEvent.Note("The run was stopped by the tester"))
            _status.value = RunnerStatus.Finished(runStatus)
            throw e
        }
        _status.value = RunnerStatus.Finished(runStatus)
        return result()
    }

    private class Stop : Exception()

    private suspend fun execute() {
        val taps = scenario.taps
        var liftPending: TapItem? = null
        try {
            for (item in scenario.flow) {
                when (item) {
                    is MessageItem -> message(item)
                    is WaitItem -> wait(item)
                    is TapItem -> {
                        val index = taps.indexOf(item)
                        liftPending = item
                        runTap(item, index)
                        liftPending = null
                        if (item.end == TapEnd.LIFT) {
                            val ok = liftPhone(item)
                            val more = scenario.flow.indexOf(item) < scenario.flow.lastIndex
                            if (!ok && more) {
                                runStatus = RunStatus.FIELD_ERROR
                                throw Stop()
                            }
                        }
                        askAfter(item)
                    }
                }
            }
        } catch (_: Stop) {
            val tap = liftPending
            if (tap != null && runStatus in setOf(RunStatus.COMPLETED, RunStatus.LINK_LOST, RunStatus.NOT_LIFTED)) liftPhone(tap)
        }
    }

    private suspend fun askAfter(tap: TapItem) {
        val id = scenario.tapId(tap)
        val ids = scenario.outcomes.filter { it.askAfter == id }.map { it.id }
        if (ids.isEmpty()) return
        _status.value = RunnerStatus.Asking(tap.label ?: id, ids)
        recorder.add(TraceEvent.Note("Questions after ${tap.label ?: id} asked, the run continues after the answer"))
        host.askOutcomes(id, ids)
    }

    private suspend fun message(item: MessageItem) {
        recorder.add(TraceEvent.Message(item.text))
        _status.value = RunnerStatus.Message(item.text, item.requireAck)
        if (item.requireAck) host.acknowledge(item.text)
    }

    private suspend fun wait(item: WaitItem) {
        val ms = resolve(item.durationMs)
        val label = item.label ?: "Wait ${seconds(ms)}"
        item.message?.let { recorder.add(TraceEvent.Message(it)) }
        val mark = timeSource.markNow()
        val skipped = countdown(ms.milliseconds) { r -> RunnerStatus.Waiting(label, item.message, r, ms.milliseconds, item.critical) }
        recorder.add(TraceEvent.Wait(label, ms, mark.ms(), item.critical, skipped))
    }

    private suspend fun runTap(tap: TapItem, index: Int) {
        recorder.tap = index + 1
        val label = tap.label ?: if (scenario.taps.size > 1) "Tap ${index + 1} of ${scenario.taps.size}" else "Tap"
        val waitS = tap.waitForPhoneS ?: if (index == 0) 120 else 60
        recorder.add(TraceEvent.TapStarted(label, waitS))
        tap.prompt?.let { recorder.add(TraceEvent.Message(it)) }
        val mark = timeSource.markNow()
        var skipped = false
        skipRequested.value = false
        val found = transport.awaitCard(waitS.seconds) { remaining ->
            _status.value = RunnerStatus.WaitingForPhone(label, tap.prompt, remaining, waitS.seconds)
            val skip = skipRequested.compareAndSet(true, false)
            if (skip) skipped = true
            !skip
        }
        if (found == null) {
            recorder.add(TraceEvent.NoPhone(mark.ms(), skipped))
            runStatus = if (index == 0) RunStatus.NO_PHONE else RunStatus.NO_SECOND_TAP
            throw Stop()
        }
        session = found
        afterFieldCycle = true
        recorder.add(TraceEvent.PhoneDetected(found.atr?.toHex(), mark.ms()))

        for ((stepIndex, step) in tap.steps.withIndex()) {
            step.message?.let { recorder.add(TraceEvent.Message(it)) }
            _status.value = RunnerStatus.Talking(step.displayLabel, step.message)
            step.delayBeforeMs?.let { delayBefore(step, resolve(it)) }
            when (step.op) {
                StepOp.FIELD_OFF -> fieldOff(step)
                StepOp.SEND_UNTIL_LIFT -> sendUntilLift(step)
                else -> commands(step, stepKey(index, stepIndex, step))
            }
        }
    }

    private suspend fun delayBefore(step: Step, ms: Long) {
        if (ms <= 0) return
        val label = "${step.displayLabel}: wait before"
        val mark = timeSource.markNow()
        val critical = step.criticalDelay == true
        val skipped = countdown(ms.milliseconds) { r -> RunnerStatus.Waiting(label, step.message, r, ms.milliseconds, critical) }
        recorder.add(TraceEvent.Wait(label, ms, mark.ms(), critical, skipped, inTap = true))
    }

    // Commands

    private class Planned(val label: String, val apdu: ByteArray, val dol: DolOut? = null)

    private class DolOut(val data: ByteArray, val dol: ByteArray?, val sources: Map<String, String>?)

    private suspend fun commands(step: Step, key: String) {
        val planned = plan(step)
        if (planned.isEmpty()) return
        val expect = step.expect?.toTrace()
        ensureSession(planned.first().label, planned.first().apdu, expect)
        val times = step.repeat ?: 1
        repeat(times) { i ->
            for ((n, command) in planned.withIndex()) {
                val apdu = gate(step, key, command, first = i == 0 && n == 0) ?: continue
                val response = try {
                    transmit(apdu)
                } catch (e: LinkLost) {
                    recorder.add(
                        TraceEvent.ApduFailed(
                            step.id, command.label, apdu.toHex(), "link_lost", expect,
                            Expectations.noAnswer(expect),
                        ),
                    )
                    recorder.add(TraceEvent.Note("${command.label}: the phone left the field (link lost, the phone ended its NFC session)"))
                    runStatus = RunStatus.LINK_LOST
                    throw Stop()
                }
                state.absorb(apdu, response.data, response.sw)
                record(step, command, apdu, response, expect, repeatIndex = if (times > 1) i + 1 else null)
            }
        }
    }

    private fun record(step: Step, command: Planned, apdu: ByteArray, response: ApduResponse, expect: TraceExpect?, repeatIndex: Int?) {
        val isGac = apdu.size > 1 && (apdu[1].toInt() and 0xFF) == 0xAE
        val edited = !apdu.contentEquals(command.apdu)
        val gac = if (isGac && response.sw == 0x9000) GenerateAcResponse.parse(response.data) else null
        val deviation = Expectations.deviation(expect, response, gac, checkCryptogram = isGac)
        deviationPending = deviation != null
        recorder.add(
            TraceEvent.Apdu(
                stepId = step.id,
                label = command.label,
                command = apdu.toHex(),
                response = response.data.toHex(),
                sw = response.sw,
                durationMs = response.duration.inWholeMicroseconds / 1000.0,
                repeatIndex = repeatIndex,
                expect = expect,
                deviation = deviation,
                cryptogram = gac?.cryptogramType?.name,
                walletStatus = gac?.walletStatus?.toHex(),
                editedFrom = if (edited) command.apdu.toHex() else null,
                dolSources = if (edited) null else command.dol?.sources,
            ),
        )
    }

    /** Builds the step's commands from what the card said so far, as Python `_emv_commands`. */
    private fun plan(step: Step): List<Planned> {
        val prefix = step.label?.let { "$it: " } ?: ""
        return when (step.op) {
            StepOp.APDU -> listOf(Planned(step.displayLabel, step.hex!!.hexToBytes()))
            StepOp.SELECT_PPSE -> listOf(Planned(step.label ?: "SELECT PPSE", Commands.selectPpse()))
            StepOp.SELECT_AID -> {
                val aid = step.aid?.hexToBytes()
                    ?: AidSelection.choose(state.aids)?.aid?.also { note("Payment app chosen from the card's list: ${it.toHex()}") }
                    ?: step.fallbackAid?.hexToBytes()?.also { note("The card listed no payment app, so the recorded AID was used") }
                    ?: return emptyList<Planned>().also { note("No AID to select: the card listed none and the step has no fallback") }
                listOf(Planned("${prefix}SELECT AID ${aid.toHex()}", Commands.select(aid)))
            }
            StepOp.GPO -> {
                val dol = dolData(state.pdol, step, "GPO")
                listOf(Planned("${prefix}GPO", Commands.gpo(dol.data), dol))
            }
            StepOp.READ_RECORDS -> {
                val afl = state.afl?.takeIf { it.isNotEmpty() }
                    ?: step.fallbackAfl?.hexToBytes()?.also { note("The card gave no file list, so the recorded one was used") }
                    ?: return emptyList()
                Afl.records(afl).map { Planned("${prefix}READ RECORD SFI ${it.sfi} rec ${it.record}", Commands.readRecord(it.sfi, it.record)) }
            }
            StepOp.GENERATE_AC -> {
                if (state.cdol1 == null && state.cryptogramInGpo) {
                    note("The card already returned its cryptogram in GPO, so GENERATE AC was skipped")
                    return emptyList()
                }
                val dol = dolData(state.cdol1, step, "GENERATE AC")
                val type = step.request ?: CryptogramType.ARQC
                val cda = step.cda == true
                val name = listOfNotNull(type.name.takeIf { type != CryptogramType.ARQC }, "CDA".takeIf { cda }).joinToString(" ")
                listOf(Planned("${prefix}GENERATE AC${if (name.isNotEmpty()) " $name" else ""}", Commands.generateAc(dol.data, type, cda), dol))
            }
            StepOp.FIELD_OFF, StepOp.SEND_UNTIL_LIFT -> emptyList()
        }
    }

    private fun dolData(dol: ByteArray?, step: Step, what: String): DolOut {
        if (dol == null) {
            note("$what data: the card did not list the data it needs, so the recorded data was used")
            return DolOut(step.fallbackData?.hexToBytes() ?: ByteArray(0), null, null)
        }
        val stepSettings = step.terminal?.let { settings(it) }
        val all = (scenario.terminal?.let { settings(it) } ?: TerminalSettings()).mergedWith(stepSettings)
        val build = Dol.build(dol, terminalData(all), all.overrides())
        note("$what data: built from the card's request ${dol.toHex()} with the current date and time and a random unpredictable number" +
            if (stepSettings != null) " with changed terminal values" else "")
        if (build.unusedOverrides.isNotEmpty()) {
            note("Changed terminal values the card did not ask for (not sent): ${build.unusedOverrides.joinToString(", ") { tagHex(it) }}")
        }
        return DolOut(build.data, dol, build.entries.associate { it.tagHex to it.source.label })
    }

    /** Step and breakpoint mode: asks the host before sending. Returns the command to send, or null to skip it. */
    private suspend fun gate(step: Step, key: String, command: Planned, first: Boolean): ByteArray? {
        val pause = when (mode) {
            RunMode.AUTO -> false
            RunMode.STEP -> true
            RunMode.BREAKPOINTS -> (first && (step.breakpoint == true || key in breakpoints)) || (breakOnDeviation && deviationPending)
        }
        if (!pause) return command.apdu
        deviationPending = false
        val paused = PausedCommand(key, command.label, command.apdu, command.dol?.dol, command.dol?.sources)
        _status.value = RunnerStatus.Paused(paused)
        val mark = timeSource.markNow()
        val decision = host.pause(paused)
        val action = when (decision) {
            PauseDecision.Send -> BreakpointAction.SEND
            is PauseDecision.SendEdited -> if (decision.apdu.contentEquals(command.apdu)) BreakpointAction.SEND else BreakpointAction.EDIT
            PauseDecision.Skip -> BreakpointAction.SKIP
            PauseDecision.Continue -> BreakpointAction.CONTINUE
            PauseDecision.Stop -> BreakpointAction.STOP
        }
        recorder.add(TraceEvent.Breakpoint(step.id, command.label, action, mark.ms()))
        _status.value = RunnerStatus.Talking(step.displayLabel, step.message)
        return when (decision) {
            PauseDecision.Send -> command.apdu
            is PauseDecision.SendEdited -> decision.apdu.also { if (action == BreakpointAction.EDIT) modified = true }
            PauseDecision.Skip -> {
                modified = true
                note("${command.label}: skipped by the tester")
                null
            }
            PauseDecision.Continue -> {
                mode = RunMode.BREAKPOINTS
                command.apdu
            }
            PauseDecision.Stop -> {
                runStatus = RunStatus.CANCELLED
                note("The run was stopped by the tester")
                throw Stop()
            }
        }
    }

    /**
     * Sends a command typed in the APDU console while the run is paused (06-ui-ux.md section 2.7). It is
     * recorded as manual and marks the run modified. Throws [LinkLost] if the phone is gone.
     */
    suspend fun sendManual(apdu: ByteArray): ApduResponse {
        check(_status.value is RunnerStatus.Paused) { "Manual commands can only be sent while the run is paused" }
        modified = true
        val label = "Manual: ${CommandNames.nameOf(apdu)}"
        val response = try {
            transmit(apdu)
        } catch (e: LinkLost) {
            recorder.add(TraceEvent.ApduFailed(null, label, apdu.toHex(), "link_lost"))
            throw e
        }
        state.absorb(apdu, response.data, response.sw)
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
        return response
    }

    private fun settings(c: TerminalConfig) = TerminalSettings(
        amountMinor = c.amountMinor?.let { resolve(it) },
        amountOtherMinor = c.amountOtherMinor?.let { resolve(it) },
        currency = c.currency,
        country = c.country,
        transactionType = c.transactionType,
        terminalType = c.terminalType,
        ttq = c.ttq,
        merchantName = c.merchantName,
        tags = c.tags ?: emptyMap(),
    )

    /** Sends one command. The first command after a new tap or field cycle reconnects once on LinkLost (03 section 3.2 rule 2). */
    private suspend fun transmit(apdu: ByteArray): ApduResponse {
        val current = session ?: throw LinkLost("No phone on the reader")
        val response = try {
            current.transmit(apdu)
        } catch (e: LinkLost) {
            if (!afterFieldCycle) throw e
            afterFieldCycle = false
            val again = current.reconnect() ?: transport.awaitCard(RETURN_WAIT) ?: throw e
            session = again
            recorder.add(TraceEvent.Note("Stale connection after the field cycle, reconnected once"))
            again.transmit(apdu)
        }
        afterFieldCycle = false
        return response
    }

    private suspend fun ensureSession(label: String, apdu: ByteArray?, expect: TraceExpect?) {
        if (session != null) return
        session = transport.awaitCard(RETURN_WAIT)
        afterFieldCycle = true
        if (session == null) {
            recorder.add(TraceEvent.ApduFailed(null, label, apdu?.toHex(), "no_phone", expect, Expectations.noAnswer(expect)))
            runStatus = RunStatus.LINK_LOST
            throw Stop()
        }
    }

    // Field and lift

    private suspend fun fieldOff(step: Step) {
        // Field pseudo APDUs go through the card connection, so field on uses the same one (03 section 3.2 rule 1).
        val current = session
        try {
            transport.setField(false, current)
        } catch (e: FieldControlRefused) {
            recorder.add(TraceEvent.Field(false, method(), FieldReason.STEP, ok = false, error = e.message))
            warn("RF field control failed: ${e.message}")
            runStatus = RunStatus.FIELD_ERROR
            throw Stop()
        } catch (e: LinkLost) {
            recorder.add(TraceEvent.Note("Link lost before the field could be switched off"))
            runStatus = RunStatus.LINK_LOST
            throw Stop()
        }
        recorder.add(TraceEvent.Field(false, method(), FieldReason.STEP, ok = true))
        session = null
        val after = step.onAfterMs?.let { resolve(it) } ?: return
        _status.value = RunnerStatus.Talking("RF field off for ${seconds(after)}", null)
        delay(after.milliseconds)
        try {
            transport.setField(true, current)
            recorder.add(TraceEvent.Field(true, method(), FieldReason.STEP, ok = true))
            session = transport.awaitCard(RETURN_WAIT)
        } catch (e: FieldControlRefused) {
            recorder.add(TraceEvent.Field(true, method(), FieldReason.STEP, ok = false, error = e.message))
            warn("RF field control failed: ${e.message}. If the next scenario finds no phone, unplug and replug the reader.")
            runStatus = RunStatus.FIELD_ERROR
            throw Stop()
        } catch (_: LinkLost) {
            session = null
        }
        if (session == null) {
            recorder.add(TraceEvent.Note("The phone did not return to the field. The app ended its session, which is expected."))
            runStatus = RunStatus.LINK_LOST
            throw Stop()
        }
        afterFieldCycle = true
    }

    private suspend fun sendUntilLift(step: Step) {
        val apdu = step.hex!!.hexToBytes()
        val expect = step.expect?.toTrace()
        ensureSession(step.displayLabel, apdu, expect)
        val timeout = (step.timeoutS ?: LIFT_WAIT_S).seconds
        val interval = (step.intervalMs ?: 500).milliseconds
        val mark = timeSource.markNow()
        var sent = 0
        skipRequested.value = false
        while (true) {
            val remaining = timeout - mark.elapsedNow()
            if (remaining <= Duration.ZERO || skipRequested.compareAndSet(true, false)) {
                recorder.add(TraceEvent.Lift(if (remaining <= Duration.ZERO) LiftResult.NOT_LIFTED else LiftResult.SKIPPED, mark.ms(), sent))
                runStatus = RunStatus.NOT_LIFTED
                throw Stop()
            }
            _status.value = RunnerStatus.SendingUntilLift(step.message, remaining, timeout, sent)
            val response = try {
                transmit(apdu)
            } catch (_: LinkLost) {
                recorder.add(TraceEvent.Lift(LiftResult.LEFT_WHILE_SENDING, mark.ms(), sent))
                session = null
                runStatus = RunStatus.LINK_LOST
                return
            }
            sent++
            state.absorb(apdu, response.data, response.sw)
            record(step, Planned(step.displayLabel, apdu), apdu, response, expect, null)
            if (Expectations.deviation(expect, response, null, checkCryptogram = false) != null) throw Stop()
            delay(interval)
        }
    }

    /**
     * Ends a tap by asking the tester to lift the phone, detected without sending anything. The field cycle
     * is only the fallback, because a new field while the phone stays makes iOS restart the payment.
     * Returns false if the field could not be controlled.
     */
    private suspend fun liftPhone(tap: TapItem): Boolean {
        val present = transport.isCardPresent()
        if (present == false) {
            session = null
            return true
        }
        val mark = timeSource.markNow()
        val total = tap.liftTimeoutS.seconds
        val outcome = if (present == true) {
            skipRequested.value = false
            transport.awaitRemoval(total) { remaining ->
                _status.value = RunnerStatus.Lifting(remaining, total)
                !skipRequested.compareAndSet(true, false)
            }
        } else {
            RemovalResult.UNKNOWN
        }
        if (outcome == RemovalResult.GONE) {
            delay(1.seconds)
            recorder.add(TraceEvent.Lift(LiftResult.GONE, mark.ms()))
            session = null
            return true
        }
        val result = when (outcome) {
            RemovalResult.STAYED -> LiftResult.STAYED
            RemovalResult.SKIPPED -> LiftResult.SKIPPED
            else -> LiftResult.UNKNOWN
        }
        recorder.add(TraceEvent.Lift(result, mark.ms()))
        if (outcome == RemovalResult.SKIPPED) {
            // The tester chose to go on with the phone on the reader: no field cycle, which would restart the payment.
            note("Lift skipped by the tester, the phone may still be on the reader. No field cycle.")
            session = null
            return true
        }
        val reason = when (outcome) {
            RemovalResult.STAYED -> "the phone stayed on the reader"
            else -> "the reader could not report whether the phone left"
        }
        if (tap.fallback == TapFallback.NONE || Capability.FIELD_CONTROL !in transport.capabilities) {
            note("The phone was not seen leaving ($reason) and this tap has no field cycle fallback here")
            session = null
            return true
        }
        _status.value = RunnerStatus.FieldCycle(reason)
        note("RF field off, then on, because $reason. The app may restart the payment and clear its result.")
        val warning = cycleField(session ?: transport.awaitCard(2.seconds))
        session = null
        afterFieldCycle = true
        if (warning != null) {
            warn(warning)
            return false
        }
        return true
    }

    private suspend fun cycleField(current: CardSession?): String? {
        val refused = { e: FieldControlRefused -> "RF field control failed: ${e.message}. If the next scenario finds no phone, unplug and replug the reader." }
        try {
            transport.setField(false, current)
            recorder.add(TraceEvent.Field(false, method(), FieldReason.LIFT_FALLBACK, ok = true))
            delay(FIELD_CYCLE_OFF)
            transport.setField(true, current)
            recorder.add(TraceEvent.Field(true, method(), FieldReason.LIFT_FALLBACK, ok = true))
            return null
        } catch (e: FieldControlRefused) {
            recorder.add(TraceEvent.Field(false, method(), FieldReason.LIFT_FALLBACK, ok = false, error = e.message))
            return refused(e)
        } catch (_: LinkLost) {
        }
        val retry = transport.awaitCard(5.seconds)
        if (retry != null) {
            try {
                transport.setField(true, retry)
                recorder.add(TraceEvent.Field(true, method(), FieldReason.LIFT_FALLBACK, ok = true))
                return null
            } catch (e: FieldControlRefused) {
                return refused(e)
            } catch (_: LinkLost) {
            }
        }
        return "Could not confirm the RF field is back on. If the next scenario finds no phone, unplug and replug the reader."
    }

    // Helpers

    /** Countdown with Skip. Returns true if skipped. */
    private suspend fun countdown(total: Duration, status: (Duration) -> RunnerStatus): Boolean {
        val mark = timeSource.markNow()
        skipRequested.value = false
        while (true) {
            val remaining = total - mark.elapsedNow()
            if (remaining <= Duration.ZERO) return false
            _status.value = status(remaining)
            if (skipRequested.compareAndSet(true, false)) return true
            delay(minOf(COUNTDOWN_TICK, remaining))
        }
    }

    private fun resolve(value: IntOrParam): Long = when (value) {
        is IntOrParam.Value -> value.value
        is IntOrParam.Ref -> parameters[value.paramId]?.let { it.longOrNull ?: it.content.toLongOrNull() }
            ?: error("Parameter ${value.paramId} has no value")
    }

    private fun note(text: String) {
        recorder.add(TraceEvent.Note(text))
    }

    private fun warn(text: String) {
        warnings += text
        recorder.add(TraceEvent.Warning(text))
    }

    private fun method() = transport.info.value.fieldMethod

    private fun kotlin.time.TimeMark.ms() = elapsedNow().inWholeMicroseconds / 1000.0

    private fun seconds(ms: Long) = if (ms % 1000 == 0L) "${ms / 1000} s" else "${ms / 1000.0} s"

    companion object {
        val RETURN_WAIT = 8.seconds
        const val LIFT_WAIT_S = 10
        val FIELD_CYCLE_OFF = 1500.milliseconds
        val COUNTDOWN_TICK = 250.milliseconds

        /** Identifies a step for session breakpoints: its id, or its position such as `tap1.step5`. */
        fun stepKey(tapIndex: Int, stepIndex: Int, step: Step): String = step.id ?: "tap${tapIndex + 1}.step${stepIndex + 1}"
    }
}
