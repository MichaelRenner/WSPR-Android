# Changelog

## 0.0.7
- Experimental offline WSPR RX decoder (types 1–3), multiple separated signals per full UTC slot, persistent collision-aware callsign hashes.
- Received-message list with UTC, audio frequency, DT, estimated SNR, sync, callsign, locator and power.
- System, English, German and French language selection; persisted UI preference.
- Migrated deprecated Kotlin `kotlinOptions` to typed `compilerOptions`; other project warnings require full build log.
- Standalone Kotlin tests passed: six message vectors, FEC, two noisy 48 kHz signals, noise/CW rejection, cancellation and partial UTC slot.
- Full Android build, hardware and off-air tests pending. No drift correction, wsprd deep search, CAT/PTT or WSPRnet upload.

## 0.0.6
- Live audio capture, input routing checks, RMS meter and FFT waterfall.
- On-demand microphone permission; TX and RX mutually exclusive.
- Decoder remains planned for 0.0.7.

## 0.0.5.2
- On-demand fused location with recent cache, network/GNSS fallback, accuracy and age display.
- Adaptive launcher icon with full-bleed artwork; original lattice tower retained.
- Approximate location permission supported; fixes must be within 1000 m reported accuracy and 120 s age.

## 0.0.5.1
- Fixed TX controls above bottom navigation; probability slider visible even in single-shot mode (disabled until repeat is enabled).

## 0.0.4.1
- GPS crosshair inside the locator field.
- Conventional mixed-case locators in manual input, stored settings, GPS and message preview; encoder accepts either case.

## 0.0.4
- Single-shot WSPR PCM playback and UTC slot scheduling; STOP and progress.
- On-demand GPS locator calculation and local persistence.
- Repeat and Auto alternation deferred to 0.0.5; Android timing and audio routing require device tests.

## 0.0.3
- WSPR 50-bit payload packing, convolutional coding, interleaving and symbol preview for types 1–3.
- Support numerical suffixes /10–/99.
- Launcher icon with lattice tower.
- Local regression tests; full WSJT-X compatibility verification pending.
- No timed WSPR playback yet.

## 0.0.2
- Live audio input/output enumeration and saved preferences.
- Sine test tone with route monitoring, stop control and 30-second limit.
- No WSPR encoding or microphone capture yet.

## 0.0.1
- Initial Compose UI and persistent station settings.
- All three message type previews and automatic alternating preview.
- UTC display, preliminary validation and GitHub Actions build workflow.
- Audio and codec intentionally not implemented.

## Version 0.0.5
Repeat TX with persisted 1–100% probability per eligible UTC slot (default 20%). Auto alternates after completed transmissions; skipped slots do not advance the message. Single TX sends the first message. STOP, route failure, or leaving the foreground ends the session. No CAT/PTT. Android build and hardware tests pending.
