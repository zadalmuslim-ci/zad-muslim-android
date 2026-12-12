#!/bin/sh
# Every gate on the app tree, in one command.
#
# Three outcomes per gate, kept apart on purpose:
#   0            the gate ran and the tree passed
#   2, 3, 4      NOT MEASURED — the gate could not run (missing gradle / APK / keystore / baseline / manifest),
#                or it found nothing to check. Never counted as a pass, and named in the last lines.
#   anything else a real finding: the gate ran and the tree is wrong.
#
# Usage: sh tools/run_all.sh [tree]
#   BASELINE=path/tools/base.json   content baseline for gate_run.py   (without it: not measured)
#   PACKS_MANIFEST=path.tsv         default tools/gate/canonical_packs.tsv
#   APK=path/app.apk                for apk_cert.py                     (without it: not measured)
#   ZAD_KEYSTORE=path/store.jks     for gate_signkey.py                 (without it: not measured)
#   GATES=/path/to/gates.py         the owner's gate file               (default tools/gates.py)
#   ALLOW_GAPS=1                    exit 0 even when some gates could not run (the list is still printed)
set -u
TREE=${1:-.}
cd "$TREE" || exit 2
fail=0
measured=0
unmeasured=0
unmeasured_names=""
GATES=${GATES:-tools/gates.py}

note_unmeasured() {   # $1 = gate name, $2 = reason
  unmeasured=$((unmeasured + 1))
  unmeasured_names="$unmeasured_names $1($2)"
}

run_gate() {          # $1 = gate name, rest = the command
  name=$1
  shift
  echo "== $name"
  "$@"
  rc=$?
  case $rc in
    0) measured=$((measured + 1)) ;;
    2) note_unmeasured "$name" "rc=2 غير مقيس" ;;
    3) note_unmeasured "$name" "nothing to check" ;;
    4) note_unmeasured "$name" "canary control" ;;
    *) fail=$((fail + 1)) ;;
  esac
  return 0
}

# The canaries run FIRST: a gate that cannot catch its own planted defect is not a gate, so until the selftest
# catches all of them nothing below is counted and the whole run is a FAIL.
if [ -f "$GATES" ]; then
  echo "== GATES SELFTEST (canaries must catch; no gate counts until this passes)"
  if ! python3 "$GATES" --selftest; then
    echo "== RESULT: FAIL (canaries did not catch — no gate was counted)"
    exit 1
  fi
else
  echo "== GATES SELFTEST FAIL (missing gate file: $GATES)"
  echo "== RESULT: FAIL (no canary proof, no gate was counted)"
  exit 1
fi

echo "== G-CONTENT-TITLES"
# عنوان فاضي أو عنوان بلا مصدر = عيب بيوصل للمستخدم في الفهرس (مقيس ١٢ ديسمبر ٢٠٢٦: ٦٠٬٥٨٤ عنوانًا
# فاضيًا = ٢٠٪ من المكتبة). الاتنين بيفشلوا بالاسم والرقم، وكاناريهم: `--canary` على كل واحد (بيزرع ويشيل ويتأكد إن الاتنين بيقلبوا).
run_gate gate_empty_titles python3 tools/gate_empty_titles.py
run_gate gate_title_source python3 tools/gate_title_source.py

echo "== G-COMPOSE-STATE"
run_gate gate_compose_state python3 tools/gate_compose_state.py app/src/main
run_gate gate_drawable_refs python3 tools/gate_drawable_refs.py .
run_gate gate_pack_hash python3 tools/gate_pack_hash.py .
run_gate gate_theme_fields python3 tools/gate_theme_fields.py .

echo "== GATE FAMILY (tools/gate/)"
run_gate gate_pins_complete python3 tools/gate/gate_pins_complete.py --tree .
run_gate gate_rtl_keys python3 tools/gate/gate_rtl_keys.py .
run_gate gate_text_resolution python3 tools/gate/gate_text_resolution.py --tree .
run_gate gate_font_cov python3 tools/gate/gate_font_cov.py --tree .
run_gate gate_dp_sp python3 tools/gate/gate_dp_sp.py .
# The manifest gate_loadability reads must be the one generated from the built packs' own indexes.
# tools/gate/canonical_packs.tsv covers only the 8 canonical packs; measured against it the gate reports
# 21 of 283 books unloadable that the corpus pack does contain. So: an explicit manifest, else the
# generated one, else generate it from the shipped pack when the pack is here, else say so.
PACKS_MANIFEST=${PACKS_MANIFEST:-}
if [ -z "$PACKS_MANIFEST" ] && [ -f BUILD_MANIFEST_ALL.tsv ]; then
  PACKS_MANIFEST=BUILD_MANIFEST_ALL.tsv
fi
# A pack found lying around is not evidence of what ships: it counts only when its size is the pinned
# CorpusImport.BYTES. Measured 2026-12-10: /downloads had two zad_corpus.pack files (291,924,634 = pinned,
# 1724 entries; and a 339,132,509 candidate, 1759 entries) and they disagree by 37 entries.
PIN_BYTES=$(sed -n 's/.*const val BYTES *= *\([0-9_]\{1,\}\)L.*/\1/p' app/src/main/java/com/zadmuslim/app2/CorpusImport.kt 2>/dev/null | head -1 | tr -d '_')
CORPUS_PACK=${ZAD_CORPUS:-}
if [ -z "$CORPUS_PACK" ] && [ -n "$PIN_BYTES" ]; then
  for c in app/build/outputs/content/zad_corpus.pack /downloads/zad_corpus.pack; do
    if [ -f "$c" ] && [ "$(wc -c < "$c")" = "$PIN_BYTES" ]; then CORPUS_PACK=$c; break; fi
    if [ -f "$c" ]; then
      echo "   (تجاهلت $c: حجمه $(wc -c < "$c") ≠ CorpusImport.BYTES=$PIN_BYTES — مش الباك المثبّت)"
    fi
  done
fi
if [ -z "$PACKS_MANIFEST" ] && [ -n "$CORPUS_PACK" ]; then
  PACKS_MANIFEST=$(mktemp -t packs_manifest.XXXXXX.tsv)
  echo "== gen_packs_manifest (manifest من فهرس الباك المشحون: $CORPUS_PACK)"
  if python3 tools/gen_packs_manifest.py "$CORPUS_PACK" app/src/main/assets/*.pack --out "$PACKS_MANIFEST"; then
    :
  else
    note_unmeasured gate_loadability "manifest generation failed"
    PACKS_MANIFEST=""
  fi
fi
if [ -n "$PACKS_MANIFEST" ]; then
  run_gate gate_loadability python3 tools/gate/gate_loadability.py --packs-manifest "$PACKS_MANIFEST"
  if [ -f BUILD_MANIFEST_ALL.tsv ] && [ -n "$CORPUS_PACK" ]; then
    run_gate packs_manifest_fresh python3 tools/gen_packs_manifest.py "$CORPUS_PACK" app/src/main/assets/*.pack --out BUILD_MANIFEST_ALL.tsv --check
  else
    echo "== packs_manifest_fresh"; echo "   NOT MEASURED: no committed BUILD_MANIFEST_ALL.tsv or no pack to compare it with"
    note_unmeasured packs_manifest_fresh "no manifest/pack pair"
  fi
else
  echo "== gate_loadability"; echo "   NOT MEASURED: no packs manifest (set PACKS_MANIFEST=…, or put the pack at ZAD_CORPUS=…)"
  note_unmeasured gate_loadability "no packs manifest"
fi
if [ -n "${BASELINE:-}" ] && [ -f "${BASELINE}" ]; then
  run_gate gate_run python3 tools/gate/gate_run.py --tree . --baseline "$BASELINE"
else
  echo "== gate_run"
  echo "   (no BASELINE=… so no content comparison — the selftest inside still runs)"
  python3 tools/gate/gate_run.py --tree .
  note_unmeasured gate_run "no baseline"
fi
if [ -n "${APK:-}" ] && [ -f "${APK}" ]; then
  run_gate apk_cert python3 tools/gate/apk_cert.py --apk "$APK" --tree .
else
  echo "== apk_cert"; echo "   NOT MEASURED: no APK (set APK=path/to/app.apk)"
  note_unmeasured apk_cert "no apk"
fi
if [ -n "${ZAD_KEYSTORE:-}" ] && [ -f "${ZAD_KEYSTORE}" ]; then
  run_gate gate_signkey python3 tools/gate/gate_signkey.py --keystore "$ZAD_KEYSTORE" --tree .
else
  echo "== gate_signkey"; echo "   NOT MEASURED: no keystore (set ZAD_KEYSTORE=path/store.jks)"
  note_unmeasured gate_signkey "no keystore"
fi
run_gate contentpack_canary bash tools/gate/contentpack_canary.sh

if [ -n "${GATES:-}" ] && [ -f "$GATES" ]; then
  echo "== OWNER GATES ($GATES)"
  run_gate owner_gates python3 "$GATES" .
else
  echo "== OWNER GATES FAIL (missing gate file: $GATES)"
  fail=$((fail + 1))
fi

echo ""
echo "== COUNTS: measured=$measured not_measured=$unmeasured failed=$fail"
if [ -n "$unmeasured_names" ]; then
  echo "== NOT MEASURED (not a pass — these did not run their check):$unmeasured_names"
fi
if [ "$fail" -gt 0 ]; then
  echo "== RESULT: FAIL"
  exit 1
fi
if [ "$unmeasured" -gt 0 ]; then
  if [ "${ALLOW_GAPS:-0}" = "1" ]; then
    echo "== RESULT: PASS (WITH GAPS — $unmeasured gate(s) did not run, see the list above)"
    exit 0
  fi
  echo "== RESULT: NOT FULLY MEASURED (nothing failed, $unmeasured gate(s) did not run; ALLOW_GAPS=1 to exit 0 anyway)"
  exit 1
fi
echo "== RESULT: PASS"
exit 0
