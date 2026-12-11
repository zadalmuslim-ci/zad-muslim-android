#!/usr/bin/env bash
# كاناري `contentPack` — بيثبت إن الـtask **بترمي** على حزمة غلط، وبعدها إنها **بتعدّي** على الحزمة الصح.
# الشجرة ما بتتلمسش: بنمرّر حزمة غلط من `ZAD_CORPUS` (متغيّر بيقراه البناء أصلًا)، فالبصمة لازم تختلف.
#   usage: tools/gate/contentpack_canary.sh [--with-size]
#   exit:  0 = الكاناري أثبت إن البوابة شغالة · 1 = البوابة سايبة · 2 = إعداد ناقص (غير مقيس)
# قاعدة: **أداة مش موجودة = غير مقيس (٢)، مش فشل (١)** — الشجرة مش فيها gradlew، فبندوّر على gradle.
set -u
ROOT=$(cd "$(dirname "$0")/../.." && pwd)
cd "$ROOT" || exit 2
GOOD=${ZAD_CORPUS:-/downloads/zad_corpus.pack}
WRONG="$ROOT/gradle.properties"
PIN=$(sed -n 's/.*EXPECTED_SHA *= *"\([0-9a-f]\{64\}\)".*/\1/p' app/src/main/java/com/zadmuslim/app2/CorpusImport.kt | head -1)
# الحجم من نفس المصدر اللي التطبيق بيقراه: CorpusImport.BYTES. قبل كده كان الرقم مكتوب هنا كمان،
# فأي تغيير في الحزمة كان محتاج حد يفتكر يعدّل مكانين.
PIN_BYTES=$(sed -n 's/.*const val BYTES *= *\([0-9_]\{1,\}\)L.*/\1/p' app/src/main/java/com/zadmuslim/app2/CorpusImport.kt | head -1 | tr -d '_')
OUT=app/build/outputs/content
fail=0
say() { printf '%s\n' "$*"; }

# ---------- ٠) Gradle: مش موجود ⇒ غير مقيس ----------
GRADLE=""
if [ -x "$ROOT/gradlew" ]; then GRADLE="$ROOT/gradlew"
elif [ -n "${GRADLE_HOME:-}" ] && [ -x "$GRADLE_HOME/bin/gradle" ]; then GRADLE="$GRADLE_HOME/bin/gradle"
elif command -v gradle >/dev/null 2>&1; then GRADLE=$(command -v gradle)
fi
if [ -z "$GRADLE" ]; then
  say "SETUP (غير مقيس): مفيش Gradle — لا ./gradlew ولا \$GRADLE_HOME/bin/gradle ولا gradle في PATH."
  say "  شغّله كده: GRADLE_HOME=/downloads/toolchain/gradle-8.7 $0"
  say "# CONTENTPACK CANARY: NOT MEASURED"
  exit 2
fi
say "GRADLE= $GRADLE"
say "PIN   = $PIN"
say "BYTES = $PIN_BYTES  (من CorpusImport.BYTES)"
[ -f "$GOOD" ] || { say "SETUP (غير مقيس): الحزمة الصح مش موجودة: $GOOD (مرّر ZAD_CORPUS=…)"; exit 2; }
[ -n "$PIN" ] || { say "SETUP (غير مقيس): مفيش EXPECTED_SHA في CorpusImport.kt"; exit 2; }
say "GOOD  = $GOOD ($(wc -c <"$GOOD") bytes)"
say "WRONG = $WRONG ($(wc -c <"$WRONG") bytes)"
say ""

# ---------- ١) حزمة غلط ⇒ لازم ترمي ----------
say "== ١) حزمة غلط (ZAD_CORPUS=gradle.properties) — المتوقع: FAILURE بسبب بصمة مختلفة"
LOG1=$(ZAD_CORPUS="$WRONG" "$GRADLE" :app:contentPack --console=plain 2>&1); RC1=$?
printf '%s\n' "$LOG1" | grep -E "content pack sha mismatch|BUILD (SUCCESSFUL|FAILED)" | head -4
if [ "$RC1" -eq 127 ] || printf '%s\n' "$LOG1" | grep -q "command not found"; then
  say "SETUP (غير مقيس): Gradle نفسه مش اشتغل (rc=$RC1)"; exit 2
elif [ "$RC1" -eq 0 ]; then
  say "CANARY FAIL: contentPack عدّت على حزمة بصمتها مختلفة — البوابة سايبة"; fail=1
elif printf '%s\n' "$LOG1" | grep -q "content pack sha mismatch"; then
  say "CANARY PASS: رمت على بصمة مختلفة (rc=$RC1)"
else
  say "CANARY UNPROVEN: فشلت بس مش بسبب البصمة — شوف الرسالة فوق"; fail=1
fi
say ""

# ---------- ٢) الحزمة الصح ⇒ لازم تعدّي ----------
say "== ٢) الحزمة الصح — المتوقع: content pack: … sha256=$PIN"
LOG2=$(ZAD_CORPUS="$GOOD" "$GRADLE" :app:contentPack --console=plain 2>&1); RC2=$?
printf '%s\n' "$LOG2" | grep -E "content pack:|BUILD (SUCCESSFUL|FAILED)" | head -3
if [ "$RC2" -eq 127 ]; then say "SETUP (غير مقيس): Gradle مش اشتغل"; exit 2; fi
if [ "$RC2" -ne 0 ]; then say "CANARY FAIL: عدّت فشلت على الحزمة الصح (rc=$RC2)"; fail=1; fi

# ---------- ٣) الملف اللي هيتسلّم: بصمته = اللي جنبه = الـpin ----------
say ""
say "== ٣) الملف اللي هيتسلّم"
if [ -f "$OUT/zad_corpus.pack" ]; then
  SHA_FILE=$(sha256sum "$OUT/zad_corpus.pack" | cut -d' ' -f1)
  SHA_SIDE=$(cut -d' ' -f1 < "$OUT/zad_corpus.pack.sha256" 2>/dev/null)
  BYTES=$(wc -c < "$OUT/zad_corpus.pack")
  say "  bytes=$BYTES  sha(الملف)=$SHA_FILE  sha(اللي جنبه)=$SHA_SIDE"
  [ "$SHA_FILE" = "$PIN" ] || { say "  FAIL: بصمة الملف ≠ pin"; fail=1; }
  [ "$SHA_SIDE" = "$PIN" ] || { say "  FAIL: البصمة اللي جنب الملف ≠ pin"; fail=1; }
  [ -n "$PIN_BYTES" ] || { say "  SETUP (غير مقيس): مفيش const val BYTES في CorpusImport.kt"; exit 2; }
  [ "$BYTES" = "$PIN_BYTES" ] || { say "  FAIL: الحجم $BYTES ≠ CorpusImport.BYTES ($PIN_BYTES)"; fail=1; }
  [ "$fail" -eq 0 ] && say "  ok: الملف والحجم والبصمة مطابقين للـpin"
else
  say "  FAIL: مفيش $OUT/zad_corpus.pack — الـtask ما أنتجتش الملف"; fail=1
fi

# ---------- ٤) اختياري: بوابة السقف ----------
if [ "${1:-}" = "--with-size" ]; then
  say ""
  say "== ٤) بوابة الحجم (--with-size)"
  CANARY_APK="app/build/outputs/apk/canary/zad-canary-size.apk"
  mkdir -p "$(dirname "$CANARY_APK")"
  head -c 110100480 /dev/zero > "$CANARY_APK"   # 105 MiB
  trap 'rm -f "$CANARY_APK"' EXIT
  LOG3=$("$GRADLE" :app:verifyApkSize --console=plain 2>&1); RC3=$?
  printf '%s\n' "$LOG3" | grep -E "size OVER cap|over the 100 MiB cap|BUILD (SUCCESSFUL|FAILED)" | head -4
  if [ "$RC3" -eq 127 ]; then say "  SETUP (غير مقيس): Gradle مش اشتغل"
  elif [ "$RC3" -ne 0 ]; then say "  CANARY PASS: رمت على APK فوق السقف"
  else say "  CANARY FAIL: عدّت على APK ١٠٥ ميجا"; fail=1; fi
  LOG4=$("$GRADLE" :app:verifyApkSize -Pzad.allowOversize=YES --console=plain 2>&1); RC4=$?
  printf '%s\n' "$LOG4" | grep -E "نسخة إثبات|BUILD (SUCCESSFUL|FAILED)" | head -3
  if [ "$RC4" -eq 0 ]; then say "  ok: بالفلاج عدّت وعلّمت إنها نسخة إثبات"
  elif [ "$RC4" -eq 127 ]; then say "  SETUP (غير مقيس): Gradle مش اشتغل"
  else say "  FAIL: الفلاج مش شغال (rc=$RC4)"; fail=1; fi
  rm -f "$CANARY_APK"
fi

say ""
[ "$fail" -eq 0 ] && say "# CONTENTPACK CANARY: PASS" || say "# CONTENTPACK CANARY: FAIL"
exit "$fail"
