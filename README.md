# WSPR for Android

Version 0.0.14 (experimental branch) — Timed WSPR TX and native wsprd RX integration. Android 10+, Kotlin, Jetpack Compose. GPL-3.0-only.

For the experimental native decoder build, see [WSPRD-INTEGRATION.md](WSPRD-INTEGRATION.md). The older deployment and RX notes below describe 0.0.7 unless explicitly stated otherwise.

## USB CAT frequency monitor (0.0.12)

In Settings, select the radio and baud rate, connect a USB data cable and tap **Read VFO via USB**. Approve USB access, turn the dial and compare the displayed frequency in Hz. CAT remains visible on the TX and RX tabs. The app closes the port in the background. Reconnect manually after unplugging.

| Radio | Connector and serial port | Defaults | Query |
| --- | --- | --- | --- |
| Yaesu FTX-1 | Side USB-C, Enhanced (CAT-1) | 38400 Bd, 8N1 | `FA;` reads MAIN |
| Kenwood TS-480HX / TS-480SAT | COM (DE-9), single-port USB-to-RS-232 adapter with RTS/CTS | 9600 Bd, 8N1; menu 56 (4800 Bd uses 8N2) | `IF;` reads current operating frequency |
| Xiegu X6100 | DEV, CH342 SERIAL-B | 19200 Bd, 8N1, CI-V A4 | CI-V 03 reads current frequency |

For the first FTX-1 test match the app baud rate to CAT-1 RATE and set one stop bit. With RX running, verify the waterfall continues while turning the dial. The audio interface remains separately selectable. For FTX-1 WSPR transmission, connect CAT, enable CAT PTT in Settings and arm TX. The app checks RX, keys during silent pre-roll and reads back CAT TX before unmuting. STOP and slot completion request RX and verify it. If USB is unplugged while keyed, check the TX indicator and return the radio to RX locally. The test tone uses manual PTT/VOX. The CAT PTT switch defaults to off on each app launch.

## Implemented
- TX, RX and Settings tabs; RX captures local audio and displays a live waterfall.
- Message types 1, 2, 3 and Auto (alternating message preview).
- Callsign, locator, power, audio frequency, level and repeat preference stored locally after every edit using SharedPreferences. No station data is prefilled; default power is 30 dBm.
- Live UTC clock and next nominal WSPR start (even minute + 1 second); single-shot transmission scheduler.
- Preliminary input checks and message previews. Callsign checks are not a complete protocol validator; some compound formats may require adjustment against WSJT-X.
- Dynamic audio device selection with saved input/output preferences. RX uses the selected input and checks the actual route.
- 48 kHz mono PCM sine test tone, 200–3000 Hz, maximum 30 seconds; actual route checked before unmuting and monitored during playback. Stop on disconnect, route change or activity pause. Android routing is best effort; transient fallback cannot be excluded. Start at low volume and keep transmitter inhibited during tests.
- WSPR encoder for all three types, including 162-symbol preview and alternate message preview. Single-shot phase-continuous 48 kHz WSPR audio playback, scheduled at even UTC minute + 1 second using Android system time. A one-second silent pre-roll allows route confirmation before the signal; playback aborts if the route is confirmed too late. Device audio latency and system-clock errors can still shift the onset; verify with a reference receiver. Repeat and Auto alternation are supported. No automatic PTT or WSPRnet upload.
- Locator field crosshair uses recent cached fixes, Google fused location (balanced accuracy), then Android network and GNSS providers. Total timeout 60 s; fixes must have reported accuracy at most 1000 m and age at most 120 s. Approximate or precise permission is accepted, but approximate fixes may not meet the accuracy threshold. Accuracy and age are displayed. Google location services may use network access and process location data; locator calculation and persistence remain local. Manual entry remains available.
- Adaptive launcher icon with full-bleed lattice radio tower artwork, spectrum and WSPR lettering.

- RX monitor: permission on demand, 48 kHz mono PCM, Hann-windowed 32768-point FFT, 200 Hz view centered on the configured audio frequency, 176 rows of history (~120 s), RMS dBFS. Normal screen rotation preserves the activity and running RX. Switching tabs or leaving the app still stops TX/RX.
- Experimental RX decoder: complex mixer, 513-tap FIR, 750 Hz decimation, 120 s UTC slots, overlapping 2048-point FFTs (0.366 Hz bin spacing), synchronization search, soft-decision bounded convolutional-code beam search, and payload validation. Supports types 1, 2 and 3, including standard prefix/suffix representations and two-digit suffixes. Multiple separated signals can be decoded in one slot. Results show UTC, audio frequency, estimated DT/SNR (2500 Hz reference), sync metric, callsign, locator and power. Up to 100 messages are retained in memory. Audio and spots are not saved to disk or uploaded.
- Locally persistent 15-bit callsign hash table, learned from decoded type 1/2 messages. Type 3 shows `<#hash>` until a unique learned call is known. Known hash collisions remain unresolved; older entries in the in-memory list are updated when new calls become known. This is not a guarantee against unknown hash collisions.
- English, German and French UI resources. Settings offers System language / Deutsch / English / Français; choice is persisted on-device. Technical diagnostic strings from unchanged source files or Android may still be English.

## Applying this update
This ZIP is an **overlay** for the existing v0.0.6 repository, not a standalone Android project. Extract it in the repository root, preserving files not included in the ZIP (including the root Gradle configuration, encoder, station/audio/location classes, icon resources and GitHub Actions workflow). Do not delete the `app` directory. Back up or commit local changes before overlaying the supplied files.

Example from the existing repository root:

```sh
unzip -o ~/Downloads/WSPR-Android-0.0.7-update.zip
git diff --stat
```

Version code 10, version name 0.0.7. Existing station preferences, application ID, SDK levels, dependency versions and launcher icon are unchanged. Updating an installed APK still requires compatible signing keys.

## Build
Use JDK 17, Android SDK 35 and Gradle 8.9. Open this directory in Android Studio or run `gradle testDebugUnitTest assembleDebug`. A Gradle wrapper is not bundled. You can generate one with `gradle wrapper --gradle-version 8.9`. The module has migrated from deprecated `kotlinOptions` to the typed Kotlin `compilerOptions` DSL (`JvmTarget.JVM_17`), retaining Java 17 and the current dependency versions. The existing Compose plugin implies Kotlin 2.x; this DSL is supported there. Full Gradle/Android deprecation checks are still required because the overlay does not contain all original source/build files.

To capture all Gradle warnings and compiler diagnostics on the real project:

```sh
set -o pipefail
gradle testDebugUnitTest assembleDebug --warning-mode all 2>&1 | tee build-0.0.7.log
```

If the repository already has a Gradle wrapper, use `./gradlew` instead of `gradle`. The GitHub Actions workflow is unchanged.

Alternatively upload the contents (including hidden `.github` directory) to a GitHub repository. The included Actions workflow builds and tests the project on push, then publishes a debug APK as a workflow artifact. Download and unzip it via Actions. Debug builds may use different signing keys on different runners; uninstalling an old build to install a new one deletes local settings. For persistent upgrades use a stable signing key in a later workflow.

## Roadmap
0.0.2: audio device selection and test tone (implemented; device testing pending).
0.0.3: WSPR symbol encoder implemented; local Kotlin smoke and independent Python channel-code checks passed. Full reference-vector and on-device validation pending.
0.0.4: timed audio output with phase continuity, slot scheduling and GPS locator (implemented; device validation pending).
0.0.5: repeated TX and alternating messages.
0.0.6: capture and waterfall.
0.0.7: experimental decoder, persistent callsign hash table, three UI languages and compiler DSL migration (implemented; Android/off-air validation pending).
0.1.0: integrated TX/RX test version; no CAT, PTT or WSPRnet upload.

Protocol reference: https://wsjtx.github.io/wsjtx/guide-full.html (WSPR Protocol).

## RX operating notes
- In TX, set the audio frequency near the receiver's WSPR audio passband (normally 1500 Hz). Select the actual audio input under Settings. Keep the receiver in USB, ensure proper levels and a synchronized Android UTC clock.
- Select RX and START RX; a partial initial slot is skipped. The UTC progress bar counts down to the first eligible slot and then shows elapsed seconds of each 120-second slot. The audio capture starts immediately. Allow a complete even-minute 120-second slot to finish, so the first result may take almost four minutes. While receiving, capture and waterfall run independently of the decoding worker; stopping RX or switching tabs cancels decode publication. A decoder that is still busy at the next slot boundary skips that slot rather than accumulating a queue.
- Frequency scan: approximately 200 Hz around the configured center, with all four tones inside that view. Time hypotheses begin at 0–3.41 s into the slot (DT −1 to +2.41 s relative to nominal +1 s). Audio timing uses the Android recording timestamp when available, otherwise a read-time estimate. Clock jumps, hardware latency and sample-clock drift can affect alignment. This prototype does not implement drift search, signal subtraction or wsprd deep search; close/overlapping signals and weak or drifting signals may be missed. False decodes remain possible (WSPR has no CRC). SNR is an uncalibrated local estimate, not guaranteed to match WSJT-X.
- A known 15-bit hash can collide with an as-yet unknown call. Brackets distinguish hashed results; unresolved hashes are displayed numerically. Clear list only clears displayed spots; learned calls stay local in the `wspr_rx_hashes` preferences. No WSPRnet upload or CAT/PTT.

## Verification
**0.0.7 standalone Kotlin checks passed** using Kotlin/JVM 1.9.0 and Java 21 (the Android project retains its Java 17 target). Tests are included in `app/src/test` and can also run without an Android SDK using `bash tools/test-wspr-rx.sh` (requires `kotlinc` and `java`):

- Six independently generated protocol fixtures covering type 1, type 2 prefix, single/numeric suffix and type 3 hash; known M0SUP/IO90/30 packed fields from the protocol reference; error correction with four corrupted soft bits.
- Complete synthetic noisy 48 kHz PCM slot with two simultaneous signals (M0SUP IO90 30 at 1463.7 Hz, DL1ABC JO62 23 at 1548.2 Hz). Both decoded, with approximately −18.3 and −20.9 dB estimated SNR (2500 Hz reference).
- Noise plus unmodulated carrier: no accepted message for the tested seed. Cancellation and partial-slot rejection pass.
- Android build, locale rendering, audio device timestamps/routing, persistent hash behavior on-device, off-air reception, and comparison against actual wsprd are **not verified here**. The update archive lacks the full project and this environment has no Android SDK/Gradle. The decoder is a new bounded-search Kotlin implementation, not a port or integration of wsprd.

RX protocol references:
- https://swharden.com/software/FSKview/wspr/ (WSPR modulation, bit packing and convolutional code)
- https://github.com/WSPRpi/WSPR-Decoder/blob/master/wsprd.c (synchronization vector and receiver concepts)
- https://sources.debian.org/src/wsjtx/2.7.0~rc6%2Bdfsg-1~bpo12%2B1/lib/wsprd/wsprd_utils.c/ (type 2/3 field interpretation)
- https://sources.debian.org/src/wsjtx/2.7.0~rc6%2Bdfsg-1~bpo12%2B1/lib/wsprd/nhash.c/ (public-domain Bob Jenkins lookup3 hash, WSPR adaptation)
- https://patrick.lidstone.net/wiki/protocols/wspr/ (known M0SUP payload)

Previous TX validation status:
The standalone Kotlin station model was smoke-tested during an earlier version. Android compilation and installation have not been verified here. CI must pass before treating the APK as ready.

Encoder references: https://github.com/pavel-demin/wsprd/blob/master/wsprsim_utils.c and https://github.com/pavel-demin/wsprd/blob/master/nhash.c (Bob Jenkins lookup3, public domain; WSPR adaptation by Joe Taylor and Steven Franke). Numerical suffix packing follows the decoder field interpretation. The regression vectors are locally generated, not independent WSJT-X vectors.

## Version 0.0.5
Repeat TX with persisted 1–100% probability per eligible UTC slot (default 20%). Auto alternates after completed transmissions; skipped slots do not advance the message. Single TX sends the first message. STOP, route failure, or leaving the foreground ends the session. No CAT/PTT. Android build and hardware tests pending.
