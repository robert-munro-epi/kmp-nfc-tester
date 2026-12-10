package com.epi.nfctester.scenario.migration

import com.epi.nfctester.emv.Commands
import com.epi.nfctester.emv.CryptogramType
import com.epi.nfctester.emv.toHex
import com.epi.nfctester.scenario.Expect
import com.epi.nfctester.scenario.FlowItem
import com.epi.nfctester.scenario.IntOrParam
import com.epi.nfctester.scenario.MessageItem
import com.epi.nfctester.scenario.Parameter
import com.epi.nfctester.scenario.ParameterType
import com.epi.nfctester.scenario.Scenario
import com.epi.nfctester.scenario.ScenarioOutcome
import com.epi.nfctester.scenario.ScenarioStatus
import com.epi.nfctester.scenario.Step
import com.epi.nfctester.scenario.StepOp
import com.epi.nfctester.scenario.TapEnd
import com.epi.nfctester.scenario.TapItem
import com.epi.nfctester.scenario.TerminalConfig
import com.epi.nfctester.scenario.WaitItem
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long

/**
 * One-off converter from the Python tool's scenario files to `nfc-tester-scenario/1`
 * (05-scenario-format.md appendix A.1). Texts are copied as they are; the committed scenarios were
 * edited by hand afterwards, so only the structure is expected to match them.
 */
object PythonMigrator {
    private val TOP_KEYS = setOf(
        "title", "summary", "expected", "expected_second", "question", "question_second", "expected_note",
        "phone_steps", "disabled", "delay_prompt", "reader", "steps",
    )
    private val STEP_KEYS = setOf(
        "label", "send", "emv", "fallback_aid", "fixed_data", "fallback_afl", "expect_sw", "expect_cryptogram",
        "expect_wallet_flag", "repeat", "amount_cents", "delay_ms", "delay_configurable", "timing_critical", "message",
        "field_off", "field_on_after_ms", "lift_while_sending_s", "end_tap", "wait_for_phone_s",
    )
    private const val DEFAULT_QUESTION = "What did the app show?"
    private val PPSE_HEX = Commands.selectPpse().toHex()

    /** [fileName] like `05-delayed-response.json`. [confirmed] comes from the README table, not the file. */
    fun migrate(fileName: String, text: String, confirmed: Boolean): Scenario {
        val base = fileName.removeSuffix(".json")
        val number = base.substringBefore('-').toIntOrNull() ?: throw IllegalArgumentException("$fileName: no NN- prefix")
        val id = base.substringAfter('-')
        val root = Json.parseToJsonElement(text).jsonObject
        (root.keys - TOP_KEYS).takeIf { it.isNotEmpty() }?.let { throw IllegalArgumentException("$fileName: unknown keys $it") }

        val parameters = mutableListOf<Parameter>()
        val flow = buildFlow(root["steps"]!!.jsonArray.map { it.jsonObject }, root.bool("reader") ?: true, root.str("delay_prompt"), parameters, fileName)
        val tapCount = flow.count { it is TapItem }
        val numbered = renumberTaps(flow, tapCount)

        val outcomes = buildList {
            val second = root.str("expected_second")
            add(ScenarioOutcome(if (second == null) "result" else "first", root.str("question") ?: DEFAULT_QUESTION, root.str("expected")!!))
            if (second != null) add(ScenarioOutcome("final", root.str("question_second") ?: DEFAULT_QUESTION, second))
        }
        return Scenario(
            format = Scenario.FORMAT,
            id = id,
            number = number,
            title = root.str("title")!!,
            summary = root.str("summary")!!,
            notes = root.str("expected_note"),
            status = when {
                root.bool("disabled") == true -> ScenarioStatus.DISABLED
                confirmed -> ScenarioStatus.CONFIRMED
                else -> ScenarioStatus.UNCONFIRMED
            },
            instructions = root["phone_steps"]?.jsonArray?.map { it.jsonPrimitive.content } ?: emptyList(),
            parameters = parameters,
            outcomes = outcomes,
            flow = numbered,
        )
    }

    private class OpenTap(val waitForPhoneS: Int?, var label: String?, val prompt: String?) {
        val steps = mutableListOf<Step>()
    }

    private fun buildFlow(
        steps: List<JsonObject>,
        reader: Boolean,
        delayPrompt: String?,
        parameters: MutableList<Parameter>,
        fileName: String,
    ): List<FlowItem> {
        val flow = mutableListOf<FlowItem>()
        var tap: OpenTap? = null

        fun close() {
            val t = tap ?: return
            val lastOp = t.steps.lastOrNull()
            val endsItself = lastOp?.op == StepOp.SEND_UNTIL_LIFT || (lastOp?.op == StepOp.FIELD_OFF && lastOp.onAfterMs == null)
            flow += TapItem(label = t.label, prompt = t.prompt, waitForPhoneS = t.waitForPhoneS, steps = t.steps.toList(), end = if (endsItself) TapEnd.NONE else TapEnd.LIFT)
            tap = null
        }

        for (s in steps) {
            (s.keys - STEP_KEYS).takeIf { it.isNotEmpty() }?.let { throw IllegalArgumentException("$fileName: unknown step keys $it") }
            val label = s.str("label")
            val hasCommand = s.str("send") != null || s.str("emv") != null
            val delay = s.long("delay_ms")
            val critical = s.bool("timing_critical") ?: false
            val message = s.str("message")

            if (s.containsKey("wait_for_phone_s")) {
                close()
                if (delay != null) flow += WaitItem(label = null, durationMs = IntOrParam.Value(delay), critical = critical, message = message)
                tap = OpenTap(s.long("wait_for_phone_s")!!.toInt(), label, if (delay == null) message else null)
                continue
            }
            if (s.bool("end_tap") == true) {
                tap?.let { if (it.label == null) it.label = label?.removeSuffix(" ends") }
                close()
                continue
            }
            if (!hasCommand && s.bool("field_off") != true) {
                close()
                flow += when {
                    delay != null -> WaitItem(label = label, durationMs = IntOrParam.Value(delay), critical = critical, message = message)
                    else -> MessageItem(text = message ?: label ?: "")
                }
                continue
            }
            if (!reader) throw IllegalArgumentException("$fileName: command in a scenario with \"reader\": false")
            val current = tap ?: OpenTap(null, null, null).also { tap = it }
            current.steps += step(s, label, current.label, delay, critical, message, delayPrompt, parameters)
        }
        close()
        return flow
    }

    private fun step(
        s: JsonObject,
        rawLabel: String?,
        tapLabel: String?,
        delay: Long?,
        critical: Boolean,
        message: String?,
        delayPrompt: String?,
        parameters: MutableList<Parameter>,
    ): Step {
        val send = s.str("send")
        val op = when {
            s.bool("field_off") == true -> StepOp.FIELD_OFF
            s.containsKey("lift_while_sending_s") -> StepOp.SEND_UNTIL_LIFT
            send != null && send.uppercase() == PPSE_HEX -> StepOp.SELECT_PPSE
            send != null -> StepOp.APDU
            else -> when (val emv = s.str("emv")) {
                "select_aid" -> StepOp.SELECT_AID
                "gpo" -> StepOp.GPO
                "read_records" -> StepOp.READ_RECORDS
                "generate_ac" -> StepOp.GENERATE_AC
                else -> throw IllegalArgumentException("Unknown emv op \"$emv\"")
            }
        }
        val label = rawLabel?.takeUnless { l ->
            l == op.defaultLabel || l == tapLabel || (tapLabel != null && l == "$tapLabel: ${op.defaultLabel}") ||
                (tapLabel == null && TAP_PREFIX.find(l)?.let { l.removePrefix(it.value) == op.defaultLabel } == true)
        }
        val delayValue: IntOrParam? = delay?.let { ms ->
            if (s.bool("delay_configurable") == true) {
                val paramId = "${op.name.lowercase()}_delay_ms"
                parameters += Parameter(paramId, delayPrompt ?: "Delay before ${op.defaultLabel} in ms", ParameterType.DURATION_MS, JsonPrimitive(ms), 0, 10_000)
                IntOrParam.Ref(paramId)
            } else {
                IntOrParam.Value(ms)
            }
        }
        val expect = Expect(
            sw = s.str("expect_sw")?.let { listOf(it) },
            cryptogram = s.str("expect_cryptogram")?.let { CryptogramType.valueOf(it) },
            walletFlags = s.str("expect_wallet_flag")?.let { listOf(it) },
        ).takeUnless { it == Expect() }
        return Step(
            op = op,
            label = label,
            message = message,
            repeat = s.long("repeat")?.toInt()?.takeIf { it != 1 },
            expect = expect,
            delayBeforeMs = delayValue,
            criticalDelay = if (delay != null && critical) true else null,
            hex = send?.takeIf { op == StepOp.APDU || op == StepOp.SEND_UNTIL_LIFT },
            fallbackAid = s.str("fallback_aid"),
            fallbackData = s.str("fixed_data"),
            fallbackAfl = s.str("fallback_afl"),
            terminal = s.long("amount_cents")?.let { TerminalConfig(amountMinor = IntOrParam.Value(it)) },
            onAfterMs = s.long("field_on_after_ms")?.let { IntOrParam.Value(it) },
            intervalMs = if (op == StepOp.SEND_UNTIL_LIFT) 500 else null,
            timeoutS = s.long("lift_while_sending_s")?.toInt(),
        )
    }

    /** With more than one tap, taps get ids `tap<n>` so outcomes can refer to them. */
    private fun renumberTaps(flow: List<FlowItem>, tapCount: Int): List<FlowItem> {
        if (tapCount < 2) return flow
        var n = 0
        return flow.map { if (it is TapItem) it.copy(id = "tap${++n}") else it }
    }

    private val TAP_PREFIX = Regex("^Tap \\d+ of \\d+: ")

    private fun JsonObject.str(key: String) = (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content
    private fun JsonObject.bool(key: String) = (this[key] as? JsonPrimitive)?.boolean
    private fun JsonObject.long(key: String) = (this[key] as? JsonPrimitive)?.long

}
