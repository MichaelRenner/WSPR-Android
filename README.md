# WSPR for Android

Version 0.0.6 — Timed WSPR TX and RX monitor. Android 10+, Kotlin, Jetpack Compose. GPL-3.0-only.

## Implemented
- TX, RX and Settings tabs; RX captures local audio and displays a live waterfall.
- Message types 1, 2, 3 and Auto (alternating message preview).
- Callsign, locator, power, audio frequency, level and repeat preference stored locally after every edit using SharedPreferences. No station data is prefilled; default power is 30 dBm.
- Live UTC clock and next nominal WSPR start (even minute + 1 second); single-shot transmission scheduler.
- Preliminary input checks and message previews. Callsign checks are not a complete protocol validator; some compound formats may require adjustment against WSJT-X.
- Dynamic audio device selection with saved input/output preferences. RX uses the selected input and checks the actual route.
- 48 kHz mono PCM sine test tone, 200–3000 Hz, maximum 30 seconds; actual route checked before unmuting and monitored during playback. Stop on disconnect, route change or activity pause. Android routing is best effort; transient fallback cannot be excluded. Start at low volume and keep transmitter inhibited during tests.
- WSPR encoder for all three types, including 162-symbol preview and alternate message preview. Single-shot phase-continuous 48 kHz WSPR audio playback, scheduled at even UTC minute + 1 second using Android system time. A one-second silent pre-roll allows route confirmation before the signal; playback aborts if the route is confirmed too late. Device audio latency and system-clock errors can still shift the onset; verify with a reference receiver. Repeat and Auto alternation are supported. No CAT, PTT or WSPRnet upload.
- Locator field crosshair uses recent cached fixes, Google fused location (balanced accuracy), then Android network and GNSS providers. Total timeout 60 s; fixes must have reported accuracy at most 1000 m and age at most 120 s. Approximate or precise permission is accepted, but approximate fixes may not meet the accuracy threshold. Accuracy and age are displayed. Google location services may use network access and process location data; locator calculation and persistence remain local. Manual entry remains available.
- Adaptive launcher icon with full-bleed lattice radio tower artwork, spectrum and WSPR lettering.

- RX monitor: permission on demand, 48 kHz mono PCM, Hann-windowed 32768-point FFT, 200 Hz view centered on the configured audio frequency, 120 rows of history (~82 s), RMS dBFS. No audio files or decoded spots are saved. Switching tabs or leaving the app stops TX/RX. No decoder yet.

## Build
Use JDK 17, Android SDK 35 and Gradle 8.9. Open this directory in Android Studio or run `gradle testDebugUnitTest assembleDebug`. A Gradle wrapper is not bundled. You can generate one with `gradle wrapper --gradle-version 8.9`.

Alternatively upload the contents (including hidden `.github` directory) to a GitHub repository. The included Actions workflow builds and tests the project on push, then publishes a debug APK as a workflow artifact. Download and unzip it via Actions. Debug builds may use different signing keys on different runners; uninstalling an old build to install a new one deletes local settings. For persistent upgrades use a stable signing key in a later workflow.

## Roadmap
0.0.2: audio device selection and test tone (implemented; device testing pending).
0.0.3: WSPR symbol encoder implemented; local Kotlin smoke and independent Python channel-code checks passed. Full reference-vector and on-device validation pending.
0.0.4: timed audio output with phase continuity, slot scheduling and GPS locator (implemented; device validation pending).
0.0.5: repeated TX and alternating messages.
0.0.6: capture and waterfall.
0.0.7: decoder and persistent callsign hash table.
0.1.0: integrated TX/RX test version; no CAT, PTT or WSPRnet upload.

Protocol reference: https://wsjtx.github.io/wsjtx/guide-full.html (WSPR Protocol).

## Verification
The standalone Kotlin station model was smoke-tested locally. Android compilation and installation have not been verified here; Android SDK and Gradle are unavailable in the authoring environment. CI must pass before treating the APK as ready.

Encoder references: https://github.com/pavel-demin/wsprd/blob/master/wsprsim_utils.c and https://github.com/pavel-demin/wsprd/blob/master/nhash.c (Bob Jenkins lookup3, public domain; WSPR adaptation by Joe Taylor and Steven Franke). Numerical suffix packing follows the decoder field interpretation. The regression vectors are locally generated, not independent WSJT-X vectors.

## Version 0.0.5
Repeat TX with persisted 1–100% probability per eligible UTC slot (default 20%). Auto alternates after completed transmissions; skipped slots do not advance the message. Single TX sends the first message. STOP, route failure, or leaving the foreground ends the session. No CAT/PTT. Android build and hardware tests pending.
