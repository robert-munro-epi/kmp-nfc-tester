package com.epi.nfctester.emv

import kotlinx.datetime.LocalDateTime

/** Same fixed clock and random as tools/golden/generate_emv_golden.py. */
fun fixedTerminal(settings: TerminalSettings = TerminalSettings()) = TerminalData(
    settings = settings,
    clock = { LocalDateTime(2026, 12, 10, 14, 35, 7) },
    random = { n -> "11223344".hexToBytes().copyOf(n) },
)

fun h(hex: String): ByteArray = hex.hexToBytes()
