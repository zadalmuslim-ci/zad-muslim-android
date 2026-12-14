#!/usr/bin/env bash
# مقياس البحث — أمر واحد: يبني الأداة من المصادر ثم يشغّلها.
#   tools/search_bench.sh --index <idx> --gold-doc <tsv> --gold-answer <tsv> --zero <tsv> [--index-answer <idx>]
set -euo pipefail
TREE="${TREE:-$(cd "$(dirname "$0")/.." && pwd)}"
OUT="${OUT:-$TREE/build/search_bench}"
KOTLINC="${KOTLINC:-$(command -v kotlinc || true)}"
if [ -z "$KOTLINC" ]; then echo "::error::مفيش kotlinc — حدّده بـKOTLINC" >&2; exit 2; fi
mkdir -p "$OUT"
CORE="$TREE/core/src/main/kotlin/zadcore"
"$KOTLINC" -include-runtime -nowarn -d "$OUT/search_bench.jar" \
  "$TREE/tools/SearchBench.kt" \
  "$CORE/SearchNorm.kt" "$CORE/SearchIndex.kt" "$CORE/SearchEngine.kt" "$CORE/Data.kt" "$CORE/Json.kt"
exec java -Xmx1500m -Dfile.encoding=UTF-8 -jar "$OUT/search_bench.jar" "$@"
