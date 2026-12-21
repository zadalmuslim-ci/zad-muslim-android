#!/usr/bin/env bash
# قياس قابل للتكرار لمجموعتي الـgold (34 عام + 27 فقهي) على الفهرس المشحون.
# الاستخدام: tools/bench/run_bench.sh <oi_search.idx.gz> <docs.tsv> [مجلد المرادفات]
#   docs.tsv هو اللي بيطلعه tools/search_index_build.py (نفس البناء اللي عمل الفهرس) —
#   منه بيتقرا عنوان كل قسم عشان الدامب اللي بيتقرا بالعين للمعيار الرسمي.
set -euo pipefail
GZ=${1:?محتاج ملف oi_search.idx.gz}
DOCS=${2:?محتاج docs.tsv من نفس البناء}
ALIAS=${3:-}
echo "INDEX gz=$GZ sha256=$(sha256sum "$GZ" | cut -d' ' -f1) bytes=$(stat -c%s "$GZ")"
W=$(mktemp -d); trap 'rm -rf "$W"' EXIT
gunzip -c "$GZ" > "$W/oi_search.idx"
echo "INDEX raw_bytes=$(stat -c%s "$W/oi_search.idx") sha256=$(sha256sum "$W/oi_search.idx" | cut -d' ' -f1)"
[ -n "$ALIAS" ] && export ZAD_ALIAS_DIR="$ALIAS"
for g in 34 27; do
  echo "=== gold_$g (المعيار الصارم: قسم الـgold بالحرف)"
  python3 tools/search_gold.py --tree . --index "$W/oi_search.idx" \
    --gold "tools/bench/gold_$g.tsv" --corpus "$DOCS" --pairs "$DOCS" --limit 10 \
    --dump "$W/top10_$g.txt"
  echo "دامب توب-١٠: $W/top10_$g.txt"
  diff -q "$W/top10_$g.txt" "tools/bench/top10_$g.txt" >/dev/null 2>&1 \
    && echo "الدامب مطابق للمحفوظ" || echo "الدامب مختلف عن المحفوظ — قارن بالعين"
done
