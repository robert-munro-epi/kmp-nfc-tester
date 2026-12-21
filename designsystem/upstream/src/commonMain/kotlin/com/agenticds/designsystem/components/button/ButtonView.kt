// Adapted from generated Android output for Compose Multiplatform. Maintained manually.
package com.agenticds.designsystem.components.button

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.agenticds.designsystem.components.DS
import com.agenticds.designsystem.components.componentLog
import com.agenticds.designsystem.components.dimensions
import com.agenticds.designsystem.constants.DSConstantsButton
import com.agenticds.designsystem.constants.DSConstantsIcon

/**
 * Visual implementation of the `DS.component.button` factories. Internal to
 * the package — consumers use the public factory composables on
 * `DSComponentButtonNamespace`.
 *
 * Layout mirrors the Figma frame structure 1:1:
 * - Surface ([Box] with rounded background + optional stroked border), driven
 *   by [buttonPalette].
 * - Horizontal content row ([Row]) with resolved leading image, label, and
 *   trailing image; replaced by a centred spinner when `loading == true` and
 *   an empty rectangle when `placeholder == true`.
 *
 * All text-scaling dimensions (label font, icon size, spinner size, button
 * intrinsic min-height) route through the system font scale via
 * [LocalDensity.current.fontScale] per R6. Non-scaling values
 * (horizontal padding, corner radius, border width) stay in raw dp.
 */
@Composable
internal fun ButtonView(
    variant:            ButtonVariant,
    text:               String?,
    image:              ButtonImage,
    iconOnlyImage:      Painter?,
    style:              DSButtonStyle,
    size:               DSButtonSize,
    enabled:            Boolean,
    loading:            Boolean,
    placeholder:        Boolean,
    hugsContent:        Boolean,
    accessibilityLabel: String,
    accessibilityHint:  String?,
    onClick:            () -> Unit,
    modifier:           Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    // Empty-text normalisation.
    //
    // Text-factory calls (`primary`, `emphasis`, `destructive`) pass a
    // non-null `text` and a null `iconOnlyImage`. Icon-only factory calls
    // pass a null `text` and a populated `iconOnlyImage`, so this logic never
    // affects them — it only fires for text-factory calls whose caller
    // passed an empty string.
    //
    // - Empty text + `ButtonImage.None` is a programmer error: there is
    //   nothing for the button to display. Log it consistently on every
    //   platform and retain the existing empty fallback.
    // - Empty text + `Leading`/`Trailing` redirects to icon-only rendering
    //   using that image's painter, preserving `variant` (the caller's own
    //   variant/style/size are untouched — no call into a sibling `*Icon`
    //   factory is made).
    val isEmptyTextFallback = text != null && text.isEmpty()
    val hasInvalidEmptyContent = isEmptyTextFallback && image is ButtonImage.None
    LaunchedEffect(hasInvalidEmptyContent) {
        if (hasInvalidEmptyContent) {
            componentLog(
                "DS.Component.Button",
                "invalid usage: text must not be empty when image is ButtonImage.None",
            )
        }
    }
    val effectiveText: String? = if (isEmptyTextFallback) null else text
    val effectiveImage: ButtonImage = if (isEmptyTextFallback) ButtonImage.None else image
    val effectiveIconOnlyImage: Painter? = if (!isEmptyTextFallback) {
        iconOnlyImage
    } else {
        when (val img = image) {
            is ButtonImage.None -> null
            is ButtonImage.Leading  -> img.painter
            is ButtonImage.Trailing -> img.painter
        }
    }

    // Priority: placeholder > loading > !enabled > pressed > enabled.
    val state = resolveButtonState(
        enabled = enabled,
        loading = loading,
        placeholder = placeholder,
        isPressed = isPressed,
    )
    val palette = buttonPalette(variant = variant, style = style, state = state)
    val metrics = buttonMetrics(size = size)

    // R6 — every glyph-adjacent dimension scales with body-large text via
    // the system font scale. Base values still come from DS.constants (single
    // source of truth).
    val fontScale = LocalDensity.current.fontScale
    val scaledIconSize     = metrics.iconSize    * fontScale
    val scaledIconOnlySize = when (size) {
        DSButtonSize.ExtraSmall -> DSConstantsButton.IconOnlySize.extraSmall * fontScale
        DSButtonSize.Small      -> DSConstantsButton.IconOnlySize.small      * fontScale
        DSButtonSize.Medium     -> DSConstantsButton.IconOnlySize.medium     * fontScale
        DSButtonSize.Large      -> DSConstantsButton.IconOnlySize.large      * fontScale
    }
    val scaledSpinnerSize = metrics.spinnerSize * fontScale
    val scaledHeight      = metrics.visualHeight * fontScale

    val effectiveLabel = palette.label

    val isInteractive = enabled && !loading && !placeholder

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .then(if (!hugsContent) Modifier.fillMaxWidth() else Modifier)
            .defaultMinSize(
                minWidth  = if (effectiveIconOnlyImage != null) DSConstantsButton.TouchTarget.minimumDp else 0.dp,
                minHeight = DSConstantsButton.TouchTarget.minimumDp,
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = isInteractive,
                onClickLabel = accessibilityHint,
                role = Role.Button,
                onClick = {
                    componentLog(
                        "DS.Component.Button",
                        "${variant.name.lowercase()} ${style.name.lowercase()} ${size.name.lowercase()} tapped",
                    )
                    onClick()
                },
            )
            .semantics {
                contentDescription = accessibilityLabel
                role = Role.Button
                if (loading) {
                    stateDescription = "Loading"
                }
            },
    ) {
        // Inner surface — draws the visible button (background + border) at
        // the intrinsic `scaledHeight` for the current size. Separating this
        // from the outer touch-target Box lets extraSmall/small buttons keep
        // their 32/40dp visible surface while the outer Box still meets the
        // 48dp accessibility minimum.
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .then(if (!hugsContent) Modifier.fillMaxWidth() else Modifier)
                .heightIn(min = scaledHeight)
                .background(
                    color = palette.background,
                    shape = RoundedCornerShape(DS.dimensions.Radius.size4),
                )
                .border(
                    width = palette.borderWidth,
                    color = palette.border,
                    shape = RoundedCornerShape(DS.dimensions.Radius.size4),
                ),
        ) {
            SurfaceContent(
                text        = effectiveText,
                image       = effectiveImage,
                iconOnly    = effectiveIconOnlyImage,
                size        = size,
                loading     = loading,
                placeholder = placeholder,
                palette     = palette,
                iconSize    = scaledIconSize,
                iconOnlySize = scaledIconOnlySize,
                spinnerSize = scaledSpinnerSize,
                tint        = effectiveLabel,
            )
        }
    }
}

internal fun resolveButtonState(
    enabled: Boolean,
    loading: Boolean,
    placeholder: Boolean,
    isPressed: Boolean,
): ButtonState = when {
    placeholder -> ButtonState.Placeholder
    loading -> ButtonState.Loading
    !enabled -> ButtonState.Disabled
    isPressed -> ButtonState.Pressed
    else -> ButtonState.Enabled
}

@Composable
private fun SurfaceContent(
    text:        String?,
    image:       ButtonImage,
    iconOnly:    Painter?,
    size:        DSButtonSize,
    loading:     Boolean,
    placeholder: Boolean,
    palette:     ButtonPalette,
    iconSize:    Dp,
    iconOnlySize: Dp,
    spinnerSize: Dp,
    tint:        Color,
) {
    when {
        placeholder -> {
            // Placeholder — the surface fill is enough; content stays empty.
        }
        loading -> {
            CircularProgressIndicator(
                modifier = Modifier
                    .padding(horizontal = DS.dimensions.Spaces.medium)
                    .size(spinnerSize)
                    .semantics { contentDescription = "" },
                color = tint,
                strokeWidth = DS.dimensions.LayoutStrokeWidth.thick,
                trackColor = palette.spinnerStart,
            )
        }
        iconOnly != null -> {
            Row(
                modifier = Modifier.padding(horizontal = DS.dimensions.Spaces.medium),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ButtonIconImage(painter = iconOnly, tint = tint, size = iconOnlySize)
            }
        }
        else -> {
            Row(
                modifier = Modifier.padding(horizontal = DS.dimensions.Spaces.medium),
                horizontalArrangement = Arrangement.spacedBy(DS.dimensions.Spaces.small),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                when (image) {
                    is ButtonImage.Leading  -> ButtonIconImage(painter = image.painter, tint = tint, size = iconSize)
                    is ButtonImage.Trailing -> Unit
                    is ButtonImage.None     -> Unit
                }
                if (text != null) {
                    Text(
                        text = text,
                        style = buttonTextStyle(size),
                        color = tint,
                        textAlign = when (image) {
                            is ButtonImage.Leading  -> TextAlign.Start
                            is ButtonImage.Trailing -> TextAlign.End
                            is ButtonImage.None     -> TextAlign.Center
                        },
                    )
                }
                when (image) {
                    is ButtonImage.Trailing -> ButtonIconImage(painter = image.painter, tint = tint, size = iconSize)
                    is ButtonImage.Leading  -> Unit
                    is ButtonImage.None     -> Unit
                }
            }
        }
    }
}

@Composable
private fun ButtonIconImage(painter: Painter, tint: Color, size: Dp) {
    Image(
        painter = painter,
        contentDescription = null,
        modifier = Modifier.size(size),
        colorFilter = ColorFilter.tint(tint),
    )
}
