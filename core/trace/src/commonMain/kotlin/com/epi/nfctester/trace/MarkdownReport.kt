package com.epi.nfctester.trace

import com.epi.nfctester.emv.decode.ResponseSummary
import com.epi.nfctester.emv.hexToBytes
import com.epi.nfctester.emv.toHex
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

/** Markdown report in the layout of the Python tool, with the additions of 07-trace-and-reports.md section 5. */
object MarkdownReport {
    fun build(file: SessionFile, timeZone: TimeZone = TimeZone.currentSystemDefault()): String {
        val s = file.session
        val out = mutableListOf("# NFC terminal simulator report", "")
        val device = s.device
        out += listOf(
            "- Date: ${local(s.startedAt, timeZone)?.let { "${it.date} ${hm(it)}" } ?: s.startedAt}",
            "- Tester: ${s.tester.ifBlank { "-" }}",
            "- Phone: ${listOf(s.phone, s.phoneOs.takeIf { it.isNotBlank() }?.let { "($it)" }.orEmpty()).filter { it.isNotBlank() }.joinToString(" ").ifEmpty { "-" }}",
            "- App build: ${listOf(s.appBuild, s.environment).filter { it.isNotBlank() }.joinToString(", ").ifEmpty { "-" }}",
            "- Terminal: ${listOfNotNull(s.platform.ifBlank { null }, device.name ?: device.model).joinToString(", ").ifEmpty { "-" }} " +
                "(firmware ${device.firmware ?: "unknown"}, self test ${s.selfTest}, RF field control: ${device.fieldMethod ?: "unknown"})",
            "- Tester app: ${s.appVersion.ifBlank { "-" }}",
            "",
            "## Summary",
            "",
            "| # | Scenario | Expected | Observed | Result | Attempts |",
            "| --- | --- | --- | --- | --- | --- |",
        )
        val groups = file.runs.groupBy { it.scenario.id }.values
        for (runs in groups) {
            val latest = runs.last()
            out += "| ${num(latest.scenario.number)} | ${cell(latest.scenario.title)} | ${cell(expected(latest))} | ${cell(observed(latest))} " +
                "| ${latest.verdict.text} | ${runs.joinToString(", ") { it.verdict.text }} |"
        }
        out += listOf("", "## Details", "")
        for (runs in groups) {
            val sc = runs.last().scenario
            out += listOf("### ${num(sc.number)} ${sc.title}", "")
            if (runs.size == 1) {
                out += details(runs.single(), timeZone)
            } else {
                runs.forEachIndexed { i, run ->
                    out += listOf("#### Attempt ${i + 1} of ${runs.size}", "")
                    out += details(run, timeZone)
                }
            }
        }
        return out.joinToString("\n")
    }

    private fun details(run: Run, tz: TimeZone): List<String> {
        val out = mutableListOf("Result: ${run.verdict.text}", "")
        run.phoneLog?.alerts?.forEach { out += "> **Wallet problem:** $it"; out += "" }
        (run.finishedAt ?: run.startedAt).let { at -> local(at, tz)?.let { out += "- Time: ${hm(it)}:${two(it.second)}" } }
        run.underTest?.let { out += "- Under test: ${it.text}" }
        out += "- Mode: ${run.mode.name.lowercase()}"
        out += "- Parameters: ${if (run.parameters.isEmpty()) "none" else run.parameters.entries.joinToString(", ") { "${it.key} = ${it.value.content}" }}"
        out += "- Expected: ${expected(run)}"
        out += "- Observed: ${observed(run)}"
        if (run.testerNote.isNotBlank()) out += "- Tester notes: ${run.testerNote}"
        if (run.modified) out += "- Modified by hand: yes"
        out += "- Reader run: ${run.status.text}"
        val warnings = run.warnings + run.events.mapNotNull { (it.event as? TraceEvent.Warning)?.text }
        out += "- Problems: ${if (run.problems.isEmpty()) "none" else ""}"
        run.problems.forEach { out += "  - Condition not provoked: $it" }
        out += "- Warnings: ${if (warnings.isEmpty()) "none" else ""}"
        warnings.distinct().forEach { out += "  - $it" }

        out += listOf("", "| Step | Status word | Time | Command | Response |", "| --- | --- | --- | --- | --- |")
        steps(run).forEach { out += it }

        val decoded = run.events.mapNotNull { entry ->
            val e = entry.event as? TraceEvent.Apdu ?: return@mapNotNull null
            ResponseSummary.of(e.command.hexToBytes(), e.response.hexToBytes(), e.sw)?.let { "- ${e.label}: $it" }
        }.distinct()
        if (decoded.isNotEmpty()) out += listOf("", "Decoded:") + decoded
        val notes = run.events.mapNotNull { (it.event as? TraceEvent.Note)?.text }
        if (notes.isNotEmpty()) out += listOf("", "Notes:") + notes.map { "- $it" }
        if (run.snapshots.isNotEmpty()) {
            out += listOf("", "Snapshots:")
            run.snapshots.inTimeOrder().forEach { s ->
                val time = local(s.at, tz)?.let { "${hm(it)}:${two(it.second)}" } ?: s.at
                val head = listOfNotNull(
                    "${s.number}",
                    s.kindText,
                    time,
                    s.offsetText?.let { "$it from the run start" },
                    s.lastStep?.let { "after $it" },
                ).joinToString(", ")
                out += "- $head${s.note.takeIf { it.isNotBlank() }?.let { ": ${it.replace("\n", " ")}" } ?: ""}"
                s.state?.let { out += "  - State: $it" }
                s.testerImage?.let { out += "  - Tester app: ![tester app ${s.number}]($it)" }
                s.phoneImage?.let { out += "  - Phone${s.phoneDevice?.let { d -> " ($d)" } ?: ""}: ![phone ${s.number}]($it)" }
                s.cameraImage?.let { out += "  - Camera${s.cameraDevice?.let { d -> " ($d)" } ?: ""}: ![camera ${s.number}]($it)" }
                s.problems.forEach { out += "  - $it" }
            }
        }
        run.phoneLog?.let { log -> out += phoneLog(log) }
        out += ""
        return out
    }

    private fun phoneLog(log: PhoneLog): List<String> {
        val out = mutableListOf("", "Phone log (${log.device}, ${log.source}):")
        log.summary.forEach { out += "- $it" }
        log.problems.forEach { out += "- $it" }
        if (log.lines.isNotEmpty()) {
            out += listOf("", "```")
            log.lines.forEach { l -> out += "${secs(l.t).padStart(8)}  ${l.level.ifEmpty { "-" }} ${l.tag}: ${l.text}" }
            if (log.dropped > 0) out += "... ${log.dropped} more lines not kept"
            out += "```"
        } else if (log.problems.isEmpty()) {
            out += "- No wallet or NFC lines in the log during the run"
        }
        return out
    }

    /** Table rows. Consecutive identical resends (send until lift) collapse into one row, as in Python. */
    private fun steps(run: Run): List<String> {
        val rows = mutableListOf<String>()
        var i = 0
        val events = run.events.map { it.event }
        while (i < events.size) {
            when (val e = events[i]) {
                is TraceEvent.Apdu -> {
                    var count = 1
                    while (e.repeatIndex == null && i + count < events.size &&
                        (events[i + count] as? TraceEvent.Apdu)?.let { it.label == e.label && it.command == e.command && it.sw == e.sw } == true
                    ) count++
                    val last = events[i + count - 1] as TraceEvent.Apdu
                    val label = if (count > 1) "${e.label} (sent $count times)" else e.label
                    rows += "| ${cell(label)} | ${hex4(e.sw)} | ${last.durationMs.toLong()} ms | `${spaced(last.command)}` | ${last.response.ifEmpty { null }?.let { "`${spaced(it)}`" } ?: "-"} |"
                    i += count
                    continue
                }
                is TraceEvent.ApduFailed -> rows += "| ${cell(e.label)} | ${e.error.replace('_', ' ')} | - | ${e.command?.let { "`${spaced(it)}`" } ?: "-"} | - |"
                is TraceEvent.Wait -> rows += "| ${cell(e.label)} | ${if (e.skipped) "Skipped by the tester" else "Waited ${secs(e.actualMs)}"} | - | - | - |"
                is TraceEvent.Field -> rows += "| RF field ${if (e.on) "on" else "off"}${if (e.reason == FieldReason.LIFT_FALLBACK) " (lift fallback)" else ""} | ${if (e.ok) "ok" else "failed: ${e.error ?: ""}"} | - | - | - |"
                is TraceEvent.Lift -> rows += "| Phone lifted | ${liftText(e)} | - | - | - |"
                is TraceEvent.NoPhone -> rows += "| Waiting for the phone | ${if (e.skipped) "Skipped by the tester" else "No phone detected"} | - | - | - |"
                else -> Unit
            }
            i++
        }
        return rows
    }

    private fun liftText(e: TraceEvent.Lift) = when (e.result) {
        LiftResult.GONE -> "Yes, after ${secs(e.afterMs)}"
        LiftResult.LEFT_WHILE_SENDING -> "Yes, after ${e.commandsSent ?: 0} commands and ${secs(e.afterMs)}"
        LiftResult.STAYED -> "No, the phone stayed"
        LiftResult.SKIPPED -> "Wait skipped"
        LiftResult.UNKNOWN -> "Unknown, the reader cannot tell"
        LiftResult.NOT_LIFTED -> "No, not lifted in time"
    }

    fun expected(run: Run): String = when (run.outcomes.size) {
        0 -> "-"
        1 -> run.outcomes.single().expectedLabel
        else -> run.outcomes.joinToString(", then ") { it.expectedLabel }
    }

    fun observed(run: Run): String =
        if (run.outcomes.all { it.answer == null }) "-" else run.outcomes.joinToString(", then ") { it.answerLabel ?: it.answer ?: "-" }

    private fun local(iso: String, tz: TimeZone): LocalDateTime? = runCatching { Instant.parse(iso).toLocalDateTime(tz) }.getOrNull()
    private fun hm(t: LocalDateTime) = "${two(t.hour)}:${two(t.minute)}"
    private fun two(n: Int) = n.toString().padStart(2, '0')
    private fun num(n: Int) = two(n)
    private fun hex4(sw: Int) = sw.toString(16).uppercase().padStart(4, '0')
    private fun secs(ms: Double) = "${(ms / 100).toLong() / 10.0} s"
    private fun spaced(hex: String) = hex.hexToBytes().toHex(" ")
    private fun cell(text: String) = text.replace("|", "\\|").replace("\n", " ")
}
