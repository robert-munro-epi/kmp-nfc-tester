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
)
```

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

## 3. Verdict and problems
Calculated by core-scenario from the run (rules in 01-product-spec.md section 7.2) and stored in the run, so reports do not need the scenario code. If the calculation changes in a later version, the stored verdict is kept and the viewer shows a note if a recalculation would differ.

## 4. Files

- Session: `reports/<yyyyMMdd-HHmmss>-<tester>.nfcsession.json` plus the Markdown report next to it with the same name and `.md`, both in the workspace `reports/` folder (see 02-architecture.md section 6). Both are rewritten after every run.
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
