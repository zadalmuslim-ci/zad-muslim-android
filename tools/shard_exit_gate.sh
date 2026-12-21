#!/usr/bin/env bash
# شِردة فيها فشل لازم تفشل.
#
# قبل 2026-12-13 كانت الشِردة تطبع SHARD_FAIL=11 وتخرج بـ0، فالـjob يبقى أخضر. رن 49109171256:
# شردة ١ طلعت SHARD_FAIL=11 · شردة ٢ SHARD_FAIL=9 · و«18/20 نجحت» كان معناه «18 خلصت».
# الرقم من shard_numbers.txt اللي كتبه العدّاد، مش من نص اللوج.
#
# الاستخدام: shard_exit_gate.sh [DIR]   (DIR فيه shard_numbers.txt · الافتراضي .)
# الخروج: 0 لو FAIL=0 وNO_XML=0 · 1 لو فيه فشل أو الرقم مش مقروء
set -u
DIR="${1:-.}"
F="$DIR/shard_numbers.txt"
if [ ! -f "$F" ]; then
  echo "::error::shard_numbers.txt مفقود في $DIR — صفر قياس مش صفر فشل."
  exit 1
fi
FAILN=$(sed -n 's/.*FAIL=\([0-9]*\).*/\1/p' "$F"); FAILN="${FAILN%%$'\n'*}"
NOXMLN=$(sed -n 's/.*NO_XML=\([0-9]*\).*/\1/p' "$F"); NOXMLN="${NOXMLN%%$'\n'*}"
echo "SHARD_GATE FAIL=${FAILN:-?} NO_XML=${NOXMLN:-?}"
if [ -z "${FAILN:-}" ]; then
  echo "::error::$F بلا FAIL= — صفر قياس مش صفر فشل."
  exit 1
fi
if [ "${FAILN:-0}" -gt 0 ] || [ "${NOXMLN:-0}" -gt 0 ]; then
  echo "::error::شِردة بفشل: FAIL=$FAILN NO_XML=${NOXMLN:-0} — مش شِردة خضراء."
  exit 1
fi
exit 0
