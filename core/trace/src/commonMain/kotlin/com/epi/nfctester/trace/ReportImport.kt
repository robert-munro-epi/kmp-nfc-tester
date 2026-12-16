package com.epi.nfctester.trace

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlinx.serialization.json.JsonObject
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.milliseconds

/**
 * Reads a Markdown report, written by the Python tester (NfcPaymentTesterApp) or by [MarkdownReport], back into a session
 * so its runs can be compared (07-trace-and-reports.md section 7). The report has the steps with status words, times and
 * the bytes, the answers and the verdict; it has no taps, step ids, gaps or expectations, so those stay empty.
 */
object ReportImport {
    /** What the importing app knows about a scenario of the report, matched by number and title. */
    class Known(
        val ref: ScenarioRef,
        /** The scenario's questions, unanswered ([RunOutcome.expected] set). */
        val questions: List<RunOutcome>,
        /** Outcome id for an outcome label, for example "Payment completed (happy path)" to "success". */
        val outcomeId: (String) -> String?,
    )

    class Failed(message: String) : Exception(message)

    fun parse(
        fileName: String,
        text: String,
        timeZone: TimeZone = TimeZone.currentSystemDefault(),
        known: (number: Int, title: String) -> Known? = { _, _ -> null },
    ): SessionFile {
        val lines = text.lines()
        if (lines.none { it.trim() == "# NFC terminal simulator report" }) throw Failed("$fileName is not an NFC terminal simulator report")
        val header = lines.takeWhile { !it.startsWith("## ") }.mapNotNull { bullet(it) }.toMap()
        val python = "Reader" in header
        val date = header["Date"]?.let { d ->
            runCatching {
                val (day, time) = d.trim().split(" ")
                LocalDateTime(LocalDate.parse(day), LocalTime.parse(time))
            }.getOrNull()
        } ?: throw Failed("$fileName has no Date line")
        val phone = header["Phone"].orNone()
        val os = Regex("""^(.*)\((iOS|Android)\)$""").find(phone)
        val build = header["App build"].orNone()
        val session = SessionInfo(
            id = "imported-${fileName.substringBeforeLast('.')}",
            startedAt = date.toInstant(timeZone).toString(),
            tester = header["Tester"].orNone(),
            phone = os?.groupValues?.get(1)?.trim() ?: phone,
            phoneOs = os?.groupValues?.get(2).orEmpty(),
            appBuild = if (python) build else build.substringBefore(", "),
            environment = if (python) "" else build.substringAfter(", ", ""),
            platform = if (python) "Python tester" else header["Terminal"].orNone().substringBefore(", ").substringBefore(" ("),
            appVersion = if (python) "NfcPaymentTesterApp" else header["Tester app"].orNone(),
            device = DeviceSnapshot(
                name = (header["Reader"] ?: header["Terminal"]?.substringAfter(", ", ""))?.substringBefore(" (")?.trim()?.ifEmpty { null },
                firmware = Regex("""firmware ([^,)]+)""").find(header["Reader"] ?: header["Terminal"].orEmpty())?.groupValues?.get(1)?.takeIf { it != "unknown" },
                fieldMethod = Regex("""RF field control: ([^)]+)""").find(header["Reader"] ?: header["Terminal"].orEmpty())?.groupValues?.get(1)?.takeIf { it != "unknown" },
            ),
            selfTest = Regex("""self.test ([^,)]+)""").find(header["Reader"] ?: header["Terminal"].orEmpty())?.groupValues?.get(1) ?: "not run",
            importedFrom = fileName,
        )

        val runs = mutableListOf<Run>()
        var scenario: Pair<Int, String>? = null
        var block = mutableListOf<String>()
        fun flush() {
            val sc = scenario ?: return
            if (block.any { it.startsWith("Result:") }) runs += run(runs.size + 1, sc, block, date, timeZone, known(sc.first, sc.second))
            block = mutableListOf()
        }
        val details = lines.indexOfFirst { it.trim() == "## Details" }
        if (details < 0) throw Failed("$fileName has no Details section")
        for (line in lines.drop(details + 1)) {
            when {
                line.startsWith("### ") -> {
                    flush()
                    val m = Regex("""^### (\d+) (.*)$""").find(line) ?: throw Failed("Cannot read the scenario heading: $line")
                    scenario = m.groupValues[1].toInt() to m.groupValues[2].trim()
                }
                line.startsWith("#### Attempt") -> flush()
                else -> block += line
            }
        }
        flush()
        if (runs.isEmpty()) throw Failed("$fileName has no runs")
        return SessionFile(session = session, runs = runs)
    }

    private fun run(n: Int, sc: Pair<Int, String>, lines: List<String>, date: LocalDateTime, tz: TimeZone, known: Known?): Run {
        val fields = mutableMapOf<String, String>()
        val problems = mutableListOf<String>()
        val warnings = mutableListOf<String>()
        val notes = mutableListOf<String>()
        val rows = mutableListOf<List<String>>()
        var list: MutableList<String>? = null
        var inNotes = false
        for (line in lines) {
            val t = line.trim()
            when {
                t.startsWith("Result:") -> fields["Result"] = t.removePrefix("Result:").trim()
                t == "Notes:" -> inNotes = true
                t == "Decoded:" || t == "Snapshots:" -> { inNotes = false; list = null }
                t.startsWith("|") -> cells(t)?.let { rows += it }
                line.startsWith("  - ") -> {
                    val item = t.removePrefix("- ")
                    list?.add(item.removePrefix("Condition not provoked: "))
                }
                t.startsWith("- ") && inNotes -> notes += t.removePrefix("- ")
                t.startsWith("- ") -> {
                    val (k, v) = bullet(t) ?: continue
                    list = null
                    when (k) {
                        "Reader note" -> notes += v
                        "Condition not provoked" -> problems += v
                        "Problems" -> list = problems
                        "Warnings" -> list = warnings
                        else -> fields[k] = v
                    }
                }
            }
        }

        var tMs = 0.0
        val events = mutableListOf<TraceEvent>()
        val times = mutableListOf<Double>()
        fun add(e: TraceEvent, ms: Double = 0.0) { events += e; times += tMs; tMs += ms }
        for (r in rows) {
            val label = r[0]
            val status = r.getOrElse(1) { "" }
            val ms = r.getOrNull(2)?.removeSuffix(" ms")?.trim()?.toDoubleOrNull() ?: 0.0
            val cmd = r.getOrNull(3).hex()
            val resp = r.getOrNull(4).hex()
            when {
                Regex("^[0-9A-Fa-f]{4}$").matches(status) -> {
                    val sent = Regex("""^(.*) \(sent (\d+) times\)$""").find(label)
                    repeat(sent?.groupValues?.get(2)?.toInt() ?: 1) {
                        add(TraceEvent.Apdu(label = sent?.groupValues?.get(1) ?: label, command = cmd.orEmpty(), response = resp.orEmpty(), sw = status.toInt(16), durationMs = ms), ms)
                    }
                }
                label.startsWith("Phone lifted") -> add(lift(status, label.contains("while the reader was sending")))
                label.startsWith("Wait") -> {
                    val planned = Regex("""(\d+(?:\.\d+)?) s""").find(label)?.groupValues?.get(1)?.toDoubleOrNull()?.times(1000)?.toLong() ?: 0
                    val skipped = status.startsWith("Skipped")
                    val actual = if (skipped) 0.0 else secs(status) ?: planned.toDouble()
                    add(TraceEvent.Wait(label, planned, actual, skipped = skipped), actual)
                }
                label == "Waiting for the phone" -> add(TraceEvent.NoPhone(0.0, skipped = status.startsWith("Skipped")))
                label.startsWith("RF field off, then on") -> {
                    add(TraceEvent.Field(on = false, reason = FieldReason.LIFT_FALLBACK, ok = true))
                    add(TraceEvent.Field(on = true, reason = FieldReason.LIFT_FALLBACK, ok = true))
                }
                label.startsWith("RF field ") -> add(
                    TraceEvent.Field(
                        on = label.startsWith("RF field on"),
                        reason = if (label.contains("lift fallback")) FieldReason.LIFT_FALLBACK else FieldReason.STEP,
                        ok = status == "ok",
                        error = status.removePrefix("failed: ").takeIf { status != "ok" },
                    ),
                )
                else -> add(
                    TraceEvent.ApduFailed(
                        label = label,
                        command = cmd,
                        error = if (Regex("^[a-z ]+$").matches(status)) status.replace(' ', '_') else status,
                    ),
                )
            }
        }
        notes.forEach { add(TraceEvent.Note(it)) }

        val finished = fields["Time"]?.let { runCatching { LocalTime.parse(it) }.getOrNull() }
            ?.let { time ->
                val at = LocalDateTime(date.date, time).toInstant(tz)
                if (time < date.time && date.time.hour - time.hour > 12) at + 1.days else at
            } ?: date.toInstant(tz)
        val started = finished - tMs.milliseconds
        val expected = fields["Expected"].orNone().takeIf { it.isNotEmpty() }?.split(", then ").orEmpty()
        val observed = fields["Observed"].orNone().takeIf { it.isNotEmpty() }?.split(", then ")
        val outcomes = expected.mapIndexed { i, label ->
            val q = known?.questions?.takeIf { it.size == expected.size }?.get(i)
            val answer = observed?.getOrNull(i)
            RunOutcome(
                id = q?.id ?: if (i == 0) "result" else "result${i + 1}",
                question = q?.question ?: "What did the app show?",
                expected = q?.expected ?: known?.outcomeId?.invoke(label) ?: label,
                expectedLabel = label,
                answer = answer?.let { known?.outcomeId?.invoke(it) ?: it },
                answerLabel = answer,
            )
        }
        return Run(
            id = "imported-$n",
            scenario = known?.ref ?: ScenarioRef("imported-${sc.first}", sc.first, sc.second),
            scenarioSnapshot = JsonObject(emptyMap()),
            mode = RunMode.entries.firstOrNull { it.name.equals(fields["Mode"], ignoreCase = true) } ?: RunMode.AUTO,
            parameters = emptyMap(),
            startedAt = started.toString(),
            finishedAt = finished.toString(),
            status = RunStatus.entries.firstOrNull { it.text.equals(fields["Reader run"], ignoreCase = true) } ?: RunStatus.COMPLETED,
            events = events.mapIndexed { i, e ->
                TraceEntry(i, times[i], (started + times[i].milliseconds).toString(), tap = 1, event = e)
            },
            problems = problems,
            warnings = warnings,
            outcomes = outcomes,
            testerNote = fields["Tester notes"].orEmpty(),
            verdict = Verdict.entries.firstOrNull { it.text == fields["Result"] } ?: Verdict.NOT_RUN,
            modified = fields["Modified by hand"] == "yes",
            underTest = fields["Under test"]?.let { underTest(it) },
        )
    }

    private fun lift(status: String, whileSending: Boolean): TraceEvent.Lift {
        val cmds = Regex("""after (\d+) commands""").find(status)?.groupValues?.get(1)?.toInt()
        val after = secs(status) ?: 0.0
        return when {
            whileSending || cmds != null -> TraceEvent.Lift(LiftResult.LEFT_WHILE_SENDING, after, cmds)
            status.startsWith("Yes") || status.startsWith("The phone left") -> TraceEvent.Lift(LiftResult.GONE, after)
            status.startsWith("No, the phone stayed") -> TraceEvent.Lift(LiftResult.STAYED, after)
            status.startsWith("Wait skipped") -> TraceEvent.Lift(LiftResult.SKIPPED, after)
            status.startsWith("No, not lifted") -> TraceEvent.Lift(LiftResult.NOT_LIFTED, after)
            else -> TraceEvent.Lift(LiftResult.UNKNOWN, after)
        }
    }

    /** "Pixel 9 (Android), build 2.4.1, QA" as written by [UnderTest.text]. */
    private fun underTest(text: String): UnderTest? {
        if (text == "not set") return UnderTest()
        val parts = text.split(", ")
        val phone = parts.firstOrNull { !it.startsWith("build ") }.takeIf { parts.firstOrNull()?.startsWith("build ") == false }.orEmpty()
        val os = Regex("""^(.*) \((iOS|Android)\)$""").find(phone)
        val build = parts.firstOrNull { it.startsWith("build ") }?.removePrefix("build ").orEmpty()
        val env = parts.drop(1).lastOrNull { !it.startsWith("build ") }.orEmpty()
        return UnderTest(os?.groupValues?.get(1) ?: phone, os?.groupValues?.get(2).orEmpty(), build, env)
    }

    private fun secs(text: String) = Regex("""(\d+(?:\.\d+)?) s\b""").find(text)?.groupValues?.get(1)?.toDoubleOrNull()?.times(1000)

    private fun bullet(line: String): Pair<String, String>? {
        val m = Regex("""^- ([^:]+): ?(.*)$""").find(line.trim()) ?: return null
        return m.groupValues[1].trim() to m.groupValues[2].trim()
    }

    /** Cells of a table row, without the header and separator rows. */
    private fun cells(row: String): List<String>? {
        val cells = row.trim().removePrefix("|").removeSuffix("|").split(Regex("""(?<!\\)\|""")).map { it.trim().replace("\\|", "|") }
        if (cells.firstOrNull() == "Step" || cells.all { it == "---" }) return null
        return cells
    }

    private fun String?.hex(): String? = this?.trim()?.removeSurrounding("`")?.takeIf { it != "-" && it.isNotBlank() }?.replace(" ", "")?.uppercase()

    private fun String?.orNone(): String = this?.trim()?.takeIf { it != "-" }.orEmpty()
}
