package com.epi.nfctester.trace

import kotlinx.datetime.TimeZone
import kotlinx.serialization.json.JsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TraceTest {
    private fun apdu(label: String, sw: Int = 0x9000) = TraceEvent.Apdu(label = label, command = "00A404000E325041592E5359532E444446303100", response = "", sw = sw, durationMs = 141.0)

    private fun session(): SessionFile {
        val recorder = TraceRecorder()
        recorder.tap = 1
        recorder.add(TraceEvent.TapStarted("Tap", 120))
        repeat(3) { recorder.add(apdu("SELECT AID CB again")) }
        recorder.add(TraceEvent.Lift(LiftResult.LEFT_WHILE_SENDING, 9600.0, 11))
        return SessionFile(
            session = SessionInfo(id = "s1", startedAt = "2026-12-10T14:51:00Z", tester = "Rob", phone = "Pixel 8", phoneOs = "Android", platform = "macOS"),
            runs = listOf(
                Run(
                    id = "r1", scenario = ScenarioRef("02-card-removal", 2, "Card removal"), scenarioSnapshot = JsonObject(emptyMap()),
                    startedAt = "2026-12-10T14:52:00Z", status = RunStatus.LINK_LOST, events = recorder.events.value,
                    outcomes = listOf(RunOutcome("result", "What did the app show?", "generic_error", "'Something went wrong'", "success", "Payment completed")),
                    verdict = Verdict.FAIL,
                ),
            ),
        )
    }

    @Test
    fun roundTrip() {
        val file = session()
        val text = SessionJson.encode(file)
        assertTrue("\"type\": \"lift\"" in text, text)
        assertTrue("\"commands_sent\": 11" in text)
        assertEquals(file, SessionJson.decode(text))
    }

    @Test
    fun markdownCollapsesResendsAndKeepsPythonLayout() {
        val md = MarkdownReport.build(session(), TimeZone.UTC)
        assertTrue("| 02 | Card removal | 'Something went wrong' | Payment completed | FAIL | FAIL |" in md, md)
        assertTrue("| SELECT AID CB again (sent 3 times) | 9000 | 141 ms |" in md, md)
        assertTrue("| Phone lifted | Yes, after 11 commands and 9.6 s |" in md, md)
        assertTrue("- Reader run: link lost" in md)
        assertTrue("- Phone: Pixel 8 (Android)" in md, md)
    }
}
