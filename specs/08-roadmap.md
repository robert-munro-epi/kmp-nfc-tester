# 08 Roadmap, test strategy and risks

Status: draft

## 1. Phases

Each phase ends with a usable app and its own acceptance check.

### P0 Foundations
- Gradle KMP project skeleton as in 02-architecture.md (modules, version catalogue, CI build for desktop and Android, lint).
- core-emv: TLV, DOL, AFL, command builders, CardState, AID choice, status word and tag dictionaries (first version covering every tag in the Python reports), decoders for AIP, AFL, CID, DF4B.
- core-transport: interface, `FakeTransport` with the simulated Epi wallet, `ReplayTransport`.
- core-scenario: model, loader, validator, migration of the 9 Python scenarios into `scenarios/`.
- **Done when**: all unit tests pass, including golden tests against the Python behaviour (section 2), and the 9 scenarios load and validate.
- As built: modules `core/emv`, `core/transport` (interface, fakes and replay live here), `core/scenario`, `ui` (read only scenario list) and `app/desktop`, `app/android`. `transport-pcsc`, `transport-android` and `core-trace` are created in the phase that fills them (P1, P3, P1). No lint plugin yet.

### P1 macOS parity with the Python tool
- Spike first: confirm the hardware rules of 03-transport.md section 3.2 with `javax.smartcardio` on the bundled JDK (presence without APDU, stale connection after field cycle, PN532 field commands, escape control code). Decide on jnasmartcardio if needed.
- transport-pcsc with reader profiles: ACR122U first, then uTrust 3700 F and ACR1552U (03-transport.md section 3.4). The spike also runs the uTrust 3700 F checklist, since it may turn out to be the better reference reader.
- ScenarioRunner with all Python behaviour: taps, lifts with field cycle fallback, send until lift, waits with skip, critical waits, field off and on, reconnect once after a field cycle, problems and verdicts.
- UI: header with device and session, scenario list, run screen with status banner, basic live timeline, outcome questions, verdict.
- core-trace: session files, Markdown export.
- Desktop packaging: unsigned. Run from IntelliJ (`./gradlew :app:desktop:run`) or build a DMG with the Compose Desktop `packageDmg` task (bundled runtime). Testers open the unsigned DMG app the first time with right click, Open (or allow it in System Settings, Privacy and Security). Signing and notarisation can be added later.
- **Done when**: a tester runs all 9 scenarios on a real iPhone with an ACR122U and gets the same verdicts as the Python tool for the same app build (side by side session). Python stays available until then.
- As built:
  - `core/trace` (model, recorder, session JSON, Markdown report), `ScenarioRunner` with `RunAssembler` and verdicts in `core/scenario`, and `transport/pcsc` (JVM) with the ACR122U, ACR1552U, uTrust 3700 F and generic profiles.
  - Spike: `./gradlew :transport:pcsc:spike --console=plain` (optional `-Preader="<name>"`). First check: `javax.smartcardio` finds the ACR122U on macOS without extra settings. The rest of the checklist still needs a phone on the reader.
  - The desktop app sets `t0GetResponse` and `t1GetResponse` to false and the macOS PC/SC library path at start. Reader choice: "USB reader (PC/SC)" or "Demo (simulated wallet)" (places and lifts a simulated phone, automatically or with buttons).
  - Run screen: start panel (instructions, parameters), status banner with countdown, Skip and Stop, live timeline (click an APDU for the raw bytes), then outcome questions, note, Save and verdict. Saving rewrites the session JSON and Markdown in `reports/`.
  - Not yet: reader picker when several readers are connected, reports on Android, outcome questions in the middle of a run (`ask_after`).

### P2 Debugging tools
- Full timeline (collapsed repeats, gap indicator, filters, search, copy).
- Inspector: hex view linked to the TLV tree, tag dictionary cards, all decoders of 04-emv-engine.md section 7, DOL tables, card summary.
- Step and breakpoint modes, edit and send, modified runs.
- APDU console with builders.
- Reports screen, open JSON files, JSON export with masking.
- **Done when**: a developer can find, from a saved trace only, which DOL value was sent in GENERATE AC and what each DF4B and CID bit meant, and can pause before GENERATE AC with a card on the reader, change the amount and send.
- As built:
  - Decoders in `core/emv` for TVR, TSI, AUC, TTQ, CTQ, CVM list and results, track 2 (PAN masked) and IAD (raw outline only), plus `ValueFormat` for dates, amounts, currency, country and text values. TTQ and CTQ use the kernel 3 layout, best effort.
  - Trace: `Apdu.dolSources` (default, override, clock, random per tag) and the `breakpoint` event (07 section 3). The inspector replays the card state from the trace, so a saved file shows the full DOL tables.
  - Runner: Auto, Step and Breakpoints modes, break on deviation, Send, Edit and send (per DOL value, Lc recalculated), Skip, Continue, Stop, and console commands while paused. Edits, skips and console commands mark the run modified (INCONCLUSIVE).
  - Session breakpoints are toggled with the dot before each command in the scenario's Flow list, not on timeline rows: the trace has no step key for scenarios without step ids. Keys are `tap<n>.step<m>` unless the step has an id.
  - Top bar sections: Scenarios, Console (manual session, in memory only, not saved) and Reports (one folder per session in `reports/`, read only timeline and inspector per run, Show in Finder, Delete, Export masked). Export masked writes a `<name>-masked/` session folder (json, md and snapshot images) next to the original, with 5A, 57 and 9F6B masked to the first 6 and last 4 PAN digits.
  - Not yet: opening a JSON file from outside `reports/`, a chosen SW as break condition, reports on Android.

### P3 Android terminal
- transport-android with reader mode and IsoDep.
- Hardware checks with an iPhone running the Epi app on top of an Android phone: link stability, lift detection without APDUs (03-transport.md 4.4), timings.
- Capability aware scenario list and runner (04 shown as desktop only).
- Android UI layouts (stacked navigation, share sheet export).
- Optional: experimental field emulation behind a setting, only if verified.
- **Done when**: scenarios 00, 01, 02, 03, 05, 06, 07 give the same verdicts on Android as on macOS for the same app build.
- As built (hardware check with phones still to do):
  - `transport/android` (03-transport.md section 4.6), wired in the Android app as "This phone's NFC (reader mode)", with Demo as the second choice. NFC off shows as a device error.
  - Hardware check section (06-ui-ux.md section 2.11) on all platforms, replacing a separate spike for Android.
  - Range test in the same section: live link meter while moving the phone, with the Android reader settings to compare (presence check interval, NFC-A only).
  - Scenarios that need a capability the reader lacks (04 needs FIELD_CONTROL) show "Desktop only" in the list, and Start is disabled with the reason. Missing optional capabilities only show a note.
  - Reports in app storage, shared with the share sheet (Markdown and session JSON). The screen stays on during a run or check. The top bar respects the status bar.
  - Phone layout: bottom navigation, Answers, Communication and Problems tabs on the run screen, collapsible timeline filters (06-ui-ux.md section 1.2).

### P4 Authoring
- Visual scenario editor (form and JSON views, validation, platform check, run draft).
- Import and export of scenario files.
- `ask_after` support for questions asked mid flow.
- **Done when**: a QA lead creates a new scenario in the editor only, runs it on both platforms, and exports the report.
- As built (the QA lead check is still to do):
  - Scenario editor (06-ui-ux.md section 2.8): outline and forms, JSON view kept in sync, problems panel that jumps to the item, platforms panel, run draft.
  - Scenario store: workspace `scenarios/` folder on desktop, app storage on Android; import with the system file picker, export with a file dialog (desktop) or the share sheet (Android).
  - `ask_after` in the runner and the run screen (05-scenario-format.md section 7.1); questions of taps that never ran are left out of the report.

### P5 Parity and variance round (current)
The P1, P3 and P4 acceptance checks need evidence from real phones, and the iPhone and Android wallets behave differently (section 5.1). This phase builds the tools to collect and compare that evidence, then uses them.
- Tools to collect and compare evidence (as built, see the list below).
- Side by side runs: the Python tool and this app, the same scenario, the same phone and app build; then iPhone and Android with the same app build. Every run records what was under test.
- Findings in section 5.1, raised with the wallet team where the wallet is at fault.
- **Done when**: P1 parity is signed off (then the Python tool is frozen, decision 6), the P3 and P4 checks are done, and every row of section 5.1 is explained or has a ticket, with per OS expectations in scenarios where the difference is accepted.
- As built:
  - Snapshots of a run (state, tester app screen, phone under test screen over adb, photo from the camera phone) kept with the session, by hand, at each step, at the run end, or by tapping the camera phone screen (placed by tap time); iPhone camera phones over USB through usbmuxd (06-ui-ux.md section 2.12).
  - Compare two runs side by side (flow aligned by step, differing values decoded, result, details, snapshots) (06-ui-ux.md section 2.13).
  - Phone, app build and environment under test saved with each run and shown in the top bar, start panel, results, Reports and Compare (06-ui-ux.md section 2.1, 07-trace-and-reports.md section 2).
  - Reports New report, rename in place, and Import report (Python tester and Markdown reports, session JSON) to compare with runs here (07-trace-and-reports.md section 7).
  - NFC Tester Camera, a Compose Multiplatform app for a second phone (Android and iOS) that photographs the phone under test for snapshots.
  - Under test can be set on a saved report, per run or for all runs (06-ui-ux.md section 2.9).
  - Snapshot images are scaled (default 1024 px longest side, JPEG) to keep reports small for AI tools (06-ui-ux.md section 2.12).
  - Snapshots after the lift, to catch the wallet result screen (06-ui-ux.md section 2.12); Epi environment chips and a Save step for session details (06-ui-ux.md section 2.1).
  - Wero look: the design system module (copied by a script, 02-architecture.md section 4.7) for theme, fonts, buttons and alerts (06-ui-ux.md section 2.14).

### P6 Phone under test logs (first part built)
Record what the wallet SDK decided on each run, so the on-screen message is explained by evidence. Built (06-ui-ux.md section 2.17, 07 section 2.3): desktop capture filtered on the wallet app id (Android `adb logcat --uid`, iPhone `idevicesyslog` process `wero INT` and other builds), summary of SDK outcome, incidents, authentication and screen states, Phone log tab, Reports chip, Compare row, Markdown section.
Still open:
- Suggest the matching answer chip from the SDK outcome.
- Lines interleaved with APDUs by time in the Communication tab.
- iPhone: check what reaches `idevicesyslog` from the wallet (`<private>` messages; ask the wallet team for `privacy: .public` in debug builds).
- Redact PAN-like digits and HTTP lines if reports are shared outside the team.
- **Done when**: a run on an Android phone under test shows the SDK outcome in the result and report, and the 5.1 rows can cite it.

### Later (not planned)
- Windows and Linux desktop builds (PC/SC already portable; mostly control code and driver checks).
- iOS viewer for traces and reports.
- PDF export (dropped for now; print to PDF from an HTML rendering would avoid a library).

## 2. Test strategy

| Level | What | Where |
| --- | --- | --- |
| Unit | TLV, DOL, AFL, command builders, decoders, dictionaries | core-emv commonTest |
| Golden (parity with Python) | For the same inputs (DOLs, AFLs, PPSE replies from the Python reports, fixed clock and random), the Kotlin builders produce the same bytes as `emv.py`. Expected values are generated once by a small script run against the Python code and stored as fixtures | core-emv commonTest |
| Scenario | Loader, validator (each rule with a failing example), migration of the 9 Python files | core-scenario commonTest |
| Runner | Each scenario against `FakeTransport` profiles: happy wallet, wallet that refuses everything with 6A81, phone lifted early, phone never lifted, field control refused, stale connection after field cycle, no phone for tap 2. Checks run status, problems and verdict | core-scenario commonTest with kotlinx-coroutines-test virtual time |
| Trace | JSON round trip, Markdown output snapshot | core-trace commonTest |
| UI | Screenshot or semantic tests for timeline, inspector and run screen fed from `ReplayTransport` | ui tests (desktop) |
| Hardware | Manual checklist per release: each scenario on macOS with ACR122U (and uTrust 3700 F, ACR1552U when available) and on Android, with a real iPhone and the Epi app. Results saved in `reports/` (local) and attached to the release ticket | QA |

Hardware behaviour can only be confirmed on hardware. Anything not confirmed stays marked `unconfirmed` in scenarios and specs.

## 3. Risks

| Risk | Impact | Mitigation |
| --- | --- | --- |
| `javax.smartcardio` on macOS behaves differently from pyscard (presence, reconnect, control codes) | P1 blocked or flaky | Spike first in P1; jnasmartcardio as fallback; bundle a fixed JDK |
| ACR1552U field control not working with Apple's CCID driver | Scenario 04 and lift fallback unavailable on that reader | Already a known open point from Python; show clearly in device panel; ACR122U stays the reference reader |
| Android reader mode cannot detect a lift without APDUs reliably | Taps on Android need a manual "Done" | Fallback flow defined in 03-transport.md 4.4 |
| Android phone to iPhone link unstable (antenna placement) | Flaky runs on Android | Self test with repeated SELECT PPSE, placement tips |
| Step mode is of limited use with iPhones (about 3 s silence ends the session) | Developers expect to pause freely | Clear warning; promote replay transport and cards for step debugging |
| EMVCo copyright and restricted scheme documentation in dictionary texts or decoders | Legal, contractual | Own wording plus document and section references only; restricted documents never committed |
| Sensitive data (tokens, cryptograms) in shared traces | Privacy | `reports/` is git-ignored; test wallets only; masking option for Markdown; privacy note on first save |

## 4. Decisions (were open questions)

1. PDF export: dropped. Markdown and JSON only.
2. Shared scenarios and reports: scenarios committed to the repo `scenarios/` folder; reports stay local in `reports/` (git-ignored, 02-architecture.md section 6).
3. Android minimum: Android 15 (API 35).
4. macOS app: unsigned for now, run from IntelliJ or built with `packageDmg`.
5. TTQ, CTQ and IAD decoders: best effort for now. Scheme docs for Bancontact, Cartes Bancaires, Girocard, Mastercard and Visa exist internally as restricted content and are never added to the repo; decoders can be written from them in our own words (04-emv-engine.md section 7.1).
6. Python tool: kept in sync. Scenario or behaviour changes are made in both the Python tool and the KMP app (Python scenarios in the old format, KMP in the new one) until P1 parity is signed off. Then the Python tool is frozen.
7. UI: 06-ui-ux.md is a starting point. The UI is refined iteratively with each phase, based on use with real phones.
8. Phones under test: the wallet runs on iPhone and Android. Every scenario expects the same outcome on both. Phone specific details in outcome labels go in brackets (01-product-spec.md section 7.1). The session records the phone OS, and the report shows it on the Phone line, like the Python report.

## 5. Open questions

### 5.1 Scenario variance between iPhone and Android (collecting, to handle together)
The scenarios were written from iPhone behaviour. Android runs show differences in what the wallet sends and in what the app shows. They are collected here as they are found, and handled together later (for example per OS expectations or instructions in the scenario format, 05-scenario-format.md), instead of patching scenarios one by one.

| Scenario | Seen on | Difference | Open point |
| --- | --- | --- | --- |
| 08 Wallet action required | Android, 2026-12-11 | No 'Try again' button after tap 1. At tap 2 the wallet refuses with GPO tag C5 = 00 and GENERATE AC SW 6985 (no cryptogram), instead of AAC with DF4B 'CDCVM required'. After unlocking (tap 3) C5 = 85 and ARQC. The app did not show 'Wallet action required' after tap 2. | Accept either refusal at tap 2; Android instructions without 'Try again'; meaning of C5 (00, 85) to confirm with the wallet team before adding it to the tag dictionary; is the missing 'Wallet action required' screen an app bug? |
| 03 Invalid response | Android, 2026-12-11 | Wallet replies are as expected (6700, 6D00, 6E00). The app flashed 'Card error', went back to communicating, then showed 'Declined' (not in the outcome list). | Compare with iOS. Possibly an app bug; maybe add a 'Declined' outcome. 2026-12-17 (report 20261217-124919): identical commands and answers (6700, 6D00, 6E00) on both phones; Android showed 'Terminal error', iPhone 'Card error'. Wallet is consistent; the app message differs per OS. Ask the app team which is right; then per OS expectation or accept both. Outcomes 'Declined' and 'Terminal error' added. Scenario 09 (only the GPO with empty PDOL data, 6700): 'Card error' on both phones, Android 03 rerun at 13:05 (same bytes, build 'errror guard build') showed 'Card error', so the bytes do not explain 'Terminal error': the 12:49 run was on the older app build. With the error guard build, 03 shows 'Card error' on both phones. Candidates for 'Terminal error' (unconfirmed): 10 keeps talking after the error, 11 silent after GPO, 13 reset mid-transaction, 14 GENERATE AC before GPO, 15 invalid terminal data; batch 2 (one terminal value changed each, full flow): 16 refund, 17 cash, 18 USD, 19 US country, 20 terminal type 26, 21 amount 9 999 999.99, 22 PDOL data 1 byte short. TTQ variants skipped: the card's PDOL does not ask for 9F66. Batch 2 results, Android only (reports 20261217-133559, -134743): 16-20 GPO 9000 C5 85 and an ARQC, 'Payment completed' (the wallet does not check transaction type, currency, country or terminal type); 15 GPO 6A80 and 21 GPO 6985 give 'Card error'; 22 'Nothing changed' (link lost). Conclusion: every wallet error status word maps to 'Card error'; 'Terminal error' does not seem reachable from the NFC side with the error guard build. Wallet source (epi-mobile): both apps show 'Terminal error' for outcome DECLINE_BY_TERMINAL or AUTHENTICATE_OFFLINE and for incident SELECT_PPSE_ERROR or PROCESSING_ERROR; every other incident is 'Card error'. New candidates: 23 GENERATE AC requests AAC, 24 requests TC, 25 SELECT PPSE name cut short. Results (report 20261217-135532): Android 23 and 24 lost the link at SELECT AID; the wallet logcat shows 'Is authenticated? false' (last authentication about 20 min before), 'Transaction Interrupted' after about 5 s and scan state DeclinedNoOtherCards, so 'Declined' (rerun after authenticating). 25: the phone OS answers 6A82 (AID routing), the wallet never sees it, 'Nothing changed' on both. iPhone 23: GENERATE AC 9000 with CID 00 (AAC) and 'Payment completed' (same app bug as 12). iPhone 24: 6A86, 'Card error'. Next: phone log capture (P6) on every run; PPSE with the right name but P2 02 or 0C to aim at SELECT_PPSE_ERROR. Report 20261217-171051 (23, 24, 25 on both phones, every wallet line): Android still had no credentials (remainingCredentialsCount 0, GPO 6985, Card error) so 23 and 24 tested nothing there; open the wallet online until it replenishes before the next round. iPhone 23 AAC gave 'Payment completed' again (and 'Something went wrong' when the link dropped), 24 TC gave GENERATE AC 6A86 and Card error (GENERATE_AC_ERROR is a card incident). 25 never reached the wallet on either phone: the OS answered 6A82 to the cut-short PPSE name and the wallet logged nothing. Next: 26 (PPSE P2 02) and 27 (PPSE P2 0C) keep the PPSE name so the phone routes them to the wallet (aim SELECT_PPSE_ERROR); 28 sends an unknown command (80 EE) after PPSE (aim PROCESSING_ERROR). Report 20261217-172407: 27 (SELECT PPSE P2 0C) gives 'Terminal error' on both phones (6A86; Android 'fail ppseIsValid', Select PPSE error, type Terminal), confirmed: the reproducible terminal error scenario. 28 (unknown 80 EE after PPSE) gives it on Android only (6D00, Processing error); iPhone 6A81 and 'Something went wrong'. 26 (P2 02) is accepted by both (FCI 9000), not a terminal error. Afterwards the tester removed the experiment scenarios 11, 13 to 26 and 28; kept: 0 to 10, 12 and 27. Report 20261217-173120: Android happy path (10) Card error again: credentials 0 and the refill fails on the Idemia staging server (replenish POST 401 UNAUTHORIZED, then session/challenge 500 INTERNAL_ERROR; credentials REPLENISHMENT_FAILED, BLOCKED). Only token 976d…; token b818… refills fine. Wallet or backend issue: raise with the wallet team; until then use another card or re-enrol on the Android phone. |
| 09-15 Terminal error candidates | Both, 2026-12-17 (report 20261217-132340, error guard build) | No scenario gave 'Terminal error'. 09, 10, 14, 15: 'Card error' on both. 11 (valid GPO, then silence) and 13 (valid GPO, field reset, link lost on READ RECORD): 'Payment completed' on both phones, with no READ RECORD and no GENERATE AC, so no cryptogram. The only iPhone 11 run with GPO C5 00 showed nothing. The app appears to decide success from GPO C5 85, not from the GENERATE AC. 04 (field off 1.5 s after GPO) is confirmed 'Something went wrong', so the timing of the drop matters. | Serious app bug: report to the app and wallet teams. Ask which wallet state or status word should give 'Terminal error'. Consider changing 11 and 13 to expect 'Something went wrong' or 'Timeout' as regression tests. |
| Hardware check (Android terminal) | Android terminal, 2026-12-11 | After 5 s without commands the phone under test closed the session (presence check said gone). | Waits and step-through pauses between commands end the link on an Android terminal; check the same on macOS and with an iPhone. |
| 00 Happy path (Android terminal) | Android terminal, 2026-12-11 | Same commands as macOS, but GPO C5 = 00 and GENERATE AC 6985, where macOS got C5 = 85 and ARQC. The phone was already on the terminal when the run started. | Resolved: with reader mode kept on from connect to disconnect, 00 passed on the Android terminal (ARQC, 16:47). Likely cause was Android's own tag scan between runs. |

| 00 Happy path (macOS, ACR122U) | iPhone and Android, 2026-12-16 | iPhone (token PAN ending 1846, 9 runs with both testers): GPO C5 = 85 ('ready') every time, then GENERATE AC 6985 every time, app shows 'Card error' or 'Something went wrong'. Android (Xiaomi, PAN ending 3465, 4 runs): C5 = 85 gave ARQC and 'Payment completed' (2 runs); C5 = 00 gave GENERATE AC 6985 (1 run); GPO itself 6985 (1 run). Commands are byte identical in all runs (only date, time and unpredictable number differ); the card data seen by the terminal (PPSE, FCI, PDOL, AIP 0B80, AFL, CDOL1) is the same on both phones. iPhone SELECT AID takes about 790 ms, Android about 365 ms. | iPhone: the wallet says ready and then refuses the cryptogram; ask the wallet team (Face ID or key state not passed to the NFC handler?). Android: C5 shows whether the wallet will pay; failures just after unlocking fit the wallet's own Face ID window (Dev/QA 300 s and 5 payments, INT 60 s and 1 payment) rather than the screen lock; the ATC went from 000B to 0016 between the two passes with only 2 runs recorded in between. Terminal: after GPO 6985 both testers carry on with recorded data where a real terminal would stop. |
| 00 Happy path (macOS, ACR122U) | iPhone SE 2 (iOS 26.4.2) and Android, 2026-12-17 | Same again: both GPO C5 = 85; Android ARQC in 224 ms, iPhone GENERATE AC 6985 in 82 ms (refused before any cryptography, so likely a precondition check). We send P1 80 (no CDA) although AIP 0B80 says CDA and CDCVM are supported, and CVM Results 9F34 = 000000. | Experiment scenarios 09 to 12 (unconfirmed), each the happy path with one change: 09 CDA (P1 90), 10 9F34 = 010002 (CDCVM, value to check against the C-2 book), 11 both, 12 Terminal Type 21. Run each on the iPhone and Android and record which (if any) gives ARQC on iOS. Also ask the wallet team why iOS answers 6985 after C5 85. First result (report 20261217-120539): 12 on the iPhone gave GENERATE AC 9000 but CID 00 (AAC, decline) with an all-zero cryptogram, C5 = 10 and IAD CVR byte 00 (Android ARQC: CID 80, real cryptogram, C5 = 85, byte A0), yet the app showed 'Payment completed'. Not a real payment: a terminal would decline. GPO still sent 9F35 = 22 (the override is on GENERATE AC only). Open: is 'Payment completed' on an AAC an app bug; what C5 = 10 means. Since then 09 to 12 expect cryptogram ARQC (an AAC is inconclusive) and 12 sends 9F35 = 21 in GPO too; 00 unchanged for now. Report 20261217-121504: with 21 in both commands the iPhone gave GENERATE AC 6985 in about 80 ms twice (C5 85 at GPO), Android ARQC. Terminal Type is not the cause; the earlier AAC came from another wallet state (right after a 6A81 session). 12 then reverted to its first version (21 on GENERATE AC only, expects SW 9000 only); still 6985 on retests. 09 to 11 removed by the tester; 12 kept with the note 'tested working with android and ios INT'. Report 20261217-122657: 12 (GPO 22, GENERATE AC 21) on both phones gave CID 00 (AAC), all-zero 9F26 and C5 = 10, and the app showed 'Payment completed' on both. Not a payment: mismatched terminal data seems to make both wallets answer a dummy AAC, and the app shows success on an AAC (app bug, both OS). Next: Face ID timing; wallet team: success shown on AAC, meaning of C5 = 10, iOS 6985 with consistent data. |
| 00 Happy path, Python tool | Android, 2026-12-10 | Older app build showed 'Payment completed' although GENERATE AC was 6985 (and in 02 Card removal although the phone was lifted before GPO). Today's builds show 'Card error'. | Treat as fixed in the app; recheck once with the current build. |

### 5.2 Results log: Android phone under test (2026-12-11)
Terminal: Motorola edge 50 fusion in reader mode (P3 build). Phone under test: Android phone with the Epi wallet (not an iPhone). Kept as raw input for the side by side Android and iOS round (P5). Not analysed yet.

| Scenario | Verdict | Tester saw | Trace |
| --- | --- | --- | --- |
| 00 Happy path | PASS | Payment completed | ARQC. An earlier run (reader mode off between runs, since fixed) got C5 = 00 and 6985, app showed 'Declined'. |
| 01 Timeout | NOT RUN | Nothing happened | Stopped by the tester after 35 s. |
| 02 Card removal | INCONCLUSIVE | 'Declined' | First link already gone, reconnected. SELECT PPSE 9000, then the link was lost at SELECT AID. |
| 03 Invalid response | FAIL | 'Terminal issue' | 6700, 6D00, 6E00 as expected, lift seen. |
| 04 Interrupted transaction | not possible | - | Needs field control: desktop only. |
| 05 Delayed response | INCONCLUSIVE | 'Declined' | SELECT PPSE 9000, then link lost 1.4 s into SELECT AID (00 answered it in 0.4 s). |
| 06 Repeated command | INCONCLUSIVE | 'Declined' | Same as 05: link lost 1.2 s into SELECT AID. |
| 07 Unexpected status | PASS | 'Card error' | First link already gone, reconnected. 6A82 then 6985 as expected. |
| 08 Wallet action required | not saved | 'Wallet action required' then timeout (after tap 3) | Tap 2: GENERATE AC 6985 instead of AAC with DF4B. Report not saved: the tap 2 question was unanswered (screen made clearer). |

Open points for the side by side round: why the link drops during SELECT AID on some runs (wallet slow or ended the session, or antenna position), and why the first connection is sometimes already gone when the run starts.
