#!/usr/bin/env bash
# prepush_check.sh — شغّله **قبل** الدفع. كل بوابة هنا اتولدت من عيب كسر رن كامل.
# عيب بيوقع الملف قبل أي خطوة (workflow مرفوض) مفيش CI بيشوفه، فالبوابة دي هي الحماية الحقيقية.
set -euo pipefail
cd "$(dirname "$0")/.."

echo "== ١) الـworkflows بتتفك (YAML) =="
python3 - <<'PY'
import glob, sys
try:
    import yaml
except ImportError:
    print('SKIP_YAML — PyYAML مش موجود هنا (مش عيب في الشجرة)'); sys.exit(0)
bad = 0
for p in sorted(glob.glob('.github/workflows/*.y*ml')):
    try:
        yaml.safe_load(open(p, encoding='utf-8'))
    except Exception as e:
        print("::error::YAML %s — %s" % (p, e)); bad += 1
print("YAML_FILES_BAD=%d" % bad)
sys.exit(1 if bad else 0)
PY

echo "== ٢) سياقات name: في الـworkflows =="
python3 tools/gate_workflow_contexts.py --canary
python3 tools/gate_workflow_contexts.py --tree .

echo "== ٣) عدد الشاردات = matrix.shard =="
python3 tools/gate_shard_matrix.py --canary
# السبب المعلن للتشغيل الجزئي بيتقرا من `env` في الـworkflow نفسه، عشان التشغيل المحلى
# يبقى **مطابق للـCI بالحرف** — مش متغير بيئة في جهازى يخلى البوابة تعدى هنا وتفشل هناك.
SUBSET=$(python3 - <<'PY2'
import yaml
try:
    d = yaml.safe_load(open(".github/workflows/app-tests.yml", encoding="utf-8"))
    print((d.get("env") or {}).get("SHARD_SUBSET_REASON") or "")
except Exception:
    print("")
PY2
)
SHARD_SUBSET_REASON="$SUBSET" python3 tools/gate_shard_matrix.py --tree .

echo "== ٤) imports ملفات التست =="
python3 tools/gate_test_imports.py --canary
python3 tools/gate_test_imports.py --tree .

echo "== ٥) تشغيل بوابات الـworkflow فعلًا =="
python3 tools/gate_steps_dryrun.py --canary
python3 tools/gate_steps_dryrun.py --tree .

echo "PREPUSH_OK"
