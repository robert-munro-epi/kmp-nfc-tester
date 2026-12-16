# 04 EMV engine (core-emv)

Status: draft

Pure Kotlin, `commonMain` only, no I/O. Everything the runner and the inspector need to build commands and understand responses. Clock (`() -> LocalDateTime`) and random source (`(Int) -> ByteArray`) are injected.

References point to the books in `docs/`:
- **B1**: EMV 4.3 Book 1, ICC to Terminal Interface
- **B3**: EMV 4.3 Book 3, Application Specification
- **BB**: EMV Contactless Book B, Entry Point Specification v2.11

Dictionary texts are written in our own words with a section reference. Do not copy spec text verbatim (EMVCo copyright).

## 1. BER-TLV

Ref: B3 Annex B (B1 tag, B2 length, B3 value).

- `Tlv(tag: Long, value: ByteArray, children: List<Tlv>?, offset: Int, headerLength: Int)`. `offset` and lengths let the UI highlight bytes in the hex view.
- Multi byte tags: first byte `xxx11111` continues, following bytes continue while bit 8 is set.
- Lengths: short form, and long form `81`, `82`, `83`.
- Constructed if bit 6 of the first tag byte is set; parse children recursively.
- Padding bytes `00` and `FF` between objects are skipped (as in Python).
- **Lenient parsing**: malformed data never throws. The parser returns what it could parse plus a `ParseIssue` (offset, reason, for example "length 0x2A exceeds remaining 18 bytes"). The inspector shows the issue at the byte where it happened. This is a key debugging aid for wallet bugs.
- Helpers: `findAll(tag)`, `findFirst(tag)` searching nested templates, and `build(tag, value)` / `build(tag, children)` for test data and the APDU console.

## 2. Data object lists (PDOL, CDOL1, CDOL2, DDOL)

Ref: B3 5.4.

- `parseDol(bytes): List<DolEntry(tag, length)>`.
- `buildDolData(dol, terminalData, overrides): DolBuild` returns the data **and** a per entry breakdown `(tag, length, value, source)` where source is `terminal default`, `scenario override`, `random`, `clock`, or `unknown tag, zero filled`. The inspector shows this table.
- Fitting rules (B3 5.4): numeric values right aligned and left padded with zeros or truncated from the left; `an`/`ans` values (for example 9F4E) left aligned and right padded with `00`; unknown tags zero filled.

## 3. Terminal data

Defaults (carried over from Python, configurable per scenario in `terminal`, see 05-scenario-format.md):

| Tag | Name | Default |
| --- | --- | --- |
| 9F02 | Amount, Authorised | 000000001000 (10.00) |
| 9F03 | Amount, Other | 000000000000 |
| 9F1A | Terminal Country Code | 0250 (France) |
| 5F2A | Transaction Currency Code | 0978 (EUR) |
| 9A | Transaction Date | clock, YYMMDD |
| 9F21 | Transaction Time | clock, HHMMSS |
| 9C | Transaction Type | 00 (purchase) |
| 9F35 | Terminal Type | 22 |
| 9F66 | Terminal Transaction Qualifiers | 26800000 |
| 9F37 | Unpredictable Number | 4 random bytes per command |
| 9F4E | Merchant Name and Location | "Test Terminal" padded with 00 to 20 bytes |

Rules from the Python tool that must stay:
- GPO and GENERATE AC data are **always built from the card's own DOL**, with the current date and time and a fresh unpredictable number. A scenario's recorded `fallback_data` is used only when the card listed no DOL. The trace notes which one was used.
- When a scenario overrides a terminal value that the card's DOL does not ask for, the override is not sent, and the trace notes "changed terminal values the card did not ask for".

## 4. Command builders

| Command | Bytes | Ref |
| --- | --- | --- |
| SELECT by name | `00 A4 04 00 Lc <name> 00` | B1 11.3 |
| SELECT PPSE | name `2PAY.SYS.DDF01` | BB 3.3.2 |
| GET PROCESSING OPTIONS | `80 A8 00 00 Lc 83 <len> <PDOL data> 00` | B3 6.5.8 |
| READ RECORD | `00 B2 <record> <SFI << 3 or 4> 00` | B1 11.2, B3 6.5.11 |
| GENERATE AC | `80 AE <P1> 00 Lc <CDOL1 data> 00`, P1 `00` AAC, `40` TC, `80` ARQC (default ARQC, as Python) | B3 6.5.5, B3 9 |
| GET DATA | `80 CA <tag hi> <tag lo> 00` | B3 6.5.7 |
| GET RESPONSE | `00 C0 00 00 <len>` (only if a transport returns 61xx) | B1 9.3.1.3 |

## 5. AID selection

Ref: BB 3.3 Combination Selection, B1 12.

- Parse the PPSE FCI: each directory entry `61` inside `BF0C` gives `4F` (AID), `50` (label), `87` (priority, low nibble), `9F2A` (kernel identifier), `9F0A` (ASRPD).
- Choice (as Python): an AID starting with `A0 00 00 00 42` (CB) first, then the best priority (missing priority counts as 99), then the first listed.
- If the card listed none, use the scenario's `fallback_aid` and note it.

## 6. CardState

What the card has said so far in the current run. Updated after every command with SW 9000:

| After | Stores |
| --- | --- |
| SELECT PPSE (`84` equals PPSE name) | AID list |
| SELECT AID | PDOL (`9F38`), FCI fields (label, language, kernel id) |
| GPO, format 1 (`80`) | AIP (first 2 bytes) and AFL (rest) |
| GPO, format 2 (`77`) | AIP (`82`), AFL (`94`), and "cryptogram in GPO" if `9F26` is present (then GENERATE AC is skipped, as Python) |
| READ RECORD | CDOL1 (`8C`), CDOL2 (`8D`), CVM List (`8E`), and all record data for the inspector |
| GENERATE AC | CID, ATC, AC, IAD, DF4B |

`CardState` is shown in the inspector as a "Card summary" panel for the run.

## 7. Response decoders

Each decoder takes bytes and returns a `Decoded` tree: a title, a summary line, and a list of fields, each with bit range, raw value, meaning, and whether it is set. The inspector renders these trees; the Markdown export prints the summary lines.

| Data | Tag | Decoder output | Ref |
| --- | --- | --- | --- |
| Status words | SW1 SW2 | Meaning, category (success, warning, error), plus EMV specific meaning in context (for example 6985 after GPO: "conditions of use not satisfied, the phone's session is now dead") | B3 6.3.5, B3 Annex F, ISO 7816-4 |
| Application Interchange Profile | 82 | Each bit (SDA, DDA, CDA, cardholder verification, terminal risk management, issuer authentication, EMV mode) | B3 C1 |
| Application File Locator | 94 | Table: SFI, first record, last record, records used for offline authentication; plus the READ RECORD commands it produces | B3 10.2 |
| Application Usage Control | 9F07 | Each bit | B3 C2 |
| CVM List | 8E | Amounts X and Y, then each rule: method, condition, "apply next rule if this fails" | B3 C3 |
| CVM Results | 9F34 | Method performed, condition, result | B3 Annex A |
| Terminal Verification Results | 95 | Each bit of the 5 bytes | B3 C5 |
| Transaction Status Information | 9B | Each bit | B3 C6 |
| Cryptogram Information Data | 9F27 | Cryptogram type (AAC, TC, ARQC from bits 8 and 7), advice, reason code | B3 6.5.5.4, Annex A |
| Terminal Transaction Qualifiers | 9F66 | Each bit (contactless MSD, qVSDC, online cryptogram required, CVM required, and so on) | Scheme specs (restricted, see 7.1) |
| Card Transaction Qualifiers | 9F6C | Each bit | Scheme specs (restricted, see 7.1) |
| Issuer Application Data | 9F10 | Generic: length and hex. Known formats split out where the format is recognised, per scheme (Bancontact, Cartes Bancaires, Girocard, Mastercard, Visa). Marked "best effort, issuer specific" | Scheme specs (restricted, see 7.1) |
| Wallet status (CPACE CHVS) | DF4B | 3 bytes. Byte 2 bit 1 `cdcvm_required` (CDCVM missing, older than 60 s or already used), byte 2 bit 4 `context_conflicting` (2nd tap differs from the 1st). Other bits shown as raw. Marked proprietary (Wero spec, Epi code) and "not yet seen on a phone" | Wero/CPACE spec, not in docs/ |
| Terminal Capabilities | 9F33 | Each bit (card input, CVM, security) | B4 A2 |
| Transaction Type | 9C | Purchase, cash, cashback, refund, balance inquiry | B3 Annex A |
| Terminal Type | 9F35 | Operator and attendance/online ability in words (22: merchant, attended, offline with online capability) | B4 A1 |
| Epi proprietary data | C5 | 85: wallet ready, 00: wallet locked. Observed on phones, not from a spec | none |
| Dates, amounts, currency, country | 5F24, 9A, 9F02, 5F2A, 9F1A, ... | Human readable (2026-12-10, 10.00 EUR, France) | B3 Annex A |
| Text | 50, 9F12, 5F2D, 9F4E, 84 | ASCII, with non printable bytes shown as `.` | B3 Annex A |
| Track 2 equivalent | 57 | PAN, expiry, service code, discretionary data (masked on export if chosen) | B3 Annex A |

Decoders never throw. Data that is too short or not understood shows as raw hex with a note.

### 7.1 Scheme specific decoders (restricted sources)

The scheme documentation (Token Requestor related) for **Bancontact, Cartes Bancaires, Girocard, Mastercard and Visa** is available internally as restricted content. Rules:
- Restricted documents are never added to this repository (not to `docs/`, not as excerpts).
- Decoders for scheme specific data (TTQ, CTQ, IAD/CVR formats, scheme proprietary tags) may be written by someone with access, in our own words, with the reference given only as document name, version and section (for example "Visa TR spec v1.2, 4.3"). No copied tables or text in code, dictionary files or specs.
- Until a scheme decoder exists, its data is shown as raw hex with the generic TLV view, marked "best effort".
- Each decoder declares which scheme and AID prefixes it applies to, and the inspector shows which decoder was used.

## 8. Dictionaries (data files in core-emv resources)

### 8.1 `emv-tags.json`
```json
{
  "9F27": {
    "name": "Cryptogram Information Data",
    "short": "CID",
    "source": "card",
    "format": "b",
    "length": "1",
    "templates": ["77", "80"],
    "decoder": "cid",
    "description": "Type of cryptogram the card returned and whether advice is needed.",
    "ref": "B3 Annex A, B3 6.5.5.4"
  }
}
```
- `source`: `card`, `terminal`, `issuer`, `proprietary`.
- `format`: `b`, `n`, `cn`, `an`, `ans`, `var`; drives the default value rendering.
- `decoder`: optional id of a decoder from section 7.
- Must cover at least every tag seen in the Python reports, plus the B3 Annex A tags used in contactless flows. Proprietary tags such as `DF4B`, `DF20`, `DF61` are allowed with `source: proprietary` and a note on where the meaning comes from (or "unknown").
- Unknown tags are shown as "Unknown tag" with their class (universal, application, context, private) from the tag bits.

### 8.2 `status-words.json`
Exact SWs (`9000`, `6985`, `6A82`, ...) and patterns (`61XX`, `6CXX`, `63CX`), each with meaning and category. Context specific notes keyed by `INS + SW` (for example `A8:6985`, `B2:6985`, `A4:6A82`).

### 8.3 `commands.json`
CLA/INS to command name (SELECT, GPO, READ RECORD, GENERATE AC, GET DATA, GET RESPONSE, VERIFY, INTERNAL AUTHENTICATE, and the reader pseudo APDUs with CLA `FF`), so the timeline names every command, including hand typed ones.

## 9. Tests (commonTest)

- TLV: every response in the Python reports parses without issues; crafted malformed inputs give the right `ParseIssue`.
- DOL: building PDOL and CDOL1 data from the recorded DOLs with a fixed clock and random gives the expected bytes and breakdown.
- AID choice, AFL expansion, READ RECORD bytes, GPO and GENERATE AC bytes match the Python output for the same inputs (golden tests).
- Decoders: AIP, AFL, CID, TVR, CVM list and DF4B against hand checked examples.
