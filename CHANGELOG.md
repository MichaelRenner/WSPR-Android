# Changelog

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
