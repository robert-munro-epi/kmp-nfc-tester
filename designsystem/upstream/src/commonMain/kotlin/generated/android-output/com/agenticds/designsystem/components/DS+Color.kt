// Generated from Figma. Do not edit manually.
package com.agenticds.designsystem.components

import com.agenticds.designsystem.tokens.DSColor
import com.agenticds.designsystem.tokens.DSColorPrimitive

/** Namespace object surfaced as `DS.color`. */
object DSColorNamespace {
    /**
     * Raw primitive colours.
     *
     * Internal use only — not part of the public Design System API; consumers
     * should prefer semantic accessors on `DS.color.*`.
     */
    val primitive = DSColorPrimitive

    val Action = DSColorActionNamespace
    val Alert = DSColorAlertNamespace
    val Border = DSColorBorderNamespace
    val Components = DSColorComponentsNamespace
    val Icon = DSColorIconNamespace
    val StatusIllustration = DSColor.StatusIllustration
    val Surface = DSColorSurfaceNamespace
    val Text = DSColorTextNamespace
    val Utilities = DSColorUtilitiesNamespace
}

object DSColorActionNamespace {
    val Destructive = DSColor.Action.Destructive
    val Emphasis = DSColor.Action.Emphasis
    val OnBrand = DSColor.Action.OnBrand
    val OnDark = DSColor.Action.OnDark
    val Primary = DSColor.Action.Primary
}

object DSColorAlertNamespace {
    val Error = DSColor.Alert.Error
    val Info = DSColor.Alert.Info
    val Success = DSColor.Alert.Success
    val Warning = DSColor.Alert.Warning
}

object DSColorBorderNamespace {
    val Default = DSColor.Border.Default
    val OnBrand = DSColor.Border.OnBrand
    val OnDark = DSColor.Border.OnDark
    val OnLight = DSColor.Border.OnLight
}

object DSColorComponentsNamespace {
    val Avatar = DSColorComponentsAvatarNamespace
    val CreditCard = DSColorComponentsCreditCardNamespace
    val Input = DSColorComponentsInputNamespace
    val LoadingIndicator = DSColorComponentsLoadingIndicatorNamespace
    val Switch = DSColor.Components.Switch
    val Tabs = DSColorComponentsTabsNamespace
}

object DSColorComponentsAvatarNamespace {
    val Fill = DSColor.Components.Avatar.Fill
}

object DSColorComponentsCreditCardNamespace {
    val Chip = DSColorComponentsCreditCardChipNamespace
}

object DSColorComponentsCreditCardChipNamespace {
    val Error = DSColor.Components.CreditCard.Chip.Error
}

object DSColorComponentsInputNamespace {
    val Filled = DSColor.Components.Input.Filled
    val Outlined = DSColor.Components.Input.Outlined
}

object DSColorComponentsLoadingIndicatorNamespace {
    val Emphasis = DSColor.Components.LoadingIndicator.Emphasis
    val Error = DSColor.Components.LoadingIndicator.Error
    val Primary = DSColor.Components.LoadingIndicator.Primary
}

object DSColorComponentsTabsNamespace {
    val Underline = DSColor.Components.Tabs.Underline
}

object DSColorIconNamespace {
    val Default = DSColor.Icon.Default
    val OnBrand = DSColor.Icon.OnBrand
    val OnDark = DSColor.Icon.OnDark
}

object DSColorSurfaceNamespace {
    val Brand = DSColor.Surface.Brand
    val Logo = DSColor.Surface.Logo
    val Neutral = DSColor.Surface.Neutral
    val Static = DSColor.Surface.Static
}

object DSColorTextNamespace {
    val Default = DSColor.Text.Default
    val OnBrand = DSColor.Text.OnBrand
    val OnDark = DSColor.Text.OnDark
}

object DSColorUtilitiesNamespace {
    val Elevation = DSColor.Utilities.Elevation
    val Skeleton = DSColor.Utilities.Skeleton
}

val DS.color get() = DSColorNamespace
