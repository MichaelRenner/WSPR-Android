# Changelog

## 0.2.27
- Require verified CAT power readback to match the encoded WSPR dBm class and not exceed the requested RF setpoint by more than 10%. Apply the same guard to embedded Hamlib, rigctld and synchronized native CAT. Reject excessive embedded Hamlib conversion predictions before writing; retain milliwatt precision in readbacks. CAT reports a configured setpoint, not measured RF output.
- Save explicitly selected CAT USB ports per Hamlib model; restore a matching bus address or a unique USB descriptor/port match after reconnection. Missing or ambiguous saved ports require manual selection instead of silently reverting to Auto.
- Add regression tests for tolerance boundaries, Hamlib TX gating, rigctld responses and USB port restoration. Hardware validation pending.

## 0.2.25
- Enable opt-in WSPRnet uploads for confirmed Hamlib USB/data USB readback on known WSPR dials; toggling reports no longer restarts local RX. Show upload acknowledgement or error in Verbose Info. No synthetic reports sent.
- Preserve explicit Hamlib power selection, show actual readback and inhibit TX when it disagrees. Restrict choices to the existing Hamlib command limit of 100 W.
- Add a 30-second Tune button on TX using the same physical audio route, RF power and confirmed CAT PTT safeguards; retain audio-only/VOX operation. Show Android media volume and route hardware volume keys to media without forcing a volume change.
- Add upload metadata regression tests. IC-7610 hardware verification pending.

## 0.2.23
- Restore TH-D74 Hamlib HF WSPR RX band selection with a Band B RX-only override for incomplete Hamlib 4.6.2 ranges; retain the existing 100 kHz–54 MHz limit, tuning-step and USB readback checks, and TX lockout.
- Show CAT status and Connect/Disconnect for native USB and network CAT. Respect manual disconnect until reconnect or configuration change.
- Hide RF power synchronization, TX power, PTT and TX audio output settings for RX-only radios and known RX-only Hamlib bands. Add regression tests; hardware validation pending.

## 0.2.22
- Derive the embedded Hamlib USB WSPR band list from model RX/TX ranges and USB/PKTUSB modes; mark RX-only bands and guard TX using actual frequency, mode and audio offset. Preserve the existing USB/PTT profile allowlist and TH-D74 tuning limits.
- Keep manual CAT None bands and other CAT backends unchanged. Add localized labels and regression tests; hardware validation pending.

## 0.2.21
- Add manual WSPR dial selection for CAT backend None (Audio / VOX), including 2200 m and 630 m. Show the selected band in RX and permit optional WSPRnet reports using the selected USB dial frequency. No band is assumed before selection; restart RX on changes and keep experimental Hamlib upload restrictions unchanged.
- Add localized guidance and regression coverage for manual RX metadata and WSPRnet frequencies.

## 0.2.1
- First armed transmission uses the next eligible slot irrespective of repeat probability. Preselect subsequent repeat slots using independent probability draws and show actual next-TX UTC/countdown. Count skipped slots only as they occur; retain live RX and all TX safety checks.
- Add deterministic scheduler tests and localized idle/preparing status. Update README.

## 0.2
- Shorten demo TX to a 10-second preview, matching RX. Simulated 120-second progress, original-pitch audio excerpt via Android media output, no change to live WSPR timing.
- Update English, German and French UI version and demo explanations.
- Update the user-oriented README for the integrated hardware profiles, demo, CAT and privacy features. Screenshot gallery awaits real device images.
- Add a unit test for TX preview duration and waveform consistency. CI/device validation pending.

## 0.1.11 (integrated main)
- Combine all outstanding branches: FT-897, Icom profiles, direct TH-D74/D75 USB and RX-only protection, USB attachment registration, CAT None/VOX, RF power synchronization, 10-second RX demo, 120-second Android media TX and localized offline privacy notice. Build and integrated hardware validation pending.

## 0.1.10
- Persistent demo banner and USB attachment registration.

## 0.1.9
- TH-D74/D75 direct USB CDC, model identity, Band B polling, verified tuning and RX-only guard.

## 0.1.8 (CI/device validation pending)
- Use Android MediaPlayer with ordinary media routing for demo TX instead of mandatory speaker verification; temporary standard PCM WAV, full slot and progress retained.
- Offline privacy notice opens at the app language anchor, including language links.

## 0.1.7 (CI/device validation pending)
- Real-time 120-second demo TX slot with built-in speaker routing verification, stop and progress; no radio CAT.
- Clearly marked 12x accelerated RX waterfall, native decode after the 10-second preview; persistent demo banner.
- Auto-connect selected live CAT transport; retry button only if disconnected. Continuous frequency polling retained.
- Offline in-app privacy notice bundled from the GitHub Pages source.

## 0.1.6 (CI/device validation pending)
- CAT None (Audio / VOX), no CAT commands and manual station power.
- Optional RF power setpoint read/synchronize, best-match WSPR dBm, verified write, TX inhibited on unconfirmed settings. FTX-1 and TS-480 USB, backend-dependent rigctld; direct X6100 power pending.
- Unit tests for conversions and ASCII framing.

## 0.1.5 (CI/device validation pending)
- Offline demo using the real WSPR encoder, native wsprd decoder and spectrum display; no hardware, audio playback, permissions or uploads in demo.
- Fresh installs start in demo; live settings remain separate. English, German and French UI.
- Add native demo fixture test and privacy notice website sources (publication and contact review pending).

## 0.1.4 (CI/device validation pending)
- Trim callsign input and saved callsign; configurable Auto message ratio 1–4:1, default 3:1.
- Preserve capture dial frequency with RX spots, display USB RF frequency and known preset band.
- Identify probability-based skips; set and verify USB mode on band selection for FTX-1, TS-480 and rigctld.
- Full pre-TX mode guard, X6100 mode control and persistent native hash resolution remain pending.

## 0.1.3 (CI/device validation pending)
- Move test tone, encoded symbols, route details and technical diagnostics into a Debug tab visible only on devices named sedna or titan.
- Preserve ordinary status, upload feedback, waterfall controls and PTT release warnings.

## 0.1.2 (device validation pending)
- Compact single-row TX/RX/settings navigation with swipe support and accessible tab selection.
- Dark-blue/blue/cyan/green/yellow/red waterfall palette with persisted display gain, black level and reset.
- Opt-in HTTPS WSPRnet RX spot upload, slot-bound receiver/dial metadata, native drift, durable bounded queue, deduplication and limited retries.
- Network CAT via Hamlib rigctld: frequency monitoring, verified simplex tuning and optional confirmed PTT, preserving USB CAT.
- Independent optional Python guard proxy releases PTT on client loss, idle lease expiry or maximum TX duration; setup in NETWORK-CAT.md.
- New local mock tests for Hamlib framing/PTT and guard timeouts, plus upload serialization and validation tests. No synthetic spots published.


## 0.1.1
- Move the shared CAT band selector to Settings. Swipe or tap to navigate between pages; the selected tab has a contrasting indicator and bold label.
- Filter remote TX reports by the band at transmission start, including delayed lookups.

## 0.1.0
- Add manual WSPR dial-frequency selection to both TX and RX, simplex CAT tuning and frequency readback for all three radio profiles.

## 0.0.15
- Automatically receive in the foreground between actual WSPR transmissions, including skipped and armed slots. Keep local RX decodes separate from remote TX reports.
- Query WSPRnet data via wspr.live by completed UTC slot and transmitter callsign, retry for about ten minutes and list reporters on the TX tab.
- FTX-1 CAT keying and modulation confirmed on hardware by the operator.

## 0.0.14
- Add optional FTX-1 CAT PTT for scheduled WSPR transmissions. FTX-1 frequency readout and USB audio confirmed on hardware; PTT hardware validation pending.

## 0.0.13
- Read the Kenwood TS-480HX/SAT operating frequency over its RS-232 COM port using a supported single-port USB serial adapter. Hardware test pending.

## 0.0.12
- Add read-only USB CAT frequency monitoring for the Yaesu FTX-1 MAIN VFO and Xiegu X6100. Device validation pending.

## 0.0.11 (experimental)
- Handle normal orientation and screen-size changes without recreating the activity; save selected tab across other recreation. Keep existing stop-on-pause and route safety policy.
- Retain 176 FFT rows (120.15 s), preserving FFT resolution and waterfall size.
- Show a UTC-aligned countdown to the first eligible receive slot and progress during each 120-second slot, localized in English, German and French. The native decoder is unchanged.
- Add unit tests for slot timing and waterfall duration. Android build validation pending.
- Device test passed: RX continued when the phone was rotated (2026-12-06).

## 0.0.10 (experimental)
- Simplify RX results: signed SNR, audio frequency and DT; show wsprd and 2500 Hz reference bandwidth once above the list. Update all three languages and the displayed version.
- Extend native host integration tests with reproducible noise at nominal -12 and -18 dB SNR, and two simultaneous stations at -12 and -15 dB.
- Preserve the original strong-signal tests, native decoder, TX, audio capture and Node.js 24 workflow.
- 0.0.9 host and Android device decoding confirmed by user; new tests and APK require CI validation.

## 0.0.9 (experimental, CI/device validation pending)
- Integrate the C2 adapter prepared for 0.0.8; run upstream wsprd in a separate native process per slot.
- GitHub Actions installs NDK/CMake, builds host and Android binaries, and packages four ABIs.
- Host regression fixture generated by upstream wsprsim_utils, not the Android encoder.
- Optional Fortran OSD disabled; persistent native hash resolution deferred.
- TX, audio capture, waterfall and translations preserved.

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
