#!/bin/bash
# E3 size gate. A stale APK file once reported 132 MB for a 112 MB archive:
# the number is only accepted when the file size matches the archive contents.
# Usage: measure_apk.sh <variant: debug|ship>
set -u
SELF_DIR="$(cd "$(dirname "$0")" && pwd)"
V="${1:-debug}"
cd /tmp/kt/zad2 || exit 1
APK="app/build/outputs/apk/$V/app-$V.apk"
[ "$V" = "ship" ] && APK="app/build/outputs/apk/ship/app-ship-unsigned.apk"
rm -f "$APK"                                    # never measure a file we did not just write
env JAVA_HOME=/tmp/tc/jdk PATH=/tmp/tc/jdk/bin:$PATH ANDROID_HOME=/tmp/kt/sdk \
    GRADLE_USER_HOME=/tmp/kt/gh ZAD_STORE_FILE=/tmp/kt/keys/zad-release.jks \
    ZAD_STORE_PASSWORD_FILE=/tmp/kt/keys/store.pw \
    /tmp/kt/gradle-8.7/bin/gradle ":app:assemble${V^}" -x lintVitalAnalyzeShip -x lintVitalShip --offline 2>&1 | tail -2
[ -f "$APK" ] || { echo "NO APK: $APK"; exit 1; }
SIZE=$(stat -c%s "$APK")
# compressed sizes: unzip -lv columns are Length Method Size Cmpr ... Name
SUM=$(unzip -lv "$APK" | awk 'NF>7 && $3+0>0 {s+=$3} END{print s}')
OVER=$((SIZE - SUM))
SHA=$(sha256sum "$APK" | cut -d' ' -f1)
DEX=$(unzip -l "$APK" | awk 'NF>3 && $4 ~ /^classes.*dex$/ {s+=$1} END{print s+0}')
echo "variant=$V size=$SIZE entries_sum=$SUM overhead=$OVER dex=$DEX sha256=$SHA"
# السقف الوحيد في الشجرة: tools/APK_CEILING_MB.txt (ميجا ثنائية = 1024*1024).
# 2026-12-13: كان 104857600 مكتوب هنا لوحده - رقم تالت غير اللي في APK_CEILING_MB.txt
# وغير حارس النمو في app/build.gradle.kts. دلوقتي بيتقرا من الملف.
CEIL_MB=$(head -1 "$SELF_DIR/APK_CEILING_MB.txt" 2>/dev/null | tr -cd "0-9")
[ -n "$CEIL_MB" ] || { echo "GATE FAIL: no ceiling number in $SELF_DIR/APK_CEILING_MB.txt"; exit 1; }
CAP=$(( CEIL_MB * 1024 * 1024 ))
echo "ceiling=${CEIL_MB}MiB cap=${CAP}B"
if [ "$SIZE" -gt "$CAP" ]; then echo "GATE FAIL: over cap by $((SIZE-CAP))"; exit 1; fi
# overhead beyond the signing block should be small; a big gap means a stale file
if [ "$OVER" -gt 1000000 ]; then echo "GATE FAIL: overhead ${OVER}B - stale or corrupt apk"; exit 1; fi
echo "GATE OK: under cap by $((CAP-SIZE))"
