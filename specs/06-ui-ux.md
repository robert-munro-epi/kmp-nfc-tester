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
- As built (P3): under 600 dp wide the sections (Scenarios, Check, Console, Reports) move to a bottom navigation bar and the top bar shows the section name and the device chip. Top action bar (all platforms): Back on the left (single pane only, also on the system back gesture, disabled while a run is in progress), the title (and section chips on wide screens), then the visible screen's workflow actions on the right: Start and Next scenario (scenario), Stop, Restart (drops the run in progress and starts it again) and Skip, or Save to report, Run again, Next scenario and Close (run; Next scenario opens the next one in the list; Run again repeats the scenario with the same parameters and asks first if the result is not saved), Start or Run again, Skip wait, Stop, Copy result, Share (hardware check), Start, Reset, Stop (range test), Clear (console), Refresh, Share or Reveal, Export masked, Delete (reports). The bar is a standard Material top app bar: an up arrow (no text) for Back, and icon buttons with tooltips for actions (play Start, reload Restart, Run again and Refresh, stop, skip next, disk Save, close, share, copy, delete); the primary one is tinted. Actions without an icon are text buttons. Phones show up to 4 icon actions; text actions and the rest go in the overflow menu. The device chip sits on its own line under the bar. The run screen under 840 by 600 dp uses two tabs: "Result" (outcome, answer questions, save) and "Communication (N)" (timeline). It switches to Result when the run finishes. The timeline filters sit behind a "Filters" chip so the rows keep the height.

## 2. Screens

### 2.1 Device and session header
- Desktop: header bar. Android: card at the top of the scenario list.
- Shows reader or NFC state with a coloured dot (green ready, amber waiting, red problem) and a plain words fix ("Plug in the reader", "Turn NFC on", "Install the ACS driver").
- Session details: tester, phone model, app build, environment (DEV, QA, STG, INT). Asked on first start of a session, editable at any time, remembered.
- Self test: "Place any NFC card on the reader". Shows ATR, field method, result.

### 2.2 Scenario list
- Number, title, last result in this session (PASS green, FAIL red, INCONCLUSIVE amber, NOT RUN grey, number of attempts).
- Filters: tag, platform support, status; search by title.
- Multi select and "Run selected" or "Run all" (runs one after another, with the outcome questions between them).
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
- **Tree**: TLV tree. Each node: tag, name from the dictionary, length, value rendered by format (text, amount, date, hex), and a source chip (card, terminal, proprietary). Parse issues shown in red at their position.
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

### 2.9 Reports
- List of sessions: date, tester, phone, app build, counts of PASS, FAIL, INCONCLUSIVE.
- Opening a session shows the summary table (as the Markdown report) and each run's timeline and inspector, read only.
- Export: JSON trace, Markdown. Option to mask PAN and track 2 data on export.
- Lists the workspace `reports/` folder (desktop) or app storage (Android).
- Delete, and "Show in Finder" on desktop or share on Android (to commit into `reports/` from a computer).

### 2.10 Settings
Default run mode, lift and phone wait times (advanced, defaults from Python), hex grouping, theme, masking default, Android: experimental field emulation (off by default, with an explanation), presence check delay.

### 2.11 Hardware check (as built in P3)
A top level section for all platforms. Steps: place the phone (ATR, time), 10 SELECT PPSE in a row (SW, min, average and max time), 5 s of silence then one command (did the phone keep the session), lift detection without commands (time from the prompt), and a second tap. Result lines are OK, WARN, FAIL or INFO, with Copy result (Markdown) and Share on Android. Scenarios and the console wait while it runs. Run it with each new phone, reader or phone position.

A second mode, Range test, helps when the phones have to be pressed together to work. The RF field strength cannot be read on any platform, so it measures the link instead: SELECT PPSE in a loop (pause between commands: none, 100, 250 or 500 ms) and a live meter (Strong, OK, Weak, No link) from the answered share of the last 20 commands times a response time factor (1 at 50 ms or less, down to 0.4 at 300 ms or more). Also shown: last and average response time, sent and answered, drops, current and longest link time, time to find the phone again after a drop, last SW. Readers with settings (Android: presence check interval 125 ms to 2 s, polling NFC-A and B or NFC-A only) show them as chips; a change restarts polling and resets the numbers, and lasts until the app restarts (scenarios use it too). Live only, nothing is saved. Scenarios, the check and the console wait while it runs.

## 3. UX rules
- Tester facing text: short sentences, one instruction at a time, no EMV jargon in the status banner; jargon lives in the timeline and inspector.
- No em dashes or en dashes.
- The transport never waits for the UI, except where the runner explicitly asks (breakpoints, outcome questions, message acknowledgements).
- Keyboard on desktop: Space start or continue, S skip wait, N next step in step mode, Cmd+K APDU console, Cmd+F search timeline, Cmd+E export.
- Accessibility: colour is never the only signal (SW chips and verdicts also have text), minimum contrast AA, scalable text.
