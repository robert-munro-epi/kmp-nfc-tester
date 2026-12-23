package com.epi.nfctester.scenario

/** How one scenario of a sequence hands over to the next (05-scenario-format.md section 10). */
enum class SequenceJoin(val label: String) {
    /** The tester lifts the phone and places it again. */
    LIFT("Lift the phone"),

    /** EMV Try Again with a Field Off Request: field off for the gap (hold time), then on; no lift. Needs field control. */
    FIELD_OFF("Field off for the gap, no lift"),

    /** EMV Try Again with the field left on: the next scenario starts after the gap with the phone still there. */
    SAME_FIELD("Field left on, no lift"),
}

/**
 * Several scenarios run one after another as one run (05-scenario-format.md section 10): their flows joined with a
 * wait of [gapMs] between them, ids prefixed per part so they stay unique (`s1-`, `s2-`, ...), so a scenario can come
 * more than once (for example an error, then the happy path to check the wallet recovers).
 */
object ScenarioSequence {
    const val NUMBER = 100
    const val TAG = "sequence"
    private val TERMINAL_OPS = setOf(StepOp.GPO, StepOp.GENERATE_AC)

    /**
     * [askBetween]: each part's end of run questions are asked after its last tap, before the next part starts;
     * otherwise they are all asked at the end. The last part's questions are always asked at the end. Without a lift
     * between parts ([join]) the questions are always asked at the end, since a pause with the phone on the reader
     * ends the phone's NFC session. [skipLifts]: no tap waits for the lift, as if the tester pressed Skip, except the
     * lift between parts when [join] is [SequenceJoin.LIFT].
     */
    fun compose(
        parts: List<Scenario>,
        gapMs: Long,
        askBetween: Boolean,
        join: SequenceJoin = SequenceJoin.LIFT,
        skipLifts: Boolean = false,
    ): Scenario {
        val askEach = askBetween && join == SequenceJoin.LIFT
        require(parts.isNotEmpty()) { "A sequence needs at least one scenario" }
        val names = parts.map { "${it.number.toString().padStart(2, '0')} ${it.title}" }
        val sameTerminal = parts.map { it.terminal }.distinct().size == 1
        val flow = mutableListOf<FlowItem>()
        val outcomes = mutableListOf<ScenarioOutcome>()
        val parameters = mutableListOf<Parameter>()
        parts.forEachIndexed { i, part ->
            val p = "s${i + 1}"
            val name = names[i]
            if (i > 0) {
                val next = "Next: $name (${i + 1} of ${parts.size})"
                flow += if (gapMs > 0 && join != SequenceJoin.FIELD_OFF) WaitItem(label = "Gap before $name", durationMs = IntOrParam.Value(gapMs), message = next) else MessageItem(next)
            }
            fun ref(v: IntOrParam?) = (v as? IntOrParam.Ref)?.let { IntOrParam.Ref("${p}_${it.paramId}") } ?: v
            fun terminal(t: TerminalConfig?) = t?.copy(amountMinor = ref(t.amountMinor), amountOtherMinor = ref(t.amountOtherMinor))
            val handOver = part.taps.lastOrNull()?.takeIf { i < parts.lastIndex && join != SequenceJoin.LIFT && it.end == TapEnd.LIFT }
            val liftBetween = part.taps.lastOrNull()?.takeIf { i < parts.lastIndex && join == SequenceJoin.LIFT }
            part.flow.forEach { item ->
                flow += when (item) {
                    is TapItem -> item.copy(
                        end = when {
                            item === liftBetween -> TapEnd.LIFT
                            item === handOver || skipLifts -> TapEnd.NONE
                            else -> item.end
                        },
                        id = "$p-${part.tapId(item)}",
                        label = "$name: ${item.label ?: "Tap ${part.taps.indexOf(item) + 1}"}",
                        steps = item.steps.map { s ->
                            val own = terminal(s.terminal)
                            s.copy(
                                id = s.id?.let { "$p-$it" },
                                delayBeforeMs = ref(s.delayBeforeMs),
                                onAfterMs = ref(s.onAfterMs),
                                terminal = if (sameTerminal || s.op !in TERMINAL_OPS) own else merged(terminal(part.terminal), own),
                            )
                        } + listOfNotNull(
                            Step(
                                op = StepOp.FIELD_OFF,
                                id = "$p-try-again",
                                label = "Try Again: field off",
                                message = "Field off for $gapMs ms, then on, with the phone still on the reader",
                                onAfterMs = IntOrParam.Value(gapMs),
                            ).takeIf { item === handOver && join == SequenceJoin.FIELD_OFF },
                        ),
                    )
                    is WaitItem -> item.copy(durationMs = ref(item.durationMs)!!)
                    is MessageItem -> item
                }
            }
            val lastTap = part.taps.lastOrNull()?.let { "$p-${part.tapId(it)}" }
            part.outcomes.forEach { o ->
                outcomes += o.copy(
                    id = "$p-${o.id}",
                    question = "$name: ${o.question}",
                    askAfter = o.askAfter?.let { "$p-$it" } ?: lastTap.takeIf { askEach && i < parts.lastIndex },
                )
            }
            part.parameters.forEach { parameters += it.copy(id = "${p}_${it.id}", label = "$name: ${it.label}") }
        }
        val numbers = parts.map { it.number.toString().padStart(2, '0') }
        val restricted = parts.map { it.environments }.filter { it.isNotEmpty() }
        return Scenario(
            format = Scenario.FORMAT,
            id = "sequence-${numbers.joinToString("-")}",
            number = NUMBER,
            title = "Sequence: ${numbers.joinToString(" \u2192 ")}",
            summary = "Runs ${names.joinToString(", then ")}" +
                (if (parts.size > 1) ", " + when (join) {
                    SequenceJoin.LIFT -> "${if (gapMs > 0) "$gapMs ms" else "no wait"} between them"
                    SequenceJoin.FIELD_OFF -> "without a lift: field off for $gapMs ms between them (Try Again)"
                    SequenceJoin.SAME_FIELD -> "without a lift: field left on, ${if (gapMs > 0) "$gapMs ms" else "no wait"} between them (Try Again)"
                } else "") +
                (if (skipLifts) ". Lifts are not waited for" + (if (join == SequenceJoin.LIFT && parts.size > 1) ", except between scenarios" else "") else "") +
                if (askEach && parts.size > 1) ". Each scenario's questions are asked before the next one starts." else ". The questions are asked at the end.",
            status = ScenarioStatus.UNCONFIRMED,
            tags = listOf(TAG),
            environments = restricted.reduceOrNull { a, b -> a.filter { it in b } }.orEmpty(),
            instructions = parts.flatMap { it.instructions }.distinct(),
            parameters = parameters,
            terminal = if (sameTerminal) parts.first().terminal else null,
            outcomes = outcomes,
            flow = flow,
        )
    }

    /** [own] values over [base], as the runner merges a step's terminal values over the scenario's. */
    private fun merged(base: TerminalConfig?, own: TerminalConfig?): TerminalConfig? {
        if (base == null || own == null) return own ?: base
        return TerminalConfig(
            amountMinor = own.amountMinor ?: base.amountMinor,
            amountOtherMinor = own.amountOtherMinor ?: base.amountOtherMinor,
            currency = own.currency ?: base.currency,
            country = own.country ?: base.country,
            transactionType = own.transactionType ?: base.transactionType,
            terminalType = own.terminalType ?: base.terminalType,
            ttq = own.ttq ?: base.ttq,
            merchantName = own.merchantName ?: base.merchantName,
            tags = if (base.tags == null && own.tags == null) null else base.tags.orEmpty() + own.tags.orEmpty(),
        )
    }
}
