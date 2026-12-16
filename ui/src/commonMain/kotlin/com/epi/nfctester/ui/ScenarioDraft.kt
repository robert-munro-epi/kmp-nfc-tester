package com.epi.nfctester.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.epi.nfctester.scenario.LoadResult
import com.epi.nfctester.scenario.Scenario
import com.epi.nfctester.scenario.ScenarioLoader

/** What the editor's form shows (06-ui-ux.md section 2.8). */
sealed interface EditorSelection {
    data object General : EditorSelection
    data object Instructions : EditorSelection
    data object Terminal : EditorSelection
    data class Param(val index: Int) : EditorSelection
    data class Outcome(val index: Int) : EditorSelection
    data class Item(val index: Int) : EditorSelection
    data class StepAt(val item: Int, val step: Int) : EditorSelection

    companion object {
        private val INDEX = Regex("""^(flow|outcomes|parameters)\[(\d+)](?:\.steps\[(\d+)])?""")

        /** The item a validation path such as `flow[2].steps[1].hex` points at. */
        fun of(path: String): EditorSelection {
            val m = INDEX.find(path)
            if (m != null) {
                val i = m.groupValues[2].toInt()
                return when (m.groupValues[1]) {
                    "outcomes" -> Outcome(i)
                    "parameters" -> Param(i)
                    else -> m.groupValues[3].toIntOrNull()?.let { StepAt(i, it) } ?: Item(i)
                }
            }
            return when {
                path.startsWith("terminal") -> Terminal
                path.startsWith("instructions") -> Instructions
                else -> General
            }
        }
    }
}

/** A scenario being edited. [originalFile] is the stored file it was opened from, null for a new one. */
class EditorState(draft: Scenario, originalFile: String?) {
    var draft by mutableStateOf(draft)
        private set
    var originalFile by mutableStateOf(originalFile)
        internal set
    var dirty by mutableStateOf(originalFile == null)
        internal set
    var selection by mutableStateOf<EditorSelection>(EditorSelection.General)

    /** JSON view text; null while the form is shown. */
    var json by mutableStateOf<String?>(null)
        private set
    var jsonError by mutableStateOf<String?>(null)
        private set

    /** Last save or import message. */
    var message by mutableStateOf<String?>(null)
        internal set

    /** Showing the run panel (parameters, mode, Start) for the draft. */
    var starting by mutableStateOf(false)

    val fileName: String get() = ScenarioCatalog.fileName(draft.id)

    fun update(change: (Scenario) -> Scenario) {
        val next = change(draft)
        if (next == draft) return
        draft = next
        dirty = true
        message = null
    }

    fun showJson() {
        json = ScenarioLoader.encode(draft)
        jsonError = null
    }

    /** Back to the form. Refused while the JSON does not parse. */
    fun showForm(): Boolean {
        if (jsonError != null) return false
        json = null
        return true
    }

    fun editJson(text: String) {
        json = text
        when (val r = ScenarioLoader.load(fileName, text)) {
            is LoadResult.Loaded -> {
                jsonError = null
                if (r.scenario != draft) {
                    draft = r.scenario
                    dirty = true
                    message = null
                }
            }
            is LoadResult.Failed -> jsonError = r.error
        }
    }
}

internal fun <T> List<T>.replacedAt(i: Int, value: T): List<T> = mapIndexed { j, v -> if (j == i) value else v }

internal fun <T> List<T>.removedAt(i: Int): List<T> = filterIndexed { j, _ -> j != i }

/** Moves item [i] by [delta] places; unchanged at the ends. */
internal fun <T> List<T>.moved(i: Int, delta: Int): List<T> {
    val to = i + delta
    if (i !in indices || to !in indices) return this
    return toMutableList().apply { add(to, removeAt(i)) }
}
