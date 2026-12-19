# Tested connections

Reported hardware tests for WSPR for Android, as of 2026-12-19. This is a living compatibility matrix, not a list of all Hamlib models or a guarantee of support. Results apply to the tested configuration and app version; they are not a full regression test of the latest release.

| CAT backend | Transceiver | Baud rate | Status | Remarks |
| --- | --- | --- | --- | --- |
| Native USB CAT | Yaesu FTX-1 | 38400 Bd (profile default; actual rate not recorded) | TX tested | VFO readback, USB audio, CAT PTT and WSPR modulation tested successfully. |
| Native USB CAT | Kenwood TH-D74 | 9600 Bd, 8N1 | CAT tested (RX only) | Direct USB CDC-ACM; ID response verified, connection reported working. TX intentionally disabled. |
| Native USB CAT | Xiegu X6100 | 19200 Bd (profile default; Android test rate not recorded) | Partial / intermittent | Frequency control and several audible transmissions succeeded; intermittent CAT PTT confirmation failures and USB disconnects were also reported. OTG adapter/cable choice matters. |
| Hamlib USB CAT (experimental) | Yaesu FTX-1 | 38400 Bd | RX/TX tested | Frequency, band switching, RF power read/write and decoding tested; WSPR transmission received by another station with v0.2.18. Hamlib model 1051. |
| Hamlib USB CAT (experimental) | Kenwood TH-D74 | 9600 Bd, 8N1 | RX tested | Frequency polling, waterfall, tuning and reconnect tested on earlier builds. Band selection regression reported in v0.2.22; retest after fix required. TX intentionally disabled. |
| Hamlib USB CAT (experimental) | Xiegu X6100 | 19200 Bd (profile default; Android test rate not recorded) | Partial / unstable | Frequency control reported working; TX attempt caused USB disconnect. Model 3087; separate Linux rigctl test at 19200 Bd succeeded, but is not proof of Android TX. |
| Hamlib USB CAT (experimental) | Icom IC-7610 | 115200 Bd (suggested; not verified) | On-air TX / RX audio tested | External beta feedback (2026-12-19): received by other stations, RX audio/waterfall working. RF power selection returned to 5 W; WSPRnet RX upload not observed. Exact CAT rate/settings and 0.2.25 retest pending. |
| rigctld (TCP) | Kenwood TS-480 | Not recorded | CAT tested | Network CAT connection reported working in v0.1.2; full RX/TX validation not documented. |
| rigctld (TCP) | Xiegu X6100 | Not recorded | CAT tested | External rigctld connection reported working; Android end-to-end RX/TX not confirmed. |
| None (Audio / VOX) | Radio not recorded | N/A | Testing in progress | Manual band selection and optional WSPRnet uploads implemented in v0.2.21; end-to-end validation pending. |

**Status:** CAT tested = communication or frequency control confirmed, not necessarily audio or PTT. RX tested = reception functions tested; TX tested = transmission functions tested. Partial / intermittent = some functions worked, but failures remain. Pending = not yet verified on actual hardware. A profile default or suggested baud rate is not a measured test result. For rigctld, baud rate refers to the radio-to-server serial interface, not TCP.

Please report additional test results via [GitHub Issues](https://github.com/MichaelRenner/WSPR-Android/issues), including app version, CAT backend, exact radio model, baud rate, Android device, firmware, audio routing, tested RX/TX/PTT functions and any errors. Report successful and unsuccessful tests alike.
