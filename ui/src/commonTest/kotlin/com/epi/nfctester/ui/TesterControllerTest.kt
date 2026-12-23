package com.epi.nfctester.ui

import kotlin.test.assertContentEquals
import kotlin.time.Instant
import kotlin.time.Clock
import com.epi.nfctester.camera.TappedPhoto
import com.epi.nfctester.scenario.BundledScenarios
import com.epi.nfctester.scenario.LoadResult
import com.epi.nfctester.scenario.ScenarioOutcome
import com.epi.nfctester.trace.RunStatus
import com.epi.nfctester.trace.TraceEvent
import com.epi.nfctester.trace.MarkdownReport
import com.epi.nfctester.trace.SessionJson
import com.epi.nfctester.trace.UnderTest
import com.epi.nfctester.trace.Verdict
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class TesterControllerTest {
    private class MemoryStore : ReportStore {
        val files = mutableMapOf<String, String>()
        override val location = "memory"
        override fun save(baseName: String, sessionJson: String, markdown: String): String {
            files["$baseName.nfcsession.json"] = sessionJson
            files["$baseName.md"] = markdown
            return "$baseName.md"
        }

        var picked: Pair<String, String>? = null
        override val canImport = true
        override suspend fun pickImport() = picked
        override fun list() = files.keys.filter { it.endsWith(".nfcsession.json") }.map { it.removeSuffix(".nfcsession.json") }.sortedDescending()
        override fun read(baseName: String) = files.getValue("$baseName.nfcsession.json")
    }

    private fun scenario(id: String) =
        BundledScenarios.load().filterIsInstance<LoadResult.Loaded>().first { it.scenario.id == id }.scenario

    @Test
    fun demoRunIsAnsweredAndSavedToTheReport() = runTest {
        val store = MemoryStore()
        val controller = TesterController(PlatformInfo.DESKTOP.copy(reports = store), backgroundScope)
        controller.details = SessionDetails(tester = "Rob M")
        testScheduler.advanceUntilIdle()

        controller.start(scenario("happy-path"), emptyMap())
        val run = assertNotNull(controller.active)
        run.job!!.join()

        val result = assertNotNull(run.result)
        assertEquals(RunStatus.COMPLETED, result.status)
        assertTrue(result.problems.isEmpty(), result.problems.toString())

        controller.answer(run, 0, "success")
        controller.save(run)

        assertEquals(Verdict.PASS, run.saved?.verdict)
        val json = store.files.entries.single { it.key.endsWith(".nfcsession.json") }
        assertTrue(json.key.endsWith("-rob-m.nfcsession.json"), json.key)
        assertEquals("Rob M", SessionJson.decode(json.value).session.tester)
        assertTrue(store.files.values.any { "| PASS |" in it || "PASS" in it })
    }

    @Test
    fun aSequenceRunsAsOneRunAndAsksBetweenItsScenarios() = runTest {
        val controller = TesterController(PlatformInfo.DESKTOP.copy(reports = MemoryStore()), backgroundScope)
        testScheduler.advanceUntilIdle()
        val entry = assertNotNull(controller.buildSequence(listOf("happy-path", "happy-path"), 200, auto = false))
        assertEquals(SEQUENCE_ENTRY, controller.entries.first().fileName)
        assertTrue(entry.issues.none { it.severity == com.epi.nfctester.scenario.Severity.ERROR }, entry.issues.toString())

        controller.start(entry.scenario, emptyMap())
        val run = assertNotNull(controller.active)
        while (run.asking == null) kotlinx.coroutines.delay(50)
        assertEquals("s1-tap1", run.asking?.tap)
        run.continueAfterQuestions() // Answer later
        run.job!!.join()

        assertEquals(RunStatus.COMPLETED, run.result?.status)
        assertEquals(2, run.result!!.events.count { it.event is TraceEvent.TapStarted })
        assertEquals(listOf("s1-result", "s2-result"), run.relevant.map { run.answers[it].id })
        controller.answer(run, 0, "success")
        controller.answer(run, 1, "success")
        controller.save(run)
        assertEquals(Verdict.PASS, run.saved?.verdict)
    }

    @Test
    fun runAgainRunsTheSequenceAsUpdated() = runTest {
        val controller = TesterController(PlatformInfo.DESKTOP.copy(reports = MemoryStore()), backgroundScope)
        testScheduler.advanceUntilIdle()
        val first = assertNotNull(controller.buildSequence(listOf("happy-path", "happy-path"), 200, auto = true))
        controller.start(first.scenario, emptyMap())
        controller.active!!.job!!.join()

        val updated = assertNotNull(controller.buildSequence(listOf("happy-path", "happy-path"), 900, auto = true))
        controller.runAgain()
        assertEquals(updated.scenario, controller.active?.scenario)
        controller.stop()
    }

    @Test
    fun thePhoneLogIsNeverTakenFromAPhoneOfAnotherOs() = runTest {
        val xiaomi = ConnectedPhone("adb:1", "Xiaomi 14T Pro", "Android", "16")
        val logs = object : PhoneLogs {
            val started = mutableListOf<ConnectedPhone>()
            override suspend fun start(phone: ConnectedPhone, sinceMillis: Long, appId: String): PhoneLogRecording {
                started += phone
                return object : PhoneLogRecording {
                    override val source = "test"
                    override suspend fun stop() = emptyList<RawLogLine>()
                }
            }
        }
        val platform = PlatformInfo.DESKTOP.copy(
            reports = MemoryStore(),
            phoneFinder = object : PhoneFinder { override suspend fun phones() = listOf(xiaomi) },
            phoneLogs = logs,
        )
        val controller = TesterController(platform, backgroundScope)
        controller.details = SessionDetails(tester = "Rob", phoneOs = "iOS")
        testScheduler.advanceUntilIdle()

        controller.start(scenario("happy-path"), emptyMap())
        val run = assertNotNull(controller.active)
        run.job!!.join()
        controller.answer(run, 0, "success")
        controller.save(run)
        testScheduler.advanceUntilIdle()

        assertTrue(logs.started.isEmpty())
        assertTrue(run.phoneLog!!.problems.single().contains("no iOS phone under test on USB"), run.phoneLog.toString())
    }

    @Test
    fun twoRunsOfAScenarioCompareStepByStep() = runTest {
        val controller = TesterController(PlatformInfo.DESKTOP.copy(reports = MemoryStore()), backgroundScope)
        controller.snapshotAtEnd = false
        testScheduler.advanceUntilIdle()

        listOf("success", "card_error").forEachIndexed { n, answer ->
            controller.details = SessionDetails(phone = "Pixel 9", phoneOs = "Android", appBuild = "2.4.${n}")
            controller.start(scenario("happy-path"), emptyMap())
            val run = assertNotNull(controller.active)
            run.job!!.join()
            controller.answer(run, 0, answer)
            controller.save(run)
            controller.close()
        }

        val (a, b) = controller.compareCandidates().let { it[1] to it[0] }
        val c = RunComparison.of(a, b)
        assertTrue(c.rows.isNotEmpty() && c.rows.none { it.kind == DiffKind.DIFFERENT || it.kind == DiffKind.ONLY_A || it.kind == DiffKind.ONLY_B }, c.rows.map { "${it.label} ${it.kind}" }.toString())
        assertTrue(c.result.first { it.label == "Verdict" }.differs)
        // Each run keeps the build it tested, even though the session details changed in between.
        assertEquals("2.4.0", a.run.underTest?.appBuild)
        assertEquals("2.4.0" to "2.4.1", c.details.first { it.label == "App build" }.let { it.a to it.b })

        // A different status word on one step of B is a difference, with the meaning of each.
        val i = b.run.events.indexOfLast { it.event is com.epi.nfctester.trace.TraceEvent.Apdu }
        val apdu = b.run.events[i].event as com.epi.nfctester.trace.TraceEvent.Apdu
        val changed = b.run.copy(events = b.run.events.toMutableList().also { it[i] = it[i].copy(event = apdu.copy(response = "6985", sw = 0x6985)) })
        val d = RunComparison.of(a, CompareSide("B", changed, null))
        val row = d.rows.single { it.kind == DiffKind.DIFFERENT }
        assertEquals(apdu.label, row.label)
        assertEquals("6985", row.values.first { it.tag == "SW" }.b)
    }

    @Test
    fun aPythonTesterReportIsImportedRenamedAndComparedWithARunHere() = runTest {
        val store = MemoryStore()
        val controller = TesterController(PlatformInfo.DESKTOP.copy(reports = store), backgroundScope)
        controller.snapshotAtEnd = false
        testScheduler.advanceUntilIdle()
        controller.start(scenario("happy-path"), emptyMap())
        val run = assertNotNull(controller.active)
        run.job!!.join()
        controller.answer(run, 0, "success")
        controller.save(run)
        val ours = assertNotNull(run.saved)

        // The same flow as the Python tester writes it: no taps or step ids, a Reader line instead of Terminal.
        val rows = ours.events.mapNotNull { it.event as? com.epi.nfctester.trace.TraceEvent.Apdu }.joinToString("\n") {
            "| ${it.label} | ${it.sw.toString(16).uppercase().padStart(4, '0')} | 80 ms | `${it.command}` | `${it.response}` |"
        }
        store.picked = "report-20261216-201932.md" to """
            # NFC terminal simulator report

            - Date: 2026-12-16 20:19
            - Tester: -
            - Phone: -
            - App build: -
            - Reader: ACS ACR122U PICC Interface (firmware ACR122U2, self-test passed, RF field control: PN532 command)

            ## Details

            ### 00 Happy path

            Result: FAIL

            - Time: 20:21:04
            - Expected: Payment completed (happy path)
            - Observed: 'Card error', NFC sheet dismissed with red exclamation mark
            - Reader run: completed

            | Step | Status word | Time | Command | Response |
            | --- | --- | --- | --- | --- |
        """.trimIndent() + "\n" + rows + "\n| Phone lifted | The phone left the reader | - | - | - |\n"

        val name = assertNotNull(controller.importReport()).getOrThrow()
        assertEquals("imported-report-20261216-201932", name)
        val imported = SessionJson.decode(store.read(name))
        assertEquals("NfcPaymentTesterApp", imported.session.appVersion)
        val r = imported.runs.single()
        assertEquals("happy-path", r.scenario.id)
        assertEquals("success" to "card_error", r.outcomes.single().let { it.expected to it.answer })
        assertEquals(Verdict.FAIL, r.verdict)

        assertEquals(name to null, controller.renameReport(name, "Python baseline"))
        assertEquals("Python baseline", SessionJson.decode(store.read(name)).session.title)

        val other = controller.compareCandidates().first { it.run.id == r.id }
        val c = RunComparison.of(controller.compareCandidates().first { it.run == ours }, other)
        assertTrue(c.rows.none { it.kind == DiffKind.ONLY_A || it.kind == DiffKind.ONLY_B || it.kind == DiffKind.DIFFERENT }, c.rows.map { "${it.label} ${it.kind}" }.toString())
        assertTrue(other.title.endsWith("Python baseline"), other.title)
        controller.close()
    }

    @Test
    fun aNewReportPutsTheNextRunInANewSessionFile() = runTest {
        val store = MemoryStore()
        var now = Instant.parse("2026-12-16T10:00:00Z")
        val controller = TesterController(PlatformInfo.DESKTOP.copy(reports = store), backgroundScope, clock = object : Clock { override fun now() = now })
        controller.snapshotAtEnd = false
        testScheduler.advanceUntilIdle()
        repeat(2) { n ->
            controller.start(scenario("happy-path"), emptyMap())
            val run = assertNotNull(controller.active)
            assertFalse(controller.canStartNewReport)
            run.job!!.join()
            controller.answer(run, 0, "success")
            assertFalse(controller.newReport(), "an unsaved run blocks a new report")
            controller.save(run)
            if (n == 0) {
                now = Instant.parse("2026-12-16T11:00:00Z")
                assertTrue(controller.newReport())
                assertTrue(controller.runs.isEmpty())
            }
        }
        assertEquals(2, store.list().size)
        assertTrue(store.list().all { SessionJson.decode(store.read(it)).runs.size == 1 })
        controller.close()
    }

    @Test
    fun underTestCanBeSetOnASavedReportForOneRunOrAllRuns() = runTest {
        val store = MemoryStore()
        var now = Instant.parse("2026-12-16T10:00:00Z")
        val controller = TesterController(PlatformInfo.DESKTOP.copy(reports = store), backgroundScope, clock = object : Clock { override fun now() = now })
        controller.snapshotAtEnd = false
        testScheduler.advanceUntilIdle()
        suspend fun runOnce() {
            controller.start(scenario("happy-path"), emptyMap())
            val run = assertNotNull(controller.active)
            run.job!!.join()
            controller.answer(run, 0, "success")
            controller.save(run)
        }
        runOnce(); runOnce()
        val old = assertNotNull(controller.currentReport)
        now = Instant.parse("2026-12-16T11:00:00Z")
        assertTrue(controller.newReport())
        runOnce()
        val current = assertNotNull(controller.currentReport)

        val iphone = UnderTest("iPhone 15", "iOS", "2.4.1", "INT")
        assertNull(controller.editUnderTest(old, 1, iphone))
        val o = SessionJson.decode(store.read(old))
        assertEquals(listOf(null, iphone), o.runs.map { it.underTest?.takeIf { u -> u.phone.isNotBlank() } })
        assertEquals("", o.session.phone)
        assertTrue("Under test: iPhone 15 (iOS), build 2.4.1, INT" in MarkdownReport.build(o))

        val pixel = UnderTest(" Pixel 9 ", "Android", "2.4.2", "QA")
        assertNull(controller.editUnderTest(current, null, pixel))
        val c = SessionJson.decode(store.read(current))
        assertEquals("Pixel 9", c.session.phone)
        assertEquals("Pixel 9", c.runs.single().underTest?.phone)
        assertEquals("Pixel 9", controller.details.phone, "the session details follow, so later runs match")
        assertEquals("Pixel 9", controller.runs.single().underTest?.phone)
        assertNotNull(controller.editUnderTest(old, 5, iphone))
        controller.close()
    }

    @Test
    fun snapshotsKeepTheChosenPartsAndTheirImagesGoNextToTheSession() = runTest {
        val images = mutableMapOf<String, ByteArray>()
        val store = object : ReportStore by MemoryStore() {
            override fun saveImage(baseName: String, name: String, png: ByteArray): String = "$baseName.snapshots/$name".also { images[it] = png }
        }
        var blank = false
        val phone = object : PhoneScreen {
            override val label = "adb"
            override suspend fun devices() = listOf(PhoneDevice("A1", "Pixel 9"))
            override suspend fun capture(serial: String) = PhoneShot(byteArrayOf(9), blank)
        }
        val controller = TesterController(PlatformInfo.DESKTOP.copy(reports = store, phoneScreen = phone), backgroundScope)
        controller.captureApp = { byteArrayOf(1) }
        testScheduler.advanceUntilIdle()

        controller.start(scenario("happy-path"), emptyMap())
        val run = assertNotNull(controller.active)
        run.job!!.join()
        val end = run.snapshots.single().meta
        assertEquals("result", end.kind)
        assertEquals("Pixel 9", end.phoneDevice)
        assertTrue(end.state!!.startsWith("Finished"), end.state)

        blank = true
        controller.snapshot(run, "wallet screen", SnapshotChoice(state = false, testerApp = true, phone = true)).join()
        val secure = run.snapshots.last().meta
        assertNull(secure.state)
        assertTrue(secure.problems.single().contains("blocks screenshots"), secure.problems.toString())

        controller.answer(run, 0, "success")
        controller.save(run)
        val saved = assertNotNull(run.saved).snapshots
        assertEquals(listOf(true to true, true to false), saved.map { (it.testerImage != null) to (it.phoneImage != null) })
        assertEquals(3, images.size)

        controller.snapshot(run, "after save", SnapshotChoice(state = true, testerApp = false, phone = false)).join()
        assertEquals(listOf(1, 2, 3), controller.runs.single().snapshots.map { it.number })
        assertEquals(3, images.size)
    }

    @Test
    fun stepSnapshotsUseTheCameraPhoneAndAdbSkipsIt() = runTest {
        val shot = mutableListOf<String>()
        val phone = object : PhoneScreen {
            override val label = "adb"
            override suspend fun devices() = listOf(PhoneDevice("CAM", "Camera phone"), PhoneDevice("A1", "Pixel 9"))
            override suspend fun capture(serial: String) = PhoneShot(byteArrayOf(9), false).also { shot += serial }
        }
        val camera = object : CameraLink {
            override var address = ""
            override suspend fun cameras() = listOf(CameraDevice("usb:CAM", "Moto camera", "USB", adbSerial = "CAM"))
            override suspend fun shoot(id: String) = byteArrayOf(7)
        }
        val controller = TesterController(PlatformInfo.DESKTOP.copy(phoneScreen = phone, camera = camera), backgroundScope)
        controller.snapshotChoice = SnapshotChoice(state = true, testerApp = false, phone = true, camera = true)
        controller.snapshotEachStep = true
        controller.snapshotAtEnd = false
        testScheduler.advanceUntilIdle()

        controller.start(scenario("happy-path"), emptyMap())
        val run = assertNotNull(controller.active)
        run.job!!.join()
        testScheduler.advanceUntilIdle()

        val steps = run.snapshots.map { it.meta }
        assertTrue(steps.isNotEmpty())
        assertTrue(steps.all { it.kind == "step" && it.cameraDevice == "Moto camera" && it.phoneDevice == "Pixel 9" }, steps.toString())
        assertTrue(run.snapshots.all { it.camera != null })
        assertEquals(setOf("A1"), shot.toSet())
    }

    @Test
    fun snapshotsAreTakenAfterTheLiftEvenWhenTheRunHasEnded() = runTest {
        val controller = TesterController(PlatformInfo.DESKTOP, backgroundScope)
        controller.snapshotChoice = SnapshotChoice(state = true, testerApp = false, phone = false)
        controller.snapshotAtEnd = false
        controller.snapshotsAfterLift = 2
        controller.afterLiftSeconds = 1
        testScheduler.advanceUntilIdle()

        controller.start(scenario("happy-path"), emptyMap())
        val run = assertNotNull(controller.active)
        run.job!!.join()
        assertNotNull(run.result)
        assertTrue(run.snapshots.isEmpty(), "the first comes a second after the lift")
        testScheduler.advanceTimeBy(10_000)
        testScheduler.runCurrent()

        assertEquals(listOf("lift", "lift"), run.snapshots.map { it.meta.kind })
        assertTrue(run.snapshots.all { it.meta.note.endsWith("s after the lift") })

        controller.snapshotsAfterLift = 0
        controller.runAgain()
        val again = assertNotNull(controller.active)
        again.job!!.join()
        testScheduler.advanceTimeBy(10_000)
        testScheduler.runCurrent()
        assertTrue(again.snapshots.isEmpty())
    }

    @Test
    fun photosTappedOnTheCameraPhoneArePlacedByTheirTime() = runTest {
        val ahead = 5_000L
        val photos = ArrayDeque<TappedPhoto>()
        val camera = object : CameraLink {
            override var address = ""
            override suspend fun cameras() = listOf(CameraDevice("ios:1", "iPhone 15", "USB"))
            override suspend fun shoot(id: String) = byteArrayOf(7)
            override suspend fun clock(id: String) = Clock.System.now().toEpochMilliseconds() + ahead
            override suspend fun next(id: String) = photos.removeFirstOrNull()
        }
        val controller = TesterController(PlatformInfo.DESKTOP.copy(camera = camera), backgroundScope)
        controller.snapshotAtEnd = false
        testScheduler.advanceUntilIdle()

        controller.start(scenario("happy-path"), emptyMap())
        val run = assertNotNull(controller.active)
        val start = Instant.parse(run.startedAt).toEpochMilliseconds()
        photos += TappedPhoto(start - 60_000 + ahead, byteArrayOf(1))
        photos += TappedPhoto(start + 300 + ahead, byteArrayOf(2))
        run.job!!.join()
        testScheduler.advanceTimeBy(1_500)

        val tapped = run.snapshots.single()
        assertEquals("camera", tapped.meta.kind)
        assertEquals("iPhone 15", tapped.meta.cameraDevice)
        assertContentEquals(byteArrayOf(2), tapped.camera)
        assertTrue(tapped.meta.t!! in 200.0..400.0, tapped.meta.t.toString())
        controller.close()
    }

    @Test
    fun stopMarksTheRunCancelled() = runTest {
        val controller = TesterController(PlatformInfo.DESKTOP, backgroundScope)
        controller.autoPhone = false
        testScheduler.advanceUntilIdle()

        controller.start(scenario("happy-path"), emptyMap())
        val run = assertNotNull(controller.active)
        testScheduler.advanceTimeBy(5_000)
        controller.stop()
        run.job!!.join()

        assertEquals(RunStatus.CANCELLED, run.result?.status)
        controller.answer(run, 0, "nothing")
        controller.save(run)
        assertEquals(Verdict.NOT_RUN, run.saved?.verdict)
    }

    @Test
    fun runAgainStartsAFreshRunOfTheSameScenario() = runTest {
        val controller = TesterController(PlatformInfo.DESKTOP, backgroundScope)
        testScheduler.advanceUntilIdle()
        controller.start(scenario("happy-path"), emptyMap())
        val first = assertNotNull(controller.active)
        first.job!!.join()

        controller.runAgain()
        val second = assertNotNull(controller.active)
        assertTrue(second !== first)
        assertEquals("happy-path", second.scenario.id)
        second.job!!.join()
        assertEquals(RunStatus.COMPLETED, second.result?.status)
    }

    @Test
    fun restartDropsTheRunInProgressAndStartsAgain() = runTest {
        val controller = TesterController(PlatformInfo.DESKTOP, backgroundScope)
        controller.autoPhone = false
        testScheduler.advanceUntilIdle()
        controller.start(scenario("happy-path"), emptyMap())
        val first = assertNotNull(controller.active)
        testScheduler.advanceTimeBy(5_000)

        controller.restart()
        first.job!!.join()
        testScheduler.advanceTimeBy(100)
        val second = assertNotNull(controller.active)
        assertTrue(second !== first)
        assertTrue(controller.running)
        controller.stop()
    }

    @Test
    fun askAfterQuestionsPauseTheRunAndUnaskedOnesAreDropped() = runTest {
        val controller = TesterController(PlatformInfo.DESKTOP, backgroundScope)
        testScheduler.advanceUntilIdle()
        val base = scenario("happy-path")
        val tap = base.tapId(base.taps.first())
        val scenario = base.copy(
            outcomes = base.outcomes + ScenarioOutcome("mid", "After the tap?", "success", askAfter = tap) +
                ScenarioOutcome("later", "Never asked?", "success", askAfter = "tap-that-never-runs"),
        )
        controller.start(scenario, emptyMap())
        val run = assertNotNull(controller.active)
        while (run.asking == null && run.result == null) kotlinx.coroutines.delay(100)

        val asking = assertNotNull(run.asking, "status ${run.runner.status.value}, result ${run.result}")
        assertEquals(listOf("mid"), asking.outcomeIds)
        assertNull(run.result)
        controller.answer(run, run.answers.indexOfFirst { it.id == "mid" }, "success")
        run.continueAfterQuestions()
        run.job!!.join()

        assertNull(run.asking)
        assertEquals(RunStatus.COMPLETED, run.result?.status)
        val later = run.answers.indexOfFirst { it.id == "later" }
        assertFalse(run.applies(later))
        controller.answer(run, 0, "success")
        assertTrue(saveReady(controller, run))
        controller.save(run)
        assertEquals(listOf(base.outcomes.first().id, "mid"), run.saved?.outcomes?.map { it.id })
        assertEquals(Verdict.PASS, run.saved?.verdict)
    }
}
