# WSPR for Android

For the 0.1.2 network CAT, WSPRnet RX upload, display controls and Linux setup, see [NETWORK-CAT.md](NETWORK-CAT.md). Upload and PTT default to off.


Version 0.1.2 (experimental branch) — Timed WSPR TX and native wsprd RX integration. Android 10+, Kotlin, Jetpack Compose. GPL-3.0-only.

## Demo audio and privacy language (0.1.8)

Demo TX writes a temporary standard 48 kHz mono PCM WAV and plays it with Android MediaPlayer using the normal media output and media volume. No route is forced; no CAT is used. Disconnect any radio audio interface or disable VOX before demo playback, because Android may choose an external audio output. The 120-second slot, Stop, progress and lifecycle cancellation remain unchanged. The temporary WAV is removed after playback or cancellation. The offline privacy dialog opens directly at the selected app language (English fallback), with language anchor links available.

## Demo playback and automatic CAT connection (0.1.7; speaker routing superseded in 0.1.8)

Demo TX plays a complete 120-second slot at the real WSPR rate: 1 second silent pre-roll, 110.592 seconds of modulation and trailing silence. The player requests the built-in speaker and checks the actual route before unmuting; it stops if routing changes, the user stops playback, leaves TX, or backgrounds the activity. No CAT or audio output to a selected radio is used. RX displays a full 120-second synthetic slot in a clearly labelled 10-second accelerated waterfall, then performs native decoding. A persistent amber banner marks simulation.

Live CAT connects automatically on foreground entry and when the selected transport/endpoint/radio settings change (debounced). Frequency polling continues while connected. If connection fails, use Retry CAT connection; USB permission may be required. CAT None never auto-connects. CAT PTT remains opt-in.

Privacy policy opens the bundled HTML locally (no network); the APK uses the same source as GitHub Pages in docs/privacy.html. Enable Pages separately from repository Settings > Pages > Deploy from a branch > main > /docs.

## CAT None and RF power synchronization (0.1.6)

Select None (Audio / VOX) for a radio without supported CAT. Set frequency, RF power and VOX manually; audio routing is independent. RX uploads require known CAT dial frequency.

Optional RF power synchronization (off by default) reads the radio setting on connection and band changes. When enabled the app attempts CAT connection at startup; PTT is never automatically enabled. The TX field displays nearest valid WSPR dBm plus actual configured watts. Explicit changes request a new setting and readback. No adjustment of audio volume. TX requires a matching confirmed value; on error use Read RF power again or disable synchronization and configure the radio manually. Do not change power on the radio during armed TX; the setting is read on connection, frequency changes and after TX, not continuously measured.

USB: FTX-1 PC identifies field head (5–10 W per CAT manual) or SPA-1 (5–100 W); TS-480 PC uses integer watts (5–100/200 W depending on model/mode). Unsupported settings are refused or readback mismatch blocks TX. X6100 direct USB power remains unsupported pending verified mapping; rigctld may work with a suitable backend. Network uses RFPOWER, power2mW and mW2power with frequency and mode. This controls configured RF power, not actual output or duty-cycle/thermal limits. Hardware tests required before relying on synchronization.

## Offline demo mode (0.1.5)

Fresh installations open in Demo Mode; existing configured stations retain live mode. Use Settings to switch modes. No radio, microphone permission, location, account or Internet connection is required. RX generates a deterministic WSPR test waveform locally, displays its spectrum and passes the equivalent complex baseband signal to the packaged native wsprd decoder. TX generates PCM in memory; as of 0.1.8 it plays via the Android media output without CAT commands. Example remote reports are explicitly marked as examples. No demo spots are uploaded or queried. Live station configuration is not overwritten. The demo has English, German and French text.

Google Play review: open RX, run/replay the demo and inspect the decoded message; swipe to TX to play sample audio; Settings switches back to live radio operation. No hardware or credentials are needed in the demo.

Privacy notice source: [docs/privacy.html](docs/privacy.html). Before store submission, enable GitHub Pages from main /docs, verify the HTTPS address and complete the privacy contact and legal details.

## Install the test APK

Open the [Android debug APK workflow](https://github.com/MichaelRenner/WSPR-Android/actions/workflows/android.yml), select a successful run for the desired branch and download **WSPR-Android-debug** under Artifacts. Extract the ZIP and open `app-debug.apk` on the phone, or install it from Linux with USB debugging enabled:

```sh
apkdir=$(mktemp -d)
unzip "$HOME/Downloads/WSPR-Android-debug.zip" -d "$apkdir"
adb -d install -r "$apkdir/app-debug.apk"
```

Android requires compatible signing keys for an in-place update. Uninstalling the existing app removes its settings.

## Manual WSPR band selection (0.1.0)

Swipe horizontally or tap the highlighted navigation bar to switch between TX, RX and Settings. In Settings, connect USB CAT and choose the common RX/TX band below the connection button. The TX and RX pages display the live VFO frequency. Selecting a frequency explicitly configures simplex (Yaesu MAIN, Kenwood VFO A, Xiegu active VFO). The app checks the dial frequency returned by the radio. Keep USB or data USB selected and disable any RIT/XIT offsets for operation on the displayed dial. Tuning is available while TX is disarmed. The receive capture restarts after tuning to avoid mixing two bands in one decode.

For example, on 2 m select **144.489000 MHz**. With the lowest audio tone at 1500 Hz the nominal first RF tone is 144.490500 MHz. Frequency changes are manual. The preset list goes from 160 m to 6 m for all three profiles, with 2 m and 70 cm also available on FTX-1.

## Automatic RX and TX reports (0.0.15)

Grant microphone access once. The receiver runs across the TX, RX and Settings tabs while the app is in the foreground. Waiting for TX and skipped slots remain available for RX. Playback pauses capture and it resumes after the WSPR transmission, STOP or a test tone. A complete preceding waveform remains eligible for decoding at an RX/TX transition.

The TX tab shows remote reception reports from WSPRnet via the public HTTPS interface at db1.wspr.live. After each completed WSPR transmission it sends the transmitting callsign, UTC slot time and band recorded at transmission start (all bands if the CAT frequency was unavailable or unrecognised), retries at approximately 1, 3, 6 and 10 minutes, and keeps the most recent 20 transmissions in memory. Partial transmissions and test tones do not initiate queries. RX reception reports can be uploaded separately when explicitly enabled in Settings; audio is never uploaded. Results can arrive late; a missing report does not prove that the signal was unheard.

## USB CAT frequency monitor (0.0.12)

In Settings, select the radio and baud rate, connect a USB data cable and allow automatic CAT connection (or tap **Retry CAT connection** if needed). Approve USB access, turn the dial and compare the displayed frequency in Hz. CAT remains visible on the TX and RX tabs. The app closes the port in the background. Reconnect manually after unplugging.

| Radio | Connector and serial port | Defaults | Query |
| --- | --- | --- | --- |
| Yaesu FTX-1 | Side USB-C, Enhanced (CAT-1) | 38400 Bd, 8N1 | `FA;` reads MAIN |
| Kenwood TS-480HX / TS-480SAT | COM (DE-9), single-port USB-to-RS-232 adapter with RTS/CTS | 9600 Bd, 8N1; menu 56 (4800 Bd uses 8N2) | `IF;` reads current operating frequency |
| Xiegu X6100 | DEV, CH342 SERIAL-B | 19200 Bd, 8N1, CI-V A4 | CI-V 03 reads current frequency |

For the first FTX-1 test match the app baud rate to CAT-1 RATE and set one stop bit. With RX running, verify the waterfall continues while turning the dial. The audio interface remains separately selectable. For FTX-1 WSPR transmission, connect CAT, enable CAT PTT in Settings and arm TX. The app checks RX, keys during silent pre-roll and reads back CAT TX before unmuting. STOP and slot completion request RX and verify it. If USB is unplugged while keyed, check the TX indicator and return the radio to RX locally. The test tone uses manual PTT/VOX. The CAT PTT switch defaults to off on each app launch.

## Station setup and operation

1. Under Settings choose the audio input from the receiver and output to the radio. Choose the app language (system, English, German or French).
2. In TX enter the callsign, locator and power in dBm (1 W = 30 dBm). Use the crosshair for a location estimate, or enter the locator manually. Set the WSPR audio frequency and level. The CAT frequency is the radio dial frequency. The app saves station and audio preferences on the phone.
3. For receive-only use, grant microphone access and keep the app in the foreground. The RX tab shows input level, a roughly 120-second waterfall, slot progress and local spots. Allow one complete even-minute UTC slot plus decoding time. The native wsprd process decodes captured audio independently of the waterfall.
4. Start TX for one WSPR message. To interleave TX and RX, enable Repeat and choose a TX probability below 100%. The app decides independently for each eligible two-minute slot. Auto message mode alternates the encoded message after completed transmissions. STOP disarms scheduled TX and returns to receive.
5. The TX tab groups online reports by transmitting callsign and UTC slot. Each row gives reporter, locator, frequency in MHz, SNR in dB and distance in km. Lookup errors are displayed separately from empty results. Keep the clock synchronized for both local decoding and online matching.

On the FTX-1, USB audio, MAIN frequency readback, CAT keying and WSPR modulation have been confirmed on hardware. Automatic RX turnaround and remote spot display in 0.0.15 still need an on-device test.

## Build from source

Use JDK 17, Gradle 8.9, a C compiler and Make, and an Android SDK installation with platform 35, build-tools 35.0.0, NDK 28.2.13676358 and CMake 3.22.1. Set ANDROID_HOME to the SDK directory. Starting from the repository root:

```sh
git submodule update --init --recursive
bash tools/build-wsprd.sh
export WSPRD_HOST="$PWD/build/wsprd-host/wsprd"
export WSPR_FIXTURE="$PWD/build/wsprd-host/wspr_fixture"
gradle testDebugUnitTest assembleDebug --warning-mode all
adb -d install -r app/build/outputs/apk/debug/app-debug.apk
```

GitHub Actions runs the unit tests, packages the native decoder for four Android ABIs and publishes the debug APK and test reports. [Build workflow](.github/workflows/android.yml) · [Native decoder integration](WSPRD-INTEGRATION.md) · [Version history](CHANGELOG.md)

## Protocol and data references

- [WSJT-X User Guide](https://wsjtx.github.io/wsjtx/guide-full.html)
- [WSPRnet](https://wsprnet.org/) and [wspr.live query interface](https://wspr.live/)
- [Independent WSPR test signal generator](https://github.com/pavel-demin/wsprd/blob/master/wsprsim_utils.c)
