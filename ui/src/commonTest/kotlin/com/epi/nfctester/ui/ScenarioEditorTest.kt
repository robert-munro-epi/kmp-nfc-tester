package com.epi.nfctester.ui

import com.epi.nfctester.scenario.IntOrParam
import com.epi.nfctester.scenario.ScenarioLoader
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ScenarioEditorTest {
    private fun controller(store: ScenarioStore) = TesterController(PlatformInfo.DESKTOP.copy(scenarios = store), kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Unconfined))

    private fun happy(c: TesterController) = c.catalog.filterIsInstance<CatalogEntry.Valid>().first { it.scenario.id == "happy-path" }

    @Test
    fun bundledScenariosAreReadOnlyAndEditingOneSavesACopy() {
        val store = MemoryScenarioStore()
        val c = controller(store)
        val bundled = happy(c)
        assertFalse(bundled.editable)

        c.editScenario(bundled)
        val e = assertNotNull(c.editor)
        assertNull(e.originalFile)
        assertEquals("happy-path-copy", e.draft.id)
        assertTrue(c.saveEditor(), e.message)

        assertEquals(setOf("happy-path-copy.scenario.json"), store.files.keys)
        val copy = c.catalog.filterIsInstance<CatalogEntry.Valid>().single { it.scenario.id == "happy-path-copy" }
        assertTrue(copy.editable)
        assertTrue(c.editorIssues(e).none { it.severity == com.epi.nfctester.scenario.Severity.ERROR }, c.editorIssues(e).toString())
    }

    @Test
    fun changingTheIdRenamesTheFileAndAnExistingIdIsRefused() {
        val store = MemoryScenarioStore()
        val c = controller(store)
        c.newScenario()
        assertTrue(c.saveEditor())
        c.newScenario()
        assertTrue(c.saveEditor())
        assertEquals(setOf("new-scenario.scenario.json", "new-scenario-2.scenario.json"), store.files.keys)

        val e = assertNotNull(c.editor)
        e.update { it.copy(id = "new-scenario") }
        assertFalse(c.saveEditor())
        e.update { it.copy(id = "renamed") }
        assertTrue(c.saveEditor())
        assertEquals(setOf("new-scenario.scenario.json", "renamed.scenario.json"), store.files.keys)

        c.deleteEditorFile()
        assertNull(c.editor)
        assertEquals(setOf("new-scenario.scenario.json"), store.files.keys)
    }

    @Test
    fun storedFileWithABundledNameReplacesItUnlessTheStoreIsTheRepoFolder() {
        val text = ScenarioLoader.encode(happy(controller(MemoryScenarioStore())).scenario.copy(title = "Changed"))
        val store = MemoryScenarioStore().apply { files["happy-path.scenario.json"] = text }
        val merged = controller(store).catalog
        assertEquals("Changed", merged.filterIsInstance<CatalogEntry.Valid>().single { it.scenario.id == "happy-path" }.scenario.title)

        val repo = MemoryScenarioStore(replacesBundled = true).apply { files["happy-path.scenario.json"] = text }
        assertEquals(1, controller(repo).catalog.size)
    }

    @Test
    fun importOpensThePickedFileAndBrokenFilesReportTheError() = runTest {
        val text = ScenarioLoader.encode(happy(controller(MemoryScenarioStore())).scenario.copy(id = "imported", number = 99))
        var picked: Pair<String, String>? = "x.scenario.json" to text
        val store = object : ScenarioStore by MemoryScenarioStore() {
            override suspend fun pickImport() = picked
        }
        val c = controller(store)
        assertNull(c.importScenario())
        assertEquals("imported", c.editor?.draft?.id)

        picked = "bad.scenario.json" to "{"
        assertTrue(c.importScenario()!!.startsWith("bad.scenario.json"))
    }

    @Test
    fun jsonViewBlocksTheFormWhileInvalid() {
        val c = controller(MemoryScenarioStore())
        c.newScenario()
        val e = assertNotNull(c.editor)
        e.showJson()
        e.editJson(e.json!!.replace("\"New scenario\"", "\"From JSON\""))
        assertEquals("From JSON", e.draft.title)
        e.editJson("{")
        assertNotNull(e.jsonError)
        assertFalse(e.showForm())
        e.editJson(ScenarioLoader.encode(e.draft))
        assertTrue(e.showForm())
    }

    @Test
    fun validationPathsJumpToTheirItem() {
        assertEquals(EditorSelection.StepAt(2, 1), EditorSelection.of("flow[2].steps[1].hex"))
        assertEquals(EditorSelection.Item(0), EditorSelection.of("flow[0].duration_ms"))
        assertEquals(EditorSelection.Outcome(1), EditorSelection.of("outcomes[1].ask_after"))
        assertEquals(EditorSelection.Terminal, EditorSelection.of("terminal.amount_minor"))
    }

    @Test
    fun moneyAndHexFields() {
        assertEquals(IntOrParam.Value(1050), parseMoney("10.5")?.getOrNull())
        assertEquals(IntOrParam.Value(1000), parseMoney("10")?.getOrNull())
        assertEquals(IntOrParam.Ref("amount"), parseMoney("\${amount}")?.getOrNull())
        assertNull(parseMoney("10.555"))
        assertEquals("10.05", IntOrParam.Value(1005).money())
        assertEquals("00A4", parseHex("00 a4")?.getOrNull())
        assertNull(parseHex("0A4"))
        assertEquals(listOf(2, 1, 3), listOf(1, 2, 3).moved(0, 1))
    }
}
