// Generated from Figma. Do not edit manually.
package com.agenticds.designsystem.components.alert

/**
 * Label + callback pair used by `DS.component.alert` factories. Callers omit an
 * action entirely (pass `null`) when the corresponding button should not render.
 *
 * @property label   Button label rendered inside the Alert action bar. Announced by TalkBack.
 * @property hint    Optional accessibility hint describing the *outcome* of the action.
 *                   Surfaced to TalkBack via `Modifier.clickable(onClickLabel = hint)`
 *                   so the announcement reads "<label>. Double tap to <hint>."
 *                   Use for labels that are not self-explanatory (e.g. label `"Retry"`
 *                   → hint `"Attempts the failed request again"`). Leave `null` when
 *                   the label alone conveys the outcome.
 * @property onClick Callback invoked when the button is tapped.
 */
data class AlertAction(
    val label: String,
    val hint: String? = null,
    val onClick: () -> Unit,
)
