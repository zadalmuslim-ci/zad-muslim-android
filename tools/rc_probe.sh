#!/bin/bash
# rc_probe.sh — يقيس سلوك rc للأنماط الأربعة اللي بتاكل فشل القياس في .github/.
#
# ليه: `|| echo` مش نمط واحد. فيه ٤ على الأقل، وكلهم بيخلّوا خطوة تقول «نجحت» وهي مش عارفة:
#   ١) `cmd || echo "…"`                     — rc بيتحوّل لـ0
#   ٢) `cmd | tee log` بلا pipefail/PIPESTATUS — rc بتاع cmd بيضيع، والـtee بيرجّع 0
#   ٣) `cmd | tee log || echo "FAIL" | tee log` — rc ضايع، ورسالة الفشل نفسها ضايعة في الـtee التاني
#   ٤) `set +e` بلا `rc=$?` و`exit $rc` بعدها — الفشل بيعدّي بصمت
#
# الاستخدام: tools/rc_probe.sh            (بيرجع 0 لو كل النتائج مطابقة للمتوقع، و1 لو نمط اتغيّر)
#           أي حد بيعدّل نمط قياس في .github/ يشغّله الأول: القديم لازم يطلع rc=0 (ده العطل)،
#           والجديد لازم يطلع rc=1 على أمر فاشل و rc=0 على أمر ناجح (مفيش أحمر كاذب).
set -u
fails=0

probe() { # $1=التسمية  $2=rc المتوقع  $3=الأمر
  bash -c "$3" >/dev/null 2>&1; local rc=$?
  if [ "$rc" = "$2" ]; then printf 'ok   %-52s rc=%s\n' "$1" "$rc"
  else printf 'FAIL %-52s rc=%s (متوقع %s)\n' "$1" "$rc" "$2"; fails=$((fails+1)); fi
}

echo "--- النمط ١: cmd || echo"
probe 'OLD  cmd || echo                    (باكل)'   0 'false || echo "::warning::x"'
probe 'NEW  cmd || { echo; exit 1; }       (يفشّل)' 1 'false || { echo "::error::x"; exit 1; }'
probe 'NEW  على أمر ناجح                   (يعدّي)' 0 'true  || { echo "::error::x"; exit 1; }'

echo "--- النمط ٢: | tee بلا pipefail"
probe 'OLD  cmd | tee log                  (باكل)'   0 'false | tee /dev/null'
probe 'NEW  cmd | tee; rc=${PIPESTATUS[0]} (يفشّل)' 1 'set +e; false | tee /dev/null; r=${PIPESTATUS[0]}; [ "$r" = 0 ] || exit 1'
probe 'NEW  على أمر ناجح                   (يعدّي)' 0 'set +e; true  | tee /dev/null; r=${PIPESTATUS[0]}; [ "$r" = 0 ] || exit 1'

echo "--- النمط ٣: | tee || echo … | tee"
probe 'OLD  cmd | tee || echo FAIL | tee    (باكل)'   0 'false | tee /dev/null || echo "FAIL" | tee /dev/null'
probe 'NEW  rc قبل أي tee                  (يفشّل)' 1 'set +e; false | tee /dev/null; r=${PIPESTATUS[0]}; set -e; [ "$r" = 0 ] || { echo "::error::FAIL rc=$r" | tee /dev/null; exit 1; }'

echo "--- النمط ٤: set +e بلا التقاط"
probe 'OLD  set +e; cmd; set -e            (باكل)'   0 'set +e; false; set -e'
probe 'NEW  set +e; cmd; rc=$?; set -e; exit $rc'   1 'set +e; false; r=$?; set -e; exit $r'

echo
if [ "$fails" -ne 0 ]; then echo "RC_PROBE=FAIL ($fails نمط مش زي المتوقع — النمط اتغيّر أو الـshell اتغيّر)"; exit 1; fi
echo "RC_PROBE=OK — ١١ قياس، كلهم مطابقين"
