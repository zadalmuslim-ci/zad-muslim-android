#!/usr/bin/env bash
# تشغيل الفحص الإملائي كاملًا: قاموس التكرار -> فحص -> تقرير -> تصحيح -> تحقق
# الاستخدام: bash tools/spell/run_all.sh <مجلد النصوص> <مجلد الخرج> [oi_books.json]
set -euo pipefail
TXT="${1:?مجلد نصوص الكتب}"
OUT="${2:?مجلد الخرج}"
BOOKS="${3:-}"
HERE="$(cd "$(dirname "$0")" && pwd)"
mkdir -p "$OUT"
echo "== ١/٥ قاموس التكرار =="
python3 "$HERE/arabic_ortho.py" freq --root "$TXT" --out "$OUT" --freq "$OUT/freq.json"
echo "== ٢/٥ الفحص =="
python3 "$HERE/arabic_ortho.py" audit --root "$TXT" --out "$OUT" --freq "$OUT/freq.json"
echo "== ٣/٥ التقرير =="
if [ -n "$BOOKS" ]; then
  python3 "$HERE/arabic_ortho.py" report --out "$OUT" --root "$TXT" --books-json "$BOOKS"
else
  python3 "$HERE/arabic_ortho.py" report --out "$OUT" --root "$TXT"
fi
echo "== ٤/٥ التصحيح (في مجلد منفصل، الأصل لا يُلمس) =="
python3 "$HERE/arabic_ortho.py" apply --root "$TXT" --out "$OUT"
echo "== ٥/٥ التحقق: قابلية القراءة والبصمات =="
python3 "$HERE/arabic_ortho.py" verify --before-dir "$TXT" --after-dir "$OUT/fixed"
echo "خلص. التقرير: $OUT/spell_report.md · السجل: $OUT/spell_ledger.jsonl · المصحح: $OUT/fixed"
