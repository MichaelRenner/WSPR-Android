#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
work=$(mktemp -d); trap 'rm -rf "$work"' EXIT
cat > "$work/Test.kt" <<'KOTLIN'
import de.dd0ul.wspr.WsprC2
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.*
fun main(args: Array<String>) {
    val r = FloatArray(90000) { cos(2*PI*60*it/750).toFloat() }
    val q = FloatArray(90000) { sin(2*PI*60*it/750).toFloat() }
    val f = WsprC2.write(File(args[0]), 0L, r, q)
    val b = ByteBuffer.wrap(f.readBytes()).order(ByteOrder.LITTLE_ENDIAN)
    check(f.name == "700101_0000.c2" && b.capacity() == 360026)
    b.position(14); check(b.int == 2 && b.double == 0.0)
    for (i in 100 until 1000) {
        val p = 26 + i*8
        check(abs(b.getFloat(p)-cos(2*PI*60*i/375)) < 0.001)
        check(abs(b.getFloat(p+4)+sin(2*PI*60*i/375)) < 0.001)
    }
    println("PASS: C2 header, 375 Hz resampling, IQ sign and 60 Hz reference tone")
}
KOTLIN
kotlinc app/src/main/java/de/dd0ul/wspr/WsprC2.kt "$work/Test.kt" -include-runtime -d "$work/test.jar"
java -jar "$work/test.jar" "$work"
