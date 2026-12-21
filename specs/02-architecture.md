# 02 Architecture

Status: draft

## 1. Overview

One Gradle project at the repository root. Shared Kotlin code holds the EMV engine, scenario model, runner, trace and report logic, and the Compose Multiplatform UI. Platform code covers only the NFC transport, file locations and app entry points.

```mermaid
flowchart TB
  subgraph Apps
    D[app-desktop<br/>Compose Desktop, macOS]
    A[app-android<br/>Android app]
  end
  UI[ui<br/>Compose Multiplatform screens + ViewModels]
  RUN[core-scenario<br/>model, loader, validator, runner, verdict]
  TR[core-trace<br/>events, session, JSON, Markdown]
  EMV[core-emv<br/>TLV, DOL, AFL, commands, CardState, decoders, dictionaries]
  TI[core-transport<br/>NfcTransport API, fake, replay]
  PCSC[transport-pcsc<br/>javax.smartcardio, ACR122U, ACR1552U]
  AND[transport-android<br/>reader mode, IsoDep]
  D --> UI
  A --> UI
  D --> PCSC
  A --> AND
  UI --> RUN
  UI --> TR
  UI --> EMV
  RUN --> EMV
  RUN --> TI
  RUN --> TR
  TR --> EMV
  PCSC --> TI
  AND --> TI
```

## 2. Repository layout

```
kmp-nfc/
  settings.gradle.kts
  gradle/libs.versions.toml
  core/emv/                 commonMain only, no I/O
  core/transport/           commonMain: NfcTransport, FakeTransport, ReplayTransport
  core/scenario/            commonMain: model, loader, validator, runner, verdict
  core/trace/               commonMain: trace model, JSON and Markdown
  transport/pcsc/           jvmMain (desktop)
  transport/android/        androidMain
  ui/                       commonMain Compose UI, desktopMain and androidMain bits
  designsystem/             Wero design system (theme tokens, fonts, buttons, alerts) for desktop and Android
  designsystem/upstream/    copy of Prototype-AgenticDesignSystem/kmp/design-system/src, replaced by tools/sync-design-system.sh, never edited here
  tools/                    scripts (sync-design-system.sh)
  app/desktop/              Compose Desktop entry point, unsigned DMG packaging (`packageDmg`)
  app/android/              Android application
  camera/link/              camera phone protocol, server and client (ktor-network): desktop, Android, iOS
  camera/app/               NFC Tester Camera UI (Compose): CameraX on Android, AVFoundation on iOS
  camera/ios/               Xcode shell for the iOS camera app (links the CameraApp framework from camera/app)
  app/camera-android/       Android application of the camera app
  scenarios/                shared scenarios (new format) + outcomes.json; also bundled as built-in resources
  reports/                  one folder per session (.md, .nfcsession.json, snapshots/), local only (git-ignored)
  specs/                    these documents
  docs/                     EMV books (reference only, not bundled)
  python_app/               reference implementation, local only (git-ignored), kept in sync until P1 parity
```

Source sets: `commonMain`, `commonTest`, `jvmMain` (desktop), `androidMain`. The tester itself has no `iosMain`; only the camera phone app (camera/) runs on iOS. Build it with `open camera/ios/NfcTesterCamera.xcodeproj` (set a team for signing), or check it with `xcodebuild -project camera/ios/NfcTesterCamera.xcodeproj -scheme NfcTesterCamera -sdk iphonesimulator CODE_SIGNING_ALLOWED=NO build`.

## 3. Libraries

| Need | Choice | Note |
| --- | --- | --- |
| Language | Kotlin 2.x, KMP | |
| UI | Compose Multiplatform, Material 3 | Shared screens for desktop and Android |
| Concurrency | kotlinx.coroutines | Runner and transport on dedicated dispatchers |
| Serialization | kotlinx.serialization (JSON) | Scenarios, outcomes, traces, settings |
| Time | kotlinx.datetime | Wall clock for reports; monotonic `TimeSource` for durations |
| Files | kotlinx-io (or Okio) | Scenario, trace and report files |
| ViewModel and navigation | androidx.lifecycle ViewModel (KMP), Navigation Compose (KMP) | |
| Dependency injection | Manual constructor injection, one `AppGraph` per platform | Small app, no DI framework needed |
| PC/SC | `javax.smartcardio` (JDK) | Fallback: jnasmartcardio if JDK issues on macOS block us (see 03-transport.md) |
| Android | `minSdk = 35` (Android 15), latest `targetSdk` | Test tool on team devices only, so no older versions |
| Tests | kotlin.test, kotlinx-coroutines-test, Turbine | |

Rule: add a library only with a clear reason, as the Python tool did.

## 4. Modules

### 4.1 core-emv (pure, no I/O)
TLV parse and build, DOL parse and build, AFL expansion, command builders, `CardState`, response decoders, tag and status word dictionaries, terminal data provider. Clock and random source are injected so tests are deterministic. Details in 04-emv-engine.md.

### 4.2 core-transport
The `NfcTransport` interface, capability flags, error types, and two pure implementations:
- `FakeTransport`: scripted card for tests and UI previews (for example a simulated Epi wallet built from recorded traces).
- `ReplayTransport`: replays a saved trace so a run can be stepped through and inspected offline.
Details in 03-transport.md.

### 4.3 transport-pcsc (desktop) and transport-android
Platform implementations of `NfcTransport`. They contain all hardware rules (stale connection after a field cycle, field control methods per reader model, and so on).

### 4.4 core-scenario
- Scenario model (kotlinx.serialization), loader, validator, migration of the old Python format (used once to convert the 9 scenarios, kept as a test).
- `ScenarioRunner`: executes a scenario against an `NfcTransport` and emits `TraceEvent`s. It never talks to the user directly. User interaction (countdown skips, breakpoints, "lift the phone") goes through a `RunnerHost` interface, like the `say` and `on_wait` callbacks in Python.
- Verdict calculation (rules in 01-product-spec.md section 7).

### 4.5 core-trace
Trace event model, session model, JSON (de)serialisation, Markdown export. Details in 07-trace-and-reports.md.

### 4.6 ui
Compose screens, ViewModels and UI state. Adaptive layout: three panes on desktop, stacked navigation on Android phones. Details in 06-ui-ux.md.

### 4.7 designsystem
The Wero design system (Compose Multiplatform, generated from Figma) used by ui for its theme, fonts, buttons and alerts. `designsystem/upstream/` is a verbatim copy of the design system sources; `designsystem/build.gradle.kts` is ours and builds it for desktop and Android only (its iOS and JS sources are copied but not built). To update: `tools/sync-design-system.sh` (copies the last commit of the source repo; `--working-tree` copies local edits too; a path argument picks another checkout), then build. `upstream/SOURCE.txt` records the source and commit. The camera phone app does not use it.

## 5. Runtime model

```mermaid
sequenceDiagram
  participant UI as UI (ViewModel)
  participant R as ScenarioRunner
  participant H as RunnerHost
  participant T as NfcTransport
  participant S as TraceRecorder
  UI->>R: run(scenario, params, mode)
  R->>T: awaitCard(timeout)
  T-->>R: CardSession
  R->>S: TapStarted, PhoneDetected
  loop each step
    R->>H: beforeCommand(step, apdu) (step mode or breakpoint)
    H-->>R: Send | Edit(apdu) | Skip | Stop
    R->>T: transmit(apdu)
    T-->>R: response, sw, duration
    R->>S: ApduExchanged(+decoded, +expectation result)
  end
  R->>H: askLift()
  R->>T: awaitRemoval(timeout)
  R->>S: PhoneLifted
  S-->>UI: StateFlow<Trace> (live timeline)
  R-->>UI: RunResult
  UI->>UI: ask outcome(s), compute Verdict
```

- **Threads**: transport calls run on a single dedicated dispatcher (`limitedParallelism(1)` on `Dispatchers.IO`, or a single thread executor on desktop), because PC/SC handles must not be shared across threads. The runner runs in the same confinement. UI only collects `StateFlow`s.
- **Event flow**: the runner appends events to a `TraceRecorder`, which exposes `StateFlow<Trace>`. The UI never blocks the runner; the recorder is append only.
- **Cancellation**: cancelling the run coroutine stops the runner at the next suspension point, runs the cleanup (lift or field cycle fallback where safe), writes the trace, and saves the report.
- **Clock**: all durations use a monotonic `TimeSource`; each event also gets a wall clock timestamp for reports.

## 6. Persistence

All data is plain files, no database. Scenarios and reports are shared through this git repository.

**Workspace folder**: the desktop app works on a workspace folder, by default the checkout of this repository (chosen on first start, stored in settings). Shared data lives in it:
- `<workspace>/scenarios/`: shared scenarios. New and edited scenarios are saved here, so they are shared by committing them.
- `<workspace>/reports/`: one folder per session (`<yyyyMMdd-HHmmss>-<tester>/`, renamed with the report's name) with the Markdown report, the JSON session file and the snapshot images (07 section 4), written after every run. Not committed (git-ignored); shared by attaching the files to tickets.

Note: the Python tool's `.gitignore` excludes its `reports/` folder. The KMP app's reports go to the repository root `reports/`, which is git-ignored too.

| Data | Desktop (macOS) | Android |
| --- | --- | --- |
| Built-in scenarios, outcomes, tag dictionary | Bundled resources (copy of `scenarios/` at build time) | Bundled resources |
| Shared scenarios | `<workspace>/scenarios/` (wins over the bundled copy with the same `id`) | Bundled copy, plus scenarios imported from files. New ones are exported with the share sheet and committed to `scenarios/` from a computer |
| Reports and session files | `<workspace>/reports/` | App internal storage `reports/`, exported with the share sheet |
| Settings (workspace, tester name, phone, last build, run mode) | `~/Library/Application Support/NfcPaymentTester/settings.json` | App internal storage `settings.json` |

If no workspace is set (for example a tester without a checkout), the desktop app uses `~/Library/Application Support/NfcPaymentTester/` with the same `scenarios/` and `reports/` subfolders, and shows a hint to set the workspace.

A session file is written after every run (not only at the end), so a crash never loses more than the current run.

## 7. Error handling

- Transport errors are typed: `ReaderMissing`, `ServiceUnavailable`, `LinkLost` (phone left or session ended), `FieldControlRefused` (not a lost link), `Timeout`, `Unsupported(capability)`.
- The runner turns them into trace events and run statuses (`no_phone`, `link_lost`, `no_second_tap`, `not_lifted`, `field_error`, `completed`, plus `cancelled`), as in Python.
- The UI shows every error in plain words with a next step. Stack traces only go to a log file (desktop) or Logcat (Android).

## 8. Security and privacy

- Traces contain payment tokens (DPAN), cryptograms and expiry dates from test wallets. They are test data, but the app still shows a privacy note on export, and the Markdown export can optionally mask tag 5A, 57 and 9F6B (keep first 6 and last 4 digits).
- No network access. No analytics.
