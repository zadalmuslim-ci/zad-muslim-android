# الأوامر الخام — كل أمر بيثبت إيه، وإيه اللي يعتبره فشل

شغّلهم من جوه مجلد الـAPK. حط مسار الـAPK في المتغيّر `APK`.

```bash
APK=/path/to/app.apk
```

---

## ١) الـAPK ملف سليم ومش مقطوع

```bash
python3 - <<'PY'
import zipfile,sys
z=zipfile.ZipFile(sys.argv[1]); bad=z.testzip()
print("entries",len(z.infolist())); print("first_bad",bad)
PY
```
- **يثبت:** كل مدخل في الـzip سليم و CRC مطابق.
- **فشل:** أي مدخل تالف يطلع بالاسم، أو الملف ما يفتحش كـzip.

## ٢) التوقيع: v2/v3 موجود وصحيح حسابيًا

```bash
apksigner verify --verbose --print-certs "$APK"
```
- **يثبت:** التوقيع الحسابي لكل مُوقّع + بصمة الشهادة + الأنظمة المستخدمة.
- **فشل:** `DOES NOT VERIFY`، أو `Verified using v2 scheme: false` مع `v3: false`، أو شهادة `CN=Android Debug`.

## ٣) الصلاحيات

```bash
aapt2 dump permissions "$APK"
aapt2 dump badging "$APK" | grep -E "uses-permission|sdkVersion|targetSdkVersion|package"
```
- **يثبت:** قائمة الصلاحيات حرفيًا + الحزمة وSDK.
- **فشل:** وجود `android.permission.INTERNET` (أو أي صلاحية شبكة)، أو اختلاف الحزمة/الـSDK عن المتوقع.

## ٤) المكوّنات المكشوفة

```bash
aapt2 dump xmltree --file AndroidManifest.xml "$APK" | grep -B4 -A2 "exported.*=true"
```
- **يثبت:** كل مكوّن `exported=true` ومن معاه `permission`.
- **فشل:** مكوّن مكشوف بلا صلاحية ومش نشاط الإقلاع، أو `data scheme` بـ`file`/`content`، أو رابط `http`.

## ٥) cleartext والنسخ الاحتياطي

```bash
aapt2 dump xmltree --file AndroidManifest.xml "$APK" | grep -E "allowBackup|usesCleartextTraffic|networkSecurityConfig|debuggable"
```
- **يثبت:** قيم الخصائص الفعلية.
- **فشل:** `allowBackup=true` أو غيابه (الافتراضي true)، `debuggable=true`، `usesCleartextTraffic=true`، أو NSC بيسمح cleartext (يتقرأ من `res/xml`).

## ٦) قائمة المحتوى والحجم

```bash
unzip -l "$APK" | sort -k1 -n -r | head -20
unzip -l "$APK" | tail -3
```
- **يثبت:** إجمالي الحجم وأكبر ٢٠ مدخل.
- **فشل:** مفيش فشل هنا؛ رقم للمقارنة بسقف الحجم.

## ٧) المكتبات الأصلية

```bash
unzip -l "$APK" | grep "\.so$"
unzip -o "$APK" "lib/*" -d /tmp/libscan && file /tmp/libscan/lib/*/*.so
```
- **يثبت:** كل مكتبة أصلية ومعماريتها.
- **فشل:** `.so` لمعمارية غريبة، أو مكتبة غير متوقعة، أو حجم شاذ.

## ٨) صفر Zip APIs (ZipInputStream / ZipFile)

```bash
unzip -o "$APK" "classes*.dex" -d /tmp/dexscan
python3 - <<'PY'
import glob,re
for f in sorted(glob.glob('/tmp/dexscan/*.dex')):
    b=open(f,'rb').read()
    hits=[n for n in (b'Ljava/util/zip/ZipInputStream;',b'Ljava/util/zip/ZipFile;',
                      b'Ljava/util/zip/ZipOutputStream;') if n in b]
    print(f, len(b), [h.decode() for h in hits])
PY
```
- **يثبت:** النوع مش موجود في جدول نصوص الـdex (يعني الكود مش بيشاور عليه).
- **فشل:** أي واحد من التلاتة يظهر.

## ٩) صفر شبكة / WebView

```bash
python3 - <<'PY'
import glob
needles=[b'Ljava/net/HttpURLConnection;',b'Ljava/net/Socket;',b'Lokhttp3/',
         b'Landroid/webkit/WebView;',b'addJavascriptInterface']
for f in sorted(glob.glob('/tmp/dexscan/*.dex')):
    b=open(f,'rb').read()
    print(f,[n.decode() for n in needles if n in b])
PY
```
- **يثبت:** مفيش واجهات شبكة ولا WebView في الكود.
- **فشل:** أي واحد يظهر مع عدم وجود صلاحية INTERNET = كود ميت على الأقل.

## ١٠) الأصول مقابل بصماتها

```bash
python3 - <<'PY'
import zipfile,hashlib,re,sys,json
z=zipfile.ZipFile(sys.argv[1])
names=[n for n in z.namelist() if n.lower().endswith(('.txt','.json')) and ('manifest' in n.lower() or 'hash' in n.lower())]
print("manifest candidates:",names)
for n in names:
    t=z.read(n).decode('utf-8','replace')
    rows=[(m.group(1),m.group(4) if m.lastindex>=4 else m.group(2)) for m in
          re.finditer(r'([0-9a-f]{64})\s+(\d+)\s+(\d+)\s+(\S+)|([0-9a-f]{64})\s+(\S+)',t)]
    print(n,"rows",len(rows))
PY
```
- **يثبت:** عدد سطور البصمات وأسماء الملفات اللي بتغطيها.
- **فشل:** سطر بصمة لملف مش موجود، أو ملف أصل بدون سطر بصمة.

**ملاحظة:** الأمر ١٠ بيعرض المانيفست بس. التحقق الكامل (حساب sha256 لكل أصل ومقارنته) موجود في الأداة كبند I01.

---

## أوامر على جهاز (مش من هنا)

```bash
adb install -r "$APK" && adb shell am start -n <package>/.MainActivity
adb shell am start -W -n <package>/.MainActivity        # زمن أول فتح
adb shell dumpsys meminfo <package> | head -20          # الرام بعد ١٠ دقايق
adb shell du -sh /data/app/<package>*                    # الحجم بعد التثبيت
```
