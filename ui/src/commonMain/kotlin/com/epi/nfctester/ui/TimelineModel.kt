package com.epi.nfctester.ui

import com.epi.nfctester.trace.TraceEntry
import com.epi.nfctester.trace.TraceEvent

/** Row types for the timeline filter (06-ui-ux.md section 2.4). */
enum class RowKind(val label: String) { APDU("APDUs"), TIMING("Timing"), MESSAGES("Messages") }

/** A timeline row: one event, or consecutive repeats of the same command collapsed into one. */
sealed interface TimelineItem {
    val first: TraceEntry
    val key: Int get() = first.seq

    /** [gapMs] is the silence before this APDU in the same tap, when known. */
    data class Single(val entry: TraceEntry, val gapMs: Double? = null) : TimelineItem {
        override val first get() = entry
    }

    data class Repeats(val entries: List<TraceEntry>) : TimelineItem {
        override val first get() = entries.first()
        val label: String get() = (first.event as TraceEvent.Apdu).label
    }
}

object TimelineModel {
    const val GAP_WARN_MS = 2500.0
    private const val GAP_SHOW_MS = 300.0

    fun kind(e: TraceEvent): RowKind = when (e) {
        is TraceEvent.Apdu, is TraceEvent.ApduFailed -> RowKind.APDU
        is TraceEvent.Wait, is TraceEvent.Field, is TraceEvent.Lift, is TraceEvent.PhoneDetected, is TraceEvent.NoPhone,
        is TraceEvent.TapStarted, is TraceEvent.Breakpoint -> RowKind.TIMING
        is TraceEvent.Message, is TraceEvent.Note, is TraceEvent.Warning, is TraceEvent.OutcomeAsked -> RowKind.MESSAGES
    }

    fun isProblem(e: TraceEvent): Boolean = when (e) {
        is TraceEvent.Apdu -> e.deviation != null || e.sw != 0x9000
        is TraceEvent.ApduFailed, is TraceEvent.Warning, is TraceEvent.NoPhone -> true
        is TraceEvent.Field -> !e.ok
        else -> false
    }

    fun matches(entry: TraceEntry, query: String): Boolean {
        if (query.isBlank()) return true
        val q = query.trim().lowercase()
        val hex = q.replace(" ", "")
        return text(entry.event).lowercase().contains(q) || when (val e = entry.event) {
            is TraceEvent.Apdu -> e.command.lowercase().contains(hex) || e.response.lowercase().contains(hex) || swHex(e.sw).lowercase() == hex
            is TraceEvent.ApduFailed -> e.command?.lowercase()?.contains(hex) == true
            else -> false
        }
    }

    fun items(events: List<TraceEntry>, kinds: Set<RowKind>, problemsOnly: Boolean, query: String): List<TimelineItem> {
        val gaps = gaps(events)
        val visible = events.filter { e ->
            (kind(e.event) in kinds || e.event is TraceEvent.TapStarted) &&
                (!problemsOnly || isProblem(e.event) || e.event is TraceEvent.TapStarted) &&
                (query.isBlank() || matches(e, query))
        }
        val out = mutableListOf<TimelineItem>()
        var i = 0
        while (i < visible.size) {
            val e = visible[i]
            val apdu = e.event as? TraceEvent.Apdu
            var j = i + 1
            if (apdu != null) {
                while (j < visible.size && sameCommand(apdu, visible[j].event)) j++
            }
            out += if (j - i > 1) TimelineItem.Repeats(visible.subList(i, j).toList()) else TimelineItem.Single(e, gaps[e.seq])
            i = j
        }
        return out
    }

    private fun sameCommand(a: TraceEvent.Apdu, b: TraceEvent): Boolean =
        b is TraceEvent.Apdu && a.repeatIndex != null && b.repeatIndex != null && b.label == a.label && b.stepId == a.stepId

    /** Silence before each APDU since the previous APDU of the same tap. */
    fun gaps(events: List<TraceEntry>): Map<Int, Double> {
        val out = mutableMapOf<Int, Double>()
        var previous: TraceEntry? = null
        for (e in events) {
            when (val ev = e.event) {
                is TraceEvent.TapStarted -> previous = null
                is TraceEvent.Apdu -> {
                    val gap = ev.gapBeforeMs ?: previous?.let { e.t - it.t - ev.durationMs }
                    if (gap != null && gap >= GAP_SHOW_MS) out[e.seq] = gap
                    previous = e
                }
                else -> Unit
            }
        }
        return out
    }

    /** One line per event, used for search and copy. */
    fun text(e: TraceEvent): String = when (e) {
        is TraceEvent.Apdu -> "${e.label}  SW ${swHex(e.sw)}${e.deviation?.let { "  $it" } ?: ""}"
        is TraceEvent.ApduFailed -> "${e.label}  ${e.error}"
        is TraceEvent.PhoneDetected -> "Phone detected${e.atr?.let { ", ATR $it" } ?: ""}"
        is TraceEvent.NoPhone -> "No phone"
        is TraceEvent.Wait -> "Wait ${e.label}: ${e.plannedMs} ms planned, ${e.actualMs.toLong()} ms actual"
        is TraceEvent.Field -> "Field ${if (e.on) "on" else "off"}${e.method?.let { " ($it)" } ?: ""}"
        is TraceEvent.Lift -> "Lift: ${e.result.name.lowercase()}"
        is TraceEvent.Message -> "Message: ${e.text}"
        is TraceEvent.Note -> e.text
        is TraceEvent.Warning -> e.text
        is TraceEvent.OutcomeAsked -> "Asked: ${e.question}"
        is TraceEvent.TapStarted -> e.label
        is TraceEvent.Breakpoint -> "Paused at ${e.label}: ${e.action.name.lowercase()}, ${e.pausedMs.toLong()} ms"
    }

    /** Markdown table of the given entries (copy as text). */
    fun markdown(entries: List<TraceEntry>): String = buildString {
        appendLine("| t (s) | Event | Command | Response |")
        appendLine("| --- | --- | --- | --- |")
        for (e in entries) {
            val ev = e.event
            val (c, r) = if (ev is TraceEvent.Apdu) ev.command to ev.response + swHex(ev.sw) else "" to ""
            appendLine("| ${e.t.toLong() / 1000.0} | ${text(ev).replace("|", "/")} | $c | $r |")
        }
    }
}
