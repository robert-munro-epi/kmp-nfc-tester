package com.epi.nfctester.trace

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlin.time.Clock
import kotlin.time.TimeSource

/** Append only event log of one run, exposed as a [StateFlow] for the live timeline. */
class TraceRecorder(
    private val timeSource: TimeSource = TimeSource.Monotonic,
    private val clock: Clock = Clock.System,
) {
    private val start = timeSource.markNow()
    private val _events = MutableStateFlow<List<TraceEntry>>(emptyList())
    val events: StateFlow<List<TraceEntry>> = _events.asStateFlow()

    /** Current tap (1 based), stamped on every event until changed. */
    var tap: Int? = null

    val elapsedMs: Double get() = start.elapsedNow().inWholeMicroseconds / 100 / 10.0

    fun now(): String = clock.now().toString()

    fun add(event: TraceEvent): TraceEntry {
        lateinit var entry: TraceEntry
        _events.update { list ->
            entry = TraceEntry(list.size + 1, elapsedMs, now(), tap, event)
            list + entry
        }
        return entry
    }
}
