// Adapted from generated Android output for Compose Multiplatform. Maintained manually.
package com.agenticds.designsystem.components.alert

import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.layout.Measured
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import com.agenticds.designsystem.components.DS
import com.agenticds.designsystem.components.body
import com.agenticds.designsystem.components.dimensions
import com.agenticds.designsystem.components.fonts
import com.agenticds.designsystem.components.images
import com.agenticds.designsystem.components.label
import com.agenticds.designsystem.components.componentLog
import com.agenticds.designsystem.components.platformTextStyleWithoutFontPadding
import com.agenticds.designsystem.constants.DSConstantsButton
import com.agenticds.designsystem.constants.DSConstantsIcon

/**
 * Visual implementation of the `DS.component.alert` factories. Internal to the
 * package — consumers use the public factory composables on
 * `DSComponentAlertNamespace`.
 */
@Composable
internal fun AlertView(
    severity:        AlertSeverity,
    text:            String,
    onClose:         () -> Unit,
    primaryAction:   AlertAction?,
    secondaryAction: AlertAction?,
    modifier:        Modifier = Modifier,
    closeAccessibilityLabel: String = ALERT_CLOSE_LABEL,
    closeAccessibilityHint:  String = ALERT_CLOSE_HINT,
) {
    val palette = alertPalette(severity)
    val severityLabel = remember(severity, text) {
        "${alertSeverityAccessibilityName(severity)} alert: $text"
    }
    val liveRegionMode = when (severity) {
        AlertSeverity.Error, AlertSeverity.Warning -> LiveRegionMode.Assertive
        AlertSeverity.Info, AlertSeverity.Success  -> LiveRegionMode.Polite
    }

    // Per R6 — icon sizes scale with the system font scale so glyphs grow in
    // step with body-large text. Base values still come from DS.constants.icon.
    val fontScale = LocalDensity.current.fontScale
    val severityIconSize = DSConstantsIcon.medium * fontScale
    val closeIconSize    = DSConstantsIcon.small  * fontScale

    // Per R6 — at accessibility text scaling (>= 1.6x, matching iOS
    // dynamicTypeSize.isAccessibilitySize / .accessibility1 ~= 1.64x) the
    // horizontal layout no longer fits comfortably; reflow so icon + close
    // occupy the top row and description + actions flow below at full width.
    val useAccessibilityLayout = fontScale >= ACCESSIBILITY_FONT_SCALE_THRESHOLD

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(
                color = palette.background,
                shape = RoundedCornerShape(DS.dimensions.Radius.size4),
            )
            .border(
                width = DS.dimensions.LayoutStrokeWidth.thick,
                color = palette.border,
                shape = RoundedCornerShape(DS.dimensions.Radius.size4),
            )
            .semantics(mergeDescendants = false) {
                contentDescription = severityLabel
                liveRegion = liveRegionMode
            },
    ) {
        if (useAccessibilityLayout) {
            AccessibilityLayout(
                severity = severity,
                text = text,
                palette = palette,
                onClose = onClose,
                primaryAction = primaryAction,
                secondaryAction = secondaryAction,
                severityIconSize = severityIconSize,
                closeIconSize = closeIconSize,
                closeAccessibilityLabel = closeAccessibilityLabel,
                closeAccessibilityHint = closeAccessibilityHint,
            )
        } else {
            StandardLayout(
                severity = severity,
                text = text,
                palette = palette,
                onClose = onClose,
                primaryAction = primaryAction,
                secondaryAction = secondaryAction,
                severityIconSize = severityIconSize,
                closeIconSize = closeIconSize,
                closeAccessibilityLabel = closeAccessibilityLabel,
                closeAccessibilityHint = closeAccessibilityHint,
            )
        }
    }
}

// MARK: - Standard layout (default font scale)

@Composable
private fun StandardLayout(
    severity: AlertSeverity,
    text: String,
    palette: AlertPalette,
    onClose: () -> Unit,
    primaryAction: AlertAction?,
    secondaryAction: AlertAction?,
    severityIconSize: Dp,
    closeIconSize: Dp,
    closeAccessibilityLabel: String,
    closeAccessibilityHint: String,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                PaddingValues(
                    start  = DS.dimensions.Spaces.medium,
                    top    = DS.dimensions.Spaces.medium,
                    end    = DS.dimensions.Spaces.large,
                    bottom = DS.dimensions.Spaces.medium,
                )
            ),
        horizontalArrangement = Arrangement.spacedBy(DS.dimensions.Spaces.medium),
        verticalAlignment = Alignment.Top,
    ) {
        // Per R9 — mirrors iOS's HStack(alignment: .firstTextBaseline): the
        // icon (24dp) is taller than body-large's natural cap-height, so a
        // plain Alignment.Top puts the icon's visual centre above the text's
        // first-line centre. alignBy/alignByBaseline align the icon against
        // the description's FirstBaseline (propagated up through Column from
        // DescriptionText) instead, using the same 0.75-of-height cap-height
        // approximation as iOS's alignment guide.
        SeverityIcon(
            severity = severity,
            tint = palette.icon,
            size = severityIconSize,
            modifier = Modifier.alignBy { measured: Measured -> (measured.measuredHeight * 0.75f).roundToInt() },
        )
        Column(
            modifier = Modifier.fillMaxWidth().alignByBaseline(),
            verticalArrangement = Arrangement.spacedBy(DS.dimensions.Spaces.small),
        ) {
            DescriptionText(text = text, tint = palette.text)
            if (primaryAction != null || secondaryAction != null) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(DS.dimensions.Spaces.medium),
                ) {
                    if (primaryAction != null) {
                        AlertActionButton(action = primaryAction, tint = palette.text)
                    }
                    if (secondaryAction != null) {
                        AlertActionButton(action = secondaryAction, tint = palette.text)
                    }
                }
            }
        }
    }

    // Overlay the close button in the top-right padding area.
    Box(modifier = Modifier.fillMaxWidth()) {
        AlertCloseButton(
            onClose = onClose,
            tint = palette.icon,
            size = closeIconSize,
            accessibilityLabel = closeAccessibilityLabel,
            accessibilityHint = closeAccessibilityHint,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(
                    top = DS.dimensions.Spaces.small,
                    end = DS.dimensions.Spaces.small,
                ),
        )
    }
}

// MARK: - Accessibility layout (fontScale >= 1.3f)

@Composable
private fun AccessibilityLayout(
    severity: AlertSeverity,
    text: String,
    palette: AlertPalette,
    onClose: () -> Unit,
    primaryAction: AlertAction?,
    secondaryAction: AlertAction?,
    severityIconSize: Dp,
    closeIconSize: Dp,
    closeAccessibilityLabel: String,
    closeAccessibilityHint: String,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(DS.dimensions.Spaces.medium),
        verticalArrangement = Arrangement.spacedBy(DS.dimensions.Spaces.medium),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(DS.dimensions.Spaces.medium),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SeverityIcon(severity = severity, tint = palette.icon, size = severityIconSize)
            Spacer(modifier = Modifier.weight(1f))
            AlertCloseButton(
                onClose = onClose,
                tint = palette.icon,
                size = closeIconSize,
                accessibilityLabel = closeAccessibilityLabel,
                accessibilityHint = closeAccessibilityHint,
            )
        }
        DescriptionText(text = text, tint = palette.text)
        if (primaryAction != null || secondaryAction != null) {
            Column(
                verticalArrangement = Arrangement.spacedBy(DS.dimensions.Spaces.small),
            ) {
                if (primaryAction != null) {
                    AlertActionButton(action = primaryAction, tint = palette.text)
                }
                if (secondaryAction != null) {
                    AlertActionButton(action = secondaryAction, tint = palette.text)
                }
            }
        }
    }
}

// MARK: - Shared building blocks

@Composable
private fun SeverityIcon(
    severity: AlertSeverity,
    tint: Color,
    size: Dp,
    modifier: Modifier = Modifier,
) {
    Image(
        painter = alertSeverityIcon(severity),
        contentDescription = null,
        modifier = modifier
            .size(size)
            .clearAndSetSemantics { },
        colorFilter = ColorFilter.tint(tint),
    )
}

@Composable
private fun DescriptionText(text: String, tint: Color) {
    Text(
        text = text,
        // Per R9 — enforce Figma's body/large line-height (24sp). Also disable
        // includeFontPadding so the visual top of the first text line sits flush
        // with the Row's top edge. This is the Android equivalent of iOS's
        // HStack(alignment: .firstTextBaseline) — without it, Compose's default
        // extra leading above the first line causes the severity icon (Alignment.Top)
        // to appear above the text, not aligned with it.
        style = DS.fonts.body.large().copy(
            lineHeight = 24.sp,
            platformStyle = platformTextStyleWithoutFontPadding(),
        ),
        color = tint,
    )
}

/** Text-style button used inside the Alert action row. */
@Composable
private fun AlertActionButton(
    action: AlertAction,
    tint:   Color,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    // Per R7 — onClickLabel carries the outcome hint (defaults to the label
    // itself when no hint is supplied) so TalkBack announces
    // "<label>. Double tap to <hint>." on activation.
    val effectiveHint = action.hint ?: action.label
    Box(
        modifier = modifier
            .heightIn(min = DSConstantsButton.Height.standard)
            .defaultMinSize(minWidth = ACCESSIBILITY_TOUCH_TARGET_DP, minHeight = ACCESSIBILITY_TOUCH_TARGET_DP)
            .clickable(
                interactionSource = interactionSource,
                // Per platform-parity review — iOS's `.buttonStyle(.plain)`
                // and Web's MUI `ButtonBase` both show a pressed-state visual
                // by default; Android must too, so use the standard ripple
                // instead of suppressing indication entirely.
                indication = LocalIndication.current,
                onClickLabel = effectiveHint,
                role = Role.Button,
                onClick = {
                    componentLog("DS.Component.Alert", "action '${action.label}' tapped")
                    action.onClick()
                },
            )
            .semantics { contentDescription = action.label }
            .padding(vertical = DS.dimensions.Spaces.small)
            .wrapContentSize(Alignment.Center),
    ) {
        Text(
            text = action.label,
            style = DS.fonts.label.large(),
            color = tint,
        )
    }
}

/** Dismiss button. Hint defaults to "Dismisses the alert" per R7 — icon-only
 *  controls always carry an outcome hint — but both label and hint are
 *  configurable via [accessibilityLabel] / [accessibilityHint] so callers can
 *  override the wording. Icon size is passed in so the caller can scale it
 *  with the system font scale (per R6). */
@Composable
private fun AlertCloseButton(
    onClose: () -> Unit,
    tint:    Color,
    size:    Dp,
    modifier: Modifier = Modifier,
    accessibilityLabel: String = ALERT_CLOSE_LABEL,
    accessibilityHint:  String = ALERT_CLOSE_HINT,
) {
    val interactionSource = remember { MutableInteractionSource() }
    // Per R8 — anchor the visual glyph at the Box's top-end corner and let the
    // 48dp hit region extend inward (down-start). The caller places this Box at
    // the container's top-right corner via .padding(top, end).
    //
    // The pressed-state ripple, however, must read as centred on the glyph, not
    // on the (corner-anchored, inward-extending) 48dp hit box — otherwise it
    // renders down-start of the "x". So the ripple is decoupled from the
    // clickable: the 48dp Box stays the touch target with `indication = null`,
    // and an unbounded ripple sharing the same `interactionSource` is drawn on
    // the icon-sized inner Box, centred on the glyph. Its radius is the exact
    // distance from the glyph centre to the alert's edge (the `Spaces.small`
    // inset the caller applies, plus half the glyph), so the highlight reaches
    // the corner symmetrically without ever spilling past it at any text scale.
    val closeRippleRadius = DS.dimensions.Spaces.small + size / 2
    Box(
        modifier = modifier
            .defaultMinSize(minWidth = ACCESSIBILITY_TOUCH_TARGET_DP, minHeight = ACCESSIBILITY_TOUCH_TARGET_DP)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClickLabel = accessibilityHint,
                role = Role.Button,
                onClick = {
                    componentLog("DS.Component.Alert", "close tapped")
                    onClose()
                },
            )
            .semantics { contentDescription = accessibilityLabel },
        contentAlignment = Alignment.TopEnd,
    ) {
        Box(
            modifier = Modifier
                .size(size)
                .indication(
                    interactionSource = interactionSource,
                    indication = ripple(bounded = false, radius = closeRippleRadius),
                ),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                painter = DS.images.outlined.xmark(),
                contentDescription = null,
                modifier = Modifier.size(size),
                colorFilter = ColorFilter.tint(tint),
            )
        }
    }
}

/** Public label for the close button — surfaced from tests + showcase. */
internal const val ALERT_CLOSE_LABEL: String = "Close alert"

/** Public hint for the close button — surfaced from tests + showcase. */
internal const val ALERT_CLOSE_HINT: String = "Dismisses the alert"

/**
 * WCAG 2.5.5 / Material accessibility minimum touch target. Not a design token
 * — this is an OS-level accessibility baseline (the same 48dp Material uses in
 * `Modifier.minimumInteractiveComponentSize()`).
 */
private val ACCESSIBILITY_TOUCH_TARGET_DP = 48.dp

/**
 * Font-scale threshold at which the Alert reflows to the vertical
 * accessibility layout. `1.6f` matches iOS's `dynamicTypeSize.isAccessibilitySize`
 * (i.e. `.accessibility1` ~= 1.64x scale factor), so both platforms reflow at
 * the same semantic point — the moment the user has explicitly opted into
 * true accessibility text scaling. Per R6.
 */
private const val ACCESSIBILITY_FONT_SCALE_THRESHOLD: Float = 1.6f
