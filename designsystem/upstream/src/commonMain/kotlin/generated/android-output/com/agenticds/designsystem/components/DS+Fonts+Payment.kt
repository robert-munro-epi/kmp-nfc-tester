// Generated from Figma. Do not edit manually.

package com.agenticds.designsystem.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.text.TextStyle

/**
 * Composed text styles for the Payment section.
 *
 * Each function returns a Compose `TextStyle` combining the matching `DS.fonts` cut
 * with the matching `DS.fonts.size` accessor. Surfaced as
 * `DS.fonts.payment.<style>()`.
 */
object DSFontsPaymentNamespace {

    /** Payment/PAN — medium cut at DS.fonts.size.payment.pan (18sp). */
    @Composable
    fun pan(): TextStyle =
        DS.fonts.medium(DS.fonts.size.payment.pan)
}

/** Use as `DS.fonts.payment.pan()`. */
val DSFontsNamespace.payment get() = DSFontsPaymentNamespace
