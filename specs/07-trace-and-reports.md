# 07 Trace and reports

Status: draft

## 1. Principles

- The **trace** is the single source of truth. The UI timeline, the inspector, the verdict, and every export are built from it.
- Traces store raw bytes and facts. Decoded views are recalculated when displayed, so improvements to decoders apply to old traces too.
- A session file is written after every run, so a crash loses at most the current run.

## 2. Model

```kotlin
@Serializable data class SessionFile(
    val format: String = "nfc-tester-session/1",
    val session: SessionInfo,
    val runs: List<Run>,
)

@Serializable data class SessionInfo(
    val id: String,                 // UUID
    val startedAt: Instant,
    val tester: String, val phone: String, val phoneOs: String, val appBuild: String, val environment: String, // phoneOs: iOS or Android
    val platform: String,           // "macOS 15.2", "Android 15 (Pixel 8)"
    val appVersion: String,         // this tester app
    val device: DeviceInfo,         // reader model, name, firmware, field method, or Android NFC info
    val selfTest: String,           // "passed", "failed: ...", "not run"
)

@Serializable data class Run(
    val id: String,
    val scenario: ScenarioRef,      // id, number, title, file hash, draft flag
    val scenarioSnapshot: JsonObject, // the scenario as it was run
    val parameters: Map<String, JsonPrimitive>,
    val mode: String,               // auto, step, breakpoints
    val startedAt: Instant, val finishedAt: Instant?,
    val status: String,             // completed, no_phone, link_lost, no_second_tap, not_lifted, field_error, cancelled
    val events: List<TraceEvent>,
    val problems: List<String>,     // calculated at the end, stored for reports
    val warnings: List<String>,
    val outcomes: List<RunOutcome>, // outcome id, question, expected (+ label), answer (+ label), asked at
    val testerNote: String,
    val verdict: String,            // NOT RUN, PASS, FAIL, INCONCLUSIVE
    val modified: Boolean,
    val underTest: UnderTest?,      // phone, phoneOs, appBuild, environment when the run was saved; null in older files
)
```

`Run.underTest` (as built): the phone, app build and environment under test are copied from the session details into each run when it is saved, so changing them mid session does not relabel earlier runs, and runs from different phones or builds can be compared. Older files without it use the session's values. The Markdown report adds "- Under test: ..." to each run.

### 2.1 Trace events

Every event has `seq` (int), `t` (ms since run start, monotonic), `at` (wall clock), and `tap` (tap index or null).

| Event | Extra fields |
| --- | --- |
| `TapStarted` | label, waitForPhoneS |
| `PhoneDetected` | atr, waitedMs |
| `NoPhone` | waitedMs, skipped |
| `Apdu` | stepId, label, command (hex), response (hex), sw, durationMs, gapBeforeMs, repeatIndex, expect (as in scenario), deviation (text or null), cryptogram, walletStatus (DF4B hex), manual (bool), editedFrom (original command hex, if edited), dolSources (GPO and GENERATE AC: tag to `default`, `override`, `clock` or `random`) |
| `ApduFailed` | stepId, label, command, error (`link_lost` and so on), expect, deviation |
| `Wait` | label, plannedMs, actualMs, critical, skipped, inTap |
| `Field` | on (bool), method, reason (`step`, `lift_fallback`), ok, error |
| `Lift` | result (`gone`, `stayed`, `skipped`, `unknown`, `left_while_sending`, `not_lifted`), afterMs, commandsSent (for send until lift) |
| `Message` | text |
| `Note` | text (runner notes, for example "GPO data: built from the card's request ...") |
| `Warning` | text |
| `Breakpoint` | stepId, label, action (`send`, `edit`, `skip`, `continue`, `stop`), pausedMs |
| `OutcomeAsked` | outcomeId, question |

Bytes are stored as uppercase hex without spaces. Times in milliseconds with one decimal. In `Apdu`, `response` holds the response data only; the status word is in `sw`.

As built (P1): the model lives in `core/trace` (`Trace.kt`). `Breakpoint` and `dolSources` were added in P2. Outcome questions are asked after the run (also for outcomes with `ask_after`), so `OutcomeAsked` is not recorded yet.

### 2.2 Snapshots
`Run.snapshots`: what the tester recorded at a moment of the run (06-ui-ux.md section 2.12). Fields: number, at, kind (`manual`, `step` at a scenario item, `result` when taken as the run ended, `lift` a few seconds after the phone was lifted, or `camera` when tapped on the camera phone), t (ms from the run start, like trace entries; negative for a tap just before the start), event_count (events in the trace at that time), note, state, last_step, tester_image, phone_image, phone_device, camera_image, camera_device, problems (why a chosen image is missing, skipped step snapshots). Images are files in `reports/<session>/snapshots/<run>-snapshot-<n>-tester.png`, `-phone.png` and `-camera.jpg`; the session stores their paths relative to the session folder, the Markdown report links them. Snapshots taken after the run is saved rewrite the session. Deleting a session deletes the folder; sharing it on Android includes the images.

### 2.3 Phone log
`Run.phone_log` (optional): the wallet app's log lines on the phone under test during the run (06-ui-ux.md section 2.17). Fields: device, source (`adb logcat` or `idevicesyslog`), lines (t ms from the run start, tag, text, level), dropped (0: every wallet line from the run start until the run is saved is kept; reports saved before 2026-12-17 17:30 dropped stack frames and capped at 5000 lines), problems (why no log, for example adb or idevicesyslog missing, wallet not installed). Key material (names with key, kek, dek, iv, nonce, secret, cryptogram or token followed by 16 or more characters with a digit) is redacted to its first 4 characters. The summary (SDK outcome, incidents, authenticated, credentials left or depleted, credentials refill failed, HTTP 4xx and 5xx answers the wallet got, iPhone NFC errors, screen states) is computed from the lines when shown, not stored. Markdown adds a "Phone log" block to the run details: the summary as bullets and the lines in a code block. Wallet alerts: when the log shows the wallet has no payment credentials left ("Credentials depleted" or credentials left 0), it refuses every payment (GPO 6985, 'Card error') whatever the scenario, so the run screen shows a "Wallet problem: this run does not count" banner on every tab, the Reports run header and the Markdown run details show the alert (with the refill failure and server codes when logged), and a PASS or FAIL verdict becomes INCONCLUSIVE when the log is attached (at save or when it arrives after save).

## 3. Verdict and problems
Calculated by core-scenario from the run (rules in 01-product-spec.md section 7.2) and stored in the run, so reports do not need the scenario code. If the calculation changes in a later version, the stored verdict is kept and the viewer shows a note if a recalculation would differ.

## 4. Files

- Session: one folder per session in the workspace `reports/` folder (see 02-architecture.md section 6): `reports/<name>/<name>.nfcsession.json`, the Markdown report `<name>/<name>.md` and the snapshot images in `<name>/snapshots/` (section 2.2). Both files are rewritten after every run. The name is `<yyyyMMdd-HHmmss>-<tester>`; naming the report (Reports, or the session title) renames the folder and both files to `<yyyyMMdd-HHmmss> <title>` (characters not allowed in file names become `-`, at most 60 characters of title, `-2`, `-3` when taken). Image paths are relative to the session folder, so renaming keeps them. Sessions saved before this layout (files side by side, images in `<name>.snapshots/`) move into their folders the next time the Reports list loads, their image paths and links rewritten. Export masked writes `<name>-masked/` with copies of the images. The Reports list is newest first by the date-time at the start of the name (file times change on migration and rename), then by file time.
- Single run export: `<scenario-id>-<yyyyMMdd-HHmmss>.nfctrace.json` (a `SessionFile` with one run).
- JSON is pretty printed, UTF-8, stable key order, so it diffs well in git and tickets.

## 5. Markdown export

Same structure as the Python report, so people used to it can read it, with small additions.

```
# NFC terminal simulator report

- Date: 2026-12-10 14:51
- Tester: Anna
- Phone: iPhone 15
- App build: 4.12 (873), INT
- Terminal: macOS 15.2, ACS ACR122U PICC Interface (firmware ACR122U2, self test passed, RF field control: PN532 command)
- Tester app: 1.0.0

## Summary

| # | Scenario | Expected | Observed | Result | Attempts |
| --- | --- | --- | --- | --- | --- |
| 02 | Card removal | 'Something went wrong', ... | Payment completed (happy path) | FAIL | FAIL |

## Details

### 02 Card removal

Result: FAIL

- Time: 14:53:25
- Mode: auto
- Parameters: none
- Expected: ...
- Observed: ...
- Tester notes: ...
- Reader run: link lost
- Problems: none
- Warnings: none

| Step | Status word | Time | Command | Response |
| --- | --- | --- | --- | --- |
| SELECT PPSE | 9000 | 141 ms | `00 A4 04 00 ...` | `6F 51 ...` |

Decoded:
- SELECT PPSE: AIDs A0000000426010 (CB, priority 1), A0000000031010 (Visa Credit, priority 2)
- GENERATE AC: ARQC, ATC 002A, DF4B 000000 (no CDCVM flag set)

Notes:
- GPO data: built from the card's request 9F02069F...
```

- Additions compared with Python: environment, terminal platform, tester app version, mode, parameters, a short "Decoded" list per run (one line per key response, from the decoders' summary lines), and a "modified by hand" line when relevant.
- Repeated attempts: every attempt is listed with its time; the latest sets the result (as Python).
- Masking option applies to 5A, 57 and 9F6B in both the table and the decoded lines.

## 6. JSON export
The session or run file itself. This is the format to attach to tickets for developers; it can be opened in the app (Reports, Open file) with full timeline and inspector, and replayed with the replay transport.

## 7. Importing reports (as built)

Reports, Import report reads a Markdown report of the Python tester (NfcPaymentTesterApp) or of this app (section 5), or a `.nfcsession.json`, and saves it as the session `imported-<file name>` (with `-2`, `-3` when taken), so it can be opened and compared with runs made here (06-ui-ux.md section 2.13).

- Header: date (local time), tester, phone ("model (OS)" when written so), app build and environment, reader name, firmware, self test and RF field control (the Python "Reader" line or this app's "Terminal" line). `SessionInfo.importedFrom` keeps the file name; Python reports get platform "Python tester" and tester app "NfcPaymentTesterApp".
- Runs: one per scenario heading or "Attempt n of m". Result, time (the end of the run; the start is that minus the step times), expected and observed, tester notes, reader run status, mode, under test, problems ("Condition not provoked"), warnings, reader notes and notes (as Note events).
- Steps from the table: a 4 digit status word is an APDU with command, response and time (a row "(sent N times)" becomes N APDUs); other status texts are failed APDUs (for example "Link lost"); waits, phone lifted (with commands and time when sending), RF field rows and "Waiting for the phone" become their events. All steps are in tap 1.
- Scenarios are matched to the catalog by number and title (or the title alone), so the imported run has the scenario id and questions of the scenario here; otherwise the id is `imported-<number>`. Outcome labels are matched to `outcomes.json` by label, or by their first phrase (the labels were reworded since the Python tester).
- Not in a report, so empty: taps, step ids, gaps, expectations, DOL sources, parameters, the scenario file (Compare shows "not recorded"), snapshots. Compare matches the steps by label (ignoring an amount such as "GPO 10.00 EUR") when either run has no step ids.

`SessionInfo.title` is the name given in Reports (empty shows the file name); renaming does not rename the files. What was under test (`Run.underTest`, and the session fields when set for all runs) can be set after saving, for example on imported or older reports (06-ui-ux.md section 2.9).

