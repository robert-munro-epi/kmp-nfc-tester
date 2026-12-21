// Adapted from generated Android output for Compose Multiplatform. Maintained manually.
package com.agenticds.designsystem.components.pincode

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import com.agenticds.designsystem.components.DS
import com.agenticds.designsystem.components.fonts
import com.agenticds.designsystem.components.headline
import com.agenticds.designsystem.components.platformTextStyleWithoutFontPadding

/**
 * Visual for a single pin input cell. Draws:
 *   * A 2dp-thick underline in the state-appropriate palette colour.
 *   * Optional focused-state background (rounded 2dp at the top corners) that
 *     sits above the underline.
 *   * The cell content — either a small dot (masked) or a digit rendered in
 *     Headline/Small — vertically centred within the cell.
 *
 * Sizing scales with system font scale per R6: cell height, dot diameter, and
 * the digit font all multiply by `LocalDensity.current.fontScale` so
 * glyphs grow in step with body text at every accessibility size.
 */
@Composable
internal fun PINCodeCellView(
    state: PINCodeCellState,
    masked: Boolean,
    digit: String,
    modifier: Modifier = Modifier,
) {
    val palette = pinCodeCellPalette(state)
    val fontScale = LocalDensity.current.fontScale
    val cellHeight  = PINCodeMetrics.cellBaseHeight  * fontScale
    val dotDiameter = PINCodeMetrics.dotBaseDiameter * fontScale

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(cellHeight)
            // Cells are decorative once the composite is announced as one
            // element — the composite handles all accessibility labelling.
            .clearAndSetSemantics { },
    ) {
        // Transparent background fill — ensures the outer Box reports the
        // correct cellHeight to its parent (HStack / Row) even when no
        // visible content is present. Without this, some Compose layout passes
        // can collapse the cell to just the underline height.
        Box(modifier = Modifier.fillMaxSize())

        // Focused-state background sits behind the content and above the
        // underline. Rounded on the top corners only per Figma.
        if (palette.background != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(
                        RoundedCornerShape(
                            topStart    = PINCodeMetrics.focusedBackgroundCornerRadius,
                            topEnd      = PINCodeMetrics.focusedBackgroundCornerRadius,
                            bottomStart = 0.dp,
                            bottomEnd   = 0.dp,
                        )
                    )
                    .background(palette.background),
            )
        }

        // Content (dot or digit) — vertically centred inside the cell.
        if (digit.isNotEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .alpha(palette.contentOpacity),
                contentAlignment = Alignment.Center,
            ) {
                if (masked) {
                    Box(
                        modifier = Modifier
                            .size(dotDiameter)
                            .clip(RoundedCornerShape(percent = 50))
                            .background(palette.content),
                    )
                } else {
                    Text(
                        text = digit,
                        // Per R9 — enforce Figma's headline/small line-height
                        // and disable includeFontPadding so the visual metrics
                        // match the Figma reference.
                        style = DS.fonts.headline.small().copy(
                            lineHeight    = PINCodeMetrics.digitDesignLineHeight,
                            platformStyle = platformTextStyleWithoutFontPadding(),
                        ),
                        color = palette.content,
                        maxLines = 1,
                    )
                }
            }
        }

        // Underline pinned to the bottom of the cell.
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(PINCodeMetrics.underlineWidth)
                .background(palette.underline),
        )
    }
}
