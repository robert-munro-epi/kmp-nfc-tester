# 05 Scenario format

Status: draft. Format version 1. Not compatible with the Python format; the 9 Python scenarios are migrated once (appendix A).

## 1. Why a new format

The Python format grew step by step: tap boundaries are implied by `end_tap` and `wait_for_phone_s`, one step can mix a message, a wait, a field change and a command, outcomes are fixed to one or two questions, and the platform cannot tell in advance which hardware a scenario needs. The new format makes taps, waits and outcomes explicit, so the editor, the validator and the capability check can work on it.

## 2. Files

- One scenario per file: `<id>.scenario.json`. Shared scenarios live in `scenarios/` in the repo (the desktop workspace, see 02-architecture.md section 6) and are shared by committing them. A copy is bundled into the apps at build time; a workspace file with the same `id` wins over the bundled copy.
- `scenarios/outcomes.json` holds the outcome catalogue (section 7).
- Ordering in the list uses the `number` field, not the file name.

## 3. Top level

```json
{
  "format": "nfc-tester-scenario/1",
  "id": "delayed-response",
  "number": 5,
  "title": "Delayed response",
  "summary": "Full valid payment, with extra latency before the reader sends GPO.",
  "notes": "Up to 2000 ms is tolerated. From about 3000 ms iOS ends the session.",
  "status": "confirmed",
  "tags": ["timing"],
  "environments": [],
  "instructions": [],
  "parameters": [],
  "terminal": {},
  "outcomes": [{"id": "result", "question": "What did the app show?", "expected": "success"}],
  "flow": []
}
```

| Key | Required | Type | Meaning |
| --- | --- | --- | --- |
| `format` | yes | string | Always `nfc-tester-scenario/1` for this version |
| `id` | yes | string | Stable kebab case id, unique. Used in traces and reports |
| `number` | yes | int | Menu number, shown as `05` |
| `title`, `summary` | yes | string | Shown in the list and on the run screen |
| `notes` | no | string | Extra context on the expected outcome (was `expected_note`) |
| `status` | no | `confirmed`, `unconfirmed`, `disabled` | Default `unconfirmed`. `confirmed` only when the outcome was seen on a real phone. `disabled` hides it from the list |
| `tags` | no | string[] | Free filter tags |
| `environments` | no | string[] | App environments it makes sense for (for example `["INT"]`). Empty means all. The run screen warns if the session environment is not listed |
| `instructions` | no | string[] | Phone steps shown before start. Default: the standard three steps (open payment screen, press Start and place the phone, lift when asked) |
| `parameters` | no | Parameter[] | Values asked before the run (section 6) |
| `terminal` | no | TerminalConfig | Terminal data defaults for this scenario (section 5) |
| `outcomes` | yes | Outcome[] | One or more questions to the tester, each with its expected answer (section 7) |
| `flow` | yes | FlowItem[] | Taps, waits and messages, in order (section 4) |

## 4. Flow

### 4.1 Flow items

A flow is a list of items. Each item has a `type`.

**`tap`**: the phone is on the reader.
```json
{
  "type": "tap",
  "id": "tap2",
  "label": "Tap 2 of 3",
  "prompt": "Tap 2 of 3: place the phone on the reader NOW.",
  "wait_for_phone_s": 60,
  "steps": [],
  "end": "lift",
  "lift_timeout_s": 10,
  "fallback": "field_cycle"
}
```
| Key | Default | Meaning |
| --- | --- | --- |
| `id` | `tap<n>` | Referenced by outcomes (`ask_after`) |
| `label` | `Tap <n>` | Shown in timeline and report |
| `prompt` | "Place the phone on the reader" | Shown while waiting |
| `wait_for_phone_s` | 120 for the first tap, 60 after | No phone in time: first tap gives status `no_phone` (the tester can retry), later taps give `no_second_tap` (INCONCLUSIVE) |
| `steps` | required | Steps inside the tap (4.2) |
| `end` | `lift` | `lift`: ask the tester to lift the phone and detect it without sending anything. `none`: the tap already ended (for example after `send_until_lift` or `field_off`) |
| `lift_timeout_s` | 10 | How long to wait for the lift |
| `fallback` | `field_cycle` | What to do if the phone stays: `field_cycle` (off 1.5 s, on; recorded with a warning) or `none` |

**`wait`**: time between taps, field on, nothing sent.
```json
{"type": "wait", "label": "Phone away, before Try again", "duration_ms": 40000, "critical": true,
 "message": "Keep the phone away from the reader."}
```
`duration_ms` is a number or a parameter reference `"${param_id}"`. `critical: true` means skipping it makes the run INCONCLUSIVE.

**`message`**: text shown to the tester. `{"type": "message", "text": "...", "require_ack": false}`. With `require_ack` the flow pauses until the tester presses Continue.

A flow without any `tap` keeps the reader fully idle for the whole run (no polling, commands or field control). This replaces `"reader": false`.

### 4.2 Steps inside a tap

Each step has an `op`, plus the common keys:

| Common key | Meaning |
| --- | --- |
| `id` | Optional, for breakpoints and references |
| `label` | Shown in timeline and report. Default is the command name |
| `message` | Text shown before the step runs |
| `repeat` | Send the step's command(s) this many times (default 1) |
| `expect` | Preconditions (4.3) |
| `breakpoint` | `true` pauses before this step in Breakpoints mode |
| `delay_before_ms` | Wait with the field on before the step (number or `${param}`). Silence of about 3 s ends the iOS session, so the editor warns above 2500 |
| `critical_delay` | `true` if skipping `delay_before_ms` makes the run INCONCLUSIVE |

| `op` | Keys | Behaviour |
| --- | --- | --- |
| `apdu` | `hex` | Sends the APDU as written |
| `select_ppse` | | `00 A4 04 00 0E 2PAY.SYS.DDF01 00`; stores the AID list |
| `select_aid` | `aid` (`"auto"` default, or hex), `fallback_aid` | Auto picks from the PPSE list (04-emv-engine.md section 5) |
| `gpo` | `fallback_data`, `terminal` | Builds PDOL data from the card's PDOL; label shows the amount (`GPO 10.00 EUR`) |
| `read_records` | `fallback_afl` | One READ RECORD per record in the AFL |
| `generate_ac` | `request` (`ARQC` default, `TC`, `AAC`), `cda` (true: P1 bit 10 asks for a CDA signature, so ARQC is sent as `80 AE 90 00`), `fallback_data`, `terminal` | Builds CDOL1 data. Skipped with a note if the card returned its cryptogram in GPO and has no CDOL1 |
| `field_off` | `on_after_ms` (optional) | Switches the field off; if `on_after_ms` is set, back on after that time, then waits 8 s for the phone. If it does not come back, the tap ends with `link_lost` (expected, the app ended its session). Needs `FIELD_CONTROL` |
| `send_until_lift` | `hex`, `interval_ms` (500), `timeout_s` | Resends the command until the phone leaves. Not lifted in time gives `not_lifted` (INCONCLUSIVE). A deviation stops it. The tap's `end` must be `none` after it |

`terminal` on `gpo` and `generate_ac` overrides terminal values for that command only (same keys as section 5), for example `{"amount_minor": 150000}`.

### 4.3 Expectations (preconditions only)

```json
"expect": {"sw": "9000", "cryptogram": "AAC", "wallet_flags": ["cdcvm_required"]}
```
| Key | Type | Meaning |
| --- | --- | --- |
| `sw` | string or string[] | Exact SW (`"6985"`) or pattern (`"61XX"`) |
| `cryptogram` | `ARQC`, `TC`, `AAC` | From CID (generate_ac only) |
| `wallet_flags` | string[] | DF4B flags that must be set: `cdcvm_required`, `context_conflicting` |
| `tags_present` | string[] | Tags that must appear in the response |

Expectations only describe what the **reader** must provoke, never what the wallet or app should do. A miss makes the run INCONCLUSIVE, never PASS or FAIL. Do not change a scenario's expectations to make an outcome match.

## 5. Terminal configuration

```json
"terminal": {
  "amount_minor": 1000,
  "amount_other_minor": 0,
  "currency": "978",
  "country": "250",
  "transaction_type": "00",
  "terminal_type": "22",
  "ttq": "26800000",
  "merchant_name": "Test Terminal",
  "tags": {"9F33": "E0F0C8"}
}
```
All keys optional; missing keys use the defaults in 04-emv-engine.md section 3. `tags` sets any other tag by hex. Date, time and unpredictable number are always generated and cannot be fixed in a scenario (they can be fixed in tests through the injected clock and random source).

## 6. Parameters

```json
"parameters": [
  {"id": "gpo_delay_ms", "label": "Delay before GPO in ms", "type": "duration_ms", "default": 2000, "min": 0, "max": 10000}
]
```
Types: `duration_ms`, `int`, `amount_minor`, `string`. Referenced as `"${gpo_delay_ms}"` in `duration_ms`, `delay_before_ms` and `terminal` values. The chosen values are stored in the run's trace and shown in the report.

## 7. Outcomes

### 7.1 Scenario outcomes
```json
"outcomes": [
  {"id": "tap2", "question": "What did the app show after tap 2?", "expected": "action_required", "ask_after": "tap2"},
  {"id": "final", "question": "What did the app show after tap 3?", "expected": "success"}
]
```
- `expected` must be an id from `outcomes.json`.
- `ask_after` (optional) is a tap id: the question is shown as soon as that tap has ended (after its lift). The run waits for the answer (Continue) before the next flow item, so a `wait` after that tap starts only once the tester answers; use it where tester time between taps does not matter. Without it, questions are asked after the run. Mid run answers stay editable until the run is saved.
- If the run stops before a tap with a question (for example `no_second_tap`), that question is not asked.
- PASS needs every asked answer to match. A note is mandatory if any answer is `other`.

### 7.2 Outcome catalogue `outcomes.json`
```json
[
  {"id": "success", "label": "Payment completed (happy path)", "expectable": true},
  {"id": "nothing", "label": "Nothing changed, still on 'Hold near reader'", "expectable": false},
  {"id": "other", "label": "Something else (describe it next)", "expectable": false, "note_required": true}
]
```
Full list in 01-product-spec.md section 7.1. `expectable: false` outcomes can be answered but not used as `expected`.

## 8. Validation rules

Errors (cannot be saved or run):
1. `format`, `id`, `number`, `title`, `summary`, `outcomes`, `flow` present; `id` unique; `number` unique among enabled scenarios.
2. Every `expected` is an expectable outcome id; every `ask_after` is an existing tap id.
3. Every `${param}` reference exists and its type fits.
4. `apdu.hex` and `send_until_lift.hex` are even length hex, at least 4 bytes, with a consistent Lc if present.
5. `send_until_lift` is the last step of its tap, and that tap has `end: "none"`.
6. `field_off` without `on_after_ms` is the last step of its tap, and that tap has `end: "none"`.
7. Unknown keys are errors (catches typos).

Warnings (can be saved):
1. `delay_before_ms` above 2500 inside a tap (iOS ends the session after about 3 s of silence).
2. Waits that set up timing are not marked `critical`.
3. A command after an expected `6985` in the same tap (the phone's session is dead after the first 6985).
4. Two `generate_ac` in one tap (the phone replays the first answer).
5. The scenario needs a capability the current platform lacks (shown per platform).
6. `status` is `confirmed` but the scenario changed since (the editor offers to reset it to `unconfirmed`).

## 9. Required capabilities (derived, not written)

| Content | Capability |
| --- | --- |
| any `tap` | TRANSMIT |
| tap `end: lift` | PRESENCE_WITHOUT_APDU (Android falls back to "press Done after lifting") |
| tap `fallback: field_cycle` | FIELD_CONTROL, optional (skipped with a warning if missing) |
| `field_off` | FIELD_CONTROL, required |
| `send_until_lift` | TRANSMIT |

## 10. Sequences (built in the app, not a file)

A sequence runs several scenarios one after another as one run (06-ui-ux.md section 2.18). The app joins them into one scenario (`ScenarioSequence.compose`), which passes the same validation:

- id `sequence-<numbers>` (for example `sequence-11-00`), number 100, title `Sequence: 11 → 00`, tag `sequence`.
- Flow: each part's flow in order. Between parts, a `wait` of the gap (default 200 ms; label "Gap before <part>", message "Next: <part> (n of N)"), or a `message` when the gap is 0.
- Part n's ids get the prefix `s<n>-`: tap ids, step ids, outcome ids (`s1-result`) and `ask_after`. Parameters get `s<n>_` and their references follow. Tap labels and questions start with the part's number and title. A scenario can come more than once.
- Questions: without Auto, each part's end of run questions get `ask_after` its last tap, so they are asked before the next part starts. With Auto, or for the last part, they are asked at the end. One verdict covers all the answers.
- Between scenarios (`SequenceJoin`): `lift` (default, the tester lifts and places the phone again), or without a lift, like an EMV Try Again outcome (Book B section 3.5), where the terminal restarts with the card still in the field: `field_off` (Field Off Request: the part's last tap gets `end: none` and a `field_off` step with `on_after_ms` = the gap as hold time; needs field control) or `same_field` (the last tap gets `end: none`, then the gap). Without a lift the questions are always asked at the end, since a pause with the phone on the reader ends its NFC session.
- Auto skip lifts: every tap gets `end: none`, as if the tester skipped each lift, except the last tap of each scenario but the last when Between scenarios is Lift the phone (that lift is the join).
- Terminal values: kept at scenario level when every part has the same; otherwise each part's values move into its `gpo` and `generate_ac` steps.
- Card state (from GPO and READ RECORDs) carries over from one part to the next, as between the taps of one scenario.

"Save as scenario" opens the joined scenario in the editor as a copy, to keep it as a file.

## Appendix A. Migration from the Python format

### A.1 Key mapping

| Python key | New format |
| --- | --- |
| file name prefix `NN-` | `number`; file name becomes `id` |
| `title`, `summary` | same |
| `expected` | `outcomes[0].expected` |
| `expected_second` | `outcomes[1].expected`, asked after the last tap |
| `question`, `question_second` | `outcomes[i].question` |
| `expected_note` | `notes` |
| `phone_steps` | `instructions` |
| `disabled` | `status: "disabled"` |
| `delay_prompt` + `delay_configurable` | `parameters` entry + `${param}` reference |
| `reader: false` | flow without taps |
| `send` | step `op: apdu`, `hex` (`select_ppse` when it is the PPSE command) |
| `emv: select_aid / gpo / read_records / generate_ac` | step `op` of the same name |
| `fallback_aid`, `fixed_data`, `fallback_afl` | `fallback_aid`, `fallback_data`, `fallback_afl` |
| `expect_sw`, `expect_cryptogram`, `expect_wallet_flag` | `expect.sw`, `expect.cryptogram`, `expect.wallet_flags[]` |
| `repeat` | `repeat` |
| `amount_cents` | `terminal.amount_minor` on the step |
| `delay_ms` on a step with a command | `delay_before_ms` (`critical_delay` from `timing_critical`) |
| `delay_ms` on a step without a command | flow item `wait` (`critical` from `timing_critical`) |
| `message` | step `message`, or flow `message` / `wait.message` between taps |
| `field_off`, `field_on_after_ms` | step `op: field_off`, `on_after_ms`; tap `end: none` |
| `lift_while_sending_s` | step `op: send_until_lift`, `timeout_s`; tap `end: none` |
| `end_tap` | closes the current `tap` item (`end: lift`) |
| `wait_for_phone_s` | starts a new `tap` item with that `wait_for_phone_s` |

`status` is `confirmed` for 00 to 07 (README: "Seen on a phone: Yes") and `unconfirmed` for 08.

### A.2 Migrated scenarios

Shared values used below:
- PPSE: `op: select_ppse` (same bytes as `00A404000E325041592E5359532E444446303100`)
- `GPO_FB` = `00000000100009780250220054657374205465726D696E616C00000000000000`
- `GAC_FB` = `000000001000000000000000025000000000000978261120001A2B3C4D2200000010502954657374205465726D696E616C00000000000000`
- `AFL_FB` = `1001010018020400`

In the real files these values are written out in full (the format has no constants).

**00 happy-path**
```json
{"format": "nfc-tester-scenario/1", "id": "happy-path", "number": 0, "title": "Happy path",
 "summary": "Full valid payment: SELECT PPSE, SELECT AID, GPO (10.00 EUR), READ RECORDs and GENERATE AC. Confirms the setup works before any error case.",
 "status": "confirmed",
 "outcomes": [{"id": "result", "question": "What did the app show?", "expected": "success"}],
 "flow": [{"type": "tap", "steps": [
   {"op": "select_ppse", "expect": {"sw": "9000"}},
   {"op": "select_aid", "fallback_aid": "A0000000426010", "expect": {"sw": "9000"}},
   {"op": "gpo", "fallback_data": "GPO_FB", "expect": {"sw": "9000"}},
   {"op": "read_records", "fallback_afl": "AFL_FB", "expect": {"sw": "9000"}},
   {"op": "generate_ac", "fallback_data": "GAC_FB", "expect": {"sw": "9000"}}]}]}
```

**01 timeout** (no tap, reader idle)
```json
{"format": "nfc-tester-scenario/1", "id": "timeout", "number": 1, "title": "Timeout",
 "summary": "The reader stays completely idle. The phone shows 'Hold near reader' and is never placed on the reader, so the app's own timeout runs.",
 "notes": "The app should time out after about 60 s. The reader sends nothing and does not switch its field, so the app's reaction is its own. Not placing the phone on the reader is the test.",
 "status": "confirmed",
 "instructions": ["On the phone, open the Epi card payment screen so the NFC sheet says 'Hold near reader'.", "Keep the phone away from the reader. Do not place it on the reader at any point.", "Press Start. Watch the phone for about 60 s, and press Skip once the timeout shows."],
 "outcomes": [{"id": "result", "question": "What did the app show?", "expected": "timeout"}],
 "flow": [{"type": "wait", "label": "Wait for the app's timeout", "duration_ms": 75000}]}
```

**02 card-removal**
```json
{"format": "nfc-tester-scenario/1", "id": "card-removal", "number": 2, "title": "Card removal",
 "summary": "Valid start (SELECT PPSE, SELECT AID), then the tester lifts the phone while the reader keeps sending SELECT AID every 0.5 s, like pulling the phone away mid-payment. The RF field is never switched.",
 "status": "confirmed",
 "instructions": ["Open the Epi app on the card payment screen so the NFC sheet says 'Hold near reader'.", "Press Start, then place the phone on the reader within 120 s.", "When the app says 'Lift the phone off the reader NOW', lift it straight away (within 15 s), then watch what the app shows."],
 "outcomes": [{"id": "result", "question": "What did the app show?", "expected": "generic_error"}],
 "flow": [{"type": "tap", "end": "none", "steps": [
   {"op": "select_ppse", "expect": {"sw": "9000"}},
   {"op": "apdu", "label": "SELECT AID CB", "hex": "00A4040007A000000042601000", "expect": {"sw": "9000"}},
   {"op": "send_until_lift", "label": "SELECT AID CB again", "message": "Lift the phone off the reader NOW. The reader keeps talking to it until it is gone.",
    "hex": "00A4040007A000000042601000", "interval_ms": 500, "timeout_s": 15, "expect": {"sw": "9000"}}]}]}
```

**03 invalid-response**
```json
{"format": "nfc-tester-scenario/1", "id": "invalid-response", "number": 3, "title": "Invalid response",
 "summary": "Valid start, then malformed and unsupported commands: GPO without terminal data (6700), unsupported INS (6D00) and unsupported CLA (6E00). The reader cannot forge the phone's replies, so this sends invalid commands, not invalid responses.",
 "status": "confirmed",
 "outcomes": [{"id": "result", "question": "What did the app show?", "expected": "card_error"}],
 "flow": [{"type": "tap", "steps": [
   {"op": "select_ppse", "expect": {"sw": "9000"}},
   {"op": "apdu", "label": "SELECT AID CB", "hex": "00A4040007A000000042601000", "expect": {"sw": "9000"}},
   {"op": "apdu", "label": "GPO with empty PDOL data", "hex": "80A80000028300", "expect": {"sw": "6700"}},
   {"op": "apdu", "label": "Unsupported INS", "hex": "00FF000000", "expect": {"sw": "6D00"}},
   {"op": "apdu", "label": "Unsupported CLA", "hex": "A0A4040000", "expect": {"sw": "6E00"}}]}]}
```

**04 interrupted-transaction** (desktop only: needs FIELD_CONTROL)
```json
{"format": "nfc-tester-scenario/1", "id": "interrupted-transaction", "number": 4, "title": "Interrupted transaction",
 "summary": "Valid flow up to and including GPO, then the field drops before the card data is read.",
 "notes": "Like every error, the NFC sheet ends with a red exclamation mark, but the app shows 'Something went wrong', not 'Card error'.",
 "status": "confirmed",
 "outcomes": [{"id": "result", "question": "What did the app show?", "expected": "generic_error"}],
 "flow": [{"type": "tap", "steps": [
   {"op": "select_ppse", "expect": {"sw": "9000"}},
   {"op": "select_aid", "fallback_aid": "A0000000426010", "expect": {"sw": "9000"}},
   {"op": "gpo", "fallback_data": "GPO_FB", "expect": {"sw": "9000"}},
   {"op": "field_off", "label": "Stop halfway: field off", "on_after_ms": 1500}]}]}
```
Note: in Python the run then went to the normal lift step if the phone came back. Here the tap keeps `end: lift`, so this is the same.

**05 delayed-response**
```json
{"format": "nfc-tester-scenario/1", "id": "delayed-response", "number": 5, "title": "Delayed response",
 "summary": "Full valid payment, with extra latency before the reader sends GPO. This delays the reader's command; the phone's own response time cannot be changed.",
 "notes": "Up to 2000 ms is tolerated. From about 3000 ms iOS ends the session and the app shows 'something went wrong', which is worth recording with a note.",
 "status": "confirmed",
 "parameters": [{"id": "gpo_delay_ms", "label": "Delay before GPO in ms", "type": "duration_ms", "default": 2000, "min": 0, "max": 10000}],
 "outcomes": [{"id": "result", "question": "What did the app show?", "expected": "success"}],
 "flow": [{"type": "tap", "steps": [
   {"op": "select_ppse", "expect": {"sw": "9000"}},
   {"op": "select_aid", "fallback_aid": "A0000000426010", "expect": {"sw": "9000"}},
   {"op": "gpo", "label": "GPO after the delay", "delay_before_ms": "${gpo_delay_ms}", "critical_delay": true, "fallback_data": "GPO_FB", "expect": {"sw": "9000"}},
   {"op": "read_records", "fallback_afl": "AFL_FB", "expect": {"sw": "9000"}},
   {"op": "generate_ac", "fallback_data": "GAC_FB", "expect": {"sw": "9000"}}]}]}
```
Note: the Python file has `delay_configurable` but no `delay_prompt`, so the delay was never asked. Making it a parameter is a deliberate change; the default keeps the old behaviour.

**06 repeated-command**
```json
{"format": "nfc-tester-scenario/1", "id": "repeated-command", "number": 6, "title": "Repeated command",
 "summary": "SELECT AID and GPO are each sent twice. The phone accepts the second SELECT AID and rejects the second GPO with 6985.",
 "status": "confirmed",
 "outcomes": [{"id": "result", "question": "What did the app show?", "expected": "card_error"}],
 "flow": [{"type": "tap", "steps": [
   {"op": "select_ppse", "expect": {"sw": "9000"}},
   {"op": "select_aid", "fallback_aid": "A0000000426010", "repeat": 2, "expect": {"sw": "9000"}},
   {"op": "gpo", "label": "GPO", "fallback_data": "GPO_FB", "expect": {"sw": "9000"}},
   {"op": "gpo", "label": "GPO again", "fallback_data": "GPO_FB", "expect": {"sw": "6985"}}]}]}
```

**07 unexpected-status**
```json
{"format": "nfc-tester-scenario/1", "id": "unexpected-status", "number": 7, "title": "Unexpected status",
 "summary": "An unknown AID (6A82), then a READ RECORD before GPO (6985). The phone cannot be made to return arbitrary status words, so they are provoked with bad commands. The unknown AID may be answered by iOS without reaching the app; the READ RECORD before GPO is the real trigger.",
 "status": "confirmed",
 "outcomes": [{"id": "result", "question": "What did the app show?", "expected": "card_error"}],
 "flow": [{"type": "tap", "steps": [
   {"op": "select_ppse", "expect": {"sw": "9000"}},
   {"op": "apdu", "label": "Unknown AID", "hex": "00A4040007A000000000DEAD00", "expect": {"sw": "6A82"}},
   {"op": "apdu", "label": "SELECT AID CB", "hex": "00A4040007A000000042601000", "expect": {"sw": "9000"}},
   {"op": "apdu", "label": "READ RECORD before GPO", "hex": "00B2011400", "expect": {"sw": "6985"}}]}]}
```

**08 wallet-action-required** (unconfirmed, INT only)
```json
{"format": "nfc-tester-scenario/1", "id": "wallet-action-required", "number": 8, "title": "Wallet action required",
 "summary": "The Face ID expires before the payment. Tap 1 ends early with an error, 'Try again' keeps the old Face ID, and tap 2 comes more than 60 s after it. The wallet should refuse the payment (AAC, CDCVM required) and the app should ask for Face ID again. Tap 3 then sends the same payment again. There are three taps in total.",
 "notes": "The reader only checks that the wallet answered tap 2 with AAC and wallet status DF4B 'CDCVM required'. If it answers with an ARQC the Face ID was still valid (for example 'Try again' asked for Face ID, or a wait was skipped), and the run is reported as inconclusive. If that happens even with the full waits, the wallet may check the Face ID only when the session starts. Not yet confirmed on a phone.",
 "status": "unconfirmed",
 "tags": ["cdcvm"],
 "environments": ["INT"],
 "instructions": ["Use an INT build (STG tokens: one Face ID covers one payment for 60 s, whatever the amount). Dev/QA tokens allow 300 s and 5 payments under 100 EUR, so this cannot trigger there.", "Press Start first. The reader then waits for the phone.", "On the phone, open the card payment screen and do Face ID, then place the phone on the reader straight away (tap 1 of 3).", "Then follow the instructions on screen. You will be asked to lift the phone after each tap. The whole run takes about 2 minutes. Skipping a wait spoils the timing."],
 "outcomes": [
   {"id": "tap2", "question": "What did the app show after tap 2 (the payment the wallet refused)?", "expected": "action_required"},
   {"id": "final", "question": "What did the app show after tap 3?", "expected": "success"}],
 "flow": [
   {"type": "tap", "id": "tap1", "label": "Tap 1 of 3", "steps": [
     {"op": "select_ppse", "expect": {"sw": "9000"}}]},
   {"type": "wait", "label": "Phone away, before Try again", "duration_ms": 40000, "critical": true,
    "message": "Keep the phone away from the reader. The app should show 'Something went wrong' and 'Try again'. Do not touch the app yet."},
   {"type": "wait", "label": "Phone away, after Try again", "duration_ms": 40000, "critical": true,
    "message": "NOW tap 'Try again' in the app. It should NOT ask for Face ID. Keep the phone away from the reader."},
   {"type": "tap", "id": "tap2", "label": "Tap 2 of 3", "prompt": "Tap 2 of 3: place the phone on the reader NOW.", "wait_for_phone_s": 60, "steps": [
     {"op": "select_ppse", "expect": {"sw": "9000"}},
     {"op": "select_aid", "fallback_aid": "A0000000426010", "expect": {"sw": "9000"}},
     {"op": "gpo", "fallback_data": "GPO_FB", "expect": {"sw": "9000"}},
     {"op": "read_records", "fallback_afl": "AFL_FB", "expect": {"sw": "9000"}},
     {"op": "generate_ac", "fallback_data": "GAC_FB", "expect": {"sw": "9000", "cryptogram": "AAC", "wallet_flags": ["cdcvm_required"]}}]},
   {"type": "wait", "label": "Before tap 3", "duration_ms": 4000,
    "message": "Tap 3 of 3: the app should now ask for Face ID. Do it, and when it shows 'Hold near reader' place the phone on the reader again."},
   {"type": "tap", "id": "tap3", "label": "Tap 3 of 3", "wait_for_phone_s": 60, "steps": [
     {"op": "select_ppse", "expect": {"sw": "9000"}},
     {"op": "select_aid", "fallback_aid": "A0000000426010", "expect": {"sw": "9000"}},
     {"op": "gpo", "fallback_data": "GPO_FB", "expect": {"sw": "9000"}},
     {"op": "read_records", "fallback_afl": "AFL_FB", "expect": {"sw": "9000"}},
     {"op": "generate_ac", "fallback_data": "GAC_FB", "expect": {"sw": "9000"}}]}]}
```

**09 transaction-timeout** (unconfirmed, made for Android; the iOS silence warning is expected)
Valid start (SELECT PPSE, SELECT AID CB) so the wallet starts a transaction, then `delay_before_ms: "${hold_ms}"` (parameter, default 60000, 1000 to 300000, `critical_delay`) with the phone kept on the reader, then one SELECT AID CB to see whether the wallet still answers, then the lift. GPO is never sent: the Android wallet completes at GPO. Expected: `timeout`. See `scenarios/transaction-timeout.scenario.json`.
Kept as in Python: both questions are asked after the run. `ask_after` now exists (section 7.1), but asking the tap 2 question right after tap 2 would add tester time inside the timed window, so this scenario does not use it.

The migration is kept as an automated test (`core/scenario` `PythonMigrationTest`): migrating each Python file must give the same structure as the committed `scenarios/<id>.scenario.json`. Texts (summary, notes, instructions, labels, messages, prompts, questions) and outcome ids were edited by hand after the migration, so the test ignores them.
