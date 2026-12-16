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
    val onClick: () -> Unit,
)

/** An item of a [BarAction.menu]. [checked] non null: a toggle shown with a check box. */
internal class BarMenuItem(val label: String, val checked: Boolean? = null, val enabled: Boolean = true, val onClick: () -> Unit)

internal class BarContent(val owner: Any, val onBack: (() -> Unit)?, val backEnabled: Boolean, val actions: List<BarAction>)

/** What the visible screen puts in the top bar. One screen owns it at a time: the innermost one shown. */
internal class TopBarState {
    var content by mutableStateOf<BarContent?>(null)
}

internal val LocalTopBar = staticCompositionLocalOf<TopBarState?> { null }

/** Publishes Back and the actions of the calling screen while it is shown. */
@Composable
internal fun TopBarContent(onBack: (() -> Unit)? = null, backEnabled: Boolean = true, actions: List<BarAction> = emptyList()) {
    val bar = LocalTopBar.current ?: return
    val owner = remember { Any() }
    SideEffect { bar.content = BarContent(owner, onBack, backEnabled, actions) }
    DisposableEffect(bar, owner) {
        onDispose { if (bar.content?.owner === owner) bar.content = null }
    }
}
