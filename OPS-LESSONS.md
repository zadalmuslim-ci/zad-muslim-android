# دروس تشغيل — أخطاء وقعت فعلًا وطريقة تجنّبها

ملف واحد، سطر لكل درس. كل درس مكتوب بعد ما حصل مش قبلها، ومعه الأمر اللي بيثبته.

## ١) `git add` بيتجاهل بصمت أي ملف معلّم `skip-worktree`

**اللي حصل (٢١ ديسمبر):** كتبت `docs/spec-vs-built.csv` الجديد (٢٠٦٦٩ بايت) على القرص، و`git add --sparse`، والكوميت شال **النسخة القديمة** (١٧٧٤٦ بايت). الـCI قرا القديمة ورنّتين فشلوا (`50822586914`, `50822586925`) قبل ما الـCSV الصح يتدفع.

**الإثبات (بيتكرر في أي وقت):**
```
$ git ls-files -v docs/spec-vs-built.csv
S docs/spec-vs-built.csv     ← S = skip-worktree
$ git cat-file -s $(git rev-parse HEAD:docs/spec-vs-built.csv)
20669                        ← بعد الإصلاح: المتفوّت = اللي على القرص
```

**القاعدة:** قبل أي `git add` لملف بره الشجرة، شوف الحرف. لو `S`، اعمل `git update-index --no-skip-worktree <path>` الأول.

## ٢) `git reset --hard` مابيرجّعش ملفات الشجرة الـsparse

**اللي حصل:** `git reset --hard a011534a` رجّع الـHEAD، **وساب الملفات على القرص بجواها تعديلات الكوميت اللي اتشال**. `git status` بقى نضيف، والباتشات رفضت بـ«does not apply» من غير سبب واضح — والسبب إن المحتوى على القرص مش محتوى الـHEAD.

**الإثبات (بيتكرر):**
```
$ git ls-files -v app/src/main/java/com/zad/search/LexicalSearch.kt
S app/src/main/java/com/zad/search/LexicalSearch.kt
$ test -f app/src/main/java/com/zad/search/LexicalSearch.kt || echo MISSING
MISSING
```

**القاعدة:** على شجرة sparse، الطريقة المضمونة لترجيع ملف لحالته في كوميت معيّن هي كتابة البايتات من الـblob مباشرة:
```
git show <sha>:<path> > <path>
```
مش `git checkout`, مش `git reset --hard`, مش `git checkout-index`. ده اللي اتعمل مع كل ملفات `power1.patch` التسعة قبل التطبيق.

## ٣) `git sparse-checkout add` مش بينزّل ملفات معلّمة `skip-worktree`

**اللي حصل:** `app/src/main/java/com/zad/search/LexicalSearch.kt` و`core/src/main/kotlin/zadcore/AnswerEngine.kt` في الفهرس بس مش على القرص. `git sparse-checkout add` للاتنين ما نزّلهمش، والباتش فضل يقول «No such file or directory».

**الإثبات:** نفس الأمرين فوق — `S` في الفهرس و`MISSING` على القرص، بعد الـ`sparse-checkout add`.

**الحل اللي اشتغل:**
```
git update-index --no-skip-worktree <path>
git checkout -- <path>
```

**القاعدة:** نفس عيلة الدرس اللي قبله. الحرف `S` هو اللي بيمنع التنزيل، مش إعدادات الـsparse.

## ٤) جوب تقارير مايفشلش بسبب تقرير

**اللي حصل:** جوب `gates` (رنّة `50827191729`) رجع `exit 2` من غير أي مخرج. السبب: GitHub بيشغّل `bash -e`، و`set -uo pipefail` **مابيشيلش** `-e` — فأول بوابة بترجع غير صفر بتقتل الخطوة قبل ما الملفات التانية تتكتب، والتقرير بيضيع.

**القاعدة:** في أي جوب بيولّد تقارير: `set +e` في الأول، كل مخرج يتسجل بكوده، والنشر في خطوة `if: always()‎`، و`exit 0` في الآخر. **تقرير ضايع = كل القياس ضايع.** (الإصلاح في `fc928806`.)
