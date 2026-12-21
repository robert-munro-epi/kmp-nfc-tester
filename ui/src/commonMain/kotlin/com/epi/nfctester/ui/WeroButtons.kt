package com.epi.nfctester.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import com.agenticds.designsystem.components.DS
import com.agenticds.designsystem.components.button
import com.agenticds.designsystem.components.component
import com.agenticds.designsystem.components.button.ButtonImage
import com.agenticds.designsystem.components.button.DSButtonSize
import com.agenticds.designsystem.components.button.DSButtonStyle

// Wero design system buttons as used by the tester: small, sized to their label.

/** The main action of a screen or dialog (filled). */
@Composable
internal fun MainButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, icon: ImageVector? = null) =
    DS.component.button.primary(text, onClick, modifier, image(icon), DSButtonStyle.Filled, DSButtonSize.Small, enabled, hugsContent = true)

/** A secondary action next to a main one (outlined). */
@Composable
internal fun SecondButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) =
    DS.component.button.primary(text, onClick, modifier, ButtonImage.None, DSButtonStyle.Outlined, DSButtonSize.Small, enabled, hugsContent = true)

/** A low emphasis action: Cancel, Copy, Show (text only). */
@Composable
internal fun QuietButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) =
    DS.component.button.primary(text, onClick, modifier, ButtonImage.None, DSButtonStyle.Text, DSButtonSize.Small, enabled, hugsContent = true)

/** An action that loses data: Delete, Discard. */
@Composable
internal fun DangerButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) =
    DS.component.button.destructive(text, onClick, modifier, ButtonImage.None, DSButtonStyle.Filled, DSButtonSize.Small, enabled, hugsContent = true)

@Composable
private fun image(icon: ImageVector?): ButtonImage = icon?.let { ButtonImage.Leading(rememberVectorPainter(it)) } ?: ButtonImage.None
