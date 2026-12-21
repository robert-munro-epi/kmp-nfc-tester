# 01 Product spec: NFC Payment Tester (KMP)

Status: draft
Replaces: `python_app/NfcPaymentTesterApp` (the reference implementation, kept locally next to the KMP code but not committed, and kept in sync until P1 parity)

## 1. Summary

NFC Payment Tester is a scripted EMV contactless **terminal simulator**. It sends EMV commands to a phone running our payment app (the Epi app, an HCE wallet), provokes specific success and error conditions, records every command and response, and asks the tester what the app showed. The result is a verdict per scenario (PASS, FAIL, INCONCLUSIVE) and a report.

The Python tool does this today as a command line tool on macOS with an ACS USB reader. This project rebuilds it as a Kotlin Multiplatform (KMP) app with a graphical UI that lets testers and developers **watch EMV messages live and debug them**.

## 2. Goals

1. Feature parity with the Python tool on macOS with ACR122U and ACR1552U readers (all 9 scenarios, verdict rules, reports).
2. An Android app that turns an Android phone into the terminal (NFC reader mode), so testing does not need a Mac and a USB reader.
3. A UI that makes EMV traffic understandable: live APDU timeline, TLV decoding, bit level explanations, and step by step execution.
4. Scenarios that testers can create and edit in the app without touching code.
5. Reports that developers of the payment app can use directly when debugging (JSON trace, Markdown).

## 3. Non goals

- Not a certified EMV terminal or kernel. No offline data authentication (SDA, DDA, CDA), no online authorisation, no issuer scripts, no kernel C-2/C-3/C-8 compliance.
- No card emulation. The app is always the terminal side, and the payment app under test is always the card side.
- No iOS app. Core NFC does not allow selecting payment AIDs (PPSE), and Tap to Pay on iPhone does not expose APDUs, so an iPhone cannot act as this terminal.
- No Windows or Linux desktop builds in this project. The desktop transport uses PC/SC through the JVM, so these can be added later at low cost (see 08-roadmap.md).
- No import of reports produced by the Python tool. (Comparing two runs side by side was added in P4, see 06-ui-ux.md section 2.13.)

## 4. Users

| Persona | Needs |
| --- | --- |
| QA tester | Pick a scenario, follow clear instructions, answer what the app showed, get a PASS/FAIL/INCONCLUSIVE verdict and a report to share. Must not need EMV knowledge. |
| Payment app developer | See exactly what the terminal sent and what the wallet answered, with every TLV decoded. Pause before a command, change it, resend it, and export a trace to attach to a ticket. |
| Scenario author (QA lead or developer) | Create or change scenarios in a visual editor with validation, and see which platforms can run them. |

## 5. Platforms

| Platform | Role | Transport |
| --- | --- | --- |
| macOS desktop (Apple silicon and Intel) | Terminal, primary platform | PC/SC through `javax.smartcardio`, ACS ACR122U and ACR1552U USB readers |
| Android phone (Android 15, API 35, or newer) | Terminal | `NfcAdapter` reader mode plus `IsoDep` |

Both share the EMV engine, scenario runner, trace model and the Compose Multiplatform UI. Platform differences are described in 03-transport.md.

## 6. Core concepts

| Term | Meaning |
| --- | --- |
| Scenario | A scripted test: one or more taps, waits and messages, plus the outcome the app should show. See 05-scenario-format.md. |
| Tap | One period where the phone is on the reader. It starts when the phone is detected and ends when the phone is lifted (or the field is cycled). |
| Step | One action inside a tap: send an APDU, build an EMV command from the card's data, wait, switch the field, and so on. |
| Expectation (precondition) | What the **reader** must provoke, for example "this command returns SW 6985". It never describes what the app should do. A missed expectation makes the run INCONCLUSIVE. |
| Outcome | What the **app** showed, reported by the tester (for example `card_error`). Compared with the scenario's expected outcome for PASS or FAIL. |
| Run (attempt) | One execution of a scenario. A scenario may be run several times in a session. The latest run sets the result, and all runs are kept. |
| Session | One testing sitting: tester, phone, app build, environment, reader, and all runs. Produces one report. |
| Trace | The full, timestamped list of events of a run (APDUs, waits, field changes, lifts, messages). The source of truth for reports and the UI. |

## 7. Outcome and verdict model (carried over from Python, must not change)

### 7.1 Outcomes the tester can report

| id | Label (as shown) | What the app shows |
| --- | --- | --- |
| `success` | Payment completed | Payment completed (happy path) |
| `timeout` | Timeout | Timeout screen |
| `generic_error` | Something went wrong | "Something went wrong" (iPhone: NFC sheet dismissed with red exclamation mark) |
| `card_error` | Card error | "Card error" (iPhone: NFC sheet dismissed with red exclamation mark) |
| `terminal_error` | Terminal error | "Terminal error" (added 2026-12-17) |
| `declined` | Declined | "Declined" (added 2026-12-17: seen on Android in 03 Invalid response) |
| `action_required` | Wallet action required | "Wallet action required", asked to unlock again, then "Hold near reader" (iPhone: NFC sheet dismissed with red exclamation mark, Face ID or passcode) |
| `nothing` | Nothing changed | Still on "Hold near reader" |
| `other` | Something else (describe it) | A note is then mandatory |

The list is data (`outcomes.json`, see 05-scenario-format.md), not code, so new outcomes can be added without a release.

The wallet runs on iPhone and Android and every scenario expects the same outcome on both. Labels are short (since 2026-12-17) and name what both show; what each phone OS shows is described in the table above, not in the label. Reports with the older long labels still import (matched on the leading words). The phone OS is part of the session details and shows in the report.

### 7.2 Verdict rules

1. **NOT RUN**: the tester skipped the scenario or no phone was ever detected.
2. **INCONCLUSIVE**: the run has at least one *problem*. Problems are:
   - a step's expectation was not met (wrong SW, wrong cryptogram type, wallet flag missing, or no answer);
   - two or more expectations failed, all with the same non-9000 SW (the wallet was refusing commands). The report adds advice to close and reopen the payment screen, then rerun;
   - a wait marked `critical` was skipped;
   - no phone was detected for a later tap;
   - the phone was not lifted during a "send until lift" step;
   - the RF field could not be controlled;
   - the run was modified by hand (step-through edit or manual APDU inside a run). This is new compared with Python.
3. **PASS**: no problems, and every outcome answered by the tester matches the expected outcome (both answers for scenarios with two questions).
4. **FAIL**: no problems, and at least one answer differs from the expected outcome.

INCONCLUSIVE always wins over PASS and FAIL, because if the reader did not provoke the condition, the app's reaction proves nothing.

## 8. User journeys

### 8.1 Run a test session (QA tester, macOS or Android)

1. Open the app. The **Device** panel shows the reader (model, firmware, RF field method) or, on Android, NFC status. Problems are explained in plain words with a fix (for example "Install the ACS macOS driver").
2. Optional self test: place any NFC card, the app reads the ATR and checks field control.
3. Fill in the session details: tester, phone model, app build, environment (DEV, QA, STG, INT). They are remembered between launches.
4. Choose scenarios from the list (one, several, or all). Each shows its number, title, last result in this session, and a badge if it cannot run on this platform.
5. For each scenario the **Run** screen shows the summary, the expected outcome, and the phone instructions. The tester presses Start.
6. While it runs: large status banner ("Place the phone on the reader", "Lift the phone NOW", countdowns with a Skip button), and the live APDU timeline below.
7. When the reader is finished, the app asks the scenario's question(s) with the outcome list, plus an optional note. A verdict is shown with its reason.
8. Repeat or go to the next scenario. At the end (or when the window is closed) the report is saved automatically.

### 8.2 Debug a failing wallet response (developer)

1. Open a run, live or from Reports.
2. Click any APDU in the timeline. The **Inspector** shows command and response as hex, a TLV tree linked to the hex, tag names, decoded values and bit explanations (AIP, AFL, CID, TVR, TTQ, CTQ, CVM list, DF4B wallet status, and so on), plus how the terminal built the GPO and GENERATE AC data from the card's PDOL and CDOL1.
3. Switch the run to **Step** mode, set a breakpoint before GENERATE AC, change the amount, and send. The trace marks the change and the verdict becomes INCONCLUSIVE (modified).
4. Use the **APDU console** to send free commands to the phone in the same tap, with builders for common commands.
5. Export the run as JSON trace or Markdown and attach it to a ticket.

### 8.3 Author a scenario (scenario author)

1. Duplicate a built-in scenario or create a new one.
2. Edit taps, steps and waits in the visual editor, or in the JSON view. Validation runs live.
3. The editor shows which platforms can run the scenario (for example "Android: not supported, uses RF field off").
4. Save. On desktop the scenario is saved to the workspace `scenarios/` folder (the repo checkout) and shared by committing it. On Android it is exported with the share sheet.

## 9. Features and acceptance criteria

### F1 Device and reader management
- Detects ACR122U and ACR1552U (PICC interface only, never the SAM interface) and shows model, firmware, and RF field method once known.
- Recovers from unplug and replug without restarting the app.
- Self test with any card: ATR, field off and on, result shown and stored in the session.
- Android: shows NFC off or missing, with a button to open NFC settings.

### F2 Scenario library
- Lists the workspace `scenarios/` folder (desktop) or the bundled copy plus imported files (Android), ordered by number, with filters by tag and platform support.
- Hides disabled scenarios unless "show disabled" is on.
- Shows status `confirmed` or `unconfirmed` (seen on a real phone or not).

### F3 Scenario runner
- Runs every scenario of the Python tool with the same behaviour on macOS (see 03-transport.md for the hardware rules that must not regress).
- Waits can be skipped. Skipping a critical wait makes the run INCONCLUSIVE.
- Every tap that used the reader ends with the tester lifting the phone, detected without sending anything. The field cycle is only a fallback.
- Parameters (for example the GPO delay) are asked before the run with their defaults.
- Ctrl-C, closing the window, or leaving the Android screen stops the run cleanly and still saves the report.

### F4 Live APDU timeline (see 06-ui-ux.md)
- Each command and response appears within 100 ms of the exchange.
- Shows label, command name, SW with meaning, duration, and expectation result.
- Shows taps, waits, field changes, lifts and messages as separate rows.

### F5 Inspector: TLV tree, tag dictionary and bit explainers (see 04-emv-engine.md)
- Any response is decoded as a TLV tree linked to the hex view (selecting one highlights the other).
- Every known tag shows its name, source (card or terminal), format and decoded value.
- Bitmap and structured values have bit level explanations: AIP, AUC, AFL, CID, TVR, TSI, TTQ, CTQ, CVM list, CVM results, DF4B wallet status, and known CVR formats inside Issuer Application Data.
- DOL view: for PDOL and CDOL1, a table of each requested tag, its length, and the exact bytes the terminal sent.

### F6 Step-through and breakpoints
- Modes: Auto, Step (pause before every command), Breakpoints (pause on marked steps, on any deviation, or on a chosen SW).
- When paused: Send, Edit and send, Skip, Continue, Stop.
- A visible warning and timer while paused with a phone in the field, because about 3 s of silence ends the iOS NFC session.
- Any edit marks the run as modified (INCONCLUSIVE).

### F7 APDU console
- Free hex input with validation, history, and builders: SELECT by name or AID, GPO built from the current PDOL, READ RECORD, GET DATA, GENERATE AC (AAC, TC or ARQC).
- Works outside a scenario (connected card or phone) and inside a paused run.
- Every manual command is recorded in the trace as manual.

### F8 Visual scenario editor
- Create, duplicate, edit, delete and import or export scenarios in the workspace `scenarios/` folder. On Android, or without a workspace, the bundled scenarios are read only (duplicate to edit).
- Form view and JSON view, kept in sync, with live validation messages.
- Platform capability check per scenario.
- Warns when a wait inside a tap is longer than 2500 ms (iOS session will likely end).

### F9 Reports and export (see 07-trace-and-reports.md)
- Report per session, saved automatically, listed in a Reports screen.
- Export JSON trace (lossless), Markdown (same structure as the Python report, readable in tickets). No PDF export (dropped: Markdown and JSON cover tickets and debugging, and PDF would need a library per platform).
- Reports are saved to the workspace `reports/` folder (Markdown and JSON per session) kept locally (git-ignored) and shared by attaching the files.
- Reports open in the same timeline and inspector, read only.

## 10. Quality requirements

- Beginner friendly language in all tester facing text: short sentences, no tracebacks, a next step for every error.
- No em dashes or en dashes in user facing text (team convention).
- Only outcomes observed on a real phone are recorded as fact in scenarios and docs. Anything unconfirmed is marked `unconfirmed`.
- The EMV engine and runner have automated tests (unlike the Python tool). See 08-roadmap.md.
- Timing: the terminal must never add more than 50 ms between steps by itself (UI updates must not block the transport thread).
