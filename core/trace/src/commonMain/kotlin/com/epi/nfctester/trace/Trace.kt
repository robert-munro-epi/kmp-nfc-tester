package com.epi.nfctester.trace

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonClassDiscriminator
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** Session file `nfc-tester-session/1` (07-trace-and-reports.md section 2). Keys are snake case in JSON. */
@Serializable
data class SessionFile(
    val format: String = FORMAT,
    val session: SessionInfo,
    val runs: List<Run> = emptyList(),
) {
    companion object {
        const val FORMAT = "nfc-tester-session/1"
    }
}

@Serializable
data class SessionInfo(
    val id: String,
    /** ISO 8601 instant. */
    val startedAt: String,
    val tester: String = "",
    val phone: String = "",
    /** "iOS" or "Android" (01-product-spec.md section 7.1). */
    val phoneOs: String = "",
    val appBuild: String = "",
    val environment: String = "",
    val platform: String = "",
    val appVersion: String = "",
    val device: DeviceSnapshot = DeviceSnapshot(),
    val selfTest: String = "not run",
)

@Serializable
data class DeviceSnapshot(
    val model: String? = null,
    val name: String? = null,
    val firmware: String? = null,
    val fieldMethod: String? = null,
)

@Serializable
data class ScenarioRef(val id: String, val number: Int, val title: String, val draft: Boolean = false)

@Serializable
data class Run(
    val id: String,
    val scenario: ScenarioRef,
    val scenarioSnapshot: JsonObject,
    val parameters: Map<String, JsonPrimitive> = emptyMap(),
    val mode: RunMode = RunMode.AUTO,
    val startedAt: String,
    val finishedAt: String? = null,
    val status: RunStatus,
    val events: List<TraceEntry>,
    val problems: List<String> = emptyList(),
    val warnings: List<String> = emptyList(),
    val outcomes: List<RunOutcome> = emptyList(),
    val testerNote: String = "",
    val verdict: Verdict = Verdict.NOT_RUN,
    val modified: Boolean = false,
)

/** A question of the scenario with its expected outcome and, once asked, the tester's answer. Labels are copied so reports are self contained. */
@Serializable
data class RunOutcome(
    val id: String,
    val question: String,
    val expected: String,
    val expectedLabel: String,
    val answer: String? = null,
    val answerLabel: String? = null,
    val askedAt: String? = null,
)

@Serializable
enum class RunMode {
    @SerialName("auto") AUTO,
    @SerialName("step") STEP,
    @SerialName("breakpoints") BREAKPOINTS,
}

@Serializable
enum class RunStatus(val text: String) {
    @SerialName("completed") COMPLETED("completed"),
    @SerialName("no_phone") NO_PHONE("no phone"),
    @SerialName("link_lost") LINK_LOST("link lost"),
    @SerialName("no_second_tap") NO_SECOND_TAP("no phone for the next tap"),
    @SerialName("not_lifted") NOT_LIFTED("not lifted"),
    @SerialName("field_error") FIELD_ERROR("field error"),
    @SerialName("cancelled") CANCELLED("cancelled"),
}

@Serializable
enum class Verdict(val text: String) {
    @SerialName("NOT RUN") NOT_RUN("NOT RUN"),
    @SerialName("PASS") PASS("PASS"),
    @SerialName("FAIL") FAIL("FAIL"),
    @SerialName("INCONCLUSIVE") INCONCLUSIVE("INCONCLUSIVE"),
}

/** One trace event with its timing. [t] is ms since the run start (monotonic), [at] the wall clock, [tap] the 1 based tap or null. */
@Serializable
data class TraceEntry(val seq: Int, val t: Double, val at: String, val tap: Int? = null, val event: TraceEvent)

/** Expectations of a step as they were when it ran (05-scenario-format.md section 4.3). */
@Serializable
data class TraceExpect(
    val sw: List<String>? = null,
    val cryptogram: String? = null,
    val walletFlags: List<String>? = null,
    val tagsPresent: List<String>? = null,
)

/** Trace events (07-trace-and-reports.md section 2.1). Bytes are uppercase hex without spaces. */
@Serializable
@JsonClassDiscriminator("type")
sealed interface TraceEvent {
    @Serializable @SerialName("tap_started")
    data class TapStarted(val label: String, val waitForPhoneS: Int) : TraceEvent

    @Serializable @SerialName("phone_detected")
    data class PhoneDetected(val atr: String? = null, val waitedMs: Double) : TraceEvent

    @Serializable @SerialName("no_phone")
    data class NoPhone(val waitedMs: Double, val skipped: Boolean) : TraceEvent

    @Serializable @SerialName("apdu")
    data class Apdu(
        val stepId: String? = null,
        val label: String,
        val command: String,
        val response: String,
        val sw: Int,
        val durationMs: Double,
        val gapBeforeMs: Double? = null,
        val repeatIndex: Int? = null,
        val expect: TraceExpect? = null,
        val deviation: String? = null,
        val cryptogram: String? = null,
        val walletStatus: String? = null,
        val manual: Boolean = false,
        val editedFrom: String? = null,
        /** For GPO and GENERATE AC: where each DOL value came from, by tag (default, override, clock, random). */
        val dolSources: Map<String, String>? = null,
    ) : TraceEvent

    @Serializable @SerialName("apdu_failed")
    data class ApduFailed(
        val stepId: String? = null,
        val label: String,
        val command: String? = null,
        val error: String,
        val expect: TraceExpect? = null,
        val deviation: String? = null,
    ) : TraceEvent

    @Serializable @SerialName("wait")
    data class Wait(
        val label: String,
        val plannedMs: Long,
        val actualMs: Double,
        val critical: Boolean = false,
        val skipped: Boolean = false,
        val inTap: Boolean = false,
    ) : TraceEvent

    @Serializable @SerialName("field")
    data class Field(
        val on: Boolean,
        val method: String? = null,
        val reason: FieldReason,
        val ok: Boolean,
        val error: String? = null,
    ) : TraceEvent

    @Serializable @SerialName("lift")
    data class Lift(val result: LiftResult, val afterMs: Double, val commandsSent: Int? = null) : TraceEvent

    @Serializable @SerialName("message")
    data class Message(val text: String) : TraceEvent

    @Serializable @SerialName("note")
    data class Note(val text: String) : TraceEvent

    @Serializable @SerialName("warning")
    data class Warning(val text: String) : TraceEvent

    @Serializable @SerialName("outcome_asked")
    data class OutcomeAsked(val outcomeId: String, val question: String) : TraceEvent

    /** The run paused before a command (step or breakpoint mode) and what the tester did. */
    @Serializable @SerialName("breakpoint")
    data class Breakpoint(val stepId: String? = null, val label: String, val action: BreakpointAction, val pausedMs: Double) : TraceEvent
}

@Serializable
enum class BreakpointAction {
    @SerialName("send") SEND,
    @SerialName("edit") EDIT,
    @SerialName("skip") SKIP,
    @SerialName("continue") CONTINUE,
    @SerialName("stop") STOP,
}

@Serializable
enum class FieldReason {
    @SerialName("step") STEP,
    @SerialName("lift_fallback") LIFT_FALLBACK,
}

@Serializable
enum class LiftResult {
    @SerialName("gone") GONE,
    @SerialName("stayed") STAYED,
    @SerialName("skipped") SKIPPED,
    @SerialName("unknown") UNKNOWN,
    /** The phone left during `send_until_lift`, detected by the lost link. */
    @SerialName("left_while_sending") LEFT_WHILE_SENDING,
    @SerialName("not_lifted") NOT_LIFTED,
}
