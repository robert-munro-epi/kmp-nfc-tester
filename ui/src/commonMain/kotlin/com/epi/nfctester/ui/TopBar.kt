package com.epi.nfctester.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.vector.ImageVector

/** A workflow action shown on the right of the top bar (06-ui-ux.md section 1.2). */
internal class BarAction(
    val label: String,
    val enabled: Boolean = true,
    val primary: Boolean = false,
    /** Shown as an icon button with [label] as tooltip; without one the action is text (or in the overflow menu on phones). */
    val icon: ImageVector? = null,
    /** Options in a menu attached to the button (a button group with a dropdown arrow). */
    val menu: List<BarMenuItem> = emptyList(),
    /** Starts a new group: a divider is drawn before it on wide screens. */
    val groupStart: Boolean = false,
    /** A top menu: the button shows [label] and a dropdown arrow and only opens [menu]; on phones its items go to the overflow menu under [label]. */
    val menuOnly: Boolean = false,
    val onClick: () -> Unit = {},
) {
    fun startingGroup() = BarAction(label, enabled, primary, icon, menu, groupStart = true, menuOnly = menuOnly, onClick = onClick)
}

/** An item of a [BarAction.menu]. [checked] non null: a toggle shown with a check box. [header]: a section title, not clickable. */
internal class BarMenuItem(
    val label: String,
    val checked: Boolean? = null,
    val enabled: Boolean = true,
    val header: Boolean = false,
    val icon: ImageVector? = null,
    val onClick: () -> Unit,
) {
    companion object {
        fun header(label: String) = BarMenuItem(label, header = true) {}
    }
}

internal class BarContent(
    val owner: Any,
    val onBack: (() -> Unit)?,
    val backEnabled: Boolean,
    val actions: List<BarAction>,
    /** The text the screen shows, read when the glossary opens to list the acronyms on this page. */
    val pageText: () -> String = { "" },
)

/** What the visible screen puts in the top bar. One screen owns it at a time: the innermost one shown. */
internal class TopBarState {
    var content by mutableStateOf<BarContent?>(null)
}

internal val LocalTopBar = staticCompositionLocalOf<TopBarState?> { null }

/** Publishes Back and the actions of the calling screen while it is shown. */
@Composable
internal fun TopBarContent(
    onBack: (() -> Unit)? = null,
    backEnabled: Boolean = true,
    actions: List<BarAction> = emptyList(),
    pageText: () -> String = { "" },
) {
    val bar = LocalTopBar.current ?: return
    val owner = remember { Any() }
    SideEffect { bar.content = BarContent(owner, onBack, backEnabled, actions, pageText) }
    DisposableEffect(bar, owner) {
        onDispose { if (bar.content?.owner === owner) bar.content = null }
    }
}
