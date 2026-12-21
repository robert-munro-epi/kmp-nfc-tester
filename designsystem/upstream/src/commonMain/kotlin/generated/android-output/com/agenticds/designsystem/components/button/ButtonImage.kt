// Generated from Figma. Do not edit manually.
package com.agenticds.designsystem.components.button

import androidx.compose.ui.graphics.painter.Painter

/**
 * Placement of an optional accompanying image inside a text button. The
 * [Painter] itself must come from the Design System's public image catalogue
 * (`DS.images.<category>.<icon>()`) — the type constrains only *placement*,
 * not the image source, because Compose's [Painter] is opaque with respect to
 * its origin. Callers should always pass a `DS.images.<category>.<icon>()`
 * accessor for cross-platform parity.
 *
 * - [None]: no image, text-only button.
 * - [Leading]: image renders before the text (LTR: left).
 * - [Trailing]: image renders after the text (LTR: right).
 *
 * Leading / trailing are mutually exclusive — the sealed class prevents both
 * being set at once. Use `DS.component.button.primaryIcon(...)` (and its
 * `emphasisIcon` / `destructiveIcon` siblings) for image-only buttons with no
 * text.
 */
sealed class ButtonImage {
    object None : ButtonImage()
    data class Leading(val painter: Painter) : ButtonImage()
    data class Trailing(val painter: Painter) : ButtonImage()
}
