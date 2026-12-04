# WSPR for Android

Version 0.0.1 — UI prototype. Android 10+, Kotlin, Jetpack Compose. GPL-3.0-only.

## Implemented
- TX, RX and Settings tabs; RX and audio settings are explicit placeholders.
- Message types 1, 2, 3 and Auto (alternating message preview).
- Callsign, locator, power, audio frequency, level and repeat preference stored locally after every edit using SharedPreferences. No station data is prefilled; default power is 30 dBm.
- Live UTC clock and next nominal WSPR start (even minute + 1 second); not a transmission scheduler.
- Preliminary input checks and message previews. Callsign checks are not a complete protocol validator; some compound formats may require adjustment against WSJT-X.
- No transmission, recording, network access, CAT, PTT or WSPRnet upload. Disabled TX controls are intentional.

## Build
Use JDK 17, Android SDK 35 and Gradle 8.9. Open this directory in Android Studio or run `gradle testDebugUnitTest assembleDebug`. A Gradle wrapper is not bundled. You can generate one with `gradle wrapper --gradle-version 8.9`.

Alternatively upload the contents (including hidden `.github` directory) to a GitHub repository. The included Actions workflow builds and tests the project on push, then publishes a debug APK as a workflow artifact. Download and unzip it via Actions. Debug builds may use different signing keys on different runners; uninstalling an old build to install a new one deletes local settings. For persistent upgrades use a stable signing key in a later workflow.

## Roadmap
0.0.2: enumerate audio devices, select output/input, test tone, verify actual routing and stop on device loss.
0.0.3: implement and test all three WSPR encoders against WSJT-X reference vectors.
0.0.4: timed audio output with phase continuity and slot scheduling.
0.0.5: repeated TX and alternating messages.
0.0.6: capture and waterfall.
0.0.7: decoder and persistent callsign hash table.
0.1.0: integrated TX/RX test version; no CAT, PTT or WSPRnet upload.

Protocol reference: https://wsjtx.github.io/wsjtx/guide-full.html (WSPR Protocol).

## Verification
The standalone Kotlin station model was smoke-tested locally. Android compilation and installation have not been verified here; Android SDK and Gradle are unavailable in the authoring environment. CI must pass before treating the APK as ready.
