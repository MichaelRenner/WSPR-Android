# Network CAT and RX uploads (0.1.2)

## Phone setup

In Settings choose `rigctld (TCP)`, enter the server hostname/IP and TCP port,
then Connect. Port 4532 is the Hamlib default. With the optional guard below use
4534 instead. Radio model, serial device, baud rate and PTT method are configured
on the server. USB CAT remains available. PTT is deliberately off at each app
start and when changing transports. The network connection is closed when the
app leaves the foreground. Network CAT carries control commands only: audio
still uses the selected phone/USB audio interfaces.

The app reads frequency, sets a selected WSPR dial frequency with split disabled
and verifies the readback. For WSPR PTT it requires RX before keying, checks TX
after keying and attempts verified RX release on stop, errors and disconnect.
Only enable network PTT after configuring a radio TX timeout or the guard proxy.
Normal transmission must fit inside the existing one-second pre-roll; excessive
network/backend latency aborts the transmission rather than starting it late.
The app never automatically changes the radio's USB/data mode or audio routing.
Select USB (or the matching USB data mode) on the radio before operating.

Hamlib must run without `-o`/VFO mode. The app uses extended responses on each
request. Unsupported split, frequency or PTT commands fail rather than assuming
that the radio accepted them. Other clients and front-panel tuning can interfere;
use exclusive control during WSPR operation.

## Example on solaris (Linux host)

Find the actual Hamlib model ID and serial device first:

```sh
sudo apt install libhamlib-utils python3
rigctl -l
ls -l /dev/serial/by-id/
```

Use the model number from `rigctl -l` and the real device path below. The example
baud rate is suitable for the previously tested FTX-1 configuration; other radios
need their own settings. The account running Hamlib needs serial-port permission.

```sh
rigctld -m MODEL_ID -r /dev/serial/by-id/YOUR_RADIO -s 38400 -P RIG -T 127.0.0.1 -t 4532
```

In a second terminal, from the repository root:

```sh
python3 tools/rigctld-guard.py --listen 192.168.1.10 --port 4534
```

Replace `192.168.1.10` with solaris's LAN address. In the app enter that address
(or `solaris` if name resolution works) and port **4534**. To edit a local service
configuration use `vi`. On a real Solaris/illumos operating system install Hamlib
and Python through its package system and use its serial device naming instead.

The guard serves one client, allows only this app's frequency/split/PTT commands,
and attempts PTT OFF when the client disconnects, stops making requests for three
seconds, or has transmitted for 115 seconds. Ordinary frequency/PTT polling renews
the idle lease; it never extends the maximum TX duration. No third-party Python
packages are required. The guard defaults to listening only on localhost until
an explicit LAN listen address is supplied.

The proxy must run on the machine with the radio, independently of the phone.
It cannot guarantee release if its process/host dies or the radio/backend stops
responding. A hardware/radio TX timeout remains the stronger protection. Hamlib
TCP has no authentication or encryption: expose only on a trusted LAN or VPN,
restrict access to the phone, and do not forward its port to the public Internet.

## RX upload

Enable **Send reception reports to WSPRnet** in Settings. It defaults to off and
publishes your receiver callsign/locator together with new decoded reports.
The visible historical list is not uploaded when enabling the switch. Disable
upload for synthetic/local test signals.

The uploader uses HTTPS POST to `https://wsprnet.org/post/`, with URL-encoded
fields compatible with WSJT-X's WSPR upload. No account password or API key is
sent. The version identifies this application. A positive `N spot(s) added`
response is required before marking success; HTTP 200 alone is insufficient.
There is no HTTP fallback and redirects are not followed.

Receiver callsign, locator and CAT dial frequency are captured when RX starts.
Changes to those values invalidate/restart capture so a slot cannot be relabelled
using settings from a later band. Only signals received in a known USB dial
context are eligible. The actual RF spot frequency is dial plus the decoded audio
frequency; the receiver reference `rqrg` follows WSJT-X's dial-plus-1500 convention.
Decoder drift is preserved. Native type-2 calls without a grid are accepted;
unresolved hashes/`<...>` and malformed values are skipped.

The queue and recent successful deduplication keys survive activity/process
recreation. Up to 500 pending reports are kept, reports older than 24 hours are
discarded, and failures get up to three attempts with 10/30-second retry delays.
Disabling uploads cancels processing and discards pending items (an HTTP request
already accepted by WSPRnet cannot be recalled). The RX display shows session
counts for pending, sent, failed and skipped reports. Clearing the RX list does
not enqueue or resend reports. As with other HTTP clients, an acknowledgement
lost after server acceptance can cause a retry of an already accepted report.

## Display

Bottom navigation uses a single 48 dp row (TX, RX, gear), plus Android system
insets. Swipe navigation is preserved. The waterfall maps dark blue through blue,
cyan, green and yellow to red. Gain and black-level sliders affect only display
colours; the capture duration, FFT resolution and decoder samples are unchanged.
Display settings persist; Reset restores gain 0 dB and black level -100 dBFS.
This is the agreed colour progression, not an imported WSJT-X palette file.

## Verification

`gradle testDebugUnitTest assembleDebug` builds/tests the Android code. Native
packaging and independent decoder fixtures use the existing CI workflow. New
tests cover fragmented Hamlib responses, error/invalid replies, confirmed PTT,
UTC/date/frequency upload fields, compound/unresolved calls, locale-independent
serialization and duplicate keys. Run the independent guard tests with:

```sh
python3 tools/test-rigctld-guard.py
```

Device layout, actual radio/network PTT and a real on-air WSPRnet upload still
need device testing. Automated tests use local mocks and do not publish spots.

Protocol references:

- https://hamlib.sourceforge.net/html/rigctld.1.html
- https://github.com/WSJTX/wsjtx/blob/master/Network/wsprnet.cpp
