#!/usr/bin/env bash
# -*- coding: utf-8 -*-
# فحص واحد لكل پاتش خارجي، بنفس ترتيب القواعد اللي اتحطّت بالدم:
# بصمة ← تطبيق نظيف ← صفر حذف ← ملفات محظورة ← بوابات ← كومبايل.
#
#   tools/verify_patch.sh <patch> <expected_sha256>
#
# كل خطوة بتطبع سطر `PASS/FAIL <اسم> <تفاصيل>`، والخروج برقم غير صفر لو أي خطوة فشلت.
# ممنوع `--3way` هنا: الپاتش اللي مش بيلتقط على الرأس يترفض ويترجع لصاحبه.
set -uo pipefail
P="${1:-}"; WANT="${2:-}"
fail=0
say() { printf '%s %s %s\n' "$1" "$2" "$3"; [ "$1" = FAIL ] && fail=1; return 0; }

[ -f "$P" ] || { say FAIL input "الملف مش موجود: $P"; exit 2; }

GOT=$(sha256sum "$P" | cut -d' ' -f1)
if [ -n "$WANT" ] && [ "$GOT" = "$WANT" ]; then say PASS sha256 "$GOT"; else say FAIL sha256 "متوقع=$WANT مقاس=$GOT"; fi

SIZE=$(stat -c%s "$P"); say PASS size "$SIZE بايت"

DEL=$(grep -cE '^deleted file mode' "$P" || true)
if [ "${DEL:-0}" -eq 0 ]; then say PASS deletions "صفر"; else say FAIL deletions "$DEL ملف محذوف في الپاتش"; fi

FORBIDDEN=$(grep -E '^\+\+\+ b/' "$P" | sed 's|^+++ b/||' | grep -E '^(\.github/workflows/|app/src/main/assets/.*\.pack$|.*oi_books\.json$)' || true)
if [ -z "$FORBIDDEN" ]; then say PASS forbidden-paths "صفر"; else say FAIL forbidden-paths "$(echo "$FORBIDDEN" | tr '\n' ' ')"; fi

if git apply --check "$P" 2>/tmp/vp_apply.err; then say PASS apply-check "نظيف على $(git rev-parse --short HEAD)"; else say FAIL apply-check "$(head -3 /tmp/vp_apply.err | tr '\n' ' ')"; fi

if [ "$fail" -eq 0 ]; then git apply "$P" && say PASS applied "اتطبّق"; else say FAIL applied "متخطّى لأن فيه فشل قبله"; fi

if [ -x tools/regression_gates.py ] || [ -f tools/regression_gates.py ]; then
  OUT=$(python3 tools/regression_gates.py . 2>&1 | grep -E '^# PASS' || true)
  case "$OUT" in *"FAIL=0"*) say PASS regression_gates "$OUT";; *) say FAIL regression_gates "${OUT:-مفيش سطر نتيجة}";; esac
fi

say INFO compile "الكومبايل مش محلي: بيتقاس على CI بعد الدفع (مفيش Gradle في الصندوق)"
printf '\n# النتيجة: %s\n' "$([ "$fail" -eq 0 ] && echo 'كل الخطوات المحلية PASS' || echo 'فيه FAIL فوق — الپاتش يترفض')"
exit "$fail"
