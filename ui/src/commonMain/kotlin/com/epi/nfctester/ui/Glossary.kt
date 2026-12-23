package com.epi.nfctester.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.PopupProperties
import com.epi.nfctester.emv.Dol
import com.epi.nfctester.emv.Tlv
import com.epi.nfctester.emv.TlvParser
import com.epi.nfctester.emv.hexToBytes
import com.epi.nfctester.scenario.MessageItem
import com.epi.nfctester.scenario.Scenario
import com.epi.nfctester.scenario.TapItem
import com.epi.nfctester.scenario.WaitItem
import com.epi.nfctester.trace.Run
import com.epi.nfctester.trace.SessionJson
import com.epi.nfctester.trace.TraceEntry
import kotlinx.serialization.builtins.ListSerializer

/** One entry: the short form as seen in the app, what it stands for, and what it means here. */
internal data class GlossaryTerm(val term: String, val stands: String, val meaning: String, val group: String)

private const val COMMANDS = "EMV commands and answers"
private const val DATA = "EMV data and tags"
private const val SECURITY = "Cryptograms and checks"
private const val HARDWARE = "NFC and hardware"
private const val EPI = "Epi and Wero"
private const val APP = "This app"

internal val GLOSSARY: List<GlossaryTerm> = listOf(
    GlossaryTerm("APDU", "Application Protocol Data Unit", "One message between terminal and phone: a command (C-APDU) and its response (R-APDU).", COMMANDS),
    GlossaryTerm("C-APDU / R-APDU", "Command / Response APDU", "The terminal's command (CLA INS P1 P2 Lc data Le) and the phone's answer (data + SW).", COMMANDS),
    GlossaryTerm("CLA, INS, P1, P2", "Class, Instruction, Parameters 1 and 2", "The 4 header bytes of a command. INS says which command (A4 SELECT, A8 GPO, B2 READ RECORD, AE GENERATE AC).", COMMANDS),
    GlossaryTerm("Lc / Le", "Length of command data / Length expected", "Byte counts in a command. Le 00 means \"send everything you have\".", COMMANDS),
    GlossaryTerm("SW, SW1 SW2", "Status Word", "The last 2 bytes of every answer. 9000 = OK. 6985 = conditions of use not satisfied. 6A82 = not found. 61XX / 6CXX = more data or wrong length.", COMMANDS),
    GlossaryTerm("SELECT", "SELECT (INS A4)", "Chooses an application by name: first the PPSE, then the payment AID.", COMMANDS),
    GlossaryTerm("PPSE", "Proximity Payment System Environment", "The directory \"2PAY.SYS.DDF01\" selected first; its answer lists the payment AIDs the phone offers.", COMMANDS),
    GlossaryTerm("GPO", "GET PROCESSING OPTIONS (INS A8)", "Starts the transaction. The terminal sends PDOL data; the phone answers with AIP and AFL (and, for Epi, C5).", COMMANDS),
    GlossaryTerm("READ RECORD", "READ RECORD (INS B2)", "Reads the card data records listed in the AFL (PAN, expiry, CDOL1, certificates).", COMMANDS),
    GlossaryTerm("GENERATE AC, GAC", "GENERATE Application Cryptogram (INS AE)", "Asks the phone to decide and sign: P1 80 asks for an ARQC, 90 for an ARQC with CDA, 40 for a TC, 00 for an AAC.", COMMANDS),
    GlossaryTerm("FCI", "File Control Information", "The answer to SELECT (tag 6F): application label, priority, PDOL.", COMMANDS),

    GlossaryTerm("TLV", "Tag Length Value", "How EMV data is encoded: a tag (1 to 3 bytes), a length, then the value; values can nest.", DATA),
    GlossaryTerm("AID", "Application Identifier (tag 4F)", "Names a payment application, e.g. A0000000041010. Starts with the RID.", DATA),
    GlossaryTerm("RID", "Registered Application Provider Identifier", "The first 5 bytes of an AID, owned by a scheme.", DATA),
    GlossaryTerm("AIP", "Application Interchange Profile (tag 82)", "2 bytes of what the card supports, e.g. 0B80: CDCVM, terminal risk management, CDA.", DATA),
    GlossaryTerm("AFL", "Application File Locator (tag 94)", "Which records to read: SFI, first and last record.", DATA),
    GlossaryTerm("SFI", "Short File Identifier", "A file number in the AFL used by READ RECORD.", DATA),
    GlossaryTerm("DOL", "Data Object List", "A list of tags and lengths the phone wants the terminal to send, in order, values only.", DATA),
    GlossaryTerm("PDOL", "Processing Options DOL (tag 9F38)", "What the terminal sends in GPO (amount, TTQ, country, UN...).", DATA),
    GlossaryTerm("CDOL1 / CDOL2", "Card Risk Management DOL 1 / 2 (8C / 8D)", "What the terminal sends in the first / second GENERATE AC.", DATA),
    GlossaryTerm("PAN", "Primary Account Number (tag 5A)", "The card number. Masked in reports except the last 4 digits.", DATA),
    GlossaryTerm("ATC", "Application Transaction Counter (tag 9F36)", "Counts transactions on the phone; goes up by one each GENERATE AC.", DATA),
    GlossaryTerm("UN", "Unpredictable Number (tag 9F37)", "4 random bytes from the terminal, signed into the cryptogram. Changes every run.", DATA),
    GlossaryTerm("TTQ", "Terminal Transaction Qualifiers (tag 9F66)", "What the terminal supports (contactless EMV, online, CVMs).", DATA),
    GlossaryTerm("CTQ", "Card Transaction Qualifiers (tag 9F6C)", "What the card wants from the terminal (e.g. CVM required).", DATA),
    GlossaryTerm("9F02 / 9F03", "Amount Authorised / Amount Other", "The amount in minor units (cents), 6 bytes BCD.", DATA),
    GlossaryTerm("9F1A / 5F2A", "Terminal Country Code / Transaction Currency Code", "ISO 3166 and 4217 numbers, e.g. 0250 France, 0978 euro.", DATA),
    GlossaryTerm("9A / 9C / 9F21", "Transaction Date / Type / Time", "YYMMDD, 00 = purchase, HHMMSS.", DATA),
    GlossaryTerm("9F35", "Terminal Type", "e.g. 22 = attended merchant, offline with online capability; 21 = online only.", DATA),
    GlossaryTerm("9F4E", "Merchant Name and Location", "Free text sent in CDOL1.", DATA),

    GlossaryTerm("AC", "Application Cryptogram (tag 9F26)", "An 8-byte MAC made by the phone over the transaction data; the issuer checks it.", SECURITY),
    GlossaryTerm("ARQC", "Authorisation Request Cryptogram", "The phone says: go online to the issuer. The normal answer for a successful tap.", SECURITY),
    GlossaryTerm("TC", "Transaction Certificate", "The phone approves offline.", SECURITY),
    GlossaryTerm("AAC", "Application Authentication Cryptogram", "The phone declines.", SECURITY),
    GlossaryTerm("CID", "Cryptogram Information Data (tag 9F27)", "Which cryptogram came back: 80 ARQC, 40 TC, 00 AAC.", SECURITY),
    GlossaryTerm("IAD", "Issuer Application Data (tag 9F10)", "Issuer-specific data next to the cryptogram, including the CVR.", SECURITY),
    GlossaryTerm("CVR", "Card Verification Results", "The card's own flags inside the IAD (why it decided what it did).", SECURITY),
    GlossaryTerm("CVM", "Cardholder Verification Method", "How the payer proved who they are: PIN, signature, none, or on the device (CDCVM).", SECURITY),
    GlossaryTerm("CDCVM", "Consumer Device CVM", "Verification on the phone itself (Face ID, fingerprint, passcode) before or during the tap.", SECURITY),
    GlossaryTerm("9F34", "CVM Results", "Which CVM the terminal performed and the outcome; sent in CDOL1.", SECURITY),
    GlossaryTerm("TVR", "Terminal Verification Results (tag 95)", "5 bytes of terminal-side check flags; 0000000000 = nothing failed.", SECURITY),
    GlossaryTerm("TSI", "Transaction Status Information (tag 9B)", "Which steps the terminal performed.", SECURITY),
    GlossaryTerm("ODA", "Offline Data Authentication", "The terminal checks the card's signature with certificates: SDA, DDA or CDA.", SECURITY),
    GlossaryTerm("SDA / DDA / CDA", "Static / Dynamic / Combined Data Authentication", "ODA kinds. CDA signs the cryptogram too; the terminal asks for it with GENERATE AC P1 90.", SECURITY),
    GlossaryTerm("IAC / TAC", "Issuer / Terminal Action Codes", "Rules that turn TVR bits into decline / online / approve.", SECURITY),

    GlossaryTerm("NFC", "Near Field Communication", "13.56 MHz radio used for contactless payments, range a few cm.", HARDWARE),
    GlossaryTerm("ISO-DEP", "ISO/IEC 14443-4", "The NFC protocol that carries APDUs.", HARDWARE),
    GlossaryTerm("ATR / ATS", "Answer To Reset / Answer To Select", "The first bytes a card or phone sends when it enters the field.", HARDWARE),
    GlossaryTerm("PC/SC", "Personal Computer / Smart Card", "The desktop smart card reader API (javax.smartcardio on the JVM).", HARDWARE),
    GlossaryTerm("ACR122U", "ACS ACR122U", "The USB NFC reader used on desktop.", HARDWARE),
    GlossaryTerm("Reader mode", "Android NFC reader mode", "How the Android tester acts as the terminal using its own NFC antenna.", HARDWARE),
    GlossaryTerm("HCE", "Host Card Emulation", "How an Android wallet acts as a card over NFC.", HARDWARE),
    GlossaryTerm("adb", "Android Debug Bridge", "USB link used for phone screenshots and finding camera phones.", HARDWARE),
    GlossaryTerm("Lift", "Phone lifted from the reader", "The phone leaves the field; some scenarios ask for a lift and a second tap.", HARDWARE),

    GlossaryTerm("Epi", "European Payments Initiative", "The company behind Wero.", EPI),
    GlossaryTerm("Wero", "Wero wallet", "The wallet app under test on the phone (iPhone or Android).", EPI),
    GlossaryTerm("C5", "Epi proprietary tag in the GPO answer", "Wallet state: 85 = ready to pay, 00 = locked / needs action. Meaning not yet confirmed by the wallet team.", EPI),
    GlossaryTerm("WAR", "Wallet Action Required", "The wallet needs the user (e.g. unlock, Face ID) before it pays; seen as C5 00, GENERATE AC 6985 or an AAC.", EPI),
    GlossaryTerm("INT / UAT / PROD", "Environments", "Integration, user acceptance and production backends the app build talks to.", EPI),

    GlossaryTerm("EMV", "Europay, Mastercard, Visa", "The chip payment standard; EMVCo maintains the books in docs/.", APP),
    GlossaryTerm("Scenario", "A test script", "A sequence of commands, waits, questions and expected answers (specs/05).", APP),
    GlossaryTerm("Run", "One scenario execution", "Its timeline, answers, problems and snapshots; saved into a report.", APP),
    GlossaryTerm("Report", "A test session file", "Runs plus the under test details (tester, phone, OS, build, environment).", APP),
    GlossaryTerm("Deviation", "Answer not as expected", "An answer that does not match the scenario; Break on deviation pauses there.", APP),
    GlossaryTerm("Auto / Step / Breakpoints", "Run modes", "Run straight through, pause before each command, or pause at marked steps.", APP),
    GlossaryTerm("Snapshot", "Picture or state kept in a run", "Run state, tester app screen, phone screenshot or camera phone photo.", APP),
    GlossaryTerm("Console", "Manual APDU console", "Send hand-typed commands to the phone, alone or inside a paused run.", APP),
    GlossaryTerm("Parity", "Same result as the Python tool", "Same commands, bytes and verdicts for the same phone and build.", APP),
    GlossaryTerm("Variance", "Difference between phones", "Different answers between iPhone and Android for the same scenario.", APP),
    GlossaryTerm("KMP / CMP", "Kotlin / Compose Multiplatform", "How this app runs on desktop and Android from one codebase.", APP),
)

internal fun glossaryMatches(query: String): List<GlossaryTerm> {
    val q = query.trim()
    if (q.isEmpty()) return GLOSSARY
    return GLOSSARY.filter { listOf(it.term, it.stands, it.meaning).any { s -> s.contains(q, ignoreCase = true) } }
        .sortedBy { if (it.term.contains(q, ignoreCase = true)) 0 else 1 }
}

private val STANDS_TAGS = Regex("\\((?:tag )?([0-9A-F]{2,4}(?: / [0-9A-F]{2,4})*)\\)")

/** The spellings of a term ("SDA / DDA / CDA" has three), plus its tags ("TTQ" is also 9F66). */
private fun GlossaryTerm.aliases(): List<String> =
    (term.split(" / ", ", ") + STANDS_TAGS.findAll(stands).flatMap { it.groupValues[1].split(" / ") })
        .map { it.trim() }.filter { it.isNotEmpty() }

/** Acronyms, command names and tags: no lower case letters (plus adb). Words like "Run" would match every page. */
private fun isAcronym(alias: String) = alias == "adb" || alias.none { it.isLowerCase() }

private val PAGE_PATTERNS: List<Pair<GlossaryTerm, List<Regex>>> by lazy {
    GLOSSARY.map { t -> t to t.aliases().filter(::isAcronym).map { Regex("(?<![A-Za-z0-9])${Regex.escape(it)}(?![A-Za-z0-9])") } }
        .filter { it.second.isNotEmpty() }
}

/** Glossary acronyms found in [text], in the order they first appear. Case sensitive, whole words only. */
internal fun glossaryOnPage(text: String): List<GlossaryTerm> {
    if (text.isBlank()) return emptyList()
    return PAGE_PATTERNS.mapNotNull { (t, patterns) -> patterns.mapNotNull { it.find(text)?.range?.first }.minOrNull()?.let { t to it } }
        .sortedBy { it.second }
        .map { it.first }
}

/** What a scenario shows: title, texts and step labels. */
internal fun scenarioPageText(s: Scenario): String = buildList {
    add(s.title); add(s.summary); s.notes?.let(::add); addAll(s.instructions)
    s.flow.forEach { item ->
        when (item) {
            is TapItem -> { item.label?.let(::add); item.prompt?.let(::add); item.steps.forEach { add(it.displayLabel); it.message?.let(::add) } }
            is WaitItem -> { item.label?.let(::add); item.message?.let(::add) }
            is MessageItem -> add(item.text)
        }
    }
}.joinToString("\n")

internal fun eventsPageText(events: List<TraceEntry>): String =
    withTags(SessionJson.json.encodeToString(ListSerializer(TraceEntry.serializer()), events))

internal fun runPageText(run: Run): String = withTags(SessionJson.json.encodeToString(Run.serializer(), run))

private val RESPONSE = Regex("\"response\"\\s*:\\s*\"([0-9A-Fa-f]{6,})\"")
private val DOL_TAGS = setOf(0x9F38L, 0x8CL, 0x8DL)

/** Adds the tags in the responses (and in their PDOL / CDOLs), as the decoded tree shows them. */
private fun withTags(json: String): String {
    val tags = linkedSetOf<String>()
    fun walk(items: List<Tlv>) {
        items.forEach { t ->
            tags += t.tagHex
            if (t.tag in DOL_TAGS) runCatching { Dol.parse(t.value) }.getOrNull()?.forEach { tags += it.tagHex }
            t.children?.let(::walk)
        }
    }
    RESPONSE.findAll(json).forEach { m ->
        val parsed = runCatching { TlvParser.parse(m.groupValues[1].dropLast(4).hexToBytes()) }.getOrNull()
        if (parsed != null && parsed.isClean) walk(parsed.items)
    }
    return json + "\n" + tags.joinToString(" ")
}

private const val RECENT_SIZE = 12

/**
 * The glossary in the top bar (06-ui-ux.md section 2.9): an icon that opens a search field. Its dropdown shows the
 * recent terms and the acronyms on the current page, or the matches once something is typed.
 */
@Composable
internal fun GlossarySearch(
    recent: MutableList<String>,
    pageText: () -> String,
    open: Boolean,
    onOpen: (Boolean) -> Unit,
    compact: Boolean,
    modifier: Modifier = Modifier,
) {
    if (!open) {
        BarIconButton("Glossary", BarIcons.Glossary) { onOpen(true) }
        return
    }
    var query by remember { mutableStateOf("") }
    var focused by remember { mutableStateOf(false) }
    var shown by remember { mutableStateOf<String?>(null) }
    val focus = remember { FocusRequester() }
    val onPage = remember { glossaryOnPage(pageText()) }
    val close = { query = ""; onOpen(false) }
    LaunchedEffect(Unit) { focus.requestFocus() }
    fun pick(t: GlossaryTerm) {
        shown = if (shown == t.term) null else t.term
        recent.remove(t.term)
        recent.add(0, t.term)
        while (recent.size > RECENT_SIZE) recent.removeAt(recent.lastIndex)
    }
    val width = if (compact) Dp.Unspecified else 320.dp
    Box(modifier) {
        OutlinedTextField(
            query,
            { query = it; shown = null },
            placeholder = { Text("Search glossary, e.g. GPO, 9F34") },
            singleLine = true,
            leadingIcon = { Icon(BarIcons.Search, contentDescription = null) },
            trailingIcon = { IconButton(onClick = close) { Icon(BarIcons.Close, contentDescription = "Close glossary") } },
            modifier = (if (compact) Modifier.fillMaxWidth() else Modifier.width(width))
                .focusRequester(focus)
                .onFocusChanged { focused = it.isFocused }
                .onPreviewKeyEvent { if (it.key == Key.Escape) { close(); true } else false },
        )
        DropdownMenu(
            expanded = focused,
            onDismissRequest = { if (query.isEmpty()) close() else focused = false },
            properties = PopupProperties(focusable = false),
            modifier = Modifier.width(if (compact) 360.dp else 640.dp),
        ) {
            val row = @Composable { t: GlossaryTerm -> GlossaryRow(t, shown == t.term) { pick(t) } }
            if (query.isNotBlank()) {
                val found = glossaryMatches(query)
                GlossaryHeading("Matches")
                if (found.isEmpty()) GlossaryEmpty("No term matches \"$query\".")
                found.forEach { row(it) }
            } else {
                val recents = recent.mapNotNull { r -> GLOSSARY.firstOrNull { it.term == r } }
                val recentColumn = @Composable { m: Modifier ->
                    Column(m) {
                        GlossaryHeading("Recent")
                        if (recents.isEmpty()) GlossaryEmpty("Terms you open show here.")
                        recents.forEach { row(it) }
                    }
                }
                val pageColumn = @Composable { m: Modifier ->
                    Column(m) {
                        GlossaryHeading("On this page")
                        if (onPage.isEmpty()) GlossaryEmpty("No glossary terms on this page.")
                        onPage.forEach { row(it) }
                    }
                }
                if (compact) {
                    pageColumn(Modifier.fillMaxWidth())
                    HorizontalDivider()
                    recentColumn(Modifier.fillMaxWidth())
                } else {
                    Row {
                        recentColumn(Modifier.weight(1f))
                        pageColumn(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun GlossaryHeading(text: String) =
    Text(text, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))

@Composable
private fun GlossaryEmpty(text: String) =
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))

/** A term and what it stands for; clicked, it also shows what it means here. */
@Composable
private fun GlossaryRow(t: GlossaryTerm, open: Boolean, onClick: () -> Unit) {
    Column(
        Modifier.fillMaxWidth()
            .then(if (open) Modifier.background(MaterialTheme.colorScheme.secondaryContainer) else Modifier)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(t.term, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
        Text(t.stands, style = MaterialTheme.typography.bodySmall)
        if (open) Text(t.meaning, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
