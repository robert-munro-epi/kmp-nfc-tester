# NFC Payment Tester

An EMV contactless terminal simulator for testing the Epi/Wero wallet. It plays scripted payment scenarios (happy path, timeouts, card removal, bad status words, terminal errors, ...) against a phone under test, shows every EMV message (APDU) as it goes, decoded, and saves a report per session so results can be compared across phones and app builds.

Built with Kotlin Multiplatform and Compose Multiplatform. It replaces the Python tool `NfcPaymentTesterApp`.

| Scenario and flow | After a run: what did the app show? |
| --- | --- |
| ![Scenario screen](docs/images/scenario.jpg) | ![Answer screen after a run](docs/images/run-answer.jpg) |

## Platforms

| App | Runs on | Role |
| --- | --- | --- |
| Desktop tester (`app/desktop`) | macOS | Terminal through a USB PC/SC reader (ACS ACR122U) |
| Android tester (`app/android`) | Android 15+ (API 35) | The phone itself is the terminal (NFC reader mode) |
| Camera app (`app/camera-android`, `camera/ios`) | Android, iPhone | Optional second phone on a stand that photographs the phone under test |

The phone under test (iPhone or Android, with the wallet app) is tapped on the reader. An iPhone cannot be the terminal: Core NFC cannot select payment AIDs.

## Requirements

- JDK 17 (the Gradle wrapper downloads Gradle itself)
- Android SDK (Android Studio, or `ANDROID_HOME` set), compile SDK 36, for the Android apps; `local.properties` with `sdk.dir` is created by Android Studio
- Desktop: an ACS ACR122U reader (macOS has the PC/SC driver built in)
- Optional, for phone screenshots and wallet logs on the desktop:
  - Android phone under test: `adb` (Android SDK platform-tools) and USB debugging on
  - iPhone under test: `brew install libimobiledevice`; the iPhone unlocked and trusting the Mac
- Optional, iOS camera app: Xcode

## Build and run

Desktop tester (macOS):

```bash
./gradlew :app:desktop:run
```

Plug the reader in first; the reader chip at the top left shows it, and Hardware check tests it. Reports and scenarios are read from this checkout (`reports/`, `scenarios/`); outside a checkout they go to `~/NfcPaymentTester`.

Desktop app package (unsigned `.dmg`):

```bash
./gradlew :app:desktop:packageDmg   # app/desktop/build/compose/binaries/main/dmg/
```

Android tester:

```bash
./gradlew :app:android:assembleDebug           # app/android/build/outputs/apk/debug/
./gradlew :app:android:installDebug            # or install on a connected phone
```

Camera app (optional):

```bash
./gradlew :app:camera-android:assembleDebug    # Android
open camera/ios/NfcTesterCamera.xcodeproj      # iPhone: set your signing team, then Run
```

Tests:

```bash
./gradlew :core:emv:desktopTest :core:scenario:desktopTest :core:trace:desktopTest :ui:desktopTest :camera:link:desktopTest :transport:pcsc:test
```

## Using it

1. Set the session details (tester, phone under test, app build, environment) from the chips in the top bar.
2. Pick a scenario on the left and press Start (Auto, Step, or Breakpoints mode).
3. Tap the phone under test on the reader when asked. Watch the APDUs in Communication, and the wallet's own log in Phone log.
4. Answer what the app showed, then Save to report. The verdict (PASS, FAIL, INCONCLUSIVE) comes from the expected outcome in the scenario.
5. Reports: one folder per session in `reports/`, with JSON, Markdown and snapshots; compare runs side by side, export a masked copy to share.

To run several scenarios back to back as one run (for example a retry: 11 then 00), use Sequence ▾ > New sequence... in the Scenarios top bar (Clear sequence removes it).

Scenarios are JSON files in `scenarios/` and can be edited in the app (pencil icon).

## Project layout

```
core/emv        TLV, DOL, EMV commands, decoders and tag dictionary
core/scenario   Scenario format, runner, verdicts
core/trace      Trace events, session files, Markdown reports, phone logs
core/transport  Transport interface
transport/      PC/SC (desktop) and reader mode (Android)
ui/             Shared Compose UI
app/            Desktop and Android applications
camera/         Camera phone app and the link to it
scenarios/      Bundled scenarios and outcome definitions
specs/          Specifications (start with specs/README.md)
docs/           EMV references (PDFs kept locally, see docs/README.md)
```
