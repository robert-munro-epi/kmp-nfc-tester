package com.epi.nfctester.trace

import kotlinx.serialization.Serializable

/** Lines of the wallet app from the log of the phone under test during a run (07-trace-and-reports.md section 2.3). */
@Serializable
data class PhoneLog(
    /** For example "Xiaomi 14T Pro, Android 15". */
    val device: String,
    /** For example "adb logcat" or "idevicesyslog". */
    val source: String,
    val lines: List<PhoneLogLine> = emptyList(),
    /** Lines not kept; reports saved before every line was kept dropped stack frames and lines over a cap. */
    val dropped: Int = 0,
    /** Why the log is missing or incomplete. */
    val problems: List<String> = emptyList(),
) {
    /** What the wallet SDK decided, in short (see [WalletLog.summary]). */
    val summary: List<String> get() = WalletLog.summary(lines)

    /** Wallet states in which no scenario can be tested (see [WalletLog.alerts]). */
    val alerts: List<String> get() = WalletLog.alerts(lines)
}

/**
 * [phoneLog] set on the run. When its [PhoneLog.alerts] say the wallet could not pay at all, a PASS or FAIL becomes
 * INCONCLUSIVE: the wallet refused for its own reason, not because of what the scenario did.
 */
fun Run.withPhoneLog(log: PhoneLog?): Run {
    val blocked = log?.alerts.orEmpty().isNotEmpty() && (verdict == Verdict.PASS || verdict == Verdict.FAIL)
    return copy(phoneLog = log, verdict = if (blocked) Verdict.INCONCLUSIVE else verdict)
}

/** [t]: ms since the run start, as [TraceEntry.t]; the phone clock is corrected to ours where it can be measured. */
@Serializable
data class PhoneLogLine(val t: Double, val tag: String, val text: String, val level: String = "")

/** What to keep from the phone log and how to read it (07-trace-and-reports.md section 2.3). */
object WalletLog {
    /** Android application id of the wallet, or its start: every build (int, qa, debug) starts with it. */
    const val APP_ID = "eu.epicompany.wero.wallet"

    /**
     * The iPhone log names processes, not bundle ids. The wallet's executable is its product name: "wero", "wero INT",
     * "wero QA", "wero UAT", "wero DEV" (epi-mobile ios xcconfig); "Epi" for builds of the Xcode target name.
     */
    val IOS_PROCESSES = listOf("wero", "Epi")

    fun keepIos(process: String): Boolean = IOS_PROCESSES.any { process.startsWith(it, ignoreCase = true) }

    private val completed = Regex("""Transaction completed: (.+?), since""")
    private val incident = Regex("""Transaction incident: ([^,]+)""")
    private val authenticated = Regex("""Is authenticated\? (true|false)""")
    private val lastAuth = Regex("""Get last auth timestamp: \d+, (\d+) ms ago""")
    private val scanState = Regex("""scanState updated: (\w+)""")
    private val apdu = Regex("""processCommandApdu\(\) apdu: ([0-9A-Fa-f]+)""")
    private val iosSdk = Regex("""Idemia SDK nfc payment (.+)""")
    private val credentials = Regex("""remainingCredentialsCount: (\d+)""")
    private val depleted = Regex("""(Credentials depleted)""")
    private val replenished = Regex("""Replenishment result: is success (true|false)""")
    private val serverError = Regex("""(<-- [45]\d\d \S+)""")
    private val iosNfcError = Regex("""NFCHardwareManager .*?:\d+ (.+)$""")

    /** Key material that debug builds print: a key, kek, dek, iv or nonce name followed by 16 or more hex or base64 characters with a digit. */
    private val secret = Regex(
        """((?:key|kek|dek|iv|nonce|secret|cryptogram|token)[\w ]*?\W{1,4})([0-9A-Za-z+/=_-]{16,})""",
        RegexOption.IGNORE_CASE,
    )

    /** Hides key material in [text]: the first 4 characters stay so equal values can still be matched. */
    fun redact(text: String): String = secret.replace(text) { m ->
        val value = m.groupValues[2]
        if (value.none { it.isDigit() }) m.value else "${m.groupValues[1]}${value.take(4)}…(redacted)"
    }

    /** Every line of the run is kept, key material redacted (07-trace-and-reports.md section 2.3). */
    fun keep(lines: List<PhoneLogLine>): List<PhoneLogLine> = lines.map { it.copy(text = redact(it.text)) }

    /**
     * Errors that make the run useless as a test: the wallet has no payment credentials left (it answers GPO 6985 and
     * the app shows 'Card error' whatever the terminal sends), with why the refill failed when the log says.
     */
    fun alerts(lines: List<PhoneLogLine>): List<String> {
        val texts = lines.map { it.text }
        fun all(r: Regex) = texts.mapNotNull { r.find(it)?.groupValues?.get(1)?.trim() }
        val empty = all(depleted).isNotEmpty() || all(credentials).lastOrNull() == "0"
        if (!empty) return emptyList()
        val out = mutableListOf(
            "The wallet has no payment credentials left: it refuses every payment (GPO 6985, 'Card error'), so this run does not test the scenario. " +
                "Open the wallet online so it refills them, then run again.",
        )
        if ("false" in all(replenished)) {
            val errors = all(serverError).map { it.removePrefix("<-- ").substringBefore(' ') }.distinct()
            out += "The wallet could not refill them${if (errors.isEmpty()) "" else " (server answered ${errors.joinToString(", ")})"}: " +
                "raise it with the wallet team, and use another card or re-add the card meanwhile."
        }
        return out
    }

    /**
     * Facts from the wallet lines, for the results, the report and Compare: for example "SDK outcome: Transaction
     * Interrupted", "Authenticated: no (last 19.8 min before)", "Screen: InProgress → DeclinedNoOtherCards".
     */
    fun summary(lines: List<PhoneLogLine>): List<String> {
        val texts = lines.map { it.text }
        fun all(r: Regex) = texts.mapNotNull { r.find(it)?.groupValues?.get(1)?.trim() }
        val out = mutableListOf<String>()
        all(completed).takeIf { it.isNotEmpty() }?.let { out += "SDK outcome: ${it.joinToString(", then ")}" }
        all(iosSdk).takeIf { it.isNotEmpty() }?.let { out += "SDK: payment ${it.joinToString(", then ")}" }
        all(incident).distinct().forEach { out += "Incident: $it" }
        all(authenticated).lastOrNull()?.let { a ->
            val age = all(lastAuth).lastOrNull()?.toLongOrNull()?.let { ms -> " (last ${ms / 6_000 / 10.0} min before)" }.orEmpty()
            out += "Authenticated: ${if (a == "true") "yes" else "no"}$age"
        }
        all(depleted).firstOrNull()?.let { out += "Credentials depleted (payment keys used up: the wallet answers GPO 6985 until it replenishes online)" }
        all(credentials).lastOrNull()?.let { out += "Credentials left: $it" }
        if ("false" in all(replenished)) out += "Credentials refill failed"
        all(serverError).map { it.removePrefix("<-- ").substringBefore('?') }.distinct().forEach { out += "Server error: $it" }
        all(iosNfcError).distinct().forEach { out += "iPhone NFC: $it" }
        all(apdu).takeIf { it.isNotEmpty() }?.let { out += "Wallet received ${it.size} command(s), first ${it.first().take(14).uppercase()}" }
        val states = all(scanState).fold(listOf<String>()) { acc, s -> if (acc.lastOrNull() == s) acc else acc + s }
        if (states.isNotEmpty()) out += "Screen: ${states.joinToString(" → ")}"
        return out
    }
}
