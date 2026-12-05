# WSPR Android 0.0.9 — experimental native decoder

Base: 72d3a102ca73fafbcb32dbfd84e35a639573edaa (0.0.7). This update includes the 0.0.8 C2 preparation. Upstream: https://github.com/pavel-demin/wsprd (GPLv3; keep the exact gitlink, AUTHORS, COPYING and source available when distributing APKs). No upstream source is embedded in this update ZIP. Add it as a pinned submodule:

```
git submodule add https://github.com/pavel-demin/wsprd.git vendor/wsprd
git submodule status
```

GitHub Actions checks out the pinned gitlink and installs NDK 28.2.13676358 and CMake 3.22.1. It compiles a Linux executable and Android PIE executables for arm64-v8a, armeabi-v7a, x86_64 and x86. The latter are packaged as libwsprd.so and extracted by Android at install time. Do not copy executable code to writable app storage. Run the decoder via ProcessBuilder in a private temporary directory, with a 90-second limit and cancellation. The app does not load it as a JNI library. It retains the original Kotlin decoder for regression tests and uses its capture and Spot model; runtime RX uses wsprd. No fallback to the old decoder. TX is not changed.

The 750 Hz complex stream is filtered and decimated to 375 Hz; the C2 file uses a synthetic zero reference and inverted file Q as expected by upstream readc2file. The parser assumes the customary wsprd stdout format and 1500 Hz IF convention; the host test checks this assumption at both +60 and -60 Hz. The displayed SNR is from wsprd and is not an invented sync percentage. Optional Fortran OSD is not linked: the stub terminates if invoked. Native hash persistence is disabled (-H); hashed/extended calls are not fully validated in this iteration. No WSPRnet upload.

The host integration test generates a synthetic DD0UL JN58 37 fixture using upstream's encoder (independent of our Android encoder), runs the same Kotlin C2 adapter and native process wrapper used by Android, and checks callsign, locator, power and frequency. The Linux native build, Android cross-build and hardware testing have not yet been executed in the editing environment (no access to upstream git or Android SDK); GitHub Actions must pass before testing the APK. Local verification: C2 layout/tone test and mock native-process adapter test passed. The mock is not a WSPR decode test.

For an optional local native build after installing SDK packages, run `bash tools/build-wsprd.sh` before `gradle testDebugUnitTest assembleDebug`. No local build is required for the GitHub workflow. Do not merge this experimental branch until real audio has decoded correctly on Android.
