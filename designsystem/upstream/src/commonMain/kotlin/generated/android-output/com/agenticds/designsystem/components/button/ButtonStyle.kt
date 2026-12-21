// Generated from Figma. Do not edit manually.
package com.agenticds.designsystem.components.button

/**
 * Visual treatment of the button surface. Orthogonal to [ButtonVariant] —
 * every variant supports all three styles.
 *
 * - [Filled]: solid background using the variant's action colour, contrasting
 *   label colour on top. High emphasis.
 * - [Outlined]: transparent background with a stroked border in the variant's
 *   action colour, and label in the variant's action colour. Medium emphasis.
 *   When pressed, the outlined style visually adopts a filled
 *   treatment per Figma spec.
 * - [Text]: transparent background, no border, label in the variant's action
 *   colour. Low emphasis.
 */
enum class DSButtonStyle { Filled, Outlined, Text }

/**
 * Button size, controlling the intrinsic height, horizontal padding, icon
 * dimension, label typography, and loading indicator size. Values mirror
 * Figma's four size variants exactly.
 *
 * - [ExtraSmall]: 32dp visual height, Label/Medium (14/20) typography, 16dp
 *   icon, 20dp spinner. Touch target expanded to 48dp (invisible).
 * - [Small]: 40dp visual height, Label/Large (16/24) typography, 16dp icon,
 *   24dp spinner. Touch target expanded to 48dp (invisible).
 * - [Medium] (default): 48dp visual height, Label/Large (16/24) typography,
 *   16dp icon, 32dp spinner.
 * - [Large]: 56dp visual height, Label/Large (16/24) typography, 24dp icon,
 *   32dp spinner.
 */
enum class DSButtonSize { ExtraSmall, Small, Medium, Large }

/**
 * Semantic variant — one per public factory on `DS.component.button`
 * ([Primary] → `.primary()`, [Emphasis] → `.emphasis()`, [Destructive] →
 * `.destructive()`). Callers never pass this directly.
 */
internal enum class ButtonVariant { Primary, Emphasis, Destructive }

/**
 * Runtime state the button is currently rendering at, resolved by the view
 * from the caller-supplied `enabled` / `loading` / `placeholder` flags plus
 * the runtime press state. Precedence: [Placeholder] > [Loading] >
 * [Disabled] > [Pressed] > [Enabled].
 */
internal enum class ButtonState { Enabled, Pressed, Loading, Disabled, Placeholder }
