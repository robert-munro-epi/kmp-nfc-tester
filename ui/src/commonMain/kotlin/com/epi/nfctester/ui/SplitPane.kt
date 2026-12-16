package com.epi.nfctester.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Cursor shown over a split divider: left-right resize on desktop. */
internal expect val ResizeHorizontalIcon: PointerIcon

/**
 * Master and detail side by side with a divider the tester can drag. One pane keeps a width ([initial], the start
 * pane unless [resizeEnd]); the other takes the rest. The width is kept per [key] while the app runs.
 */
@Composable
internal fun HorizontalSplit(
    key: String,
    initial: Dp,
    modifier: Modifier = Modifier,
    min: Dp = 220.dp,
    minOther: Dp = 320.dp,
    resizeEnd: Boolean = false,
    start: @Composable (Modifier) -> Unit,
    end: @Composable (Modifier) -> Unit,
) {
    var width by rememberSaveable(key) { mutableFloatStateOf(initial.value) }
    val density = LocalDensity.current
    BoxWithConstraints(modifier.fillMaxSize()) {
        val max = (maxWidth - minOther).coerceAtLeast(min)
        val fixed = width.dp.coerceIn(min, max)
        val source = remember { MutableInteractionSource() }
        val dragged by source.collectIsDraggedAsState()
        val hovered by source.collectIsHoveredAsState()
        val drag = rememberDraggableState { px ->
            val d = with(density) { px.toDp() }
            width = (fixed + if (resizeEnd) -d else d).coerceIn(min, max).value
        }
        Row(Modifier.fillMaxSize()) {
            if (resizeEnd) end(Modifier.weight(1f).fillMaxHeight()) else start(Modifier.width(fixed).fillMaxHeight())
            Box(
                Modifier.width(9.dp).fillMaxHeight()
                    .pointerHoverIcon(ResizeHorizontalIcon)
                    .hoverable(source)
                    .draggable(drag, Orientation.Horizontal, interactionSource = source),
                contentAlignment = Alignment.Center,
            ) {
                val active = dragged || hovered
                Box(
                    Modifier.width(if (active) 3.dp else 1.dp).fillMaxHeight()
                        .background(if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
                )
            }
            if (resizeEnd) start(Modifier.width(fixed).fillMaxHeight()) else end(Modifier.weight(1f).fillMaxHeight())
        }
    }
}
