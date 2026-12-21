// Generated from Figma. Do not edit manually.
package com.agenticds.designsystem.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.Painter
import com.agenticds.designsystem.components.button.ButtonImage
import com.agenticds.designsystem.components.button.ButtonVariant
import com.agenticds.designsystem.components.button.ButtonView
import com.agenticds.designsystem.components.button.DSButtonSize
import com.agenticds.designsystem.components.button.DSButtonStyle

/**
 * Public accessors for the Button component. Surfaced as
 * `DS.component.button.<variant>(...)` for text buttons and
 * `DS.component.button.<variant>Icon(...)` for icon-only buttons.
 *
 * Every factory shares the same parameter set (see [primary]); variant-specific
 * factories differ only in the palette they resolve to. Icon-only factories
 * drop the `text` + `image` parameters and require a single `image` painter
 * plus a `contentDescription` for accessibility.
 */
object DSComponentButtonNamespace {

    // ==============================================================
    // Text-button factories
    // ==============================================================

    /**
     * Primary button — highest-emphasis action on the screen. Use for the
     * single most important call to action per screen.
     *
     * @param text                 Button label; announced verbatim by TalkBack.
     * @param onClick              Invoked when the button is tapped.
     * @param modifier             Optional modifier applied to the root.
     * @param image                Optional accompanying image and its placement.
     *                             Defaults to [ButtonImage.None].
     * @param style                Visual treatment. Defaults to [DSButtonStyle.Filled].
     * @param size                 Height + typography variant. Defaults to [DSButtonSize.Medium].
     * @param enabled              Whether the button responds to taps. Defaults to `true`.
     * @param loading              Whether the button shows a loading spinner instead of its
     *                             label. Non-interactive while `true`. Defaults to `false`.
     * @param placeholder          Whether the button renders as a skeleton placeholder.
     *                             Defaults to `false`.
     * @param contentDescription   TalkBack description. Defaults to `text` when `null`.
     * @param accessibilityHint    TalkBack `onClickLabel` describing the outcome (per R7).
     *                             Omit when `text` is self-explanatory. Defaults to `null`.
     */
    @Composable
    fun primary(
        text:               String,
        onClick:            () -> Unit,
        modifier:           Modifier = Modifier,
        image:              ButtonImage = ButtonImage.None,
        style:              DSButtonStyle = DSButtonStyle.Filled,
        size:               DSButtonSize = DSButtonSize.Medium,
        enabled:            Boolean = true,
        loading:            Boolean = false,
        placeholder:        Boolean = false,
        hugsContent:        Boolean = false,
        contentDescription: String? = null,
        accessibilityHint:  String? = null,
    ) {
        ButtonView(
            variant            = ButtonVariant.Primary,
            text               = text,
            image              = image,
            iconOnlyImage      = null,
            style              = style,
            size               = size,
            enabled            = enabled,
            loading            = loading,
            placeholder        = placeholder,
            hugsContent        = hugsContent,
            accessibilityLabel = contentDescription ?: text,
            accessibilityHint  = accessibilityHint,
            onClick            = onClick,
            modifier           = modifier,
        )
    }

    /**
     * Emphasis button — reserved for dark surfaces per Figma component note
     * ("Emphasis variant should only be used on surface/static/dark").
     *
     * See [primary] for the parameter list.
     */
    @Composable
    fun emphasis(
        text:               String,
        onClick:            () -> Unit,
        modifier:           Modifier = Modifier,
        image:              ButtonImage = ButtonImage.None,
        style:              DSButtonStyle = DSButtonStyle.Filled,
        size:               DSButtonSize = DSButtonSize.Medium,
        enabled:            Boolean = true,
        loading:            Boolean = false,
        placeholder:        Boolean = false,
        hugsContent:        Boolean = false,
        contentDescription: String? = null,
        accessibilityHint:  String? = null,
    ) {
        ButtonView(
            variant            = ButtonVariant.Emphasis,
            text               = text,
            image              = image,
            iconOnlyImage      = null,
            style              = style,
            size               = size,
            enabled            = enabled,
            loading            = loading,
            placeholder        = placeholder,
            hugsContent        = hugsContent,
            accessibilityLabel = contentDescription ?: text,
            accessibilityHint  = accessibilityHint,
            onClick            = onClick,
            modifier           = modifier,
        )
    }

    /**
     * Destructive button — action with irreversible or destructive
     * consequences (e.g. "Delete account").
     *
     * See [primary] for the parameter list.
     */
    @Composable
    fun destructive(
        text:               String,
        onClick:            () -> Unit,
        modifier:           Modifier = Modifier,
        image:              ButtonImage = ButtonImage.None,
        style:              DSButtonStyle = DSButtonStyle.Filled,
        size:               DSButtonSize = DSButtonSize.Medium,
        enabled:            Boolean = true,
        loading:            Boolean = false,
        placeholder:        Boolean = false,
        hugsContent:        Boolean = false,
        contentDescription: String? = null,
        accessibilityHint:  String? = null,
    ) {
        ButtonView(
            variant            = ButtonVariant.Destructive,
            text               = text,
            image              = image,
            iconOnlyImage      = null,
            style              = style,
            size               = size,
            enabled            = enabled,
            loading            = loading,
            placeholder        = placeholder,
            hugsContent        = hugsContent,
            accessibilityLabel = contentDescription ?: text,
            accessibilityHint  = accessibilityHint,
            onClick            = onClick,
            modifier           = modifier,
        )
    }

    // ==============================================================
    // Icon-only factories
    // ==============================================================

    /**
     * Icon-only Primary button — square button with a single centred image
     * and no text. `contentDescription` is required since there is no visible
     * label to fall back on.
     *
     * @param image                The centred image; should come from
     *                             `DS.images.<category>.<icon>()`.
     * @param contentDescription   **Required.** TalkBack label describing the
     *                             action (e.g. `"Close"`, `"Add to cart"`).
     * @param onClick              Invoked when the button is tapped.
     * @param modifier             Optional modifier applied to the root.
     * @param style                Visual treatment. Defaults to [DSButtonStyle.Filled].
     * @param size                 Square dimension + icon size. Defaults to [DSButtonSize.Medium].
     * @param enabled              Whether the button responds to taps. Defaults to `true`.
     * @param loading              Whether the button shows a loading spinner. Defaults to `false`.
     * @param placeholder          Whether the button renders as a skeleton placeholder.
     *                             Defaults to `false`.
     * @param accessibilityHint    Optional TalkBack `onClickLabel` describing the outcome.
     *                             **Recommended** for icon-only buttons per R7 since the
     *                             icon glyph rarely conveys the outcome unambiguously
     *                             (e.g. ✕ icon with hint `"Dismisses the dialog"`).
     *                             Defaults to `null`.
     */
    @Composable
    fun primaryIcon(
        image:               Painter,
        contentDescription:  String,
        onClick:             () -> Unit,
        modifier:            Modifier = Modifier,
        style:               DSButtonStyle = DSButtonStyle.Filled,
        size:                DSButtonSize = DSButtonSize.Medium,
        enabled:             Boolean = true,
        loading:             Boolean = false,
        placeholder:         Boolean = false,
        hugsContent:         Boolean = false,
        accessibilityHint:   String? = null,
    ) {
        ButtonView(
            variant            = ButtonVariant.Primary,
            text               = null,
            image              = ButtonImage.None,
            iconOnlyImage      = image,
            style              = style,
            size               = size,
            enabled            = enabled,
            loading            = loading,
            placeholder        = placeholder,
            hugsContent        = hugsContent,
            accessibilityLabel = contentDescription,
            accessibilityHint  = accessibilityHint,
            onClick            = onClick,
            modifier           = modifier,
        )
    }

    /** Icon-only Emphasis button — see [primaryIcon]. Uses the Emphasis palette. */
    @Composable
    fun emphasisIcon(
        image:               Painter,
        contentDescription:  String,
        onClick:             () -> Unit,
        modifier:            Modifier = Modifier,
        style:               DSButtonStyle = DSButtonStyle.Filled,
        size:                DSButtonSize = DSButtonSize.Medium,
        enabled:             Boolean = true,
        loading:             Boolean = false,
        placeholder:         Boolean = false,
        hugsContent:         Boolean = false,
        accessibilityHint:   String? = null,
    ) {
        ButtonView(
            variant            = ButtonVariant.Emphasis,
            text               = null,
            image              = ButtonImage.None,
            iconOnlyImage      = image,
            style              = style,
            size               = size,
            enabled            = enabled,
            loading            = loading,
            placeholder        = placeholder,
            hugsContent        = hugsContent,
            accessibilityLabel = contentDescription,
            accessibilityHint  = accessibilityHint,
            onClick            = onClick,
            modifier           = modifier,
        )
    }

    /** Icon-only Destructive button — see [primaryIcon]. Uses the Destructive palette. */
    @Composable
    fun destructiveIcon(
        image:               Painter,
        contentDescription:  String,
        onClick:             () -> Unit,
        modifier:            Modifier = Modifier,
        style:               DSButtonStyle = DSButtonStyle.Filled,
        size:                DSButtonSize = DSButtonSize.Medium,
        enabled:             Boolean = true,
        loading:             Boolean = false,
        placeholder:         Boolean = false,
        hugsContent:         Boolean = false,
        accessibilityHint:   String? = null,
    ) {
        ButtonView(
            variant            = ButtonVariant.Destructive,
            text               = null,
            image              = ButtonImage.None,
            iconOnlyImage      = image,
            style              = style,
            size               = size,
            enabled            = enabled,
            loading            = loading,
            placeholder        = placeholder,
            hugsContent        = hugsContent,
            accessibilityLabel = contentDescription,
            accessibilityHint  = accessibilityHint,
            onClick            = onClick,
            modifier           = modifier,
        )
    }
}

/** Use as `DS.component.button.primary(text = "…", onClick = { … })`. */
val DSComponentNamespace.button get() = DSComponentButtonNamespace
