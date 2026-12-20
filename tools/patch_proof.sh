#!/usr/bin/env bash
# إثبات باتش = تطبيق فعلًا + تصريف، مش `git apply --check`.
#
# 2026-12-13: ستة أنواع عيوب عدّت `git apply --check` (hunk مقطوع · tmp/ مسرّب · base قديم ·
# ملف untracked ناقص · رقم بوابة مكرر · كود لا يُصرَّف). الفحص الثابت بيقول «الشكل مقبول»،
# ومش بيقول «النتيجة شغالة».
#
# الاستخدام: patch_proof.sh <patch> <base-ref> [--repo DIR]
# الخروج: 0 لو اتطبق + كل ملف .py اتغير صُرِّف · غير كده 1
set -u
PATCH="${1:?usage: patch_proof.sh <patch> <base-ref> [--repo DIR]}"
BASE="${2:?usage: patch_proof.sh <patch> <base-ref> [--repo DIR]}"
REPO="."
if [ "${3:-}" = "--repo" ] && [ -n "${4:-}" ]; then REPO="$4"; fi
PATCH=$(cd "$(dirname "$PATCH")" && pwd)/$(basename "$PATCH")

WT=$(mktemp -d)
cleanup() { git -C "$REPO" worktree remove --force "$WT" >/dev/null 2>&1 || rm -rf "$WT"; }
trap cleanup EXIT

if ! git -C "$REPO" worktree add --detach "$WT" "$BASE" >/dev/null 2>&1; then
  echo "PATCH_PROOF worktree=0 — base $BASE مش موجود"
  exit 1
fi

if ! git -C "$WT" apply --check "$PATCH" >/dev/null 2>&1; then
  echo "PATCH_PROOF check=0 — الباتش مش بيتطبق على $BASE (ده اللي --check بيمسكه)"
  exit 1
fi

if ! git -C "$WT" apply "$PATCH"; then
  echo "PATCH_PROOF applied=0 — عدّى --check وفشل عند التطبيق"
  exit 1
fi

CHANGED=$(git -C "$WT" status --porcelain | wc -l)
PYFILES=$(git -C "$WT" status --porcelain | awk '{print $2}' | grep '\.py$' || true)
COMPILED=0
for f in $PYFILES; do
  if ! python3 -m py_compile "$WT/$f"; then
    echo "PATCH_PROOF py_compile=0 — $f"
    exit 1
  fi
  COMPILED=$((COMPILED+1))
done

echo "PATCH_PROOF applied=1 files=$CHANGED py_compiled=$COMPILED base=$BASE"
exit 0
