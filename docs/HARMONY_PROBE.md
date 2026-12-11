# HarmonyProbe — منتج القياس اللي بوابة G46 بتقراه

G46 كانت بتفشل بـ«غير مقيس: مفيش RESULTS/harmony_ledger.json — شغّل HarmonyProbe على جهاز»
ومفيش HarmonyProbe في الشجرة. الملفات دي هي المنتج: تست instrumentation بيقيس على جهاز
وبيكتب الـledger بالشكل اللي G46 بتقراه بالحرف.

## الملفات وفين تتحط

```
app/src/androidTest/java/com/zadmuslim/app2/HarmonyProbe.kt          ← التست
app/src/androidTest/java/com/zadmuslim/app2/HarmonyProbeActivity.kt  ← نشاط المضيف (في APK الاختبار بس)
app/src/androidTest/AndroidManifest.xml                              ← تسجيل النشاط
tools/harmony_ledger_check.py                                        ← فحص الشكل + تشغيل G46 محليًا
```

المانيفست الحالي للـandroidTest في الشجرة فيه نشاطات تانية؟ لو فيه، ضُمّ الـ`<activity>` من
الملف المرفق جوّاه بدل ما تستبدله.

## المتطلبات في `app/build.gradle.kts`

الموجود في الشجرة كفاية (`testInstrumentationRunner` + `androidx.test.ext:junit` +
`androidx.test:runner`). التست مش محتاج `compose-ui-test`.

## الأمر الحرفي

```bash
# ١. شغّل القياس على جهاز/محاكي متصل
./gradlew :app:connectedDebugAndroidTest \
  -Pandroid.testInstrumentationRunnerArguments.class=com.zadmuslim.app2.HarmonyProbe

# ٢. اسحب الـledger لمجلد RESULTS في الشجرة
adb pull /sdcard/Android/data/com.zadmuslim.app2/files/RESULTS/harmony_ledger.json RESULTS/

# ٣. افحص الشكل وطبّق G46 عليه قبل أي حاجة
python3 tools/harmony_ledger_check.py --ledger RESULTS/harmony_ledger.json --tree .

# ٤. البوابة
python3 tools/gates.py .
```

`applicationId` في الشجرة `com.zadmuslim.app2` (سطر ٢٥٦ في `app/build.gradle.kts`). لو اتغيّر،
غيّر مسار `adb pull`.

## اللي بيتقاس بالظبط

| الحقل | إيه هو | مصدره |
|---|---|---|
| `screens[].first_frame_ms` | من طلب عرض الشاشة لحد الإطار اللي بعده (إطارين: أول إطار ممكن يكون لسه بيعمل recomposition) | `Choreographer.postFrameCallback` ×٢ على الجهاز |
| `screens[].probe_ok` | هل `ScreenDef.probe()` رجّع نص بلا استثناء — يعني الشاشة بتقري بياناتها | نداء حقيقي على خيط الواجهة |
| `modules[].standalone_ms` | `ZpkReader.open` و`SearchNorm.norm` على خيط الاختبار لوحدهم، وسيط ٥ تشغيلات | قياس |
| `modules[].in_app_ms` | نفس النداء على خيط الواجهة والتطبيق شغّال | قياس |
| `injection` | نفس الشاشات التلاتة الأولى ونفس الموديولات، بحقنة نوم **جوه مسار التركيب** | قياس، مش رقم مكتوب |

## الحقنة: ليه جوه التركيب

الحقنة `SystemClock.sleep(320)` بتتنفذ على الخيط الرئيسي **قبل** ما الشاشة تترسم، جوه
`setContent` في نشاط المضيف. يعني الإطار بيتأخر فعلًا، والقياس بيمسك التأخير لأنه حصل في نفس
المسار اللي بيقيسه. لو الحقنة كانت بعد الإطار، كانت هتثبت إن العداد شغال ومش هتثبت إن البوابة
بتميّز زمن الرسم.

الحقنة كلها في `androidTest` — **مفيش سطر في الكود اللي بيتشحن بيتغيّر**، ومحتاجة لا debug flag
ولا تعديل في التطبيق.

## لو القياس مااشتغلش

التست بيرمي استثناء **ومبيكتبش ledger خالص**: شاشة ماجابتش إطار في ٢٠ ثانية · البيانات
ماحملتش · مفيش ملف `.pack` · الـregistry رجّع صفر شاشة. مفيش حالة بيكتب فيها أصفار —
صفر في `first_frame_ms` كان هيعدّي كـ«سريع»، وده بالظبط اللي G46 اتعملت عشانه.

## حدود لازم تعرفها (مقيسة بالكود، مش آراء)

1. **بيقسّم شاشة الشاشة، مش التنقل.** الرقم هو أول إطار لمحتوى الشاشة في نشاط مضيف، مش زمن
   الانتقال الكامل (شريط العنوان + أنيميشن التنقل + الرجوع). لو عايز الزمن من ضغطة المستخدم
   لحد أول إطار، ده بروب تاني عبر `MainActivity` و`Nav` — قول وأعمله.
2. **أرقام debug.** أي instrumentation بيشتغل على بناء debuggable، وCompose في debug أبطأ من
   الإصدار. الـledger بيسجّل `device.debuggable=true` عشان الرقم مايتقريش كرقم إصدار.
   السقف ٢٥٠ms واسع كفاية لاستيعاب الفرق، بس متقارنش الرقم ده برقم المستخدم.
3. **الضجيج.** كل شاشة بتتقاس مرة واحدة. لو الأرقام طلعت متذبذبة، الوسيط على ٣ تشغيلات لكل
   شاشة هو الحل — بيكلّف ٣× وقت (٧١ شاشة × ٣).
4. **`probe_ok=false` مش بيفشل التست.** G46 مش بتقرا الحقل ده. لو عايز شاشة بترمي في الـprobe
   تفشل القياس كله، ده سطر واحد — قول وأعمله.
5. **مش على JVM/Robolectric.** مفيش إطارات حقيقية هناك، والتست هيرمي — وده المطلوب.

## شكل الـledger

```json
{
  "schema": "zad.harmony/1",
  "measured_at": "2026-12-10T15:00:00+0200",
  "device": {"model": "...", "sdk": 34, "fingerprint": "...", "debuggable": true},
  "screens_declared": 71,
  "screens": [{"id": "tasbih", "first_frame_ms": 41.2, "probe_ok": true}],
  "modules": [{"id": "zpk", "standalone_ms": 3.1, "in_app_ms": 3.6}],
  "injection": {
    "what": "حقنة جوه مسار التركيب: نوم 320 ms …",
    "screens": [{"id": "tasbih", "first_frame_ms": 402.7, "probe_ok": true}],
    "screen_ids": ["tasbih", "..."],
    "modules": [{"id": "zpk", "standalone_ms": 44.0, "in_app_ms": 45.1}]
  }
}
```

## تحقق الشكل (اتعمل فعلًا)

على نسخة من الشجرة بلا سيملينكات، وبـledger فيه ٧١ شاشة + موديولين + حقن (**أرقام مزروعة
للتحقق من الشكل فقط، مش قياس**):

```
G46 PASS بوابة التناغم: زمن مش وجود — شاشات=71 سقف=250ms تداخل<=8ms موديولات=2 حقن(...) أوقعها: [...]
```

يعني الشكل اللي التست بيكتبه بيعدّي G46. الرقم الحقيقي لسه محتاج جهاز.
