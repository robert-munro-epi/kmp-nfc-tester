# 06 UI and UX

Status: draft. A starting point: the UI is refined iteratively with each phase, based on use with real phones.

Compose Multiplatform, Material 3, light and dark theme. A monospace font for all hex. One shared set of screens; the layout adapts to the window size.

## 1. Layout

### 1.1 Desktop (window 1280 px wide or more): three panes

```
+--------------------------------------------------------------------------------------------+
| NFC Payment Tester   Reader: ACR122U (fw ACR122U2, field: PN532)  Session: Anna / iPhone 15 |
|                      [Self test]                                   INT 4.12 (873) [Edit]    |
+----------------------+-----------------------------------------------+---------------------+
| SCENARIOS        [+] | 05 Delayed response              [Auto v][>]  | INSPECTOR           |
| [filter........]     | Expected: Payment completed                   | GENERATE AC         |
|                      | +-------------------------------------------+ | Cmd 80 AE 80 00 38  |
|  00 Happy path  PASS | |  LIFT THE PHONE OFF THE READER NOW   7 s  | | Rsp 77 29 9F27 ...  |
|  01 Timeout     -    | +-------------------------------------------+ |                     |
|  02 Card removal FAIL| TIMELINE                     [filter][search] | [Hex][Tree][Explain]|
|  03 Invalid resp INC | -- Tap 1 ------------------------------------ | v 77 Response tmpl  |
|  04 Interrupted  [D] |  > SELECT PPSE        9000   141 ms   ok      |   9F27 CID   80     |
|> 05 Delayed resp RUN |  > SELECT AID A00..10 9000   467 ms   ok      |     ARQC            |
|  06 Repeated     -   |  .. wait 2.0 s (critical) ............. done   |   9F36 ATC  00 2A   |
|  07 Unexpected   -   |  > GPO 10.00 EUR      9000    88 ms   ok      |   9F26 AC   1A..    |
|  08 Wallet act.  [U] |  > READ RECORD 2/1    9000    61 ms   ok      |   9F10 IAD  06..    |
|                      |  > GENERATE AC ARQC   9000   212 ms   ok  <-- |   DF4B CHVS 000000  |
|                      |  ^ Phone lifted                               |     no CDCVM flag   |
|                      |                                               |                     |
|                      | [APDU console v]                              | Card summary  DOLs  |
+----------------------+-----------------------------------------------+---------------------+
```

Badges: `[D]` desktop only (needs a capability this platform lacks), `[U]` unconfirmed, `INC` inconclusive.

### 1.2 Android phone: stacked navigation
- Scenario list -> Run screen (status banner and timeline) -> tap an APDU -> Inspector as a full screen sheet.
- APDU console and Editor are separate screens.
- Large tap targets, status banner always visible at the top while running.
- Tablet or foldable in landscape uses the two or three pane layout.
- As built: the window opens at 1600 x 960 dp. Wider than 600 dp, the sections (Scenarios, Hardware check, Console, Reports) are tabs in the top bar, styled like the run and compare tabs, one line each. Under 600 dp wide the sections (Scenarios, Check, Console, Reports) move to a bottom navigation bar and the top bar shows the section name and the device chip. Top action bar (all platforms): Back on the left (single pane only, also on the system back gesture, disabled while a run is in progress), the title (and section chips on wide screens), then the glossary icon (2.16) and the visible screen's workflow actions on the right: in Scenarios, first two top menus, each a text button with an icon and a dropdown arrow whose items have icons: Scenario (New scenario, Import scenario..., then under the selected scenario's number and title: Edit scenario, Duplicate scenario and Delete scenario... with a confirm for stored scenarios, or Duplicate to edit for bundled ones) and Sequence (New sequence... or, once built, Edit sequence..., Save as scenario and Clear sequence; 2.18), a divider, then Snapshot, Next scenario and Start on the far right (a divider separates action groups on wide screens), Stop, Restart (drops the run in progress and starts it again) and Skip, or Save to report, Run again, Next scenario, Compare with... and Close, after the Scenario and Sequence menus (finished run; Next scenario opens the next one in the list; Run again repeats the scenario with the same parameters and asks first if the result is not saved), Start or Run again, Skip wait, Stop, Copy result, Share (hardware check), Start, Reset, Stop (range test), Clear (console), Refresh, Share or Reveal, Export masked, Compare with..., Delete (reports). The bar is a standard Material top app bar: an up arrow (no text) for Back, and icon buttons with tooltips for actions (play Start, reload Restart, Run again and Refresh, stop, skip next, disk Save, close, share, copy, delete); the primary one is tinted. Actions without an icon are text buttons. Phones show up to 4 icon actions; text actions and the rest go in the overflow menu, and the Scenario and Sequence menus always go there, below a divider, as their items under a "Scenario" and a "Sequence" heading. The reader and session chips sit on one line under the bar, never wrapped (the line scrolls sideways; phones use a shorter session label, for example "Rob · (iOS), INT · incomplete"). The run screen uses tabs on every screen size: "Scenario" (the scenario as run: summary, notes, instructions, expected outcome, what the reader needs, validation and the flow with its breakpoints), "Answers" (answer questions, note, save), "Communication (N)" (timeline, plus the console in Step and Breakpoints modes) and, when the run has any, "Problems (N)" (deviations and warnings). On phones the tab row scrolls sideways and the labels are short and on one line: Scenario, Answers (a dot when there is something to save, Saved once saved), APDUs (N), Problems (N), Snaps (N). It shows Communication while running and switches to Answers when the run finishes. The timeline filters sit behind a collapsed "Filters" chip on every screen size so the rows keep the height; the chip shows the number of active filters ("Filters (2)") and an x next to it resets them. Kind chips (APDUs, Timing, Messages) show only the chosen kinds, none chosen shows all; then Problems only and a search field with its own x. No copy buttons on the timeline (export from Reports). On wide screens the master and detail panes (scenario list, editor outline, reports list, timeline and inspector) are split by a divider the tester can drag; the widths are kept while the app runs.

## 2. Screens

### 2.1 Device and session header
- Desktop: header bar. Android: card at the top of the scenario list.
- Shows reader or NFC state with a coloured dot (green ready, amber waiting, red problem) and a plain words fix ("Plug in the reader", "Turn NFC on", "Install the ACS driver").
- Session details: tester, phone model, app build, environment (chips DEV, INT, UAT, PROD; no free text, an older value not in the list shows as an extra chip). Asked on first start of a session, editable at any time, remembered. As built: two dialogs. The reader chip (reader name) opens Reader: reader choice, details, Reconnect and Self test, acting at once. The session chip (tester and what is under test), the Under test tags and Update open Session, which edits a draft; Save (shown once something changed) applies it, Cancel drops it, and a tap outside the dialog does not close it while there are unsaved changes. On the desktop the dialog lists the phones on USB as chips that fill Phone and OS: Android phones through adb (`getprop`: marketing name, or maker and model, and Android version, for example "Xiaomi 14T Pro, Android 15"), iPhones through usbmuxd and lockdownd (model from ProductType and iOS version, for example "iPhone 15 Pro, iOS 18.2"; the iPhone must be unlocked and trust this computer). Camera phones are left out; Rescan (a button) searches again.
- Under test (as built): a top bar chip "Under test: <phone> (<OS>), build <x>, <env>" (amber when the phone or build is missing) opens the session details. The start panel and the answer panel before Save show the same line with Set/Change, and a warning when incomplete; it does not block Start. On desktop with adb, the session dialog offers "Use <device> (adb)" for connected phones (not camera phones). Each saved run keeps these values (07-trace-and-reports.md section 2); the run result, Reports and Compare show them.
- Self test: "Place any NFC card on the reader". Shows ATR, field method, result.

### 2.2 Scenario list
- Number, title, last result in this session (PASS green, FAIL red, INCONCLUSIVE amber, NOT RUN grey, number of attempts).
- Filters: tag, platform support, status; search by title.
- Multi select and "Run selected" or "Run all" (runs one after another, with the outcome questions between them). As built: sequences (section 2.18).
- Context menu: Run, Open in editor, Duplicate, Export, Show file.

### 2.3 Run screen
Top to bottom:
1. **Header**: title, summary, expected outcome(s), notes, environment warning (for example "This scenario is for INT builds, the session says QA").
2. **Before start**: phone instructions as a numbered list, parameter fields with defaults, run mode selector (Auto, Step, Breakpoints), Start button.
3. **Status banner** while running: one big instruction at a time, from the runner: "Place the phone on the reader (115 s)", "Lift the phone off the reader NOW", "Tap 'Try again' in the app now (38 s)". Countdowns show a Skip button; if the wait is critical, the button says "Skip (spoils the timing)" and asks for confirmation.
4. **Timeline** (2.4).
5. **After the run**: warnings and "not provoked" problems in plain words, then the outcome question(s) as large radio buttons with the outcome labels, then an optional note (mandatory for "Something else"). Then the verdict card with its reason and buttons: Run again, Next scenario, Open report.

### 2.4 Live APDU timeline
One row per trace event, appended live; auto scroll unless the user has scrolled up (then a "new events" pill).

| Row type | Shows |
| --- | --- |
| Tap separator | "Tap 2 of 3", phone detected time, ATR on hover |
| APDU | Direction arrow, label, command name (from CLA/INS), short summary of the response (for example "ARQC, ATC 42" or "AID list: CB, Visa"), SW chip with meaning on hover, duration, expectation badge (ok, deviation with reason) |
| Repeated or resent APDU | Collapsed: "SELECT AID CB again x11", expand to see each |
| Wait | Planned and actual time, progress bar while running, "skipped" tag, "critical" tag |
| Field | Field off or on, method, "fallback used" warning |
| Lift | "Phone lifted after 9.6 s" or "Phone stayed, field cycled instead" |
| Message | The text shown to the tester |
| Manual | APDUs sent from the console or edited in step mode, highlighted in purple |
| Note and warning | Runner notes (for example "GPO data built from the card's PDOL") and warnings |

SW chip colours: `9000` green; `61XX`, `62XX`, `63XX` amber; other errors red; no answer grey.

Gap indicator: between two APDUs in the same tap, the silence time is drawn as a thin bar; above 2500 ms it turns amber with the hint "iOS ends the session after about 3 s of silence".

Toolbar: filter by row type, search (label, hex, tag), copy selected rows (as hex, as the Markdown table, as JSON), export.

### 2.5 Inspector
Opens for the selected timeline row. Tabs:
- **Hex**: command and response in hex and ASCII, 16 bytes per line, offsets. Selecting a TLV node highlights its bytes (tag, length and value in three shades), and selecting bytes highlights the node.
- **Tree**: TLV tree. Each node: tag, name from the dictionary, length, value rendered by format (text, amount, date, hex), and a source chip (card, terminal, proprietary). Parse issues shown in red at their position. Selecting a node shows its description and, when a decoder exists, the full breakdown in plain words (bits, AFL entries with the READ RECORDs they produce); the book reference is a small last line, so nothing needs looking up in the EMV book.
- **Explain**: decoded views (04-emv-engine.md section 7) for every tag with a decoder: bit tables with set bits highlighted and a one line meaning each. For the command side of GPO and GENERATE AC: the **DOL table** (tag, name, length, value sent, source: default, override, clock, random, zero filled).
- **Card summary**: the run's `CardState`: AIDs, chosen AID and why, PDOL, AIP, AFL with its records, CDOL1, CVM list, last cryptogram and DF4B.
- **Raw**: the trace event as JSON.

Every tag name links to a small dictionary card (description, format, source, reference such as "B3 Annex A").

### 2.6 Step-through and breakpoints
- Mode selector before start and in the run toolbar: **Auto**, **Step** (pause before every command), **Breakpoints** (pause on steps marked `breakpoint`, and optionally on any deviation, or on a chosen SW).
- Breakpoints can be toggled on timeline rows of the current scenario (they apply to the next runs in this session, not saved to the file unless done in the editor). As built (P2): toggled with a dot before each command in the scenario's Flow list instead, see 08-roadmap.md.
- When paused, a bar appears above the timeline:
  ```
  PAUSED before GENERATE AC   phone in field, silence 1.8 s (iOS ends the session at about 3 s)
  [Send]  [Edit and send]  [Skip]  [Continue]  [Stop]
  ```
- "Edit and send" opens the APDU editor with the built command and its DOL table, so single values (amount, TTQ) can be changed without hex arithmetic. Lc is recalculated.
- Any edit or skip marks the run **modified**: a purple badge on the run, and the verdict is INCONCLUSIVE with the reason "modified by hand".
- Step mode is mainly useful with cards, Android HCE or the replay transport, since the iPhone session ends after about 3 s. The UI says so once, the first time Step mode is chosen.

### 2.7 APDU console
- A collapsible panel under the timeline (desktop), a screen on Android.
- Hex input with live validation (even length, header complete, Lc consistent), spaces optional, paste friendly.
- Builders: SELECT (by AID from the card's list, or by name), GPO (from current PDOL, editable DOL table), READ RECORD (SFI and record pickers, or "all from AFL"), GET DATA (common tags: 9F36 ATC, 9F17, 9F13, 9F4F), GENERATE AC (AAC, TC, ARQC).
- History with up and down arrow keys; saved snippets.
- Works when: idle with a card or phone on the reader (own trace, "manual session"), or paused inside a run (recorded as manual in the run's trace).
- Responses appear in the timeline and open in the inspector.

### 2.8 Scenario editor
```
+----------------------------------------------------------------------------------+
| Edit: 05 Delayed response (copy)          [Form | JSON]   [Validate] [Save] [Run]|
+----------------------------------+-----------------------------------------------+
| General                          | Step: GPO after the delay                     |
|  Title, number, summary, notes,  |  Operation   [gpo v]                          |
|  status, tags, environments      |  Label       [GPO after the delay        ]    |
| Instructions (list)              |  Delay before [${gpo_delay_ms}] critical [x]  |
| Parameters (list)                |  Terminal overrides  amount [ 10.00 EUR ]     |
| Terminal                         |  Fallback data [0000000010000978...]          |
| Outcomes                         |  Expect  SW [9000]  cryptogram [-]  flags [ ] |
| Flow                             |  Breakpoint [ ]                               |
|  v Tap 1                         |                                               |
|     1 SELECT PPSE                | Problems                                      |
|     2 SELECT AID (auto)          |  ! Delay before 2000 ms is fine (< 2500)      |
|     3 GPO after the delay  <--   |                                               |
|     4 READ RECORDs               | Platforms                                     |
|     5 GENERATE AC                |  macOS: OK   Android: OK                      |
|  [+ tap] [+ wait] [+ message]    |                                               |
+----------------------------------+-----------------------------------------------+
```
- Left: outline with drag and drop reordering of flow items and steps, add buttons per level.
- Right: form for the selected item, fields depend on `op`. Hex fields validated; amounts entered as money and stored as minor units.
- Form and JSON views stay in sync; invalid JSON shows the error at its line and blocks switching back to Form until fixed.
- Problems panel: errors and warnings from 05-scenario-format.md section 8, each clickable to jump to the item.
- Platforms panel: required capabilities vs. this platform and the other one.
- Scenarios in the workspace `scenarios/` folder are editable in place. Bundled scenarios (Android, or desktop without a workspace) open read only with a "Duplicate to edit" button.
- After saving, the desktop app reminds the author to commit the file.
- Run from the editor uses the unsaved version and marks the run "draft scenario" in the trace.
- As built (P4):
  - Entry points: New scenario and Import scenario... in the Scenario top menu; Edit scenario (stored files) or "Duplicate to edit" (bundled files) there once a scenario is selected.
  - Desktop: the store is the workspace `scenarios/` folder. Run from the repo checkout, that folder replaces the bundled scenarios and every file is editable in place; elsewhere (`~/NfcPaymentTester/scenarios`) its files are added to the bundled ones. Import and Export use the system file dialog.
  - Android: created, duplicated and imported scenarios are kept in app storage and listed with the bundled ones (a stored file with a bundled file's name replaces it on that phone). Import uses the system file picker, Export is Share.
  - Reordering uses move up and move down buttons on the selected outline row (no drag and drop). Phones show the outline, then one item's form; Back returns to the outline.
  - Top bar: Save, Run draft (disabled while there are errors), Duplicate, Export or Share, Delete (stored files), Close (asks when there are unsaved changes).
  - Changing the id renames the file on Save; Save refuses an id that another stored file already uses. Saving with errors is allowed, the list then shows the scenario as Invalid.
  - Amounts are typed as money with 2 decimals (10.50) and stored in minor units; number fields also take `${param}`.
  - Questions with `ask_after` (05-scenario-format.md section 7.1) appear in a dialog when their tap ends; Continue is enabled once they are answered.

### 2.9 Reports
- List of sessions: date, tester, phone, app build, counts of PASS, FAIL, INCONCLUSIVE.
- Opening a session shows the summary table (as the Markdown report) and each run's timeline and inspector, read only.
- Export: JSON trace, Markdown. Option to mask PAN and track 2 data on export.
- Lists the workspace `reports/` folder (desktop) or app storage (Android).
- Delete, and "Show in Finder" on desktop or share on Android (to attach to a ticket).
- As built: the bar has New report, Import report and Refresh. New report (after confirming) sends the next saved run to a new session file; the session details stay; not while a run is on screen and not saved. Import report reads a Python tester or Markdown report, or a session JSON (07-trace-and-reports.md section 7) and opens it. Click a report's name to rename it in place (Enter or the tick keeps it, Escape or the cross cancels); the name shows in the list, the report and Compare, and the session folder and files are renamed to `<date-time> <name>` (07 section 4). The list tags the current session and imported ones. Under the run title, "Under test" shows a tag per field (OS, phone, build, environment; a missing phone or build is an amber "Add phone model" or "Add app build" tag that opens the editor; the OS and environment chips do not fill them) and an Update button (the start panel shows the same row for the session): OS chips, phone, app build and environment, applied to the shown run or all runs; all runs also sets the session header, and for the current session the session details, so later runs match. JSON and Markdown are rewritten.

### 2.10 Settings
Default run mode, lift and phone wait times (advanced, defaults from Python), hex grouping, theme, masking default, Android: experimental field emulation (off by default, with an explanation), presence check delay.

### 2.11 Hardware check (as built in P3)
A top level section for all platforms. Steps: place the phone (ATR, time), 10 SELECT PPSE in a row (SW, min, average and max time), 5 s of silence then one command (did the phone keep the session), lift detection without commands (time from the prompt), and a second tap. Result lines are OK, WARN, FAIL or INFO, with Copy result (Markdown) and Share on Android. Scenarios and the console wait while it runs. Run it with each new phone, reader or phone position.

A second mode, Range test, helps when the phones have to be pressed together to work. The RF field strength cannot be read on any platform, so it measures the link instead: SELECT PPSE in a loop (pause between commands: none, 100, 250 or 500 ms) and a live meter (Strong, OK, Weak, No link) from the answered share of the last 20 commands times a response time factor (1 at 50 ms or less, down to 0.4 at 300 ms or more). Also shown: last and average response time, sent and answered, drops, current and longest link time, time to find the phone again after a drop, last SW. Readers with settings (Android: presence check interval 125 ms to 2 s, polling NFC-A and B or NFC-A only) show them as chips; a change restarts polling and resets the numbers, and lasts until the app restarts (scenarios use it too). Live only, nothing is saved. Scenarios, the check and the console wait while it runs.

### 2.12 Snapshots (as built)
A camera button group in the top bar of the scenario start screen and of the run (during and after it): the camera icon takes a snapshot straight away with the current choices (on the start screen it opens the settings), and the attached dropdown arrow opens a menu with "Snapshot with a note...", then sections: Record data (check items for each source: run state, tester app screen, phone screenshot, camera phone photo), Record events ("Taps on the camera phone screen", "At each step", "When the run ends", "After the lift") and Settings ("Phones and cameras...", the dialog). The dialog also sets the image size in the report: Full (PNG as taken), Large 1568 px, Medium 1024 px (default) or Small 768 px; images are scaled to that longest side and saved as JPEG, so reports stay small and cost fewer tokens when an AI tool reads them. The dialog has checkboxes for what to keep:
- Run state: the status line (or the result once finished), the last command and the number of events so far.
- Tester app screen: drawn from the app's own Compose layer, so no screen recording permission is needed. Dialogs are not in it.
- Phone under test screen: `adb exec-out screencap -p` on the desktop (adb from `ANDROID_HOME`, the Android SDK in the home folder, Homebrew or `PATH`). With several phones on adb the dialog lists them to pick one. Android returns a black image when the app on screen blocks screenshots (secure window); the snapshot then keeps a note saying so instead of the image. A build of the app under test that allows screenshots is needed for pictures, or use the camera phone. Not available on the Android tester app.
- Phone under test photo from the camera phone: a second phone (Android or iPhone) runs the NFC Tester Camera app (`camera/`), on a stand pointed at the phone under test. It keeps its preview running, so a photo takes a fraction of a second, and it is not blocked by secure windows. The tester finds it by itself over USB: Android camera phones through `adb forward` (USB debugging on), iPhones through macOS's own usbmuxd (nothing to install; the iPhone must be unlocked and trust this computer, and the camera app open). Or type its Wi-Fi address (shown on the camera app) in the dialog; that is the only way on the Android tester app. A camera phone on adb is left out of the phone screenshot list. Photos are upright JPEG, at most 1600 pixels on the long side.
- Tapping the camera phone's screen takes a photo there and then, stamped with the phone's clock. While a run is on screen, the tester fetches tapped photos every second and adds them as snapshots of kind `camera`, placed at the tap time from the run start (the phone clock corrected by its offset to the tester's, measured on the first fetch). Taps from more than 2 s before the run start are dropped; the camera app keeps at most 50 waiting. Switch it off with "Taps on the camera phone screen" in the snapshot menu or dialog. Snapshot lists and reports show snapshots in time order with their offset, for example "+2.4 s".

Camera protocol (camera/link, TCP port 38517, one connection per request): `PING` answers `OK <model>`; `SHOOT` answers `OK <length>` and the JPEG bytes; failures answer `ERR <message>`.

Plus an optional note, and when to take them by themselves:
- At each step (off by default): at each scenario item as the runner reaches it (tap start, phone detected or no phone, after a wait, lift, questions after a tap). They never hold up the runner: one is taken at a time, and steps that come while one is still being taken are skipped and counted in the next snapshot's problems (a whole tap takes under half a second, an adb screenshot up to a second). Kind "step", the note is the step.
- After the lift (on by default, 2 snapshots 3 s apart; the dialog sets None, 1, 2, 3 or 5, every 1, 2, 3, 5 or 10 s): when the phone leaves the reader at a lift item (lift result gone or left while sending), timed from the lift, so the wallet result screen is caught as it changes. For a run without a lift item the tester waits up to 60 s after the run for the phone to be lifted. They go on after the run ends and stop when another run starts; a new lift restarts the series. Kind "lift", the note is the time after the lift, for example "3.0 s after the lift".
- When each run ends (on by default; waits 1.5 s when the phone screenshot is chosen, as the wallet shows its result after the lift). Kind "result".

A snapshot taken by hand during the run also adds a Note to the trace, so it shows in the timeline at that point. The run screen shows a Snapshots tab with thumbnails (click to enlarge); saved sessions in Reports have the same view. Stored as 07-trace-and-reports.md section 2.2.

### 2.13 Compare runs (as built)

Why: the same scenario can behave differently from run to run (wallet state, timing, data). Comparing two runs shows where.

- Compare with...: on a finished run (saved or not) and on a run in Reports. The picker lists the run on screen when not saved, the runs of this session, then the runs of every saved report (newest first), "Same scenario only" ticked by default. Comparisons are A against B; Swap exchanges them.
- Header: A and B (title, under test, warnings) on the left; the verdict top right in a framed badge, IDENTICAL (green) or DIFFERENT (red), with the count of differing steps and result fields under it.
- Flow tab: the steps of both traces (taps, APDUs, failed APDUs, waits, lifts, no phone) aligned by scenario step (step id or label, repeat index, tap, occurrence) with a longest common sequence, so a step missing on one side shows as "only in A" or "only in B". Each row shows the status word and command name, and the step time (APDU duration, wait, lift time) on each side. Differing rows are tinted and open to show the values that differ: status word with its meaning, DOL values sent (GPO, GENERATE AC) and response TLV values received, each with its decoded meaning (for example the AFL entries, or C5 wallet state), plus the deviation. "Only differences" hides the same rows. The value rows use the same columns as the step rows, so A values sit under A and B under B. Matching steps say "identical"; when no step and no result field differs, the header shows IDENTICAL.
- Values that change on every transaction are hidden by default ("Show changing values" in the bar): ATC 9F36, application cryptogram 9F26, unpredictable number 9F37, signed dynamic data 9F4B, issuer application data 9F10, ICC dynamic number 9F4C, date 9A, time 9F21, 9F6E. A step where only these differ counts as the same.
- Result tab: verdict, status, observed outcome, each question's answer, problems, warnings, note.
- Details tab: scenario (and whether its file changed between the runs), parameters, mode, modified by hand, start, duration, the phone under test, app build and environment of each run, and the session details (tester, reader, tester app). The header shows what each side tested and warns "Different phone, build or environment under test" when they differ.
- Snapshots tab (when either run has any): snapshots in time order, paired by position, A next to B, with the camera photo, phone screenshot and tester app image.
- Nothing is saved: the comparison is a view of two runs.

### 2.14 Look (as built): Wero design system
- `WeroTheme` (ui) maps the design system colour tokens (action, surface, text, border, alert) onto the Material 3 colour scheme and sets the GT Walsheim Wero font on every text style, so Material components follow Wero. Monospace text (hex, APDUs) keeps its font. Light or dark follows the system.
- Buttons are design system buttons (small, sized to the label): `MainButton` (filled, the main action of a dialog or panel), `SecondButton` (outlined), `QuietButton` (text, Cancel, Copy, Show), `DangerButton` (destructive, Delete and leave without saving).
- Top bar: on wide windows primary actions (Start, Stop, Save) are filled buttons with their icon and label; on phones they stay icons.
- Run problems show as a design system error alert with See Problems.
- Status colours (pass, warning, error, manual) and the Compare A and B colours are unchanged.

### 2.15 Kept between app starts (as built)

The tester's choices are saved as they change and restored at the next start (multiplatform-settings: Java Preferences node `com/epi/nfctester` on desktop, SharedPreferences `nfc-tester` on Android). Kept: session details (tester, phone, OS, app build, environment), the chosen reader (connected again at start), run mode and break on deviation, snapshot settings (what to keep, at each step, at the end, after the lift count and interval, image size, camera taps, chosen phone and camera), the camera phone address, Compare's hide changing values, and the last 50 console commands. Not kept: pane widths, filters, open tabs and run results (runs live in reports).

### 2.17 Phone log (as built, desktop)

The wallet app's log lines on the phone under test, recorded with each run so the on-screen message is explained by what the wallet SDK decided. Switch: Snapshots menu, Record data, "Phone log (wallet app lines)", or the snapshot settings with the wallet app id (default `eu.epicompany.wero.wallet`, kept between starts).
- Phone: a phone on USB that is not the camera phone and, when the session's phone OS is set, of that OS (never another phone: with the iPhone under test and only the Android phone on USB the run gets 'no iOS phone under test on USB'); with several, the one matching the session's phone.
- Android: at the start the app ids starting with the wallet app id are resolved to Linux uids (`adb shell pm list packages -U`); `adb logcat -v epoch --uid=<uids> -T <run start>` streams until the run is saved (the wallet writes about 1000 lines a second, so the phone's buffer would lose the start of the run if read only at the end). Phone clock differences are measured with `adb shell date`.
- iPhone: `idevicesyslog` (libimobiledevice, `brew install libimobiledevice`) streams during the run; lines from processes named `wero...` (the product name: `wero INT`, `wero QA`) or `Epi...` are kept. The wallet logs with `os.Logger` without `privacy: .public`, so messages may show as `<private>`.
- Recording: from the run start until Save to report (or the next run starts, at most 5 min after the run ends), so the wallet's result screen and later lines are in. Every line of the wallet is kept, with time from the run start, level, tag and text; key material is redacted (07 section 2.3). The lines include HTTP client lines: share reports with care.
- iPhone: only system framework lines of the wallet process arrive (CoreNFC connect, disconnect, field and errors such as the NFC cool-down); the wallet's own messages and APDU bytes are `<private>`.
- Summary: SDK outcome (`Transaction completed: <outcome>`), incidents, authenticated and time since the last authentication, APDUs the wallet received, and screen states (`scanState updated:`).
- Run screen: a Phone log tab ("Phone log (N)..." while recording; the kept lines show live, refreshed each second, under a "Recording until the run is saved" note). Reports: a Phone log chip and a summary line. Compare: a Phone log row with the summaries. Markdown: a Phone log section per run.
- Android terminal app: not available (the phone under test is another device).

### 2.18 Sequences (as built)

The Sequence top menu in Scenarios has New sequence... (Edit sequence... once built). The sequence dialog lists the chosen scenarios in order (Up, Remove; a scenario can be added more than once), chips to add any scenario, the gap between scenarios in ms (default 200, 0 to 600000) and an Auto check box, an Auto skip lifts check box (no tap waits for the lift, except the lift between scenarios when Between scenarios is Lift the phone) and Between scenarios: Lift the phone (default), Field off for the gap, no lift (needs field control; the gap is the hold time) or Field left on, no lift (05-scenario-format.md section 10; without a lift Auto is forced on). With Auto off, each scenario's questions are asked when it ends and the next one starts after Continue; Answer later continues at once and leaves them for the Answers tab, where they must be answered before Save. With Auto on, the run does not stop between scenarios and all questions come at the end. Create (Update once built) adds the sequence at the top of the list as "SEQ  Sequence: 11 → 00" and opens it; it runs, saves and compares like any scenario (one run, one verdict; 05-scenario-format.md section 10). The Sequence menu then has Edit sequence... (the dialog), Save as scenario (the editor, with a copy) and Clear sequence (removes it from the list, and the dialog starts empty; disabled while the sequence runs). Run again and Restart on a sequence run use the sequence as last updated. The sequence lasts for the app session.

### 2.16 Glossary (as built)

The acronyms and terms seen in the app and specs (EMV commands, tags, cryptograms, NFC hardware, Epi and Wero, app terms), each with the short form, what it stands for and what it means here. Not a section: a book icon in the top bar, on every screen, left of the screen's actions. Clicking it turns it into a search field (search icon, x on the right to close; Escape also closes) with a dropdown under it:
- Nothing typed: two columns, Recent (terms opened last, newest first, up to 12, kept between starts) and On this page (the glossary acronyms in what the current screen shows, in order of appearance). On this page matches whole words, case sensitive, only spellings without lower case letters (plus adb), so words like Run or Lift do not match everything; a term's tags count too (TTQ is also 9F66). The screen gives its text to the top bar: the scenario texts and step labels, the trace (with the tags in each response's TLVs and in its PDOL / CDOLs, as the decoded tree shows them), the phone log, the hardware check lines, the compared runs or the report's runs.
- Something typed: the matches on the short form, what it stands for and what it means; short form matches first.
- A term shows its short form and what it stands for; clicking it also shows what it means and puts it first in Recent.
- Clicking outside hides the dropdown; with nothing typed it also closes the field. Phones: the open field takes the whole top bar and the columns are stacked (On this page first).
Source: `ui/.../Glossary.kt`.

## 3. UX rules
- Tester facing text: short sentences, one instruction at a time, no EMV jargon in the status banner; jargon lives in the timeline and inspector.
- No em dashes or en dashes.
- The transport never waits for the UI, except where the runner explicitly asks (breakpoints, outcome questions, message acknowledgements).
- Keyboard on desktop: Space start or continue, S skip wait, N next step in step mode, Cmd+K APDU console, Cmd+F search timeline, Cmd+E export.
- Accessibility: colour is never the only signal (SW chips and verdicts also have text), minimum contrast AA, scalable text.
