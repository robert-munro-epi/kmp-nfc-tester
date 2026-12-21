// Generated from Figma. Do not edit manually.
package com.agenticds.designsystem.components

import com.agenticds.designsystem.constants.DSConstantsIcon
import com.agenticds.designsystem.constants.DSConstantsButton

/**
 * Component-scoped design constants that do not yet have a first-class Figma
 * variable (design team flagged). Populated by `ds-sync-component` as new
 * components need them.
 *
 * Surfaced as `DS.constants.icon.small`, `DS.constants.button.Height.standard`, etc.
 */
object DSConstantsNamespace {
    val icon = DSConstantsIcon
    val button = DSConstantsButton
}

val DS.constants get() = DSConstantsNamespace
