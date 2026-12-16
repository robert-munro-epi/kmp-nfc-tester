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

    @Test
    fun markdownLinksSnapshotImages() {
        val file = session().let { f ->
            f.copy(runs = f.runs.map {
                it.copy(snapshots = listOf(Snapshot(
                    1, "2026-12-10T14:52:30Z", "manual", 4, note = "Spinner stuck", state = "Lift the phone now", lastStep = "SELECT AID CB again",
                    testerImage = "s1.snapshots/r1-snapshot-1-tester.png", phoneDevice = "Pixel 8",
                    problems = listOf("The phone screenshot is black"),
                )))
            })
        }
        assertEquals(file, SessionJson.decode(SessionJson.encode(file)))
        val md = MarkdownReport.build(file, TimeZone.UTC)
        assertTrue("- 1, taken by the tester, 14:52:30, after SELECT AID CB again: Spinner stuck" in md, md)
        assertTrue("  - Tester app: ![tester app 1](s1.snapshots/r1-snapshot-1-tester.png)" in md, md)
        assertTrue("  - The phone screenshot is black" in md, md)
    }

    @Test
    fun aPythonTesterReportIsReadBackIntoRuns() {
        val text = """
            # NFC terminal simulator report

            - Date: 2026-12-10 14:51
            - Tester: rob
            - Phone: Pixel 8 (Android)
            - App build: 1
            - Reader: ACS ACR122U PICC Interface (firmware ACR122U2, self-test passed, RF field control: PN532 command)

            ## Details

            ### 02 Card removal

            #### Attempt 1 of 2

            Result: FAIL

            - Time: 14:53:25
            - Expected: 'Something went wrong', NFC sheet dismissed with red exclamation mark
            - Observed: Payment completed (happy path)
            - Tester notes: app froze
            - Reader run: link lost
            - Reader note: Payment app chosen from the card's list: A0000000426010

            | Step | Status word | Time | Command | Response |
            | --- | --- | --- | --- | --- |
            | SELECT PPSE | 9000 | 141 ms | `00 A4 04 00 0E 32 50 41 59 2E 53 59 53 2E 44 44 46 30 31 00` | `6F 00` |
            | SELECT AID CB again (sent 3 times) | 9000 | 376 ms | `00 A4 04 00 07 A0 00 00 00 42 60 10 00` | `6F 00` |
            | Phone lifted while the reader was sending | Yes, after 4 commands and 9.6 s | - | - | - |

            #### Attempt 2 of 2

            Result: INCONCLUSIVE

            - Time: 14:55:00
            - Expected: 'Something went wrong', NFC sheet dismissed with red exclamation mark
            - Observed: -
            - Reader run: link lost
            - Condition not provoked: 'SELECT AID CB' got no answer, expected 9000

            | Step | Status word | Time | Command | Response |
            | --- | --- | --- | --- | --- |
            | SELECT AID CB | Link lost (the phone ended its NFC session) | - | - | - |
            | Wait 75 s | Skipped by the tester | - | - | - |
        """.trimIndent()
        val file = ReportImport.parse("report-20261210-145140.md", text, TimeZone.of("Europe/Paris"))
        assertEquals("Pixel 8" to "Android", file.session.phone to file.session.phoneOs)
        assertEquals("2026-12-10T13:51:00Z", file.session.startedAt)
        assertEquals("ACR122U2", file.session.device.firmware)
        val (a, b) = file.runs
        assertEquals(RunStatus.LINK_LOST, a.status)
        assertEquals("2026-12-10T13:53:25Z", a.finishedAt)
        assertEquals("app froze", a.testerNote)
        val apdus = a.events.mapNotNull { it.event as? TraceEvent.Apdu }
        assertEquals(listOf("SELECT PPSE", "SELECT AID CB again", "SELECT AID CB again", "SELECT AID CB again"), apdus.map { it.label })
        assertEquals("6F00", apdus.first().response)
        assertEquals(TraceEvent.Lift(LiftResult.LEFT_WHILE_SENDING, 9600.0, 4), a.events.map { it.event }.filterIsInstance<TraceEvent.Lift>().single())
        assertTrue(a.events.any { it.event == TraceEvent.Note("Payment app chosen from the card's list: A0000000426010") })
        assertEquals(Verdict.INCONCLUSIVE, b.verdict)
        assertEquals(listOf("'SELECT AID CB' got no answer, expected 9000"), b.problems)
        assertEquals(null, b.outcomes.single().answer)
        assertTrue(b.events.first().event is TraceEvent.ApduFailed)
        assertTrue((b.events[1].event as TraceEvent.Wait).skipped)

        // Our own Markdown of the imported session reads back to the same steps.
        val again = ReportImport.parse("again.md", MarkdownReport.build(file, TimeZone.of("Europe/Paris")), TimeZone.of("Europe/Paris"))
        assertEquals(file.runs.map { r -> r.events.map { it.event } }, again.runs.map { r -> r.events.map { it.event } })
    }
}
