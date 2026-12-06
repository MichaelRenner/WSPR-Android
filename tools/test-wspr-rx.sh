#!/usr/bin/env bash
# Standalone decoder smoke tests (no Android SDK or Gradle required).
set -euo pipefail
cd "$(dirname "$0")/.."
command -v kotlinc >/dev/null
command -v java >/dev/null
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
cat > "$work/Main.kt" <<'KOTLIN'
package de.dd0ul.wspr
fun main() {
    WsprRxChecks.protocol(); println("PASS: six message vectors (types 1, 2, 3), hash and FEC")
    val start=System.nanoTime(); val found=WsprRxChecks.pcmSlot(); println("PASS: two simultaneous noisy 48 kHz PCM signals in ${(System.nanoTime()-start)/1e9}s")
    found.forEach(::println)
    WsprRxChecks.noiseAndCarrier(); println("PASS: noise / CW and cancellation")
    WsprRxChecks.partialSlot(); println("PASS: partial UTC slot skipped")
}
KOTLIN
kotlinc app/src/main/java/de/dd0ul/wspr/RxTiming.kt app/src/main/java/de/dd0ul/wspr/WsprRxDecoder.kt app/src/test/java/de/dd0ul/wspr/WsprRxChecks.kt "$work/Main.kt" -include-runtime -d "$work/check.jar"
java -jar "$work/check.jar"
