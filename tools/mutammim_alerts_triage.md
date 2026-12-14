# فرز إنذارات المتمم — ٤٣ إنذار فاتت مهلتها

مولّد من `tools/ALERTS.tsv` + `tools/DEFECTS.tsv` + `tools/QUEUE.tsv` + `tools/defects/library-audit.tsv`
على الشجرة `feaf372d` (فرع `mutammim/state`) بتاريخ 2026-12-14. كل خلية من ملف، مفيش تقدير.

## الحصيلة

| البند | العدد |
|---|---|
| إنذارات مفتوحة | 43 |
| `AGENT_STOPPED` (منها ROLLBACK_NO_EVIDENCE=18 · HOLD_OWNER_BLOCKED=12) | 30 |
| `GATE_RED` (شروط تسليم) | 11 |
| `SILENCE` | 1 |
| `DAEMON_DOWN` | 1 |
| صفوف الدفتر كلها | 112 |
| صفوف فيها `probe` | 0 |
| صفوف فيها `expect` | 0 |
| صفوف فيها `deadline` | 0 |
| صفوف فيها `probe2` | 0 |
| صفوف فيها `reviewer` | 0 |
| صفوف فيها `root_cause` | 0 |

**السبب الجذري للأربعين اللي تحت بند الإنذارات:** الدفتر فيه ١١٢ صف، صفر منهم له مسبار.
`measure()` بيرجع `NO_PROBE` لكل بند، فمفيش بند يتقفل بـ`verified=1` أبدًا (rate=0.00 من ٩ دورات)،
وكل صف مقفول بكلام بيرجع `ROLLBACK_NO_EVIDENCE` في الدورة اللي بعدها، وكل رجوع بيفتح إنذار
ويوقف مالكه (`HOLD_OWNER_BLOCKED`). يعني الـ٣٠ إنذار دول مش ٣٠ عطل — دول عطل واحد متكرر ٣٠ مرة.

**عطل تاني مقيس:** `cfg["owners"]` قائمة ثابتة فيها ٩ وكلاء، كلهم مش موجودين في `tools tasks list`
النهاردة (٢٠ وكيل حي، ولا واحد منهم في القائمة). `next_owner()` كان بيختار منهم، فـ١٢ إنذار
(A-001 · A-003 · A-004 · A-005 · A-006 · A-011 … A-018) اتحطّوا على `agent-01M9NJRX2QCG06QQGBC8SBMKT7`
— وكيل مات — والإنذار بيفضل «مفتوح لمالك مش موجود» للأبد. اتصلح في الپاتش: الأولوية لأسماء الدفتر.

**عطل تالت:** الـ`kind` غلط. الإنذارات دي مش وكلاء وقفوا؛ دي بنود رجعت. الكود بيصدرها كلها
بـ`AGENT_STOPPED`، فعدّاد «٣٠ وكيل واقف» مالوش معنى. الكاناري `t_agent_stopped_raises_alert`
بتفرض السلوك الغلط ده (بتفتح rollback وتتوقع `kind=AGENT_STOPPED`)، فمش اتغيّر — البند ده
محتاج قرار على مستوى الخاصية P45 نفسها.

## جدول الفرز
| alert | النوع | البند | owner_now (مقترح) | الحكم | الدليل |
|---|---|---|---|---|---|
| A-001 | ROLLBACK_NO_EVIDENCE | D-01 | main | REASSIGN | البند FAIL · المالك المسجّل agent-01M9NJRX2QCG06QQGBC8SBMKT7 (ملقّب مجهول ⇒ main) |
| A-002 | ROLLBACK_NO_EVIDENCE | D-06 | main | REASSIGN | البند FAIL · المالك المسجّل وكيل الأمان (ملقّب ⇒ main) |
| A-003 | ROLLBACK_NO_EVIDENCE | D-15 | main | REASSIGN | البند FAIL · المالك المسجّل agent-01M9NJRX2QCG06QQGBC8SBMKT7 (ملقّب مجهول ⇒ main) |
| A-004 | ROLLBACK_NO_EVIDENCE | D-18 | main | REASSIGN | البند FAIL · المالك المسجّل agent-01M9NJRX2QCG06QQGBC8SBMKT7 (ملقّب مجهول ⇒ main) |
| A-005 | ROLLBACK_NO_EVIDENCE | D-20 | main | REASSIGN | البند FAIL · المالك المسجّل agent-01M9NJRX2QCG06QQGBC8SBMKT7 (ملقّب مجهول ⇒ main) |
| A-006 | ROLLBACK_NO_EVIDENCE | D-22 | main | REASSIGN | البند FAIL · المالك المسجّل agent-01M9NJRX2QCG06QQGBC8SBMKT7 (ملقّب مجهول ⇒ main) |
| A-007 | ROLLBACK_NO_EVIDENCE | D-23 | agent-01M9QGMXY4Z3B5BGMMKSZZ0A0F | REASSIGN | البند FAIL · المالك المسجّل task:build (ملقّب ⇒ حي) |
| A-008 | HOLD_OWNER_BLOCKED | D-03 | main | REASSIGN | البند HOLD · المالك المسجّل وكيل الأمان (ملقّب ⇒ main) |
| A-009 | HOLD_OWNER_BLOCKED | D-04 | main | REASSIGN | البند HOLD · المالك المسجّل وكيل الأمان (ملقّب ⇒ main) |
| A-010 | HOLD_OWNER_BLOCKED | D-05 | main | REASSIGN | البند HOLD · المالك المسجّل وكيل الأمان (ملقّب ⇒ main) |
| A-011 | HOLD_OWNER_BLOCKED | D-08 | main | REASSIGN | البند HOLD · المالك المسجّل agent-01M9NJRX2QCG06QQGBC8SBMKT7 (ملقّب مجهول ⇒ main) |
| A-012 | HOLD_OWNER_BLOCKED | D-10 | main | REASSIGN | البند HOLD · المالك المسجّل agent-01M9NJRX2QCG06QQGBC8SBMKT7 (ملقّب مجهول ⇒ main) |
| A-013 | HOLD_OWNER_BLOCKED | D-11 | main | REASSIGN | البند HOLD · المالك المسجّل agent-01M9NJRX2QCG06QQGBC8SBMKT7 (ملقّب مجهول ⇒ main) |
| A-014 | HOLD_OWNER_BLOCKED | D-12 | main | REASSIGN | البند HOLD · المالك المسجّل agent-01M9NJRX2QCG06QQGBC8SBMKT7 (ملقّب مجهول ⇒ main) |
| A-015 | HOLD_OWNER_BLOCKED | D-13 | main | REASSIGN | البند HOLD · المالك المسجّل agent-01M9NJRX2QCG06QQGBC8SBMKT7 (ملقّب مجهول ⇒ main) |
| A-016 | HOLD_OWNER_BLOCKED | D-14 | main | REASSIGN | البند HOLD · المالك المسجّل agent-01M9NJRX2QCG06QQGBC8SBMKT7 (ملقّب مجهول ⇒ main) |
| A-017 | HOLD_OWNER_BLOCKED | D-16 | main | REASSIGN | البند HOLD · المالك المسجّل agent-01M9NJRX2QCG06QQGBC8SBMKT7 (ملقّب مجهول ⇒ main) |
| A-018 | HOLD_OWNER_BLOCKED | D-17 | main | REASSIGN | البند HOLD · المالك المسجّل agent-01M9NJRX2QCG06QQGBC8SBMKT7 (ملقّب مجهول ⇒ main) |
| A-019 | GATE_RED | build | main | STILL_REAL | شرط تسليم: inputs=1.0 BUILD_EXIT=1.0 ==0 NO; APK_BYTES=0.0 >0 NO |
| A-020 | GATE_RED | screens_open | main | STILL_REAL | شرط تسليم: inputs=0.0 INPUTS=0.0; SCREENS_EMPTY=0.0; SCREENS_NO_CONTENT=0.0; SCREENS_OPENED=0.0; SCREENS_REGISTERED=0.0; WHY=NO_REG |
| A-021 | GATE_RED | no_empty_screens | main | STILL_REAL | شرط تسليم: inputs=0.0 INPUTS=0.0; SCREENS_EMPTY=0.0; SCREENS_NO_CONTENT=0.0; SCREENS_OPENED=0.0; SCREENS_REGISTERED=0.0; WHY=NO_REG |
| A-022 | GATE_RED | main_tests_green | main | STILL_REAL | شرط تسليم: inputs=1.0 TESTS_FAILED=16.0 ==0 NO |
| A-023 | GATE_RED | no_overdue_fail | main | STILL_REAL | شرط تسليم: inputs=86 overdue=0 fail=7 |
| A-024 | GATE_RED | no_jank | main | STILL_REAL | شرط تسليم: inputs=0.0 INPUTS=0.0; JANK_FRAMES=0.0; JANK_FREEZE_MS=0.0; WHY=NO_PERF_REPORT; exit=0 |
| A-025 | GATE_RED | no_dead_error | main | STILL_REAL | شرط تسليم: inputs=0.0 ERRORS_LIST=-; ERRORS_NO_NEXT_STEP=0.0; ERRORS_TOTAL=0.0; INPUTS=0.0; exit=0 |
| A-026 | GATE_RED | text_sourced | main | STILL_REAL | شرط تسليم: inputs=0.0 INPUTS=0.0; TEXTS_LIST=-; TEXTS_NO_SOURCE=0.0; TEXTS_TOTAL=0.0; exit=0 |
| A-027 | GATE_RED | no_empty_sections | main | STILL_REAL | شرط تسليم: inputs=0.0 BID_CHARS=0.0; BID_EMPTY_SECTIONS=0.0; BID_PARTS=0.0; BID_SECTIONS=0.0; INPUTS=0.0; exit=0 |
| A-028 | GATE_RED | spelling_content | main | STILL_REAL | شرط تسليم: inputs=0.0 INPUTS=0.0; SPELLING_ERRORS=0.0; SPELLING_WORDS=0.0; WHY=NO_DICT; exit=0 |
| A-029 | GATE_RED | no_orphans | main | STILL_REAL | شرط تسليم: inputs=113.0 ORPHAN_FILES=1.0 ==0 NO; SCREENS_NO_ROUTE=0.0 ==0 OK |
| A-031 | SILENCE | cycle | main | STILL_REAL | آخر دورة cycle=9 at=2026-12-13T04:11:42Z · يتقفل بدليل: run=<id> conclusion=success + STATUS cycle=10 |
| A-032 | DAEMON_DOWN | heartbeat | main | STILL_REAL | آخر دورة cycle=9 at=2026-12-13T04:11:42Z · يتقفل بدليل: run=<id> conclusion=success + STATUS cycle=10 |
| A-033 | ROLLBACK_NO_EVIDENCE | READER-PAPERTONE-UNWIRED | agent-01M9S5MCGYZKDC76QEFX5K90Q9 | REASSIGN | البند مقفول بكلام: evidence بلا verified=1 وبلا probe/probe2/reviewer ⇒ مفيش حاجة تتقاس |
| A-034 | ROLLBACK_NO_EVIDENCE | C-08 | agent-01M9S814EZWWRJ3C2M29YRD6XD | REASSIGN | البند مقفول بكلام: evidence بلا verified=1 وبلا probe/probe2/reviewer ⇒ مفيش حاجة تتقاس |
| A-035 | ROLLBACK_NO_EVIDENCE | D_FRAME_D09 | agent-01M9Q28Q06JDKDK65951H0ZMVX | REASSIGN | البند مقفول بكلام: evidence بلا verified=1 وبلا probe/probe2/reviewer ⇒ مفيش حاجة تتقاس |
| A-036 | ROLLBACK_NO_EVIDENCE | A11Y-REDUCE-MOTION | agent-01M9S5MCGYZKDC76QEFX5K90Q9 | REASSIGN | البند مقفول بكلام: evidence بلا verified=1 وبلا probe/probe2/reviewer ⇒ مفيش حاجة تتقاس |
| A-037 | ROLLBACK_NO_EVIDENCE | GATES-PATHS-APP | agent-01M9QGMXY4Z3B5BGMMKSZZ0A0F | REASSIGN | البند مقفول بكلام: evidence بلا verified=1 وبلا probe/probe2/reviewer ⇒ مفيش حاجة تتقاس |
| A-038 | ROLLBACK_NO_ROOT_CAUSE | G140-SOURCE-GATE | agent-01M9S5MCGYZKDC76QEFX5K90Q9 | REASSIGN | البند مقيس (verified=1) لكن ناقصه root_cause ⇒ رجع بالـROLLBACK_NO_ROOT_CAUSE |
| A-039 | ROLLBACK_NO_EVIDENCE | REVIVE-UNWIRED | main | REASSIGN | البند مقفول بكلام: evidence بلا verified=1 وبلا probe/probe2/reviewer ⇒ مفيش حاجة تتقاس |
| A-040 | ROLLBACK_NO_EVIDENCE | APP-SUITE-MOVED-TO-SHARDS | agent-01M9QGMXY4Z3B5BGMMKSZZ0A0F | REASSIGN | البند مقفول بكلام: evidence بلا verified=1 وبلا probe/probe2/reviewer ⇒ مفيش حاجة تتقاس |
| A-041 | ROLLBACK_NO_EVIDENCE | R19-COMMENT-FALSE-POSITIVE | agent-01M9QGMXY4Z3B5BGMMKSZZ0A0F | REASSIGN | البند مقفول بكلام: evidence بلا verified=1 وبلا probe/probe2/reviewer ⇒ مفيش حاجة تتقاس |
| A-042 | ROLLBACK_NO_EVIDENCE | PACK-GROWTH-UNEXPLAINED | agent-01M9QGMXY4Z3B5BGMMKSZZ0A0F | REASSIGN | البند مقفول بكلام: evidence بلا verified=1 وبلا probe/probe2/reviewer ⇒ مفيش حاجة تتقاس |
| A-043 | ROLLBACK_NO_EVIDENCE | TAHAWIYYA-REMOVAL-CONFIRMED | agent-01M9Q28Q06JDKDK65951H0ZMVX | REASSIGN | البند مقفول بكلام: evidence بلا verified=1 وبلا probe/probe2/reviewer ⇒ مفيش حاجة تتقاس |
| A-044 | ROLLBACK_NO_EVIDENCE | SICO-GUI-REJECTED | agent-01M9Q28Q06JDKDK65951H0ZMVX | REASSIGN | البند مقفول بكلام: evidence بلا verified=1 وبلا probe/probe2/reviewer ⇒ مفيش حاجة تتقاس |

## الـ١١ بوابة حمرا: ٤ أرقام حقيقية + ٧ فجوات قياس

| الإنذار | الشرط | اللي طلع | نوعه | البند اللي بيغطيه (ممنوع يتحسب مرتين) |
|---|---|---|---|---|
| A-019 | build | BUILD_EXIT=1 · APK_BYTES=0 | رقم حقيقي | بناء الـAPK — agent-01M9QGMXY4Z3B5BGMMKSZZ0A0F |
| A-022 | main_tests_green | TESTS_FAILED=16 | رقم حقيقي | الـ٣٣٥ عطل — agent-01M9Q9M064PVSJXG3XY8N93V3Z |
| A-029 | no_orphans | ORPHAN_FILES=1 من 113 | رقم حقيقي | وكيل الريبو — agent-01M9QGMXY4Z3B5BGMMKSZZ0A0F |
| A-023 | no_overdue_fail | overdue=0 · fail=7 | مشتق | هو نفسه الـ٧ بنود D-01…D-23 ⇒ يتقفل معاهم |
| A-020 | screens_open | INPUTS=0 · WHY=NO_REGISTRY | فجوة قياس | agent-01M9S7DX15PQNZD96FXCVTXKM3 |
| A-021 | no_empty_screens | INPUTS=0 · WHY=NO_REGISTRY | فجوة قياس | agent-01M9S7DX15PQNZD96FXCVTXKM3 |
| A-024 | no_jank | INPUTS=0 · WHY=NO_PERF_REPORT | فجوة قياس | مفيش مالك — محتاج تقرير أداء |
| A-025 | no_dead_error | INPUTS=0 · ERRORS_LIST=- | فجوة قياس | مفيش مالك |
| A-026 | text_sourced | INPUTS=0 · TEXTS_LIST=- | فجوة قياس | خط المحتوى — agent-01M9Q28Q06JDKDK65951H0ZMVX |
| A-027 | no_empty_sections | INPUTS=0 · BID_SECTIONS=0 | فجوة قياس | خط المحتوى — agent-01M9Q28Q06JDKDK65951H0ZMVX |
| A-028 | spelling_content | INPUTS=0 · WHY=NO_DICT | فجوة قياس | تدقيق الإملاء — agent-01M9S841RSN59FE8HHK1X3HH19 |

## الـ٧ بنود المرتجعة: الدليل الناقص بالظبط ومين ينتجه

| البند | الدليل الناقص | المقياس اللي ينتجه | القيمة على `feaf372d` النهاردة | المالك |
|---|---|---|---|---|
| D-01 | `probe` + `expect` (الدفتر: 0/112) | G111 من `tools/gates.py` | **PASS** — معروض=278 · بلا محتوى=0 · مخزون=3 | main |
| D-06 | `probe` + `probe2` + `reviewer` | عدد تاجات `tools_*` في `SpecRegistry.kt` | **3** تاجات فريدة (library-audit بيقول ٦ ⇒ الرقم نفسه مش متأكد) | وكيل الأمان ميت ⇒ main |
| D-15 | `probe` + `expect` | G85 من `tools/gates.py` | **PASS** — 5046 نص · صفر خطأ من 76 صيغة محظورة | main |
| D-18 | `probe` يحتاج كومبايل | `NotifyStateTest` عبر gradlew | مش مقيس (محتاج JDK/CI) | main |
| D-20 | `probe` | عدّاد `scanCount`+`ScannedPageView` | **0** | main |
| D-22 | `probe` (sha256 لكل سطر) | إعادة حساب `content_manifest.txt` | مش مقيس | main |
| D-23 | `probe` + `root_cause` مكتوب (قرار) | عدّاد الكلمات المنفردة/بالسوابق في `had_bayhaqi.js` | منفردة: فى=3 · بالسوابق: وفى=345 · فهى=46 · بشئ=74 (الأرقام في library-audit قديمة: 392/161/86) | task:build ميت ⇒ agent-01M9QGMXY4Z3B5BGMMKSZZ0A0F |

الثلاثة اللي مقيسين فوق (D-01 · D-15 · D-20) دليلهم موجود بالفعل — الناقص إنه يتكتب في الدفتر
كـ`probe`/`expect` بدل ما يفضل كلام في `library-audit.tsv` محدش بيقيسه.

## تنفيذ الفرز (أوامر جاهزة)

```
# إقفال بدليل — بعد ما المسبار يتسجّل في الدفتر ويعدّي
python3 tools/mutammim.py --tree . alert-close --id A-0NN --proof "G111_OK=1 verified" --reason "المسبار اتسجّل في D-01 وعدّى على feaf372d"

# إعادة تعيين لمالك حي بمهلة جديدة
python3 tools/mutammim.py --tree . alert-assign --id A-0NN --owner agent-01M9Q28Q06JDKDK65951H0ZMVX --deadline 2026-12-15T12:00:00+02:00 --next-step "يكتب المسبار في الدفتر ويشغّله"
```

## الأدوار (قرار main 2026-12-14): المالك بالدور مش بالـID

الملف `tools/MUTAMMIM_OWNERS.tsv` بيكتبه main، والدور الغائب ⇒ `main`:

```
role	agent_id	seen_at
build	agent-01M9QGMXY4Z3B5BGMMKSZZ0A0F	2026-12-14T05:45Z
content	agent-01M9Q28Q06JDKDK65951H0ZMVX	2026-12-14T05:45Z
```

| الاسم في الدفتر | الدور |
|---|---|
| `وكيل البناء` · `task:build` | build |
| `وكيل المحتوى` · `محتوى` | content |
| `وكيل الأمان` | security |
| `وكيل الواجهة` · `وكيل التصميم` | ui |
| `وكيل الشاشات` | screens |
| `وكيل الريبو` | repo |
| `وكيل المراجعة` | review |
| `وكيل الاستخراج` | extract |
| `وكيل الحزم` | packaging |
| `وكيل الإصلاح (شاشة) + وكيل المسحة (تلقائي)` | repair |
| `صاحب الشجرة` | tree |

قبل ما الملف يوصل: `OWNERS file=MISSING roles=0 owners_resolved=0/43` — الرقم ده مش عطل، ده إعلان إن الربط لسه مش موصول.

## النوع اتصلح (قرار main 2026-12-14)

البند الراجع بقى `kind=ROLLBACK_NO_EVIDENCE` (أو `ROLLBACK_NO_ROOT_CAUSE` …) مش `AGENT_STOPPED`.
`AGENT_STOPPED` بقى لحدث العملية الحقيقي: دور وكيله اتغيّر أو اختفى من الملف.
يعني الـ٣٠ اللي فوق هيتحولوا في الدورة الجاية لـ٢٩ `ROLLBACK_*` + ١ `HOLD_OWNER_BLOCKED`،
والـ١٢ اللي على `agent-01M9NJRX` هيبقوا بنود رجعت على أدوار، مش وكيل واقف.

## P02 وP47 بقوا على الملفات مش على الكود (قرار main 2026-12-14)

```
PROP_DATA id=P02 rows=112 missing_owner=0 missing_deadline=112 verdict=FAIL
PROP_DATA id=P47 outbox_lines=43 lines_missing_fields=43 verdict=FAIL   ← على feaf372d قبل الإصلاح
```
ده أول قياس فعلي للدفتر: ١١٢ صف بلا مهلة. الرقم مرعب وهو الصح.

## مسابر الـ٣ بنود الجاهزة (اتكتبت في `tools/DEFECTS.tsv`)

| البند | probe | expect | probe2 (مسار تاني) | القيمة على `14946c2` |
|---|---|---|---|---|
| D-01 | `gates.G111(".")` مباشرة | `G111_PASS==1` | `gates.py --skip … \| grep -c '^G111 PASS'` | 1 · 1 |
| D-15 | `gates.G85(".")` مباشرة | `G85_PASS==1` | `gates.py --skip … \| grep -c '^G85 PASS'` | 1 · 1 |
| D-20 | `grep -rE 'scanCount\|ScannedPageView' app/src/main \| wc -l` | `SCAN_HITS==0` | `grep -rE 'ScannedPageView\|scannedPageView' app/src \| wc -l` | 0 · 0 |

`measure()` على التلاتة: `ok=True`. `root_cause` مكتوب من `tools/defects/library-audit.tsv` مع الكوميت المقفول.

**الناقص للإقفال مش القياس — هو المراجع المستقل:** `verify` بيرفض لو `reviewer` فاضي أو هو نفس المالك (P03/P48).

## D-06: الرقم نفسه متنازع عليه

`library-audit.tsv` بيقول «٦ تاجات `tools_*` في SpecRegistry.kt». العدّ على `14946c2`:
```
tag = "tools_group" · tag = "tools_tasbih" · tag = "tools_title"   ⇒ 3
```
و٣ برضه على مستوى `app/src/main` كله. الفرق مش في العدّ — في الرقم المتوقع. قبل ما D-06 يتقفل،
مالكه لازم يحسم: ٣ ولا ٦، وليه.

## تصنيف: `HOLD_OWNER_BLOCKED 34` مش عطل — دي شغل مستني حد

٣٤ صف موقوفين لأن مالكهم عنده بند رجع (`ROLLBACK_*`). مش ٣٤ عطل: عطل واحد لكل بند رجع،
والباقي شغل مستني. التصنيف في التقرير: **مستني** مش **عطل**. بيتحرروا لما البند الرجع يتقفل بمسبار.

## D-06: البلاغ مش كاذب — الرقم القديم كان غلط

`library-audit.tsv` كان بيقول «٦ تاجات موجودة · بلاغ كاذب». العدّ على `14946c2`:
```
tools_group · tools_tasbih · tools_title  ⇒ 3
tools_calc · tools_datecalc · tools_qibla  ⇒ مش موجودين في app/src/main خالص
```
و`ZadScreensTagsTest.kt:130` بيفترض الستة:
```kotlin
for (tag in listOf("tools_title","tools_group","tools_calc","tools_datecalc","tools_qibla","tools_tasbih"))
    assertTrue("تاج أدوات اختفى: " + tag, count(tools, "\"" + tag + "\"") >= 1)
```
⇒ `libraryAndToolsKeepTheirContract` بيفشل بـ«تاج أدوات اختفى: tools_calc». الصف رجع **OPEN**
في `library-audit.tsv` بالرقم الصح والسبب. القرار لمالكه: التست يقيس الـ٣ الموجودين، أو الأدوات
التلاتة ترجع.

## P02 كعطل مسجّل: `M-01`

`M-01` في `tools/DEFECTS.tsv`: «الدفتر مش بيكتب مهل — ١١٢ صف من ١١٢ بلا مهلة حقيقية».
صف واحد للعيب كله، بمسبار: `NO_REAL_DEADLINE==0`، مقيس النهاردة **112**. مش ١١٢ إنذار.

## المراجع المستقل للإقفال

`agent-01M9QGMXY4Z3B5BGMMKSZZ0A0F` (CI) — هو اللي بيشغّل `verify` للـ٣ بنود. مش أنا، ومش مالكهم.

## قاعدة الوركفلوات المجدولة (قرار main 2026-12-14)

أي وركفلو مجدول **لازم** يكون على `main` (جيتهاب بيشغّل `schedule` من الفرع الافتراضي بس)
**ولازم** يحدد `ref` صريح للشجرة اللي بيقيسها. اللي مش كده = مش بيشتغل ومحدش عارف.

`mutammim.yml` و`mutammim-daily.yml`: الملف على `main`، والقياس على `ref: integ10`، والحالة على
`mutammim/state`. مقيس في `M-02` (`SCHEDULED_NO_REF==0`).

اللي لسه مخالف في الشجرة (مش نطاقي — للـCI): `.github/workflows/app-tests.yml` · `.github/workflows/smoke.yml`.
