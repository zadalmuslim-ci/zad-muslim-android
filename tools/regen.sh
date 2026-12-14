#!/usr/bin/env bash
# regen.sh — التوليد المركزي بيلف لحد ما يستقر.
#
# 2026-12-13 (مقاس): لفة واحدة مش كفاية. TREE_MANIFEST بيحسب بصمة docs/NUMBERS.md،
# وNUMBERS بيحسب بصمة الشجرة اللي فيها TREE_MANIFEST. فكل واحد بيبطّل التاني.
# القياس: بعد manifest ثم numbers ⇒ TREE_MANIFEST STALE (3521 -> 3521) وNUMBERS OK.
# بعد ٣ لفّات ⇒ الاتنين نضيفين.
#
# الاستعمال:  bash tools/regen.sh [--max N]   (افتراضي ٦ لفّات)
# كود الخروج: ٠ = استقر · ١ = ما استقرّش في عدد اللفّات المسموح
set -uo pipefail
ROOT="${ROOT:-$(cd "$(dirname "$0")/.." && pwd)}"
MAX=6
[ "${1:-}" = "--max" ] && MAX="${2:-6}"
SHA="$(git -C "$ROOT" rev-parse HEAD 2>/dev/null || echo unknown)"

ok_all() {
  python3 "$ROOT/tools/ui_audit.py" gate "$ROOT" 2>&1 | grep -q '"changed": 0' || return 1
  python3 "$ROOT/tools/gen_tree_manifest.py" --tree "$ROOT" --check 2>&1 | grep -qE '^(IN STEP|OK)' || return 1
  python3 "$ROOT/tools/numbers_registry.py" --root "$ROOT" --sha "$SHA" --check 2>&1 | grep -q 'CHECK OK' || return 1
  return 0
}

for i in $(seq 1 "$MAX"); do
  python3 "$ROOT/tools/ui_audit.py" pin "$ROOT" --write >/dev/null 2>&1 || true
  python3 "$ROOT/tools/gen_tree_manifest.py" --tree "$ROOT" --out "$ROOT/tools/TREE_MANIFEST.txt" >/dev/null 2>&1 || true
  python3 "$ROOT/tools/numbers_registry.py" --root "$ROOT" --sha "$SHA" --write >/dev/null 2>&1 || true
  if ok_all; then
    echo "REGEN OK بعد $i لفة (sha=$SHA)"
    exit 0
  fi
done
echo "REGEN FAIL — ما استقرّش بعد $MAX لفة. شوف: ui_audit.py gate · gen_tree_manifest.py --check · numbers_registry.py --check"
exit 1
