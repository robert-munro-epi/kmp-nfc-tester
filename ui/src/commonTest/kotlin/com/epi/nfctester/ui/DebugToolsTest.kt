package com.epi.nfctester.ui

import com.epi.nfctester.scenario.BundledScenarios
import com.epi.nfctester.scenario.LoadResult
import com.epi.nfctester.trace.TraceEntry
import com.epi.nfctester.trace.TraceEvent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class DebugToolsTest {
    private fun apdu(seq: Int, t: Double, label: String, repeat: Int? = null, durationMs: Double = 10.0) =
        TraceEntry(seq, t, "", 1, TraceEvent.Apdu(label = label, command = "00B2010C00", response = "", sw = 0x9000, durationMs = durationMs, repeatIndex = repeat))

    @Test
    fun repeatsCollapseAndGapsUseMilliseconds() {
        val events = listOf(
            apdu(1, 0.0, "SELECT PPSE"),
            apdu(2, 3010.0, "READ RECORD", repeat = 1),
            apdu(3, 3100.0, "READ RECORD", repeat = 2),
            apdu(4, 3200.0, "READ RECORD", repeat = 3),
        )
        val items = TimelineModel.items(events, RowKind.entries.toSet(), problemsOnly = false, query = "")
        assertEquals(2, items.size)
        assertEquals(3, assertIs<TimelineItem.Repeats>(items[1]).entries.size)
        assertEquals(3000.0, TimelineModel.gaps(events)[2])
    }

    @Test
    fun apduInputChecksHexAndLc() {
        assertIs<ApduInput.Check.Ok>(ApduInput.check("00 A4 04 00 02 3F 00"))
        assertIs<ApduInput.Check.Bad>(ApduInput.check("00A40400053F00"))
        assertIs<ApduInput.Check.Bad>(ApduInput.check("00A4G0"))
        assertIs<ApduInput.Check.Bad>(ApduInput.check("00A"))
    }

    @Test
    fun maskingKeepsFirstSixAndLastFourDigits() {
        val record = "7018" + "570C" + "5607149756981792D2912221" + "5A08" + "5607149756981792"
        assertEquals("7018" + "570C" + "5607140000001792D2912221" + "5A08" + "5607140000001792", Masking.maskResponse(record))
    }

    @Test
    fun inspectionOfADemoRunShowsTheGenerateAcDol() = runTest {
        val controller = TesterController(PlatformInfo.DESKTOP, backgroundScope)
        testScheduler.advanceUntilIdle()
        val scenario = BundledScenarios.load().filterIsInstance<LoadResult.Loaded>().first { it.scenario.id == "happy-path" }.scenario
        controller.start(scenario, emptyMap())
        val run = assertNotNull(controller.active)
        run.job!!.join()
        val events = assertNotNull(run.result).events

        val genAc = events.last { (it.event as? TraceEvent.Apdu)?.command?.startsWith("80AE") == true }
        val inspection = assertNotNull(Inspection.of(events, genAc.seq))
        val dol = assertNotNull(inspection.dol)
        assertTrue(dol.rows.any { it.tag == "9F02" }, dol.rows.map { it.tag }.toString())
        assertTrue(dol.rows.all { it.source != null }, "every DOL value has a source")
        assertTrue(inspection.decoded.any { it.first == "9F27" || it.first.startsWith("95") }, inspection.decoded.map { it.first }.toString())
    }
}
