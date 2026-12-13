#!/usr/bin/env bash
# © زاد المسلم · 2026
# المفتاح الواحد للمشروع، من مكان واحد: أسرار الريبو. السكربت ده **مبيولّدش** مفتاح — بيقرا الثابت،
# بيتأكد إن بصمته هي نفس البصمة اللي في الكود والـworkflow، وبيطلع أسماء المتغيّرات اللي البناء بيقراها.
# أي workflow محتاج يوقّع نسخة بينده السكربت ده بدل ما يعمل keytool -genkeypair.
set -euo pipefail

KS_B64="${KS_B64:-}"; KS_PW="${KS_PW:-}"
[ -n "$KS_B64" ] && [ -n "$KS_PW" ] || { echo "::error::ZAD_KEYSTORE_B64/ZAD_STORE_PASSWORD مش مضبوطين"; exit 1; }
PIN_EXPECTED="${RELEASE_CERT_PIN:-}"
[ -n "$PIN_EXPECTED" ] || { echo "::error::RELEASE_CERT_PIN مش معرّف في الـworkflow"; exit 1; }

mkdir -p .ci/rel-key
KS="$PWD/.ci/rel-key/zad.jks"
printf '%s' "$KS_B64" | base64 -d > "$KS"
printf '%s' "$KS_PW" > .ci/rel-key/store.pw
chmod 600 "$KS" .ci/rel-key/store.pw

keytool -list -keystore "$KS" -storepass "$KS_PW" -alias zad > /dev/null 2>&1 \
  || { echo "::error::alias zad مش موجود في المخزن الثابت"; exit 1; }
PIN="$(keytool -exportcert -keystore "$KS" -alias zad -storepass "$KS_PW" 2>/dev/null | sha256sum | cut -d' ' -f1)"
echo "KEY: cert_sha256=$PIN"
if [ "$PIN" != "$PIN_EXPECTED" ]; then
  echo "::error::بصمة المفتاح ($PIN) مش مطابقة للثابت ($PIN_EXPECTED) — قف: هويتين مختلفتين"
  exit 1
fi

# نسخة تانية في مسار مختلف: :app:verifySigning بيطلب مسارين ويقارن الشهادتين.
mkdir -p .ci/rel-key-backup
cp "$KS" .ci/rel-key-backup/zad-release.jks
chmod 600 .ci/rel-key-backup/zad-release.jks

{
  echo "CI_CERT_SHA=$PIN"
  echo "ZAD_CI_STORE_FILE=$KS"
  echo "ZAD_CI_STORE_PW_FILE=$PWD/.ci/rel-key/store.pw"
  echo "ZAD_CI_KEY_ALIAS=zad"
  echo "ZAD_STORE_FILE=$KS"
  echo "ZAD_STORE_PASSWORD_FILE=$PWD/.ci/rel-key/store.pw"
  echo "ZAD_KEY_ALIAS=zad"
  echo "ZAD_KS1=$KS"
  echo "ZAD_KS2=$PWD/.ci/rel-key-backup/zad-release.jks"
} >> "$GITHUB_ENV"
