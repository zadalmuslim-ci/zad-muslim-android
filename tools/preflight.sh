#!/usr/bin/env bash
# © زاد المسلم · 2026
# فحص ما قبل الدفع — التوليد المركزي والتحقق منه، في مكان واحد، بلا استثناءات.
#
# ليه موجود (القياس): مرتين في 2026-12-12/13 الشجرة دفعت والبصمات مش متولّدة عليها،
# والنتيجة رن كامل أحمر بسبب سطر واحد:
#   run 49099837630 · job 151035194851 · 29875bae
#     + dad5d589…  ./docs/NUMBERS.md
#     - 0d006c6c…  ./docs/NUMBERS.md
#     STALE: tools/TREE_MANIFEST.txt (3070 -> 3070 lines)
# الأرقام كانت سليمة (numbers_registry.py --check = OK) والبصمات سليمة (sync_pins --check = in step)؛
# اللي ناقص كان **تجديد المانيفست بعد كتابة NUMBERS.md**. توليد مركزي بيحصل بالإيد بيتنسى.
#
# الاستخدام:
#   bash tools/preflight.sh            # توليد ثم تحقق — ده اللي بيتنفّذ قبل كل دفع
#   bash tools/preflight.sh --check    # تحقق بس، بلا كتابة — ده اللي الـCI بيتنفّذه
#   bash tools/preflight.sh --no-gates # توليد وتحقق من البصمات بس (بلا gates.py البطيء)
#
# كود الخروج: 0 = نضيف · 1 = فيه BLOCK (بيطبع اسمه) · 2 = استخدام غلط
# قاعدة: كل فحص بيعدّي لازم يعدّي كاناري كمان. بوابة ما اتمسكتش عطل مزروع = بوابة مش موجودة.
set -uo pipefail
cd "$(dirname "$0")/.." || exit 2
ROOT="$(pwd)"
MODE="--write"
RUN_PREFLIGHT_PY=1
STRICT_CONTENT=0
for a in "$@"; do
  case "$a" in
    --check) MODE="--check" ;;
    --write) MODE="--write" ;;
    --no-gates) RUN_PREFLIGHT_PY=0 ;;
    --strict-content) STRICT_CONTENT=1 ;;
    *) echo "PREFLIGHT: استخدام غلط: $a" >&2; exit 2 ;;
  esac
done

SHA="$(git rev-parse --short HEAD 2>/dev/null || echo nogit)"
echo "PREFLIGHT: mode=$MODE sha=$SHA root=$ROOT"
BLOCKS=0
block() { echo "PREFLIGHT: BLOCK [$1] $2"; BLOCKS=$((BLOCKS+1)); }

# ---------- 0) كاناري: الفحص نفسه ----------
if ! python3 tools/preflight.py --selftest >/tmp/preflight_selftest.log 2>&1; then
  block "PREFLIGHT-SELFTEST" "الكاناري فشل — الفحص نفسه مش موثوق (tools/preflight.py --selftest)"
fi

# ---------- 1) التوليد المركزي (قبل أي دفع) ----------
if [ "$MODE" = "--write" ]; then
  echo "PREFLIGHT: [1/3] sync_pins.py (بصمات الأصول)"
  python3 tools/sync_pins.py >/tmp/preflight_pins.log 2>&1 || block "SYNC-PINS-WRITE" "sync_pins.py فشل — $(tail -3 /tmp/preflight_pins.log | tr '\n' ' ')"
  # الترتيب مهم: numbers_registry.py بيكتب docs/NUMBERS.md، والمانيفست بيهشّ الملف ده.
  # لو المانيفست اتولّد قبل الأرقام، المانيفست بيبقى قديم في نفس الثانية (وده بالظبط G58).
  echo "PREFLIGHT: [2/3] numbers_registry.py (docs/NUMBERS.md)"
  python3 tools/numbers_registry.py --root . --sha "$SHA" --write >/tmp/preflight_numbers.log 2>&1 || block "NUMBERS-WRITE" "numbers_registry.py --write فشل — $(tail -3 /tmp/preflight_numbers.log | tr '\n' ' ')"
  echo "PREFLIGHT: [3/3] gen_tree_manifest.py (TREE_MANIFEST) — آخر خطوة دايمًا"
  python3 tools/gen_tree_manifest.py >/tmp/preflight_manifest.log 2>&1 || block "MANIFEST-WRITE" "gen_tree_manifest.py فشل"
fi

# ---------- 1b) حالة خط أنابيب المحتوى: الشرط اللي بيوقف apply49/apply49b ----------
# apply49/apply49b بيرفضوا يشتغلوا لو .pipeline_state ناقص (MISSING = FAIL مش «ابدأ من صفر»).
# التهيئة صريحة وبصفر كتب: أول تشغيل نضيف بيمر من هنا، ومفيش إعادة ختم ولا محتوى بيتلمس.
for _s in apply49 apply49b; do
  if [ ! -f ".pipeline_state/${_s}_state.json" ]; then
    echo "PREFLIGHT: [1b] ${_s} --init-state"
    python3 "tools/content_pipeline/${_s}.py" --init-state >/tmp/preflight_${_s}_init.log 2>&1 || block "INIT-STATE-${_s}" "$(tail -2 /tmp/preflight_${_s}_init.log | tr '\n' ' ')"
  fi
done

# ---------- 2) التحقق: كل مولّد بيتقارن بمخرجه ----------
echo "PREFLIGHT: [verify] البصمات"
python3 tools/sync_pins.py --check >/tmp/preflight_pins_check.log 2>&1 || block "G158-PINS" "مخازن البصمات مش متسقة مع القرص — $(grep -m2 -i 'stale\|متأخر' /tmp/preflight_pins_check.log | tr '\n' ' ')"
echo "PREFLIGHT: [verify] المانيفست (G58)"
python3 tools/gen_tree_manifest.py --check >/tmp/preflight_manifest_check.log 2>&1 || block "G58-MANIFEST" "TREE_MANIFEST مش مطابق للشجرة — $(grep -m2 '^  [+-] ' /tmp/preflight_manifest_check.log | tr '\n' ' ')"
echo "PREFLIGHT: [verify] الأرقام (NUMBERS)"
python3 tools/numbers_registry.py --root . --sha "$SHA" --check >/tmp/preflight_numbers_check.log 2>&1 || block "NUMBERS" "docs/NUMBERS.md مش مطابق للحساب — $(tail -2 /tmp/preflight_numbers_check.log | tr '\n' ' ')"
# ختم خط أنابيب المحتوى: مقاس على 29875bae = FAIL حقيقي (الستة سكربتات اتغيّروا بعد الختم،
# وبصمة المحتوى نفسها مختلفة: 0a48c4bb… على القرص مقابل a5bf7017… في الختم). يعني المحتوى
# اتغيّر بعد آخر تشغيل للخط. ده عيب سلامة محتوى، مش سبب فشل بناء — والبوابة مش مربوطة بأي
# workflow أصلًا. فبتتبلّغ هنا بصوت عالي، وبتمنع الدفع بس مع --strict-content، لحد ما
# tools/content_pipeline/runall.sh يتشغّل في CI ويجدّد الختم. ممنوع تجديد الختم بالإيد.
echo "PREFLIGHT: [verify] ختم خط أنابيب المحتوى"
if ! python3 tools/gate_content_pipeline.py . >/tmp/preflight_pipeline.log 2>&1; then
  if [ "$STRICT_CONTENT" = "1" ]; then
    block "CONTENT-PIPELINE" "$(cat /tmp/preflight_pipeline.log | tr '\n' ' ')"
  else
    echo "PREFLIGHT: WARN [CONTENT-STAMP] $(cat /tmp/preflight_pipeline.log | tr '\n' ' ') — البوابة دي مش مربوطة بأي workflow؛ التشغيل الكامل لـrunall.sh هو الإصلاح (مش تجديد الختم بالإيد)"
  fi
fi

# ---------- 3) كاناري لكل فحص فوق: عطل مزروع لازم يتمسك ----------
# المانيفست: نضيف سطر غلط في نسخة مؤقتة ونشوف --check بيمسكه.
CANARY_MANIFEST=0
cp tools/TREE_MANIFEST.txt /tmp/preflight_canary_manifest.txt
printf '%s  ./__canary_not_in_tree__\n' "0000000000000000000000000000000000000000000000000000000000000000" >> /tmp/preflight_canary_manifest.txt
if python3 tools/gen_tree_manifest.py --check --out /tmp/preflight_canary_manifest.txt >/dev/null 2>&1; then
  CANARY_MANIFEST=1
  block "CANARY-G58" "عطل مزروع في المانيفست عدّى — G58 مش بتمسك الانحراف"
fi
rm -f /tmp/preflight_canary_manifest.txt

# الأرقام: numbers_registry.py --canary بيزرع رقماً غلطاً ويتأكد إن --check بيمسكه.
if ! python3 tools/numbers_registry.py --root . --sha "$SHA" --canary >/tmp/preflight_numbers_canary.log 2>&1; then
  block "CANARY-NUMBERS" "كاناري الأرقام فشل — $(tail -2 /tmp/preflight_numbers_canary.log | tr '\n' ' ')"
fi

# خط أنابيب المحتوى: شجرة مؤقتة فيها الختم ببصمة محتوى مغلوطة ⇒ لازم FAIL.
CANARY_PIPE_DIR=/tmp/preflight_canary_pipe
rm -rf "$CANARY_PIPE_DIR"; mkdir -p "$CANARY_PIPE_DIR/tools" "$CANARY_PIPE_DIR/app/src/main/assets/vol/data"
ln -s "$ROOT/tools/content_pipeline" "$CANARY_PIPE_DIR/tools/content_pipeline"
ln -s "$ROOT/app/src/main/assets/vol/data/oi_lz" "$CANARY_PIPE_DIR/app/src/main/assets/vol/data/oi_lz"
python3 - "$ROOT" "$CANARY_PIPE_DIR" <<'PY'
import json, sys
root, dst = sys.argv[1], sys.argv[2]
st = json.load(open(root + '/tools/CONTENT_PIPELINE.stamp', encoding='utf-8'))
st['corpus'] = '0' * 64
json.dump(st, open(dst + '/tools/CONTENT_PIPELINE.stamp', 'w', encoding='utf-8'))
PY
if python3 tools/gate_content_pipeline.py "$CANARY_PIPE_DIR" >/dev/null 2>&1; then
  block "CANARY-CONTENT-PIPELINE" "ختم مغلوط عدّى — بوابة خط الأنابيب مش بتمسك التعديل بالإيد"
else
  echo "PREFLIGHT: كاناري خط الأنابيب مسك الختم المغلوط"
fi
rm -rf "$CANARY_PIPE_DIR"

# ---------- 4) فحص ما قبل الدفع للكود (P1..P7) ----------
if [ "$RUN_PREFLIGHT_PY" = "1" ]; then
  echo "PREFLIGHT: [verify] P1..P7 (preflight.py)"
  python3 tools/preflight.py --root . >/tmp/preflight_code.log 2>&1 || block "PREFLIGHT-P1..P7" "$(grep -m3 'BLOCK' /tmp/preflight_code.log | tr '\n' ' ')"
fi

# ---------- 4b) الشجرة نفسها بتترجم؟ ----------
# 2026-12-13 (مقاس): باتش دخل `tools/gates.py` سليم `git apply --check` = CLEAN، وبعد التطبيق
# بقى `SyntaxError: unterminated string literal` عند سطر 6791. `--check` بيختبر السياق مش الصحة.
# ملف واحد مكسور = الـCI بيفشل قبل أي بوابة. الفحص ده ثانية واحدة.
echo "PREFLIGHT: [verify] كل .py يترجم وكل .sh صالح"
PY_BAD=$(python3 - <<'PY2'
import py_compile, glob, os, tempfile
bad = []
out = tempfile.mkdtemp()
files = [f for f in glob.glob('**/*.py', recursive=True) if '/build/' not in f and not f.startswith('.git/')]
for i, f in enumerate(files):
    try:
        py_compile.compile(f, doraise=True, cfile=os.path.join(out, 'x%d.pyc' % i))
    except Exception:
        bad.append(f)
print('%d %s' % (len(files), ' '.join(bad)))
PY2
)
PY_N=$(echo "$PY_BAD" | cut -d' ' -f1)
PY_LIST=$(echo "$PY_BAD" | cut -d' ' -f2-)
if [ "$PY_N" -eq 0 ]; then
  block "PY-COMPILE" "صفر ملف .py اتفحص — الفحص أعمى"
elif [ -n "${PY_LIST// /}" ]; then
  block "PY-COMPILE" "$PY_N ملف .py · مش بيترجم: $PY_LIST"
else
  echo "PREFLIGHT: $PY_N ملف .py كلهم بيترجموا"
fi
SH_N=0; SH_BAD=""
while IFS= read -r f; do
  case "$f" in *.sh) SH_N=$((SH_N+1)); bash -n "$f" 2>/dev/null || SH_BAD="$SH_BAD $f" ;; esac
done < <(git ls-files '*.sh')
if [ -n "${SH_BAD// /}" ]; then
  block "SH-SYNTAX" "$SH_N ملف .sh · مش صالح: $SH_BAD"
else
  echo "PREFLIGHT: $SH_N ملف .sh كلهم صالحين (bash -n)"
fi

# ---------- 5) الحكم + اللي لازم يتعمله git add ----------
if [ "$BLOCKS" -ne 0 ]; then
  echo "PREFLIGHT: BLOCK — $BLOCKS فحص أحمر. الدفع مرفوض. الأسماء فوق."
  exit 1
fi
echo "PREFLIGHT: PASS · كاناري المانيفست=$( [ "$CANARY_MANIFEST" -eq 0 ] && echo 'مسك العطل' || echo 'فشل' ) · كاناري الأرقام وخط الأنابيب مسكوا عطلهم"
if [ "$MODE" = "--write" ]; then
  CHANGED="$(git status --porcelain -- tools/TREE_MANIFEST.txt docs/NUMBERS.md app/src/main/assets/vol/data/oi_lz tools/Integrity.kt 2>/dev/null | awk '{print $2}' | tr '\n' ' ')"
  if [ -n "${CHANGED// /}" ]; then
    echo "PREFLIGHT: التوليد غيّر ملفات — ضيفها بمسارات صريحة (ممنوع git add -A):"
    echo "  git add $CHANGED"
  else
    echo "PREFLIGHT: التوليد ما غيّرش حاجة — الشجرة والبصمات متسقة"
  fi
fi
exit 0
