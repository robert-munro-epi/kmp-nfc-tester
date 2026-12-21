package com.epi.nfctester.ui

import com.epi.nfctester.emv.dictionary.StatusWords
import com.epi.nfctester.trace.MarkdownReport
import com.epi.nfctester.trace.Run
import com.epi.nfctester.trace.SessionInfo
import com.epi.nfctester.trace.Snapshot
import com.epi.nfctester.trace.TraceEntry
import com.epi.nfctester.trace.TraceEvent
import com.epi.nfctester.trace.UnderTest
import com.epi.nfctester.trace.underTestOr
import com.epi.nfctester.trace.inTimeOrder
import kotlin.time.Instant

/** One side of a comparison: a run, the session it belongs to (when known) and its snapshot images. */
class CompareSide internal constructor(
    val title: String,
    val run: Run,
    val session: SessionInfo?,
    internal val images: (Snapshot) -> ShownSnapshot = { ShownSnapshot(it, null, null, null) },
)

enum class DiffKind {
    SAME,
    /** Only values that change on every transaction (unpredictable number, cryptogram, ATC and so on). */
    CHANGING,
    DIFFERENT,
    ONLY_A,
    ONLY_B,
}

/** A run detail (verdict, a parameter, the app build) on both sides. */
class FieldDiff(val label: String, val a: String, val b: String) {
    val differs: Boolean get() = a != b
}

/** A value of a command or response that is not the same on both sides. [aText] and [bText]: decoded, in words. */
class ValueDiff(
    val tag: String,
    val name: String,
    val a: String?,
    val b: String?,
    val aText: String?,
    val bText: String?,
    val changing: Boolean,
)

/** A step of the flow on both sides, aligned by scenario step (06-ui-ux.md section 2.13). */
class CompareRow(
    val label: String,
    val a: TraceEntry?,
    val b: TraceEntry?,
    val kind: DiffKind,
    val values: List<ValueDiff>,
) {
    /** Step time in ms: APDU duration, wait, or time to lift. */
    val timeA: Double? get() = a?.event?.stepMs()
    val timeB: Double? get() = b?.event?.stepMs()
}

/** Run A against run B (06-ui-ux.md section 2.13), built from the two traces alone. */
class RunComparison(
    val a: CompareSide,
    val b: CompareSide,
    val result: List<FieldDiff>,
    val details: List<FieldDiff>,
    val rows: List<CompareRow>,
    val snapshots: List<Pair<Snapshot?, Snapshot?>>,
) {
    val sameScenario: Boolean get() = a.run.scenario.id == b.run.scenario.id

    companion object {
        /** Tags whose value changes on every transaction, hidden by default. */
        val CHANGING_TAGS = setOf(
            "9F36", // ATC
            "9F26", // application cryptogram
            "9F37", // unpredictable number
            "9F4B", // signed dynamic application data
            "9F10", // issuer application data (holds the counters)
            "9F4C", // ICC dynamic number
            "9A", // transaction date
            "9F21", // transaction time
            "9F6E", // form factor / third party data, often with a counter
        )

        fun of(a: CompareSide, b: CompareSide): RunComparison {
            val ra = a.run
            val rb = b.run
            val result = buildList {
                add(FieldDiff("Verdict", ra.verdict.text, rb.verdict.text))
                add(FieldDiff("Status", ra.status.text, rb.status.text))
                add(FieldDiff("Observed", MarkdownReport.observed(ra), MarkdownReport.observed(rb)))
                (ra.outcomes.map { it.id } + rb.outcomes.map { it.id }).distinct().forEach { id ->
                    val oa = ra.outcomes.firstOrNull { it.id == id }
                    val ob = rb.outcomes.firstOrNull { it.id == id }
                    add(FieldDiff((oa ?: ob)!!.question, oa?.let { it.answerLabel ?: "not asked" } ?: "-", ob?.let { it.answerLabel ?: "not asked" } ?: "-"))
                }
                add(FieldDiff("Problems", ra.problems.joinToString("\n").ifEmpty { "none" }, rb.problems.joinToString("\n").ifEmpty { "none" }))
                add(FieldDiff("Warnings", ra.warnings.joinToString("\n").ifEmpty { "none" }, rb.warnings.joinToString("\n").ifEmpty { "none" }))
                add(FieldDiff("Note", ra.testerNote.ifEmpty { "-" }, rb.testerNote.ifEmpty { "-" }))
            }
            val details = buildList {
                add(FieldDiff("Scenario", scenarioText(ra), scenarioText(rb)))
                if (ra.scenario.id == rb.scenario.id) {
                    if (ra.scenarioSnapshot.isEmpty() || rb.scenarioSnapshot.isEmpty()) {
                        add(FieldDiff("Scenario file", if (ra.scenarioSnapshot.isEmpty()) "not recorded" else "as run", if (rb.scenarioSnapshot.isEmpty()) "not recorded" else "as run"))
                    } else {
                        add(FieldDiff("Scenario file", "as run", if (ra.scenarioSnapshot == rb.scenarioSnapshot) "same" else "changed"))
                    }
                }
                (ra.parameters.keys + rb.parameters.keys).distinct().forEach { k ->
                    add(FieldDiff("Parameter $k", ra.parameters[k]?.content ?: "-", rb.parameters[k]?.content ?: "-"))
                }
                add(FieldDiff("Mode", ra.mode.label, rb.mode.label))
                add(FieldDiff("Modified by hand", if (ra.modified) "yes" else "no", if (rb.modified) "yes" else "no"))
                add(FieldDiff("Started", ra.startedAt.take(19).replace('T', ' '), rb.startedAt.take(19).replace('T', ' ')))
                add(FieldDiff("Duration", duration(ra), duration(rb)))
                if (ra.phoneLog != null || rb.phoneLog != null) add(FieldDiff("Phone log", logText(ra), logText(rb)))
                val sa = a.session
                val sb = b.session
                val ua = ra.underTestOr(sa)
                val ub = rb.underTestOr(sb)
                fun u(label: String, f: (UnderTest) -> String) = add(FieldDiff(label, f(ua).ifEmpty { "-" }, f(ub).ifEmpty { "-" }))
                u("Phone under test") { it.phoneText }
                u("App build") { it.appBuild }
                u("Environment") { it.environment }
                fun s(label: String, f: (SessionInfo) -> String) = add(FieldDiff(label, sa?.let(f).orEmpty().ifEmpty { "-" }, sb?.let(f).orEmpty().ifEmpty { "-" }))
                s("Tester") { it.tester }
                s("Reader") { it.device.model ?: it.device.name ?: "" }
                s("Tester app") { listOf(it.platform, it.appVersion).filter(String::isNotBlank).joinToString(" ") }
            }
            val sa = ra.snapshots.inTimeOrder()
            val sb = rb.snapshots.inTimeOrder()
            val snapshots = (0 until maxOf(sa.size, sb.size)).map { sa.getOrNull(it) to sb.getOrNull(it) }
            return RunComparison(a, b, result, details, rows(ra.events, rb.events), snapshots)
        }

        private fun scenarioText(r: Run) = "${r.scenario.number.toString().padStart(2, '0')} ${r.scenario.title}${if (r.scenario.draft) " (draft)" else ""}"

        private fun logText(r: Run): String = r.phoneLog?.let { log -> (log.summary + log.problems).joinToString("; ").ifEmpty { "${log.lines.size} lines" } } ?: "-"

        private fun duration(r: Run): String {
            val end = r.finishedAt ?: return "-"
            val ms = runCatching { (Instant.parse(end) - Instant.parse(r.startedAt)).inWholeMilliseconds }.getOrNull() ?: return "-"
            return "${ms / 1000}.${(ms % 1000) / 100} s"
        }

        /** The amount the Python tester adds to step labels, as in "GPO 10.00 EUR". */
        private val AMOUNT = Regex(""" \d+\.\d{2} [A-Z]{3}$""")

        /** Aligns the steps of the two traces (longest common sequence of step keys), then compares each pair. */
        internal fun rows(ea: List<TraceEntry>, eb: List<TraceEntry>): List<CompareRow> {
            // An imported report has no step ids or taps: then both sides are matched by step label.
            val byLabel = listOf(ea, eb).any { es -> es.any { it.event is TraceEvent.Apdu } && es.none { (it.event as? TraceEvent.Apdu)?.stepId != null } }
            val sa = steps(ea, byLabel)
            val sb = steps(eb, byLabel)
            val n = sa.size
            val m = sb.size
            val lcs = Array(n + 1) { IntArray(m + 1) }
            for (i in n - 1 downTo 0) for (j in m - 1 downTo 0) {
                lcs[i][j] = if (sa[i].first == sb[j].first) lcs[i + 1][j + 1] + 1 else maxOf(lcs[i + 1][j], lcs[i][j + 1])
            }
            val out = mutableListOf<CompareRow>()
            var i = 0
            var j = 0
            while (i < n || j < m) {
                when {
                    i < n && j < m && sa[i].first == sb[j].first -> { out += pair(ea, sa[i].second, eb, sb[j].second); i++; j++ }
                    j >= m || (i < n && lcs[i + 1][j] >= lcs[i][j + 1]) -> { out += CompareRow(label(sa[i].second), sa[i].second, null, DiffKind.ONLY_A, emptyList()); i++ }
                    else -> { out += CompareRow(label(sb[j].second), null, sb[j].second, DiffKind.ONLY_B, emptyList()); j++ }
                }
            }
            return out
        }

        /** The entries that are steps of the flow, each with a key that is the same for the same step in another run. */
        private fun steps(entries: List<TraceEntry>, byLabel: Boolean = false): List<Pair<String, TraceEntry>> {
            val seen = mutableMapOf<String, Int>()
            return entries.mapNotNull { e ->
                val base = (if (byLabel) {
                    when (val ev = e.event) {
                        is TraceEvent.NoPhone -> "nophone"
                        is TraceEvent.Apdu -> "apdu:${ev.label.replace(AMOUNT, "")}"
                        is TraceEvent.ApduFailed -> "apdu:${ev.label.replace(AMOUNT, "")}"
                        is TraceEvent.Wait -> "wait:${ev.label}"
                        is TraceEvent.Lift -> "lift"
                        else -> null
                    }
                } else when (val ev = e.event) {
                    is TraceEvent.TapStarted -> "tap:${ev.label}"
                    is TraceEvent.NoPhone -> "nophone:${e.tap}"
                    is TraceEvent.Apdu -> "apdu:${e.tap}:${ev.stepId ?: ev.label}:${ev.repeatIndex}"
                    is TraceEvent.ApduFailed -> "apdu:${e.tap}:${ev.stepId ?: ev.label}:null"
                    is TraceEvent.Wait -> "wait:${ev.label}"
                    is TraceEvent.Lift -> "lift:${e.tap}"
                    else -> null
                }) ?: return@mapNotNull null
                val k = seen[base] ?: 0
                seen[base] = k + 1
                "$base#$k" to e
            }
        }

        private fun label(e: TraceEntry): String = when (val ev = e.event) {
            is TraceEvent.TapStarted -> ev.label
            is TraceEvent.NoPhone -> "No phone"
            is TraceEvent.Apdu -> ev.label + (ev.repeatIndex?.let { " #${it + 1}" } ?: "")
            is TraceEvent.ApduFailed -> ev.label
            is TraceEvent.Wait -> ev.label
            is TraceEvent.Lift -> "Lift"
            else -> ""
        }

        private fun pair(ea: List<TraceEntry>, a: TraceEntry, eb: List<TraceEntry>, b: TraceEntry): CompareRow {
            val va = a.event
            val vb = b.event
            val values = mutableListOf<ValueDiff>()
            var different = false
            when {
                va is TraceEvent.Apdu && vb is TraceEvent.Apdu -> {
                    if (va.sw != vb.sw) {
                        val ins = va.command.take(4).drop(2).toIntOrNull(16)
                        values += ValueDiff("SW", "Status word", swHex(va.sw), swHex(vb.sw),
                            StatusWords.lookup(va.sw, ins).meaning, StatusWords.lookup(vb.sw, ins).meaning, false)
                    }
                    values += apduValues(ea, a, eb, b)
                    if (va.deviation != vb.deviation) {
                        values += ValueDiff("", "Deviation", null, null, va.deviation ?: "none", vb.deviation ?: "none", false)
                    }
                }
                va is TraceEvent.Lift && vb is TraceEvent.Lift -> if (va.result != vb.result) {
                    values += ValueDiff("", "Lift", null, null, va.result.name.lowercase(), vb.result.name.lowercase(), false)
                }
                va is TraceEvent.Wait && vb is TraceEvent.Wait -> if (va.skipped != vb.skipped) {
                    values += ValueDiff("", "Wait", null, null, if (va.skipped) "skipped" else "waited", if (vb.skipped) "skipped" else "waited", false)
                }
                va::class != vb::class || (va is TraceEvent.ApduFailed && vb is TraceEvent.ApduFailed && va.error != vb.error) -> {
                    different = true
                    values += ValueDiff("", "Result", null, null, outcome(va), outcome(vb), false)
                }
            }
            val kind = when {
                different || values.any { !it.changing } -> DiffKind.DIFFERENT
                values.isNotEmpty() -> DiffKind.CHANGING
                else -> DiffKind.SAME
            }
            return CompareRow(label(a), a, b, kind, values)
        }

        private fun outcome(e: TraceEvent) = when (e) {
            is TraceEvent.Apdu -> "answered ${swHex(e.sw)}"
            is TraceEvent.ApduFailed -> "failed: ${e.error}"
            else -> e::class.simpleName.orEmpty()
        }

        /** Values sent (DOL data) and received (response TLV) that differ, by tag in order of appearance. */
        private fun apduValues(ea: List<TraceEntry>, a: TraceEntry, eb: List<TraceEntry>, b: TraceEntry): List<ValueDiff> {
            val ia = Inspection.of(ea, a.seq) ?: return emptyList()
            val ib = Inspection.of(eb, b.seq) ?: return emptyList()
            val out = mutableListOf<ValueDiff>()
            val pa = (ia.event.command)
            val pb = (ib.event.command)
            if (pa != pb) {
                val sentA = ia.dol?.rows.orEmpty()
                val sentB = ib.dol?.rows.orEmpty()
                if (sentA.isEmpty() && sentB.isEmpty()) {
                    out += ValueDiff("", "Command", pa, pb, null, null, false)
                } else {
                    out += compareValues(
                        sentA.map { Item(it.tag, "${it.name} (sent)", it.value, it.decoded?.summary ?: it.text) },
                        sentB.map { Item(it.tag, "${it.name} (sent)", it.value, it.decoded?.summary ?: it.text) },
                    )
                    if (out.isEmpty()) out += ValueDiff("", "Command", pa, pb, null, null, false)
                }
            }
            fun leaves(i: Inspection) = Inspection.flatten(i.tree).filter { it.children.isEmpty() }.map { n ->
                Item(n.tag, n.name, i.response.copyOfRange(n.start, n.end).let { raw -> valueHex(raw, n.length) }, n.decoded?.summary ?: n.text)
            }
            val la = leaves(ia)
            val lb = leaves(ib)
            out += if (la.isEmpty() && lb.isEmpty()) {
                val da = ia.event.response.dropLast(4)
                val db = ib.event.response.dropLast(4)
                if (da != db) listOf(ValueDiff("", "Response data", da, db, null, null, false)) else emptyList()
            } else {
                compareValues(la, lb)
            }
            return out
        }

        private class Item(val tag: String, val name: String, val value: String, val text: String?)

        private fun compareValues(a: List<Item>, b: List<Item>): List<ValueDiff> {
            fun keyed(list: List<Item>): LinkedHashMap<String, Item> {
                val seen = mutableMapOf<String, Int>()
                val out = LinkedHashMap<String, Item>()
                list.forEach { val k = seen[it.tag] ?: 0; seen[it.tag] = k + 1; out["${it.tag}#$k"] = it }
                return out
            }
            val ka = keyed(a)
            val kb = keyed(b)
            return (ka.keys + kb.keys).distinct().mapNotNull { k ->
                val x = ka[k]
                val y = kb[k]
                if (x?.value == y?.value) return@mapNotNull null
                val tag = (x ?: y)!!.tag
                ValueDiff(tag, (x ?: y)!!.name, x?.value, y?.value, x?.text, y?.text, tag in CHANGING_TAGS)
            }
        }

        /** The value bytes of a TLV node ([raw] is the whole object): the last [length] bytes. */
        private fun valueHex(raw: ByteArray, length: Int): String =
            raw.copyOfRange(raw.size - length, raw.size).joinToString("") { (it.toInt() and 0xFF).toString(16).padStart(2, '0').uppercase() }

        private fun swHex(sw: Int) = sw.toString(16).padStart(4, '0').uppercase()
    }
}

private fun TraceEvent.stepMs(): Double? = when (this) {
    is TraceEvent.Apdu -> durationMs
    is TraceEvent.Wait -> actualMs
    is TraceEvent.Lift -> afterMs
    is TraceEvent.NoPhone -> waitedMs
    else -> null
}
