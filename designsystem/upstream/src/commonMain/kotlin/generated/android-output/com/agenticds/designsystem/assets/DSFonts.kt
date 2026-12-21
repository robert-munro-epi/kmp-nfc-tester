// Generated from Figma. Do not edit manually.

package com.agenticds.designsystem.assets

import androidx.compose.runtime.Composable
import org.jetbrains.compose.resources.Font

import com.agenticds.designsystem.generated.resources.Res
import com.agenticds.designsystem.generated.resources.gt_walsheim_wero_bold
import com.agenticds.designsystem.generated.resources.gt_walsheim_wero_bold_oblique
import com.agenticds.designsystem.generated.resources.gt_walsheim_wero_condensed_regular
import com.agenticds.designsystem.generated.resources.gt_walsheim_wero_extra_bold
import com.agenticds.designsystem.generated.resources.gt_walsheim_wero_extra_bold_oblique
import com.agenticds.designsystem.generated.resources.gt_walsheim_wero_medium
import com.agenticds.designsystem.generated.resources.gt_walsheim_wero_medium_oblique
import com.agenticds.designsystem.generated.resources.gt_walsheim_wero_regular
import com.agenticds.designsystem.generated.resources.gt_walsheim_wero_regular_oblique
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight

/** GTWalsheimWero font family (normal stretch only — Compose FontFamily cannot mix stretches). */
val GTWalsheimWeroFontFamily: FontFamily
    @Composable get() = FontFamily(
    Font(Res.font.gt_walsheim_wero_regular, FontWeight.Normal, FontStyle.Normal),
    Font(Res.font.gt_walsheim_wero_regular_oblique, FontWeight.Normal, FontStyle.Italic),
    Font(Res.font.gt_walsheim_wero_medium, FontWeight.Medium, FontStyle.Normal),
    Font(Res.font.gt_walsheim_wero_medium_oblique, FontWeight.Medium, FontStyle.Italic),
    Font(Res.font.gt_walsheim_wero_bold, FontWeight.Bold, FontStyle.Normal),
    Font(Res.font.gt_walsheim_wero_bold_oblique, FontWeight.Bold, FontStyle.Italic),
    Font(Res.font.gt_walsheim_wero_extra_bold, FontWeight.ExtraBold, FontStyle.Normal),
    Font(Res.font.gt_walsheim_wero_extra_bold_oblique, FontWeight.ExtraBold, FontStyle.Italic),
)

/** GTWalsheimWero font family — condensed stretch. */
val GTWalsheimWeroCondensedFontFamily: FontFamily
    @Composable get() = FontFamily(
    Font(Res.font.gt_walsheim_wero_condensed_regular, FontWeight.Normal, FontStyle.Normal),
)
