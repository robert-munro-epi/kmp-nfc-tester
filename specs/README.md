# NFC Payment Tester (KMP): specifications

These documents specify the Kotlin Multiplatform successor of `python_app/NfcPaymentTesterApp`: an EMV contactless terminal simulator for macOS (USB reader) and Android (phone as reader). It provokes payment success and error states in the Epi wallet app, records every EMV message, and helps testers and developers understand what happened.

## Documents

| # | Document | Read it for |
| --- | --- | --- |
| 01 | [Product spec](01-product-spec.md) | Goals, non goals, users, journeys, features with acceptance criteria, outcome and verdict rules |
| 02 | [Architecture](02-architecture.md) | Modules, libraries, runtime model, persistence |
| 03 | [Transport](03-transport.md) | Talking to the phone: PC/SC on macOS, reader mode on Android, hardware rules, capability matrix |
| 04 | [EMV engine](04-emv-engine.md) | TLV, DOL, commands, card state, decoders and dictionaries, with references to the EMV books |
| 05 | [Scenario format](05-scenario-format.md) | The new scenario JSON, validation, and migration of the 9 Python scenarios |
| 06 | [UI and UX](06-ui-ux.md) | Screens, live APDU timeline, inspector, step-through, APDU console, scenario editor |
| 07 | [Trace and reports](07-trace-and-reports.md) | Trace event model, session files, Markdown and JSON export |
| 08 | [Roadmap](08-roadmap.md) | Phases P0 to P4, test strategy, risks, decisions |

Suggested reading order: 01, then 03 and 05 for testers and QA leads; 02, 04, 07 for developers; 06 for everyone.

## Key decisions

- Targets: macOS desktop and Android. iOS is out: Core NFC cannot select payment AIDs, so an iPhone cannot be this terminal.
- Compose Multiplatform UI shared by both platforms.
- The Python tool stays in the repo as the reference and is kept in sync with scenario and behaviour changes until P1 reaches parity; then the KMP app replaces it.
- New scenario format (not compatible with the Python one); the 9 scenarios are migrated.
- The hardware facts learned with the Python tool (03-transport.md section 3.2) are requirements, not suggestions.

## References

EMV books in `docs/`, cited as:
- **B1**: EMV 4.3 Book 1, ICC to Terminal Interface
- **B3**: EMV 4.3 Book 3, Application Specification
- **BB**: EMV Contactless Book B, Entry Point Specification v2.11

## Glossary

| Term | Meaning |
| --- | --- |
| AC | Application Cryptogram: AAC (declined), TC (approved offline), ARQC (online request) |
| AFL | Application File Locator: which records the terminal reads |
| AID | Application Identifier, for example A0000000426010 (CB) |
| APDU | Command or response message between terminal and card |
| ATR | Answer To Reset, reported by the reader when a card or phone is connected |
| CDCVM | Consumer Device Cardholder Verification Method (Face ID or passcode on the phone) |
| CDOL1 | Data the card wants in GENERATE AC |
| CHVS (DF4B) | Proprietary wallet status from the CPACE wallet, with CDCVM flags |
| CID | Cryptogram Information Data (9F27), tells AAC, TC or ARQC |
| DOL | Data Object List: tags and lengths the card asks the terminal for |
| GPO | GET PROCESSING OPTIONS command |
| HCE | Host Card Emulation: the phone app acts as the card |
| PC/SC | Standard smart card reader API on desktop |
| PDOL | Data the card wants in GPO |
| PPSE | Proximity Payment System Environment (2PAY.SYS.DDF01), lists the payment apps |
| SW | Status word, the last 2 bytes of a response (9000 = OK) |
| TLV | Tag, Length, Value encoding (BER-TLV) used by EMV |
| Tap | One period where the phone is on the reader |
