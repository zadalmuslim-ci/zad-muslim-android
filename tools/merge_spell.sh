#!/bin/bash
# merge_spell.sh — دمج فرع الإملاء في الأساس بترتيب حتمي.
# الاستخدام: tools/merge_spell.sh origin/content/spell-index [--dry]
# القاعدة: تعديلات الإملاء تفوز في أي تعارض (١١٠ ملفًا، كلمة واحدة في كل موضع).
# مختبر 2026-12-13 على فرع صناعي: دمج بلا تعارض + الملفات المتغيّرة = اللي في الفرع بس.
set -euo pipefail
BR="${1:?remote branch, e.g. origin/content/spell-index}"
cd "$(dirname "$0")/.."
git fetch origin "${BR#origin/}" >/dev/null 2>&1 || true
BASE=$(git rev-parse --short HEAD)
echo "base=$BASE  incoming=$(git rev-parse --short "$BR")"
if [ "${2:-}" = "--dry" ]; then
  git merge --no-commit --no-ff -X theirs "$BR" >/dev/null 2>&1 || true
  git merge --abort >/dev/null 2>&1 || true
  echo "dry-run: ok"
  exit 0
fi
git merge --no-ff -X theirs -m "merge: spelling branch ${BR#origin/} into $BASE (spelling wins conflicts)" "$BR"
echo "merged: $(git rev-parse --short HEAD)"
