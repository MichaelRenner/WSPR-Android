# Hardware test matrix — WSPR for Android

Last updated: 2026-12-21 · Current development version: **0.2.27 Beta**

This living test log records actual hardware tests, including unsuccessful and partial tests. A catalog entry, implemented feature, or successful APK build is **not** evidence that the hardware works. Results apply only to the recorded app version, radio, CAT backend, and configuration. An unknown version or parameter is marked **not recorded**, rather than assumed to be the latest version.

## Reported Android hardware tests

| App version tested | Date of report | Transceiver | CAT backend | Baud rate | RX / CAT | TX / PTT | Problems, connection details and remarks |
| --- | --- | --- | --- | --- | --- | --- | --- |
| 0.0.14-era (VFO/audio; exact APK and later TX version not recorded) | Earlier beta | Yaesu FTX-1 | Native USB CAT | 38400 Bd (profile default; actual rate not recorded) | VFO readback and USB audio confirmed | WSPR modulation and CAT PTT tested successfully on a later build | CAT-1 serial port. Exact version of the successful TX test is not recorded. |
| Not recorded | Earlier beta | Kenwood TH-D74 | Native USB CAT | 9600 Bd, 8N1 | Direct USB CDC-ACM; ID response verified; CAT connection working | RX only by design | Select Band B for USB reception. Full decoder test with this backend not separately documented. |
| Not recorded | 2026-12-13 | Xiegu X6100 | Native USB CAT | 19200 Bd (profile default; actual Android rate not recorded) | Frequency control working | Partial / intermittent: several audible transmissions, but not consistently successful | Pixel 9: working cable arrangement was USB-C OTG adapter → USB-A data cable → X6100. Other cables did not detect the radio. Intermittent `CAT PTT unconfirmed` after about 10 s; CAT sometimes remained connected, other attempts lost USB. Manual TX remained stable. Retest required. |
| **0.2.18** (on-air TX); other test versions not recorded | 2026-12-14 | Yaesu FTX-1 | Hamlib USB CAT | 38400 Bd | Frequency, band switching, RF power read/write and decoding reported across earlier beta tests | **On-air TX confirmed** — WSPR signal received by another station | Hamlib model 1051. This is the known successful version; subsequent changes need regression tests. |
| **0.2.26** | 2026-12-20 | Yaesu FTX-1 | Hamlib USB CAT | Not separately recorded | Not recorded | PTT lead time: **1000 ms** | Operator-reported setting; RX/TX outcome not yet reported. |
| Not recorded | 2026-12-13 | Kenwood TH-D74 | Hamlib USB CAT | 9600 Bd, 8N1 | Frequency readback about once per second; waterfall, frequency tuning and reconnect working | RX only by design | Earlier CAT reply framing issue (`ID TH-D74`, missing termination in Hamlib) resolved sufficiently for frequency polling. |
| **0.2.22** | 2026-12-15 | Kenwood TH-D74 | Hamlib USB CAT | Not separately recorded | Partial | RX only by design | Band selection unavailable. 0.2.24 added 2 m and 70 cm RX band selection; hardware retest still pending. |
| Not recorded | 2026-12-13 | Xiegu X6100 | Hamlib USB CAT | 19200 Bd (profile default; Android rate not recorded) | Frequency control working | **Failed / unstable** — USB lost on TX attempt | Hamlib model 3087; use SERIAL-B (second CDC port). Retest with known working OTG/cable combination and configurable PTT lead time. Linux rigctl test below was successful but does not prove Android TX. |
| Not recorded (before 0.2.25; exact APK version unconfirmed) | 2026-12-19 | Icom IC-7610 | Hamlib USB CAT | 115200 Bd (suggested/default; actual rate unconfirmed) | RX audio and waterfall working | **On-air TX confirmed** — signal received by other stations | External beta tester. RF power selection returned to 5 W; WSPRnet RX upload not observed. CI-V Port A / USB DATA and actual settings to be confirmed. Retest with 0.2.25 or newer. Hamlib model 3078. |
| **0.2.25** | 2026-12-21 (feedback received) | Icom IC-7610 | Hamlib USB CAT | Not separately recorded | **PASS:** WSPR decoding and WSPRnet upload when enabled; decoded spots remain local when disabled | **PASS:** Tune reported working; scheduled WSPR TX not separately retested in this report | Two virtual COM ports: an explicit CAT port selection is required to connect. The selection is not persistent and reverts to `Auto`. RF output power/audio level settings remain to be checked with the tester. |
| **0.1.2** | Earlier beta | Kenwood TS-480 | rigctld (TCP) | Not recorded | Network CAT working | Not recorded | End-to-end WSPR RX/TX validation still pending. |
| Not recorded | Earlier beta | Xiegu X6100 | rigctld (TCP) | Not recorded | External rigctld connection working | Not confirmed on Android | Audio path and Android PTT must be tested separately. |
| No completed hardware test recorded | — | Radio not recorded | None (Audio / VOX) | N/A | Pending | Pending | Manual operation and optional WSPRnet RX uploads were implemented in 0.2.21; end-to-end hardware validation pending. |

## Separate Linux reference test (not Android)

| Date | Transceiver | Setup | Result |
| --- | --- | --- | --- |
| 2026-12-13 | Xiegu X6100 | Linux, Hamlib 4.5.5, model 3087, `/dev/ttyACM1`, 19200 Bd | Frequency and PKTUSB mode readback, changing frequency, RF power reading/setting and PTT ON/OFF worked. Confirms the Linux CAT path, not the Android USB bridge or its audio output. |

## Hardware retest queue

These entries describe what must still be verified, not additional successful tests.

| Target app version | Transceiver / configuration | Test required |
| --- | --- | --- |
| 0.2.26 or newer | Yaesu FTX-1 / Hamlib USB CAT | Regression: RX, RF power, Tune, scheduled WSPR TX, confirmed PTT and return to RX. Operator reports a 1000 ms PTT lead time in 0.2.26; verify RX/TX outcome and repeatability. |
| 0.2.27 or newer | Icom IC-7610 / Hamlib USB CAT | Retest newly implemented per-model CAT USB port persistence across restarts/reconnections; verify that a missing/ambiguous saved port blocks connection instead of reverting to `Auto`. Clarify audio level and RF power behavior with the tester; verify the selected RF power agrees with radio, TX is inhibited for more than 10% excess even within the same WSPR dBm class, PTT timing and scheduled WSPR TX. Regression: Tune and opt-in/local-only WSPRnet behavior (both confirmed in 0.2.25). |
| 0.2.26 or newer | Xiegu X6100 / Native USB CAT and Hamlib USB CAT (separate tests) | Known working OTG setup; reliable USB connection during repeated TX slots; PTT confirmation and release; test differing PTT lead times for Hamlib. |
| 0.2.24 or newer | Kenwood TH-D74 / Hamlib USB CAT | RX band selection on 2 m/70 cm, frequency tuning, waterfall, decoder and reconnect. |
| Current beta | Kenwood TH-D75 / Native USB CAT | Hardware RX recognition, CAT frequency readback and actual reception; TX intentionally disabled. |
| 0.2.26 or newer | Other Hamlib USB CAT transceivers (e.g. FT-991, FT-710, IC-7300, IC-705 and newly enabled serial models) | Identify exact radio and CAT port, connect, verify RX, RF power readback, USB/PKTUSB and confirmed PTT; check TX only where supported. No successful hardware test is inferred from implementation. |
| Current beta | Kenwood TS-480 / rigctld (TCP) and None (Audio / VOX) | End-to-end RX/TX and return to RX, independently for each configuration. |

## How to record a new beta test

Report additional results via [GitHub Issues](https://github.com/MichaelRenner/WSPR-Android/issues) or send the details to the project maintainer. Record **each distinct version and CAT backend** separately; keep earlier failures even if fixed later. Do not mark an untested feature as failed.

Suggested report template:

```text
Date:
App version / build:
Transceiver (exact model):
Radio firmware:
Android device / Android version:
CAT backend: Native USB CAT / Hamlib USB CAT / rigctld (TCP) / None (Audio / VOX)
Hamlib model ID (if applicable):
CAT baud rate / serial parameters:
Cable, OTG adapter, USB port / hub:
Audio input / output:
Band / mode:
PTT lead time (ms, Hamlib USB CAT, 0.2.26+):
RF power requested / readback:
CAT connection and frequency polling: PASS / FAIL / NOT TESTED
Band change and mode readback: PASS / FAIL / NOT TESTED
RX audio / waterfall: PASS / FAIL / NOT TESTED
WSPR decoding: PASS / FAIL / NOT TESTED
WSPRnet RX upload: PASS / FAIL / NOT TESTED
Tune / PTT on and off: PASS / FAIL / NOT TESTED
Scheduled WSPR TX: PASS / FAIL / NOT TESTED
TX received by another station: YES / NO / NOT CHECKED
Return to RX / repeated TX slots: PASS / FAIL / NOT TESTED
Errors, unusual behavior, screenshots or diagnostics:
```

**Status:** CAT working does not establish RX decoding or TX. RX audio/waterfall working does not establish decoding or WSPRnet upload. Audible TX is not the same as confirmed on-air reception. A profile default or suggested baud rate is not a measured test result. For rigctld, baud rate refers to the radio-to-server serial interface, not TCP. Do not attempt TX on RX-only devices or bands.
