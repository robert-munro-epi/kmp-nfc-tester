package com.epi.nfctester.scenario

import com.epi.nfctester.emv.isHex
import com.epi.nfctester.transport.Capability

enum class Severity { ERROR, WARNING }

/** One validation finding. [rule] is the number in 05-scenario-format.md section 8 for its severity. */
data class ValidationIssue(val severity: Severity, val rule: Int, val path: String, val message: String)

val List<ValidationIssue>.errors get() = filter { it.severity == Severity.ERROR }
val List<ValidationIssue>.warnings get() = filter { it.severity == Severity.WARNING }

/** Validation rules of 05-scenario-format.md section 8. Rule 7 (unknown keys) is enforced by [ScenarioLoader]. */
object ScenarioValidator {
    const val IOS_SILENCE_WARN_MS = 2500L
    const val TIMING_WAIT_WARN_MS = 10_000L
    private val KEBAB = Regex("^[a-z0-9]+(-[a-z0-9]+)*$")

    fun validate(
        scenario: Scenario,
        outcomes: List<OutcomeDefinition>,
        others: List<Scenario> = emptyList(),
        platformCapabilities: Set<Capability>? = null,
    ): List<ValidationIssue> = Check(scenario).apply {
        structure(others)
        outcomes(outcomes)
        parameters()
        flow()
        platformCapabilities?.let { capabilities(it) }
    }.issues

    private class Check(val s: Scenario) {
        val issues = mutableListOf<ValidationIssue>()

        fun error(rule: Int, path: String, message: String) {
            issues += ValidationIssue(Severity.ERROR, rule, path, message)
        }

        fun warning(rule: Int, path: String, message: String) {
            issues += ValidationIssue(Severity.WARNING, rule, path, message)
        }

        fun structure(others: List<Scenario>) {
            if (s.format != Scenario.FORMAT) error(1, "format", "Expected \"${Scenario.FORMAT}\", got \"${s.format}\"")
            if (!KEBAB.matches(s.id)) error(1, "id", "Id must be kebab case, got \"${s.id}\"")
            if (s.title.isBlank()) error(1, "title", "Title is empty")
            if (s.summary.isBlank()) error(1, "summary", "Summary is empty")
            if (s.outcomes.isEmpty()) error(1, "outcomes", "At least one outcome is needed")
            if (s.flow.isEmpty()) error(1, "flow", "The flow is empty")
            val rest = others.filter { it !== s }
            if (rest.any { it.id == s.id }) error(1, "id", "Id \"${s.id}\" is used by another scenario")
            if (s.status != ScenarioStatus.DISABLED &&
                rest.any { it.status != ScenarioStatus.DISABLED && it.number == s.number }
            ) {
                error(1, "number", "Number ${s.number} is used by another enabled scenario")
            }
        }

        fun outcomes(catalogue: List<OutcomeDefinition>) {
            val expectable = catalogue.filter { it.expectable }.map { it.id }.toSet()
            val tapIds = s.taps.map { s.tapId(it) }.toSet()
            s.outcomes.forEachIndexed { i, o ->
                val path = "outcomes[$i]"
                if (o.expected !in expectable) error(2, "$path.expected", "\"${o.expected}\" is not an expectable outcome")
                if (o.askAfter != null && o.askAfter !in tapIds) error(2, "$path.ask_after", "No tap with id \"${o.askAfter}\"")
            }
            s.outcomes.groupBy { it.id }.filterValues { it.size > 1 }.keys.forEach { error(2, "outcomes", "Outcome id \"$it\" is used twice") }
            s.taps.groupBy { s.tapId(it) }.filterValues { it.size > 1 }.keys.forEach { error(2, "flow", "Tap id \"$it\" is used twice") }
        }

        fun parameters() {
            s.parameters.groupBy { it.id }.filterValues { it.size > 1 }.keys.forEach { error(3, "parameters", "Parameter id \"$it\" is used twice") }
            s.parameters.forEachIndexed { i, p ->
                val default = p.default ?: return@forEachIndexed
                if (p.type == ParameterType.STRING) return@forEachIndexed
                val value = default.content.toLongOrNull()
                if (value == null || default.isString) {
                    error(3, "parameters[$i].default", "Default must be a whole number")
                } else if ((p.min != null && value < p.min) || (p.max != null && value > p.max)) {
                    error(3, "parameters[$i].default", "Default $value is outside ${p.min ?: ""}..${p.max ?: ""}")
                }
            }
        }

        private fun ref(path: String, value: IntOrParam?, allowed: Set<ParameterType>) {
            val r = value as? IntOrParam.Ref ?: return
            val param = s.parameters.firstOrNull { it.id == r.paramId }
            when {
                param == null -> error(3, path, "Unknown parameter \"${r.paramId}\"")
                param.type !in allowed -> error(3, path, "Parameter \"${r.paramId}\" is ${param.type.name.lowercase()}, expected ${allowed.joinToString(" or ") { it.name.lowercase() }}")
            }
        }

        private fun terminalRefs(path: String, t: TerminalConfig?) {
            t ?: return
            ref("$path.amount_minor", t.amountMinor, AMOUNTS)
            ref("$path.amount_other_minor", t.amountOtherMinor, AMOUNTS)
        }

        /** Resolved value of a number or parameter default, for warnings. */
        private fun resolve(value: IntOrParam?): Long? = when (value) {
            null -> null
            is IntOrParam.Value -> value.value
            is IntOrParam.Ref -> s.parameters.firstOrNull { it.id == value.paramId }?.default?.content?.toLongOrNull()
        }

        fun flow() {
            terminalRefs("terminal", s.terminal)
            val tapIndices = s.flow.indices.filter { s.flow[it] is TapItem }
            s.flow.forEachIndexed { i, item ->
                val path = "flow[$i]"
                when (item) {
                    is TapItem -> tap(path, item)
                    is WaitItem -> {
                        ref("$path.duration_ms", item.durationMs, DURATIONS)
                        val betweenTaps = tapIndices.any { it < i } && tapIndices.any { it > i }
                        val ms = resolve(item.durationMs)
                        if (betweenTaps && !item.critical && ms != null && ms >= TIMING_WAIT_WARN_MS) {
                            warning(2, path, "A ${ms / 1000} s wait between taps sets up timing but is not marked critical")
                        }
                    }
                    is MessageItem -> Unit
                }
            }
        }

        private fun tap(path: String, tap: TapItem) {
            if (tap.steps.isEmpty()) error(1, "$path.steps", "A tap needs at least one step")
            var deadAfter: Int? = null
            var generateAcCount = 0
            tap.steps.forEachIndexed { j, step ->
                val sp = "$path.steps[$j]"
                stepKeys(sp, step)
                ref("$sp.delay_before_ms", step.delayBeforeMs, DURATIONS)
                ref("$sp.on_after_ms", step.onAfterMs, DURATIONS)
                terminalRefs("$sp.terminal", step.terminal)
                step.hex?.let { apduHex("$sp.hex", it) }
                listOfNotNull(step.aid?.takeIf { it != "auto" }, step.fallbackAid, step.fallbackData, step.fallbackAfl).forEach {
                    if (!it.isHex()) error(4, sp, "\"$it\" is not even length hex")
                }
                step.expect?.sw?.forEach { if (!SW.matches(it)) error(4, "$sp.expect.sw", "\"$it\" is not a status word (4 hex digits, X allowed)") }
                if (step.repeat != null && step.repeat < 1) error(1, "$sp.repeat", "repeat must be at least 1")

                val last = j == tap.steps.lastIndex
                if (step.op == StepOp.SEND_UNTIL_LIFT && (!last || tap.end != TapEnd.NONE)) {
                    error(5, sp, "send_until_lift must be the last step of its tap, and the tap needs \"end\": \"none\"")
                }
                if (step.op == StepOp.FIELD_OFF && step.onAfterMs == null && (!last || tap.end != TapEnd.NONE)) {
                    error(6, sp, "field_off without on_after_ms must be the last step of its tap, and the tap needs \"end\": \"none\"")
                }

                val delay = resolve(step.delayBeforeMs)
                if (delay != null && delay > IOS_SILENCE_WARN_MS) {
                    warning(1, "$sp.delay_before_ms", "$delay ms of silence: iOS ends the session after about 3 s")
                }
                if (step.delayBeforeMs != null && step.criticalDelay != true && delay != null && delay > 0) {
                    warning(2, "$sp.critical_delay", "The delay sets up timing but is not marked critical_delay")
                }
                if (deadAfter != null && step.op.sendsCommand) {
                    warning(3, sp, "Sent after the expected 6985 at step ${deadAfter + 1}: the phone's session is already dead")
                }
                if (step.expect?.sw?.contains("6985") == true && deadAfter == null) deadAfter = j
                if (step.op == StepOp.GENERATE_AC) generateAcCount += step.repeat ?: 1
            }
            if (generateAcCount > 1) warning(4, path, "Two GENERATE AC in one tap: the phone replays the first answer")
        }

        private fun stepKeys(path: String, step: Step) {
            val allowed = OP_KEYS.getValue(step.op)
            val used = buildMap {
                put("hex", step.hex)
                put("aid", step.aid)
                put("fallback_aid", step.fallbackAid)
                put("fallback_data", step.fallbackData)
                put("fallback_afl", step.fallbackAfl)
                put("terminal", step.terminal)
                put("request", step.request)
                put("cda", step.cda)
                put("on_after_ms", step.onAfterMs)
                put("interval_ms", step.intervalMs)
                put("timeout_s", step.timeoutS)
            }.filterValues { it != null }.keys
            (used - allowed).forEach { error(7, "$path.$it", "\"$it\" does not apply to op ${step.op.name.lowercase()}") }
            if (step.op in setOf(StepOp.APDU, StepOp.SEND_UNTIL_LIFT) && step.hex == null) error(1, path, "op ${step.op.name.lowercase()} needs \"hex\"")
            if (step.op in setOf(StepOp.FIELD_OFF, StepOp.SEND_UNTIL_LIFT)) {
                if (step.repeat != null) error(7, "$path.repeat", "\"repeat\" does not apply to op ${step.op.name.lowercase()}")
            }
            if (step.op == StepOp.FIELD_OFF && step.expect != null) error(7, "$path.expect", "field_off has no response to expect")
            val expect = step.expect ?: return
            if ((expect.cryptogram != null || expect.walletFlags != null) && step.op != StepOp.GENERATE_AC) {
                error(7, "$path.expect", "cryptogram and wallet_flags only apply to generate_ac")
            }
            expect.walletFlags?.forEach {
                if (com.epi.nfctester.emv.WalletFlag.fromId(it) == null) error(7, "$path.expect.wallet_flags", "Unknown wallet flag \"$it\"")
            }
        }

        private fun apduHex(path: String, hex: String) {
            if (!hex.isHex()) return error(4, path, "Not even length hex")
            val n = hex.length / 2
            if (n < 4) return error(4, path, "An APDU needs at least 4 bytes (CLA INS P1 P2)")
            if (n <= 5) return
            val lc = hex.substring(8, 10).toInt(16)
            if (lc == 0 || (n != 5 + lc && n != 6 + lc)) error(4, path, "Lc is $lc but the APDU carries ${n - 5} bytes after it")
        }

        fun capabilities(platform: Set<Capability>) {
            s.requiredCapabilities().filter { it.capability !in platform }.forEach {
                warning(5, "flow", "Needs ${it.capability.name} (${it.reason})${if (it.optional) ", optional" else ""}")
            }
        }
    }

    private val SW = Regex("^[0-9A-Fa-fXx]{4}$")
    private val DURATIONS = setOf(ParameterType.DURATION_MS, ParameterType.INT)
    private val AMOUNTS = setOf(ParameterType.AMOUNT_MINOR, ParameterType.INT)
    private val OP_KEYS: Map<StepOp, Set<String>> = mapOf(
        StepOp.APDU to setOf("hex"),
        StepOp.SELECT_PPSE to emptySet(),
        StepOp.SELECT_AID to setOf("aid", "fallback_aid"),
        StepOp.GPO to setOf("fallback_data", "terminal"),
        StepOp.READ_RECORDS to setOf("fallback_afl"),
        StepOp.GENERATE_AC to setOf("request", "cda", "fallback_data", "terminal"),
        StepOp.FIELD_OFF to setOf("on_after_ms"),
        StepOp.SEND_UNTIL_LIFT to setOf("hex", "interval_ms", "timeout_s"),
    )
}

val StepOp.sendsCommand: Boolean get() = this != StepOp.FIELD_OFF
