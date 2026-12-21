# WSPR for Android

**English** | [Deutsch](README.de.md) | [Français](README.fr.md)

**Weak Signal Propagation Reporter on your Android phone or tablet.**

Current development version: **0.2.27**. Android 10 or later.

**0.2.27 beta:** CAT power confirmation now requires both the selected WSPR dBm class and no more than 10% above the requested setpoint. Embedded Hamlib rejects excessive predicted settings before writing and verifies the returned power; this is a configured setpoint, not measured RF output. Explicit CAT USB port selections are saved per model; reconnects restore a unique match when possible, otherwise select the port again. Hardware retesting is pending.

**0.2.26 beta:** The embedded Hamlib backend now enables WSPR TX according to the model's serial CAT PTT capabilities and USB/PKTUSB transmit ranges instead of a fixed model allowlist. Select the CAT USB serial port for new models. **PTT lead time** is saved per model (default 200 ms); the WSPR audio slot stays unchanged. Increase it if PTT is not confirmed in time. RF power readback and USB audio safeguards remain required. New combinations require hardware testing.

**0.2.25 beta:** Local RX no longer restarts when switching reports on/off. Opt-in WSPRnet reports are enabled in Hamlib mode when live USB/PKTUSB readback matches a known WSPR dial. The TX page adds Tune (maximum 30 seconds) and media volume. An explicit Hamlib power selection is retained; a conflicting readback blocks TX. Beta testing continues.

**0.2.24 beta:** CAT defaults to None on a fresh install. TH-D74 Hamlib RX now includes 2 m (144.489 MHz) and 70 cm (432.300 MHz), using Band B in USB; select a sufficiently fine tuning step. TH-D75 uses Native USB CAT (RX only); Hamlib 4.7.2 has no TH-D75 model. IC-7610 (Hamlib 3078) supports RX/TX CAT, USB DATA, PTT confirmation and RF power readback/control; use CI-V Port A, matching baud rate (default 115200), USB audio input/output and disabled split. External testing confirmed on-air IC-7610 TX and RX audio; power setting and reception reports require retesting.


Developed by **DD0UL Digital Radio Labs**, WSPR for Android turns an Android device into the digital signal processing and control interface of an amateur radio WSPR station. Generate WSPR signals, decode received transmissions, observe propagation and control compatible transceivers without a dedicated desktop computer.

WSPR is a weak-signal digital mode designed to investigate radio propagation. Stations exchange compact messages containing callsign, locator and transmitter power in synchronized two-minute time slots.

## Who is this app for?

- Radio amateurs interested in propagation, antenna experiments and QRP.
- Portable operators who want to leave their laptop at home.
- Operators setting up a receive-only monitoring station.
- Radio listeners and newcomers who want to explore WSPR using the offline demo before connecting a radio.

The phone generates and processes audio; it does not itself transmit amateur radio RF. Live reception requires a suitable receiver and transmission requires a transceiver and the appropriate operating authorization.

## Features

- WSPR transmission with automatic UTC slot timing, adjustable audio frequency and level.
- Standard and extended WSPR message formats (types 1, 2 and 3).
- Native wsprd receiver/decoder, approximately two-minute waterfall, input level and slot progress.
- Continuous foreground reception between transmissions, including skipped TX slots.
- Single transmissions or repeated operation with adjustable TX probability.
- Manual band selection and frequency readback with compatible CAT equipment.
- USB CAT and network CAT via Hamlib rigctld; optional CAT PTT.
- Local reception reports and optional WSPRnet upload.
- Online reception reports for your own transmissions via wspr.live.
- Manual Maidenhead locator entry or location-assisted calculation.
- Persistent station preferences, adjustable waterfall display and English, German and French interfaces.
- Offline demonstration without a radio or account: 10-second RX and TX previews, clearly labelled as simulations.
- Optional RF power synchronization, automatic CAT connection and manual audio/VOX operation.

## Requirements and supported hardware

Android 10 or later. For live operation, connect receiver audio to the phone and, for transmission, connect phone audio to the transmitter. Depending on the radio and phone, this may require a USB audio interface, USB OTG adapter or suitable isolated audio interface. CAT and audio are separate connections logically, even when carried by the same USB cable.

| Radio | USB CAT connection | Default baud rate |
| --- | --- | --- |
| Yaesu FTX-1 | Side USB-C, Enhanced (CAT-1) | 38400 |
| Kenwood TS-480HX / SAT | COM port via USB-to-RS-232 adapter with RTS/CTS | 9600 |
| Xiegu X6100 | DEV, CH342 SERIAL-B | 19200 |
| Kenwood TH-D74 / TH-D75 (RX only) | Built-in USB CDC, Band B | 9600 |
| Yaesu FT-897 / FT-897D | CAT adapter, 8N2 | 4800 |
| Icom IC-705 / IC-706 / MkII / MkIIG | USB CAT or CI-V adapter | 19200 / 9600 |

Other radios may be usable through manual audio operation or a compatible Hamlib rigctld server. A supported CAT profile does not imply that every audio/PTT combination has been tested. The FTX-1 has been tested with USB audio, frequency readback, CAT keying and WSPR modulation.

### TH-D74 / TH-D75 direct USB (experimental)

Select Menu 980 USB Function > COM+AF/IF Output on the radio. Disable TNC/KISS and unsolicited GPS/APRS serial output for testing. Select single Band B, VFO, USB demodulation, AF (not IF/detect) output and fine tuning; set a WSPR dial manually first. Connect one radio directly to the Android USB host using a data cable. In Settings choose USB CAT and the exact Kenwood model, 9600 baud, and connect. Grant USB permission. Select the radio USB audio input explicitly and grant microphone access. Band B frequency is polled via CR-terminated FO, VM and MD commands; the app verifies ID before any tuning. Explicit band selection preserves the FO record, sets USB and verifies frequency; if rejected, tune manually. RX uploads require VFO/USB confirmation. TX and test tone are disabled for these profiles. No rigctld server is needed. Hardware validation pending, including D75 USB descriptors and audio format.

## Tested connections

See the [hardware test matrix (CAT backend, transceiver, baud rate, status and remarks)](TESTED-CONNECTIONS.md) for reported results and outstanding tests. A listed Hamlib model is not necessarily a tested connection. New hardware test reports are welcome.

## Installation

The project currently provides development APKs through [GitHub Actions](https://github.com/MichaelRenner/WSPR-Android/actions/workflows/android.yml).

1. Open a successful workflow run for the main branch.
2. Download **WSPR-Android-debug** from Artifacts (GitHub sign-in may be required).
3. Extract the ZIP and open app-debug.apk on the Android device.
4. If prompted, allow installation from the application used to open the APK.

Alternatively, with ADB and USB debugging enabled on a Linux computer:

```sh
apkdir=$(mktemp -d)
unzip "$HOME/Downloads/WSPR-Android-debug.zip" -d "$apkdir"
adb -d install -r "$apkdir/app-debug.apk"
```

Updates require compatible signing keys. Uninstalling the app removes its settings. Google Play and F-Droid distribution are planned, not currently advertised as available.

## Screenshots

Actual screenshots from version 0.2. Blurred placeholders are explicitly marked and will be replaced after further hardware testing.

| Demo RX | Demo TX | Live RX |
| --- | --- | --- |
| <img src="docs/screenshots/demo-rx.png" width="230" alt="Demo RX"> | <img src="docs/screenshots/demo-tx.png" width="230" alt="Demo TX"> | <img src="docs/screenshots/live-rx.png" width="230" alt="Live RX"> |
| Accelerated synthetic reception and native decoding | Audio preview and illustrative reports | Waterfall controls and decoded stations |

| CAT transport | Radio selection | Audio settings |
| --- | --- | --- |
| <img src="docs/screenshots/settings-cat.png" width="230" alt="CAT transport"> | <img src="docs/screenshots/settings-radio.png" width="230" alt="Radio selection"> | <img src="docs/screenshots/coming-soon.png" width="230" alt="Placeholder"> |
| Manual audio/VOX, USB CAT and rigctld | Available radio profiles | **Screenshot coming soon** |

| Live TX | Live TX reception reports | USB attachment dialog |
| --- | --- | --- |
| <img src="docs/screenshots/coming-soon.png" width="230" alt="Placeholder"> | <img src="docs/screenshots/live-tx-reports.png" width="230" alt="Live TX reception reports"> | <img src="docs/screenshots/usb-attachment.png" width="230" alt="Android USB app chooser"> |
| **Screenshot coming soon** | Real 2 m reception reports from DL2RN, 100 km away | Android offers WSPR for Android: Just once or Always |

| WSPR message types and RF power | | |
| --- | --- | --- |
| <img src="docs/screenshots/live-tx-message-types.png" width="230" alt="WSPR message types and RF power"> | | |
| Types 1, 2, 3 and Auto; radio power readback and audio tone | | |

## Quick start: try the demo

Fresh installations open in Demo Mode. Existing configured stations retain live mode. Open RX to run or replay a locally generated WSPR test signal and inspect the waterfall and decoded message. Open TX to explore signal generation. Demo reports are examples, not real on-air reception reports.

The RX demo shows 120 seconds of synthetic input in a labelled 10-second preview, followed by real native decoding. The TX demo also visualizes a 120-second slot in 10 seconds, with a real-pitch audio excerpt played through the normal Android media output. The excerpt is not a complete decodable WSPR message. Actual live WSPR timing is unchanged. Disconnect radio audio or disable VOX before playback. No CAT commands, microphone permission, location, account, Internet or spot uploads are needed. A persistent demo banner identifies the simulation. Settings switches to live operation; Privacy policy opens the bundled offline document at the selected language.

## Quick start: receive real signals

1. Connect the receiver audio to the Android device.
2. Switch to live mode in Settings and select the appropriate audio input.
3. Tune the receiver to a WSPR dial frequency in USB or a suitable USB data mode. Disable RIT/XIT.
4. Grant microphone permission when requested and open RX.
5. Keep the app in the foreground and allow a complete even-minute UTC slot plus decoding time.

The waterfall shows received audio; decoded stations appear in the RX list. Adjust waterfall gain and black level for readability; these controls do not change the decoder input. Keep the device clock synchronized. You can receive without enabling TX or online reporting.

## Station configuration and transmission

In Settings, select the language, audio input/output and optional radio control transport. CAT None supports manual audio/VOX; USB and rigctld connect automatically on foreground entry or configuration changes, with a retry option. Optional RF power sync reads the setpoint at connection and maps it to the nearest WSPR dBm; explicit changes are verified by readback. Supported direct USB profiles are FTX-1 and TS-480; Hamlib support depends on the backend. RX-only profiles cannot transmit or use power sync. In TX, enter your licensed callsign, Maidenhead locator and transmitter power in dBm. The location crosshair can help determine the locator; manual entry is also supported.

| RF power | WSPR power |
| --- | --- |
| 100 mW | 20 dBm |
| 1 W | 30 dBm |
| 5 W | 37 dBm |
| 10 W | 40 dBm |

Set the WSPR audio frequency and level. Start with low audio drive and verify clean modulation and actual RF output. Select USB or the appropriate USB data mode on the radio before transmitting; verify the mode even when using CAT.

Start TX to arm a transmission for the next technically available UTC slot, regardless of the configured probability. Enable Repeat and set a TX probability to interleave transmissions and reception. After the first transmission, future slots are drawn in advance using the configured independent probability (for example 20%, not a fixed every-fifth-slot schedule). Next TX displays the actual scheduled time and countdown; before arming, Next possible TX displays the next eligible slot. Skipped slots are counted when they start; RX continues while waiting. STOP followed by START TX starts a new session with a guaranteed first slot, subject to normal radio, audio and timing checks. Auto message mode alternates encoded messages after completed transmissions. STOP disarms scheduled TX and requests receive mode.

WSPR transmissions start on even UTC minutes and last approximately 111 seconds. The TX and RX pages display the radio dial frequency when available. For example, a dial frequency of 144.489000 MHz and a lowest audio tone of 1500 Hz correspond to 144.490500 MHz RF in USB. Check local band plans and operating privileges before transmitting.

## Wiring

WSPR for Android can be connected to a transceiver in several ways. The following examples separate radio control (CAT/PTT) from the audio paths for transmission and reception.

### Single-cable setup

![Single-cable setup](docs/wiring/single-cable.png)

A single USB data cable carries TX/RX audio and CAT commands, including frequency control and PTT, provided the radio and the selected backend support these functions. RF power can also be synchronized where supported. Depending on the phone, radio and cable, an OTG adapter may be required at the phone end; this has been observed with the Xiegu X6100.

In Settings, select USB CAT, the appropriate radio/backend and audio input/output. Allow USB access when prompted. This configuration is particularly convenient for portable operation without a computer.

### Audio + network CAT setup

![Audio + network CAT setup](docs/wiring/network-cat.png)

A notebook or another computer runs Hamlib's `rigctld`. Configure the radio model, serial interface, baud rate and PTT method on that computer. For example, on Linux:

```sh
rigctl -l
ls -l /dev/serial/by-id/
rigctld -m 3087 -r /dev/ttyACM1 -s 19200 -P RIG -T 192.168.1.50 -t 4532
```

This is an illustrative X6100 configuration; replace the model ID, device path, speed, PTT method and local server address as appropriate. The default TCP port is 4532. In Settings, select **rigctld (TCP)** and enter the notebook's hostname or IP address and port. The phone communicates with the notebook over Wi-Fi; the notebook controls the radio via its CAT interface. Audio travels directly between the phone and the transceiver, not through rigctld. This requires separate usable audio and control interfaces on the radio.

Use a trusted local network, do not expose unauthenticated rigctld to the Internet, and configure a radio TX timeout before enabling CAT PTT. See [Network CAT](NETWORK-CAT.md) for further details.

### Audio / VOX setup

![Audio / VOX setup](docs/wiring/audio-vox.png)

For radios without a suitable CAT or USB audio interface, connect the phone via a suitable audio adapter/interface to the radio's microphone (MIC) input and, for reception, its speaker/headphone output or a suitable DATA/ACC audio connection. The adapter may provide USB audio conversion, level matching, impedance matching and galvanic isolation as needed. The microphone connection alone provides only the TX audio path.

Select **None (Audio / VOX)** in Settings. Set frequency, mode and RF power manually on the radio. TX can be keyed by the radio's audio VOX (or an external interface with audio-triggered PTT), if supported. Adjust audio and VOX levels and verify reliable return to RX before unattended operation.

### Other wiring options

These examples are not exhaustive. Mixed configurations, external sound cards, isolated interfaces, USB hubs and separate PTT circuits are also possible. Each station can be very individual; the best arrangement depends on the radio, Android device, available interfaces and operating requirements. Not every combination has been tested.

## Radio control

### Native Hamlib integration (experimental)

The embedded Hamlib USB backend derives available WSPR dial frequencies from the selected model's receive frequency ranges and supported USB/PKTUSB modes (including LF/MF and VHF/UHF where supported by the implemented profile). The list is shown after connection in Settings and RX. Bands without an applicable transmit range or TX-enabled profile are marked **RX only**; WSPR transmission is blocked if the current readback frequency, mode and audio offset fall outside the applicable TX range. Missing range information is treated conservatively. The first populated RX range list and its corresponding TX list are used; these describe Hamlib's default model variant, not local licensing or verified hardware capabilities. The USB/PTT model allowlist is replaced by capability checks; TH-D74 Band B tuning limits still apply. Models requiring non-serial CAT or unsupported USB adapters are not covered by the embedded USB backend. The operator must verify regional band limits and correct radio configuration. Native USB CAT and external rigctld retain their existing band selection. In **None (Audio / VOX)** all manual WSPR bands remain available; select the actual USB dial frequency before enabling WSPRnet uploads. Embedded Hamlib reporting requires a verified USB/PKTUSB readback on a known WSPR dial.

The TH-D74 uses a dedicated Band B RX-only tuning override (100 kHz–54 MHz; 2 m and 70 cm) because Hamlib 4.7.2 omits its HF receive range. RX-only profiles and selected RX-only Hamlib WSPR bands hide TX-related settings. Native CAT provides Connect/Disconnect and connection status.

The Android Hamlib integration is intended for transceiver CAT control only. Antenna rotator and external antenna tuner control are outside the scope of the app. This does not disable autonomous tuner operation on the transceiver. Native Hamlib compilation and Android USB transport are still under development; the existing CAT drivers remain available.


### Direct USB CAT

In Settings select USB CAT, the radio profile and matching serial parameters, then connect the USB data cable. CAT connects automatically when possible; use Retry CAT connection if needed. Approve Android USB access when prompted. Verify the displayed VFO frequency before selecting a WSPR band or enabling PTT.

For the FTX-1, match CAT-1 RATE (normally 38400 baud) and use one stop bit. Select the radio USB audio input and output in Settings. Verify VFO readback, then select a WSPR band and confirm USB mode. Enable optional CAT PTT only if needed. If using RF power synchronization, confirm the read-back setpoint before arming TX. The TS-480 uses menu 56 (4800 baud requires two stop bits); the X6100 profile uses CI-V address A4.

Band changes are manual and available while TX is disarmed. The app verifies frequency readback and restarts reception after tuning. Audio routing remains separately configurable.

### Network CAT with Hamlib

Choose rigctld (TCP) in Settings, enter the Linux server hostname or IP address and port (normally 4532), then connect. Configure the radio model, serial device, baud rate and PTT method on the server.

On Debian-based Linux systems, install Hamlib with:

```sh
sudo apt install libhamlib-utils python3
rigctl -l
ls -l /dev/serial/by-id/
```

See [Network CAT and Linux setup](NETWORK-CAT.md) for the full server configuration, guard proxy, PTT safeguards and troubleshooting. Network CAT transports control commands, not audio.

CAT PTT defaults to off at app startup. Enable it only after verifying the connection and configuring a radio TX timeout, particularly for network operation. Do not expose unauthenticated rigctld ports to the Internet. If a connection fails while transmitting, check the radio locally and return it to RX if necessary. Keep the app in the foreground.

## Reception reports and Internet services

The TX page retrieves remote reports for completed transmissions through the public wspr.live interface. Reports include the receiving station, locator, frequency, SNR and distance. Reports can arrive several minutes later; an empty result does not prove that nobody received your signal.

To contribute your own reception reports, enable **Send reception reports to WSPRnet** in Settings. Upload is off by default. Configure a valid receiver callsign, locator and known USB dial frequency first. Only new eligible decoded spots are uploaded. Disable upload when using synthetic or local test signals.

Audio is not uploaded. Online reporting requires Internet access. The app can generate and decode WSPR locally without Internet access.

## Privacy

Station and audio preferences are stored locally. Location access is used for locator calculation when requested. Online report queries and optional reception uploads exchange station identifiers, timing and reception information with the relevant services. WSPRnet reports are public.

Open **Privacy policy** in the app to read the bundled notice in English, German or French, or see the [privacy notice source](docs/privacy.html). Public Pages publication and final privacy contact details must be confirmed before store submission.

## Build from source

Requirements: JDK 17, Gradle 8.9, a C compiler and Make, Android SDK platform 35, build-tools 35.0.0, NDK 28.2.13676358 and CMake 3.22.1. Set ANDROID_HOME to your SDK directory.

```sh
git clone https://github.com/MichaelRenner/WSPR-Android.git
cd WSPR-Android
git submodule update --init --recursive
bash tools/build-wsprd.sh
export WSPRD_HOST="$PWD/build/wsprd-host/wsprd"
export WSPR_FIXTURE="$PWD/build/wsprd-host/wspr_fixture"
gradle testDebugUnitTest assembleDebug --warning-mode all
adb -d install -r app/build/outputs/apk/debug/app-debug.apk
```

GitHub Actions runs unit tests and packages the native decoder for four Android ABIs.

- [Build workflow](.github/workflows/android.yml)
- [Native decoder integration](WSPRD-INTEGRATION.md)
- [Network CAT and reporting](NETWORK-CAT.md)
- [Changelog](CHANGELOG.md)

## Project status and contributions

This is an actively developed, experimental open-source application. Not every radio, Android device or on-air reporting scenario has been verified. Planned work includes automatic band hopping, broader hardware testing and preparation for Google Play and F-Droid.

Bug reports, feature suggestions and contributions are welcome via [GitHub Issues](https://github.com/MichaelRenner/WSPR-Android/issues). For hardware-related reports, include the app version, Android version, radio model, audio/CAT connection and steps to reproduce the issue.

## AI-assisted software development

Substantial portions of the application-specific source code of WSPR for Android were generated with the assistance of artificial intelligence (OpenAI ChatGPT). The concept, functional requirements, technical evaluation and practical testing are led by Michael Renner (DD0UL), with support from volunteer beta testers. Integrated open-source components such as Hamlib and wsprd were developed independently of this project.

## License and references

GPL-3.0-only.

- [WSJT-X User Guide](https://wsjtx.github.io/wsjtx/guide-full.html)
- [WSPRnet](https://wsprnet.org/)
- [wspr.live](https://wspr.live/)
- [Hamlib rigctld documentation](https://hamlib.sourceforge.net/html/rigctld.1.html)
- [Independent WSPR test signal generator](https://github.com/pavel-demin/wsprd/blob/master/wsprsim_utils.c)

73 de Micha, DD0UL
