package com.epi.nfctester.scenario

import com.epi.nfctester.transport.Capability

/** A transport capability the scenario needs, derived from its content (05-scenario-format.md section 9). */
data class RequiredCapability(val capability: Capability, val optional: Boolean, val reason: String)

fun Scenario.requiredCapabilities(): List<RequiredCapability> {
    val found = mutableListOf<RequiredCapability>()
    for (tap in taps) {
        found += RequiredCapability(Capability.TRANSMIT, false, "sends commands")
        if (tap.end == TapEnd.LIFT) found += RequiredCapability(Capability.PRESENCE_WITHOUT_APDU, true, "lift detection without commands")
        if (tap.end == TapEnd.LIFT && tap.fallback == TapFallback.FIELD_CYCLE) {
            found += RequiredCapability(Capability.FIELD_CONTROL, true, "field cycle if the phone stays")
        }
        if (tap.steps.any { it.op == StepOp.FIELD_OFF }) found += RequiredCapability(Capability.FIELD_CONTROL, false, "field_off step")
    }
    return found.groupBy { it.capability }.map { (_, list) -> list.firstOrNull { !it.optional } ?: list.first() }
}
