#!/usr/bin/env bash
# وصفة تشغيل أثر العناوين — تعمل من جذر الشجرة. بايثون 3 قياسي فقط.
set -euo pipefail
export ZAD_TREE="${ZAD_TREE:-$PWD}"
export ZAD_WORK="${ZAD_WORK:-$PWD/../prov_work}"
mkdir -p "$ZAD_WORK/src"

python3 provlib.py 2>/dev/null || true          # لا شيء — الملف مكتبة
python3 scan_tree.py                             # ١) مسح الشجرة ⇒ $ZAD_WORK/sections.jsonl
python3 cands2.py                                # ٢) المفاتيح والمعرّفات ⇒ cand2.json
python3 fetch2.py   # ٣) تنزيل المصادر من commit مثبّت ⇒ src/ + sources_sha256.tsv
for a in 0 60 125 190 218 250; do :; done        # النطاقات بالأسفل
python3 build_prov4.py 0 60                       # ٤) مطابقة (شرائح، كل واحدة < ١٠٠ ثانية)
python3 build_prov4.py 60 125
python3 build_prov4.py 125 190
python3 build_prov4.py 190 218
python3 build_prov4.py 218 250
python3 build_prov4.py 250 400
python3 assemble3.py                             # ٥) تجميع ⇒ $ZAD_WORK/TITLES_PROVENANCE.tsv
python3 measure_prov.py                          # ٦) قياس (منطق G107 تدفّقيًا)
install -m 0644 "$ZAD_WORK/TITLES_PROVENANCE.tsv" "$ZAD_TREE/tools/TITLES_PROVENANCE.tsv"
echo "OK: tools/TITLES_PROVENANCE.tsv  sha256=$(sha256sum "$ZAD_TREE/tools/TITLES_PROVENANCE.tsv" | cut -d' ' -f1)"
