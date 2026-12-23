# 03 Transport: talking to the phone

Status: draft

## 1. The interface (core-transport, commonMain)

```kotlin
interface NfcTransport {
    val info: StateFlow<DeviceInfo>               // model, firmware, field method, NFC state, connected or not
    val capabilities: Set<Capability>

    suspend fun selfTest(): SelfTestResult        // needs any card on the reader
    suspend fun awaitCard(timeout: Duration, onTick: (Duration) -> Boolean): CardSession?  // null on timeout or skip
    suspend fun isCardPresent(): Boolean?         // sends nothing to the phone; null when unknown
    suspend fun awaitRemoval(timeout: Duration, onTick: (Duration) -> Boolean): RemovalResult // Gone, Stayed, Skipped, Unknown
    suspend fun setField(on: Boolean, session: CardSession?)  // throws FieldControlRefused or LinkLost
    fun close()
}

interface CardSession {
    val atr: ByteArray?                           // PC/SC ATR, or historical bytes / ATS on Android
    suspend fun transmit(apdu: ByteArray): ApduResponse   // throws LinkLost
    suspend fun reconnect(): CardSession?
}

data class ApduResponse(val data: ByteArray, val sw: Int, val duration: Duration)

enum class Capability {
    TRANSMIT,               // every transport
    PRESENCE_WITHOUT_APDU,  // detect lift without sending anything
    FIELD_CONTROL,          // switch the RF field off and on
    READER_IDLE,            // keep the reader fully idle (no polling) during a scenario
    FIRMWARE_INFO,
    ESCAPE_COMMANDS,
}
```

The runner checks a scenario's required capabilities (see 05-scenario-format.md) before it starts, and the UI shows which scenarios a platform can run.

### Implementations

| Implementation | Module | Use |
| --- | --- | --- |
| `PcscTransport` | transport-pcsc | macOS with ACR122U, ACR1552U or Identiv uTrust 3700 F (one reader profile per model, see 3.4) |
| `AndroidReaderModeTransport` | transport-android | Android phone as terminal |
| `FakeTransport` | core-transport | Tests, UI previews, demo mode. Scripted responses, including a simulated Epi wallet built from recorded traces |
| `ReplayTransport` | core-transport | Replays a saved trace, for offline step-through and inspection |

## 2. Capability matrix

| Capability | macOS ACR122U | macOS ACR1552U | macOS uTrust 3700 F | Android |
| --- | --- | --- | --- | --- |
| TRANSMIT | Yes | Yes | Yes (CCID) | Yes |
| PRESENCE_WITHOUT_APDU | Yes (`SCardGetStatusChange`) | Yes | Expected (standard PC/SC), to verify | Partly (see 4.4), to verify on hardware |
| FIELD_CONTROL | Yes (PN532 pseudo APDU) | Pending hardware check (Part 3, then escape) | To find in the Identiv reference manual, then verify | No. Experimental emulation by stopping and restarting reader mode |
| READER_IDLE | Yes | Yes | Yes | Yes (reader mode disabled) |
| FIRMWARE_INFO | Yes | If the driver allows escape commands | To verify | No |

### Scenario step support by platform

| Step (see 05-scenario-format.md) | macOS | Android |
| --- | --- | --- |
| `apdu`, `select_ppse`, `select_aid`, `gpo`, `read_records`, `generate_ac`, `wait`, `message` | Yes | Yes |
| tap end `lift` (presence based) | Yes | Yes, if 4.4 holds on hardware |
| tap end fallback `field_cycle` | Yes | No (shown as "lift required") |
| `field_off` | Yes | Only with experimental emulation turned on |
| `send_until_lift` | Yes | Yes |
| scenario without taps (reader idle, for example 01 Timeout) | Yes | Yes |

So scenario 04 (Interrupted transaction, uses `field_off`) is desktop only unless the emulation is turned on and verified. All other current scenarios are expected to run on Android.

## 3. macOS PC/SC transport (transport-pcsc)

Implemented with `javax.smartcardio` (`TerminalFactory`, `CardTerminal`, `Card`, `CardChannel`).

### 3.1 Reader discovery
- List terminals. Pick the first whose name contains `ACR122` (model ACR122U), contains `ACR1552` and not `SAM` (model ACR1552U, PICC interface), or contains `uTrust 3700 F` (exact PC/SC name to confirm on hardware). If several are plugged in, the tester picks one in the device panel.
- Any other contactless reader can be used with the generic profile (3.4): transmit and presence only, no field control.
- No supported reader: if other readers exist, list their names; if none, say "Plug in a supported reader (ACR122U, ACR1552U or uTrust 3700 F). ACS readers need the ACS macOS driver from acs.com.hk."
- PC/SC service failure: say the smart card service is not available, with the error text.
- While waiting for a card, check every 2 s that the reader is still listed; if not, raise `ReaderMissing` so the UI can ask the tester to plug it back in and continue.

### 3.2 Hardware rules (verified with the Python tool, must not regress)
1. macOS rejects `SCARD_SHARE_DIRECT` for these readers. Field and firmware pseudo APDUs go through a connected card (`connect("*")`).
2. The first connection after a field cycle can be stale ("card is unpowered"). On `LinkLost` for the first command after a field cycle or a new tap, reconnect once and resend.
3. A tap ends with the tester lifting the phone, detected by presence (`CardTerminal.isCardPresent()` / `waitForCardAbsent`, which use `SCardGetStatusChange`), sending nothing to the phone. Wait 1 s after the lift before continuing, so the wallet can report its outcome.
4. The field cycle (off, 1.5 s, on) is only the fallback when the phone stays (lift wait 10 s) or presence is unknown. Switching the field on while the phone is on the reader makes iOS fire `readerDetected`, and the app restarts the payment and clears its result. The trace and report must say when the fallback was used. Skip on the lift prompt (a Skip lift button in the status banner, or Skip in the top bar) goes on at once with no field cycle: the tester chose to leave the phone on the reader.
5. Keep field off periods short (1.5 s). After a long off period the connection is gone and the field cannot be restored.
6. Silence of about 3 s or more mid tap ends the iOS NFC session ("Something went wrong"). Keep `send_until_lift` resends at 500 ms.
7. The phone cannot be made to return arbitrary status words. They are provoked with bad or out of order commands. After the first `6985` the phone's session is dead.
8. Two payments in one tap do not work: the phone replays a byte identical GENERATE AC answer. A new payment needs a new tap.
9. Reader LED: ACR122U red when idle, green flash on detection; ACR1552U blue. Shown as help text only.

### 3.3 RF field control

| Model | Order of methods | Commands |
| --- | --- | --- |
| ACR122U | PN532 pseudo APDU through the connected card | Off `FF 00 00 00 04 D4 32 01 00`, on `FF 00 00 00 04 D4 32 01 01`, SW must be 9000 |
| ACR1552U | 1. PC/SC Part 3 session command (as APDU) | Off `FF C2 00 00 04 81 00 83 00`, on `FF C2 00 00 04 84 00 82 00` (ends the session so polling resumes). Reply `C0 03 <index> 90 00` with index 00, then SW 9000 |
| ACR1552U | 2. Escape through `Card.transmitControlCommand` | Off `E0 00 00 25 01 00`, on `E0 00 00 25 01 01`, reply starts with `E1` and is at least 6 bytes |

- The method that worked is remembered for the reader. Once known, a lost link during field control is a `LinkLost`, not a fall through to the next method.
- A refused command raises `FieldControlRefused`, which is not a lost link. The run status becomes `field_error`.
- **Control code**: on macOS (pcsc-lite style) `SCARD_CTL_CODE(code) = 0x42000000 + code`, so the escape code is `0x42000000 + 3500`. On Windows it would be `0x00310000 + code * 4`. Wrap this in a helper.
- Firmware: ACR122U `FF 00 48 00 00` (ASCII reply). ACR1552U escape `E0 00 00 18 00`, reply `E1 00 00 00 <len> <ASCII>`; show "unknown" if the driver blocks it.
- ACR1552U support is from the ACS reference manual and still needs QA verification on hardware. Apple's CCID driver may block escape commands.
- uTrust 3700 F: field control method still to be taken from the Identiv reference manual (escape command through `transmitControlCommand` is the likely route) and verified. Until then it runs with the generic profile.

### 3.4 Reader profiles

Model specific behaviour lives in a `ReaderProfile` (name match, field control methods in order, firmware query, LED help text, quirks). Profiles: ACR122U, ACR1552U, uTrust 3700 F, and a generic profile for any other PC/SC contactless reader (TRANSMIT, PRESENCE_WITHOUT_APDU and READER_IDLE only). The device panel and reports show the profile in use.

**uTrust 3700 F (Identiv)**: a CCID class reader, so it should work with the macOS built in CCID driver without a vendor driver. Earlier informal testing suggests it behaves better than the ACR122U: it seems to end the card session cleanly after an exchange instead of holding the connection open. Not yet verified. If it holds, it may make the rules in 3.2 that exist because of ACR122U behaviour (stale connection after a field cycle, rule 2) unnecessary on this reader, but the rules stay in the code and the spike decides per profile. Things to check in the P1 spike:
1. PC/SC reader name, and whether macOS needs any driver.
2. Presence without APDU: insert and removal events while the phone stays silent, and how fast removal is reported.
3. What happens to the connection and RF field after a command and after the phone goes quiet (the "does not hang the connection open" observation).
4. Whether a field cycle is possible (escape command) and whether the first connection after it is stale.
5. Behaviour against the 3 s iOS silence limit and `send_until_lift`.
6. Run all 9 scenarios and compare with the ACR122U.

### 3.5 Known `javax.smartcardio` issues on macOS
- Some JDKs need `-Dsun.security.smartcardio.library=/System/Library/Frameworks/PCSC.framework/Versions/Current/PCSC`. Set it in the desktop launcher.
- `waitForCardPresent` / `waitForCardAbsent` behaviour and the "card reset" handling differ between JDK versions. Phase 1 starts with a spike to confirm the rules in 3.2 with the target JDK (bundled runtime, fixed version). If it blocks us, switch to jnasmartcardio (JNA, same API).
- All PC/SC calls run on one thread (see 02-architecture.md).
- Each PC/SC call has a 10 s timeout. The macOS smart card service (`ctkpcscd`) can crash (seen 2026-12-17: an assertion in `TKSmartCard endSessionWithReply`), after which calls block for ever. On a timeout the transport abandons the call thread, renews the PC/SC context and throws `ReaderMissing` ("The reader stopped responding..."), so the run ends as a reader problem and Reconnect works without restarting the app. The JDK keeps one static context (`PCSCTerminals.contextId`); renewing it needs `--add-opens java.smartcardio/sun.security.smartcardio=ALL-UNNAMED` (desktop `jvmArgs`).
- `close()` disconnects on the call thread, never on the caller's (UI) thread.

### 3.6 Spike results (ACR122U, Android phone, JDK 17, macOS)
Run with `./gradlew :transport:pcsc:spike --console=plain`. Results from 2026-12-10 with an Android phone running the wallet (HCE). The iPhone is not tested yet: run the spike again with one, since iOS ends its NFC session on its own rules (about 3 s of silence in the Python tool's notes).
- `javax.smartcardio` finds the reader with no extra settings. ATR `3B 80 80 01 01`, firmware `ACR122U2`. SELECT PPSE takes about 110 ms.
- Presence without APDU works. A lift is reported within about 5 ms.
- 5 s of silence with the phone on the reader: the Android session sometimes ends (seen once), sometimes stays (seen twice). Do not rely on either.
- When the phone leaves during a command, the ACR122U can answer with no bytes at all instead of an error. The transport treats that as a lost link.
- PN532 field cycle works. The first command on the old connection fails (rule 2 in 3.2 confirmed). The JDK caches the card handle, so a dead handle must be disconnected with reset (`SCARD_RESET_CARD`), otherwise the next connect returns the same dead handle. After that, the Android phone is back after about 2.5 s; the runner's "reconnect once, else wait up to 8 s" covers it.
- A connection left over from an earlier tap can be stale at the start of the next tap; the runner's reconnect once after a new tap covers it.

## 4. Android reader mode transport (transport-android)

### 4.1 Setup
- Minimum Android 15 (API 35): `minSdk = 35`, `targetSdk` and `compileSdk` the latest stable. No compatibility code for older versions.
- `NfcAdapter.enableReaderMode(activity, callback, flags, extras)` with `FLAG_READER_NFC_A | FLAG_READER_NFC_B | FLAG_READER_SKIP_NDEF_CHECK | FLAG_READER_NO_PLATFORM_SOUNDS`, and `EXTRA_READER_PRESENCE_CHECK_DELAY` (start with 250 ms, tune on hardware).
- Reader mode is enabled only while the run screen is in the foreground and a tap is expected. Otherwise disabled (`READER_IDLE`).
- On tag discovery: `IsoDep.get(tag)`, `connect()`, `timeout = 5000 ms`. ATR field holds historical bytes (NFC-A) or higher layer response (NFC-B).
- The screen is kept on during a run (`FLAG_KEEP_SCREEN_ON`), and the app warns if NFC is off.

### 4.2 Transmit
- `IsoDep.transceive(apdu)`; split the last two bytes as SW. `TagLostException` or `IOException` becomes `LinkLost`.
- Check `maxTransceiveLength` and extended length support; warn in the trace if a command is longer.

### 4.3 Phone to phone placement
The Android phone acts as the reader, and the iPhone under test is on top of it. Antenna positions differ by model, so the UI shows a placement tip, and the self test confirms a stable link (for example 10 SELECT PPSE in a row) before testing.

### 4.4 Lift detection without sending APDUs (to verify on hardware)
- Android runs its own presence check at the ISO-DEP protocol level (not an APDU, the wallet app never sees it). When it fails, the tag is reported lost.
- `isCardPresent()` maps to `IsoDep.isConnected()` plus the platform's tag lost event. If this proves unreliable, Android reports `PRESENCE_WITHOUT_APDU` as unsupported and taps end with "Lift the phone, then press Done".

### 4.5 RF field
- Android has no API to switch the field. `FIELD_CONTROL` is not supported.
- Experimental emulation, off by default: `disableReaderMode` then `enableReaderMode` after the requested time stops and restarts polling, which drops the field. Timing is not guaranteed. A run that uses it is marked "field emulated" in the trace. Turn it on in Settings only after it is verified with a real phone.

### 4.6 As built (P3, before the hardware check with phones)
- Module `transport/android`: `ReaderModeTransport` is plain Kotlin (tested on the JVM with fake links), `ActivityReaderModeHost` wraps `NfcAdapter` and `IsoDep`.
- Reader mode is on from `open` (picking the reader) until `close`, and off while the activity is paused. It is not switched off between taps: with reader mode off, Android's own tag scan talks to the phone under test (NDEF check) outside the trace. Seen on hardware: with reader mode off between runs, the next 00 got wallet status `C5 01 00` and GENERATE AC 6985, where macOS got `C5 01 85` and an ARQC for the same commands (after the fix, 00 passed with an ARQC).
- The tag object is read once on discovery (historical bytes, max transceive length): any later call on an out of date tag throws `SecurityException`.
- `isCardPresent` and `awaitRemoval` poll `IsoDep.isConnected` (an ISO-DEP presence check, no APDU) every 100 ms. Capabilities: TRANSMIT, PRESENCE_WITHOUT_APDU, READER_IDLE. If the hardware check shows the presence check is not reliable, the transport is built with `presenceWithoutApdu = false` and taps fall back to the tester.
- `reconnect` returns the same session while the link is up, otherwise null, so the runner waits for the phone to be found again.
- `TagLostException`, `IOException` and the out of date tag `SecurityException` become `LinkLost`. A command longer than `maxTransceiveLength` also ends as `LinkLost`, with the reason.
- The activity is not recreated on rotation (`configChanges`), because reader mode and the run belong to it.
- No field emulation yet (4.5): only if the hardware check shows a need.
- `ReaderModeTransport` is a `TunableReader` (core): presence check interval (`EXTRA_READER_PRESENCE_CHECK_DELAY`, 250 ms default) and polling technologies (NFC-A and B, or NFC-A only). `ReaderModeHost.configure` restarts reader mode, which drops a connected phone. Used by the range test (06-ui-ux.md section 2.11) to look for weaker range.

## 5. Fake and replay transports

- `FakeTransport` takes a script: a list of rules (command pattern, response, delay, SW) plus presence events. It ships with a "simulated Epi wallet" profile built from the APDUs in the Python reports (PPSE, CB AID FCI with PDOL, GPO response with AFL, records with CDOL1, GENERATE AC with ARQC), including stateful rules (second GPO returns 6985, READ RECORD before GPO returns 6985).
- `ReplayTransport` takes a trace and answers each command with the recorded response when the command matches (ignoring terminal random and date fields inside DOL data), otherwise SW `6F00` and a "no recorded answer" note. Used for demo, offline step-through and UI tests.
