#!/usr/bin/env bash
# Closing gate for a stage: runs the heavy gates and keeps their XML as evidence.
# Usage: close_stage.sh <stage-name> [chunk]
#   chunk 1 = static + archive/atomic/security/startup/fuzz tests
#   chunk 2 = UiTest group A (quran, mushaf, prayer, hijri, wisdom, search)
#   chunk 3 = UiTest group B (books, hadith, dua, azkar, cities, qisas, asma, emergency)
#   chunk 4 = screen-open gate (:app:screenOpenGate) + behaviour coverage
# A chunk that would exceed the 120 s shell limit is resumed by calling the next chunk.
set -u
STAGE="${1:?stage name}"; CHUNK="${2:-1}"
OUT="/downloads/evidence/${STAGE}"; mkdir -p "$OUT"
export JAVA_HOME=/tmp/tc/jdk PATH=/tmp/tc/jdk/bin:$PATH ANDROID_HOME=/tmp/kt/sdk GRADLE_USER_HOME=/tmp/kt/gh
G=/tmp/kt/gradle-8.7/bin/gradle
case "$CHUNK" in
 1) FILTER='-PallTests' ; TASKS=":app:testDebugUnitTest --tests *SelfRepairTest --tests *AtomicIoTest --tests *SecurityTest --tests *StartupTest --tests *FuzzTest --tests *ArchiveFingerprintTest --tests *ArchiveFingerprintFullTest --tests *DriftGuardTest --tests *CastRatchetTest --tests *DesignRulesTest --tests *BatteryRulesTest --tests *PermissionsRulesTest" ;;
 2) FILTER='' ; TASKS=":app:testDebugUnitTest --tests *UiTest.surah* --tests *UiTest.mushaf* --tests *UiTest.prayer* --tests *UiTest.hijri* --tests *UiTest.wisdom* --tests *UiTest.juzMap* --tests *UiTest.qTour* --tests *UiTest.quran*" ;;
 3) FILTER='' ; TASKS=":app:testDebugUnitTest --tests *UiTest.riyad* --tests *UiTest.dalil* --tests *UiTest.seerah* --tests *UiTest.ulum* --tests *UiTest.healthy* --tests *UiTest.sunan* --tests *UiTest.occasions* --tests *UiTest.dua* --tests *UiTest.azkar* --tests *UiTest.cities* --tests *UiTest.qisas* --tests *UiTest.asma* --tests *UiTest.emergency* --tests *UiTest.textStats* --tests *UiTest.bookmark* --tests *UiTest.resume* --tests *UiTest.selfCheck*" ;;
 4) FILTER='' ; TASKS=":app:screenOpenGate" ;;
 *) echo "unknown chunk $CHUNK"; exit 2 ;;
esac
echo "== $STAGE chunk $CHUNK =="
$G $TASKS $FILTER --offline 2>&1 | tee "$OUT/chunk$CHUNK.log" | grep -E 'FAILED|BUILD|tests completed' | head -20
rc=${PIPESTATUS[0]}
cp -v app/build/test-results/testDebugUnitTest/*.xml "$OUT/" 2>/dev/null | tail -1
echo "chunk$CHUNK rc=$rc xml=$(ls "$OUT"/*.xml 2>/dev/null | wc -l)"
