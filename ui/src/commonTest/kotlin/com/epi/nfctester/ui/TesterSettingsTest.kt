package com.epi.nfctester.ui

import com.epi.nfctester.trace.RunMode
import com.russhwolf.settings.MapSettings
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class TesterSettingsTest {
    @Test
    fun choicesAreKeptForTheNextStart() = runTest {
        val store = MapSettings()
        val first = TesterController(PlatformInfo.DESKTOP.copy(settings = store), backgroundScope)
        first.details = SessionDetails(tester = "Rob", phone = "iPhone SE (2nd gen), iOS 26.4.2", phoneOs = "iOS", appBuild = "2.4.1", environment = "INT")
        first.mode = RunMode.STEP
        first.snapshotsAfterLift = 5
        first.snapshotSize = SnapshotSize.SMALL
        first.history.add("00A4040000")
        TesterSettings(store).write(TesterSettings(store).read(first))

        val next = TesterController(PlatformInfo.DESKTOP.copy(settings = store), backgroundScope)
        assertEquals(first.details, next.details)
        assertEquals(RunMode.STEP, next.mode)
        assertEquals(5, next.snapshotsAfterLift)
        assertEquals(SnapshotSize.SMALL, next.snapshotSize)
        assertEquals(listOf("00A4040000"), next.history.toList())
    }
}
