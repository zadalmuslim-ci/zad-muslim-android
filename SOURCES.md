# SOURCES — مرجع الأصول الوحيد لزاد المسلم (نسخة ٢ · ١٢ ديسمبر ٢٠٢٦)

**قاعدة واحدة:** لكل أصل مرجع واحد. أي ملف مش مذكور هنا **مش مرجع**، وممنوع يدخل بناء.
كل بصمة هنا **مقيسة من الملف نفسه** النهاردة، مش منقولة من تقرير.

## أصول بتتشحن — مبصومة

| الأصل | المسار | sha256 | بايت | الدور |
|---|---|---|---|---|
| حزمة المحتوى (المرجع الحالي) | GitHub Release asset `zad_corpus.pack` على تاج `corpus-v1` | `9c7719d25ddf412fe74e85621d58eb13bf5e2e72cc3cce009975476f2d340f52` | 118,043,939 | مبنية بأمر `tools/repin.py` — 637 مدخل · `pack_audit` = كامل |
| حزمة المحتوى (المرجع الحالي) | GitHub Release asset `zad_corpus.pack` على تاج `corpus-v1` | `cd438aa49872798fcc6281db2411c25ef2c523f4b37eab0a4b077a032a8ef487` | 119,111,019 | اتجمّعت من ٦ شرائح (part00..05) على `corpus-v1` واتحقّقت هنا واترفعت كأصل واحد: ٦١٧ مدخل · البصمة دي هي اللي `CorpusImport.kt` بيثبّتها |
| فهرس المواضيع | `topic_index.js` (v16) | `45838ca5576892ce3360b2fad3a7c7ff8f1f98f18defc18bcc5c50f984825706` | 262,464 | ٣١٣ موضوعًا · ٥١٬٨٢١ موضعًا |
| نص القرآن | `app/src/main/assets/quran.js` | `6bf164744a6d1c0863e873d53d1d103fc8f9cfc5284d37f63e79f2f6fcca60a1` | 1,368,557 | نفس البصمة في ٣ شجرات |
| رياض الصالحين | `app/src/main/assets/riyad.js` | `e9a2e4e9b00d352bbf373a4f4e95597b60bac00c7b8e6a0f1b78866d1568579d` | 1,500,829 | النسخة الموثقة ١ ديسمبر · ٤٧١ بابًا · ١٨٩٦ حديثًا |
| حديث اليوم | `app/src/main/assets/daily_hadith.json` | `66e71ada33bf589b7657c5828a73ed3b7d2f0d6c6f744d9e9e16dc0f6b73c08b` | 143,487 | ١٨٠ حديثًا منسوخين حرفيًا من حزمة الحديث المشحونة (`had_bukhari.js` · `had_muslim.js`) بـ`tools/gen_daily_hadith.py` — الدرجة من تصنيف الكتاب؛ أحكام المحققين مش مشحونة ومش مستخدمة |
| الرخص | `assets/LICENSES.txt` | `3c6493161602e43498e4881ef4ebe984b1db7e5b597e46ce2e474218deab6c1f` | 320,820 | مطابق للمدخل `data/LICENSES.txt` في الحزمة |

## سياسة الترخيص (قرار المالك ١٣ ديسمبر ٢٠٢٦: «البرنامج استخدام شخصي بحت»)

- التطبيق **مش بيتوزّع ومش بيتباع**، فالرخص **غير التجارية** مقبولة: `CC BY-NC` · `CC BY-NC-SA`.
- الرخص المفتوحة مقبولة زي ما هي: `Apache` · `MIT` · `CC BY` · `CC0` · والمتون في الملك العام.
- **شرط ثابت:** الإسناد والمصدر مكتوبين جوّه التطبيق (صفحة المراجع)، والرخصة **تتقرا من المستودع** — ممنوع تخمين رخصة.
- **ممنوع** أي أصل رخصته غير واضحة أو ممنوعة صريحًا، حتى للاستخدام الشخصي.
- أي أصل جديد يتسجّل هنا ببصمته وسطر رخصته قبل ما يدخل بناء.

## أصول لسه ما اتبنتش (تتسجّل ببصمتها وقت البناء — ممنوع رقم تقديري)
- `had27.pack` — **مستني تصحيح الحديث في الريبو**.
- `mushaf_pages.pack` — مش في صندوقي.
- `zad_core.pack` — مش في صندوقي.
- `hadith_v3_assets` — مش في صندوقي.
- `APK` النهائي — بوابة «ابني».

## تعارض اتلقى واتحل
**`riyad.js` نسختين ببصمتين مختلفتين:**
- `app/src/main/assets/riyad.js` · 1,500,829 · `e9a2e4e9…` — **دي المرجع**: جوّاها ترويسة «نسخة موثقة المصدر ١ ديسمبر ٢٠٢٦ تحل محل اللقطة غير الموثقة»، وهي المطابقة لصف الكتالوج وقرار ١٠ ديسمبر.
- `openiti/riyad.js` · 1,216,782 · `013860f034f8e251328fc4d187b66a1a3edd2e9de1fc35e6c80e2a0c807f1c1f` — **مش مرجع**: لقطة قديمة بلا ترويسة مصدر. **ممنوعة في البناء.**

## ممنوع كمدخل
- `final_pack/zad_content_2.zpkg` — إصدار سابق (v2) بعد وجود v4.
- `final_pack/zad_corpus.pack.prev` و`.prev2` — نسخ استرجاع بس.
- أي `zad_corpus.pack` خارج `final_pack/` (الباك الوسيط ٢٩١ ميجا اللي فيه ١٥ مدخل نصّهم `404: Not Found`).
- أي باك مدخل نصّه جسم خطأ (`404: Not Found` أو فاضي).
- `topic_index` أقل من v16.

## ممنوع — قرارات ١٢ ديسمبر ٢٠٢٦
- **`sirk` و`sirk01..sirk20`**: stub ٣ بايت في `zad_core`. **المرجع الحقيقي `bid01..bid20`**. الكتاب اللي مالوش نص مش كتاب، فمفيش `sirk` في أي بناء.
- **`zad_content_2.zpkg`** (339,313,122 · `9137adfbf89ee4c760df99f15cbdac8dbc8bc8fc30a5a903f33ec1c38113c4e9`) — **اتمسح** ١٢ ديسمبر، ومسجّل في `CLEANUP_DELETED.tsv` والبديل `zad_content_4.zpkg`. أي نسخة تانية منه ممنوعة.

## بوابة قبل كل بناء
1. احسب sha256 لكل مدخل، وقارنه بالجدول أعلاه.
2. **ارفض** البناء لو مدخل مش مذكور، أو بصمته مختلفة.
3. **ارفض** أي باك مدخل نصّه جسم خطأ — **على امتدادات المحتوى بس** (`.pack .js .lzma .json .txt`)، وملفات الكود (`.py .kt .sh .md`) مستثناة لأنها بتذكر النص ده عشان تحرس منه.
4. سجّل البصمات المستخدمة في سجل البناء.
| كتالوج الجيل السابق | `app/src/main/assets/oi_books.json` | `50686a5a605dd1c2be57262362fd71f7f882a2831a1637980df8c484a6f31b09` | 306,346 | **٢٨٨ كتاب · فضاء مفاتيح مختلف · غير موصول بالشجرة · مرجع تاريخي** — مفاتيحه `x101`/`z144` بينما الشجرة `x0101`/`z15001`؛ صفر تطابق حرفي وصفر بعد التطبيع، وممنوع أي كود يربط بيه بالمفاتيح. مصدر الأسماء المعتمد `v7_names.tsv` |
| حزمة المحتوى (شرائح قديمة) | `zad_corpus.pack.part00..part05` + `SHA256SUMS.parts` على تاج `corpus-v1` | — | 119,111,019 (المجموع) | **اتشالت 2026-12-12**: قياس `git grep` على الشجرة والـworkflows لقى **صفر قارئ** للشرائح (الوحيد اللي كان بيسمّيها الملف ده). الپاك الموحّد `zad_corpus.pack` هو المرجع الوحيد؛ أصلين لنفس المحتوى = أصل قديم بيولّد أرقام متناقضة. |

## جدول مصادر كل كتاب (مولّد 2026-12-13 من الأجزاء المقيسة — سطر لكل كتاب)

| المفتاح | الكتاب | ملف OpenITI | الرخصة | أقسام | حروف |
|---|---|---|---|---|---|
| admuf | الأدب المفرد — نسخة OpenITI | 0256Bukhari.AdabMufrad.JK000011-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 631 | 385778 |
| ansab | الأنساب للسمعاني | 0562Samcani.Ansab.ShamAY0034668-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 5 | 5017565 |
| arbasharh | شرح الأربعين النووية | 0702IbnDaqiqCidQushayri.SharhArbacinaNawawiyya.Shamela0011244-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 87 | 115991 |
| asbab | أسباب النزول — نسخة OpenITI | 0468IbnAhmadWahidiNaysaburi.AsbabNuzul.Shamela0011314-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 86 | 503835 |
| asbahan | تاريخ أصبهان (أخبار أصبهان) لأبي نعيم | 0430AbuNucaymIsbahani.TarikhIsbahan.Shamela0001714-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 2091 | 1272260 |
| bagh | معالم التنزيل | 0510IbnMascudBaghawi.Tafsir.JK000464-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 5858 | 4390625 |
| bayan | البيان والتبيين للجاحظ | 0255Jahiz.BayanWaTabyin.ShamAY0033779-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 212 | 837351 |
| bidaya | بداية المجتهد ونهاية المقتصد | 0595IbnRushdHafid.BidayatMujtahid.JK000222-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 432 | 1568816 |
| bk110 | صحيح البخاري — نسخة OpenITI | 0256Bukhari.Sahih.JK000110-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 4060 | 3042079 |
| bk1681 | صحيح البخاري — نسخة الشاملة ١٦٨١ | 0256Bukhari.Sahih.Shamela0001681-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 12887 | 3190624 |
| buld | معجم البلدان لياقوت الحموي | 0626YaqutHamawi.MucjamBuldan.JK000129-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 589 | 5124570 |
| dalil140 | دليل الفالحين لابن علان | 1057IbnCallan.DalilFalihin.Shamela0000140-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 2368 | 3663373 |
| darm | سنن الدارمي — نسخة OpenITI | 0255CabdAllahDarimi.Sunan.JK000842-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 1397 | 865420 |
| data:الأدب المفرد | الأدب المفرد | 0256Bukhari.AdabMufrad.Shamela0012991-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 3357 | 436482 |
| data:سنن أبي داود | سنن أبي داود | 0275AbuDawudSijistani.Sunan.Shamela0117359-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 7306 | 2097172 |
| data:سنن ابن ماجه | سنن ابن ماجه | 0273IbnMaja.Sunan.Shamela0098138-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 6003 | 1493677 |
| data:سنن الترمذي | سنن الترمذي | 0279Tirmidhi.Sunan.Shia001735Vols-ara3 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 10922 | 1850639 |
| data:سنن الدارمي | سنن الدارمي | 0255CabdAllahDarimi.Sunan.Sham19Y0036114-ara5 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 1390 | 1706718 |
| data:سنن النسائي | سنن النسائي | 0303Nasai.SunanSughra.JK000130-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 2581 | 1771749 |
| data:صحيح ابن حبان | صحيح ابن حبان | 0739CalaDinIbnBalban.Ihsan.Sham19Y0001734-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 7390 | 4854087 |
| data:صحيح ابن خزيمة | صحيح ابن خزيمة | 0311IbnKhuzaymaNaysaburi.Sahih.ShamAY0031687-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 2209 | 1997773 |
| data:صحيح البخاري | صحيح البخاري | 0256Bukhari.Sahih.Shia001715Vols-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 1950 | 2910917 |
| data:صحيح مسلم | صحيح مسلم | 0261Muslim.Sahih.Shamela0001727-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 1677 | 2621933 |
| data:موطأ مالك | موطأ مالك | 0179MalikIbnAnas.Muwatta.Shamela0028107-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 761 | 1308987 |
| daud | سنن أبي داود — نسخة OpenITI | 0275AbuDawudSijistani.Sunan.JK000142-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 1913 | 1732203 |
| dimashq | تاريخ دمشق لابن عساكر | 0571IbnCasakir.TarikhDimashq.Shamela0000071-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 3472 | 42510825 |
| dshf | ديوان الإمام الشافعي | 0204Shafici.Diwan.JK007599-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 411 | 26579 |
| dthw | ديوان أبي العتاهية | 0211AbuCatahiya.Diwan.JK007579-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 1199 | 73621 |
| fb166 | فتح الباري بشرح صحيح البخاري | 0852IbnHajarCasqalani.FathBari.JK000166-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 3809 | 16589988 |
| fbari | فتح الباري شرح صحيح البخاري لابن حجر | 0852IbnHajarCasqalani.FathBari.JK000166-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 3809 | 16589988 |
| fbmq | هدي الساري مقدمة فتح الباري | 0852IbnHajarCasqalani.MuqaddimatFathBari.ShamAY0038211-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 872 | 1287327 |
| fitan | الفتن لنعيم بن حماد | 0228IbnHammadKhuzaci.Fitan.JK000025-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 78 | 566378 |
| frq | الفروق اللغوية | 0395AbuHilalCaskari.FuruqLughawiyya.Shia003912-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 4747 | 647150 |
| ghrb | غريب القرآن | 0276IbnQutaybaDinawari.GharibQuran.Shamela0003259-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 2498 | 331140 |
| hmsa | الحماسة لأبي تمام (بشرح المرزوقي) | 0421IbnMuhammadMarzuqi.SharhDiwanHamasa.JK010521-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 9796 | 1757918 |
| ibnhs | السيرة النبوية لابن هشام | 0213IbnHisham.SiraNabawiyya.Shamela0023833-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 2373 | 1445834 |
| ibnqyaclam | إعلام الموقعين عن رب العالمين | 0751IbnQayyimJawziyya.AclamMuwaqqicin.Shamela0011496-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 645 | 2402460 |
| ibnqyamthal | الأمثال في القرآن الكريم | 0751IbnQayyimJawziyya.AmthalFiQuran.JK000869-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 24 | 56943 |
| ibnqyasma | أسماء مؤلفات شيخ الإسلام ابن تيمية | 0751IbnQayyimJawziyya.AsmaMuallafatIbnTaymiya.JK000093-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 2 | 18046 |
| ibnqyasrar | أسرار الصلاة | 0751IbnQayyimJawziyya.AsrarSalat.ShamAY0034431-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 348 | 53979 |
| ibnqybadai | بدائع الفوائد | 0751IbnQayyimJawziyya.BadaicFawaid.JK000064-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 87 | 1473582 |
| ibnqydawa | الجواب الكافي لمن سأل عن الدواء الشافي (الداء والدواء) | 0751IbnQayyimJawziyya.DaWaDawa.Shamela0000158-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 118 | 389044 |
| ibnqydhimma | أحكام أهل الذمة | 0751IbnQayyimJawziyya.AhkamAhlDhimma.JK000103-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 322 | 873666 |
| ibnqyfawaid | الفوائد | 0751IbnQayyimJawziyya.Fawaid.JK000060-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 124 | 295706 |
| ibnqyfawhad | الفوائد الحديثية | 0751IbnQayyimJawziyya.FawaidHadithiyya.ShamAY0034405-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 32 | 60644 |
| ibnqyfurus | الفروسية | 0751IbnQayyimJawziyya.Furusiyya.JK000106-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 165 | 299449 |
| ibnqyfutya | فتيا في صيغة الحمد | 0751IbnQayyimJawziyya.FutyaFiSighatHamd.ShamAY0038346-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 2 | 40973 |
| ibnqyhadi | حادي الأرواح إلى بلاد الأفراح | 0751IbnQayyimJawziyya.HadiArwah.JK000083-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 77 | 543741 |
| ibnqyhamd | جواب في صيغ الحمد | 0751IbnQayyimJawziyya.JawabFiSiyaghHamd.Shamela0006841-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 45 | 21692 |
| ibnqyhashiya | حاشية ابن القيم على سنن أبي داود | 0751IbnQayyimJawziyya.HashiyaCalaSunanAbiDawud.JK000097-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 25 | 879778 |
| ibnqyhayara | هداية الحيارى في أجوبة اليهود والنصارى | 0751IbnQayyimJawziyya.HidayatHayara.ShamAY0034429-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 107 | 383108 |
| ibnqyhijratayn | طريق الهجرتين وباب السعادتين | 0751IbnQayyimJawziyya.TariqHijratayn.JK000065-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 28 | 726800 |
| ibnqyighatha | إغاثة اللهفان من مصائد الشيطان | 0751IbnQayyimJawziyya.IghathatLahfan.JK000087-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 206 | 995315 |
| ibnqyijtima | اجتماع الجيوش الإسلامية على غزو المعطلة والجهمية | 0751IbnQayyimJawziyya.IjtimacJuyush.JK000090-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 32 | 279127 |
| ibnqyikhwan | رسالة ابن القيم إلى أحد إخوانه | 0751IbnQayyimJawziyya.RisalaIlaAhadIkhwan.ShamAY0038350-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 18 | 76451 |
| ibnqyjala | جلاء الأفهام في فضل الصلاة على محمد خير الأنام | 0751IbnQayyimJawziyya.JalaAfham.JK000088-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 150 | 380630 |
| ibnqyjalila | فائدة جليلة في قواعد الأسماء الحسنى | 0751IbnQayyimJawziyya.FaidaJalila.Shamela0011329-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 27 | 23270 |
| ibnqykafiya | الكافية الشافية في الانتصار للفرقة الناجية (النونية) | 0751IbnQayyimJawziyya.KafiyaShafiya.ShamAY0034419-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 190 | 320743 |
| ibnqymadarij | مدارج السالكين بين منازل إياك نعبد وإياك نستعين | 0751IbnQayyimJawziyya.MadarijSalikin.JK000081-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 595 | 1978936 |
| ibnqymanar | المنار المنيف في الصحيح والضعيف | 0751IbnQayyimJawziyya.ManarMunif.JK000092-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 51 | 75517 |
| ibnqymiftah | مفتاح دار السعادة ومنشور ولاية العلم والإرادة | 0751IbnQayyimJawziyya.MiftahDarSacada.JK000082-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 182 | 1275187 |
| ibnqymunaf | صفات المنافقين | 0751IbnQayyimJawziyya.SifatMunafiqin.Shamela0030842-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 5 | 18147 |
| ibnqynaqd | نقد المنقول والمحك المميز بين المردود والمقبول | 0751IbnQayyimJawziyya.NaqdManqul.ShamAY0034407-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 45 | 49275 |
| ibnqyrafc | رفع اليدين في الصلاة | 0751IbnQayyimJawziyya.RafcYadaynFiSalat.ShamAY0038390-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 18 | 208183 |
| ibnqyrawda | روضة المحبين ونزهة المشتاقين | 0751IbnQayyimJawziyya.RawdatMuhibbin.JK000063-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 43 | 481866 |
| ibnqyruh | الروح في الكلام على أرواح الأموات والأحياء بالدلائل من الكتا | 0751IbnQayyimJawziyya.RuhFiKalam.JK000056-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 161 | 486258 |
| ibnqysabirin | عدة الصابرين وذخيرة الشاكرين | 0751IbnQayyimJawziyya.CuddatSabirin.JK000057-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 43 | 401609 |
| ibnqysalat | الصلاة وحكم تاركها وسياق صلاة النبي من حين كان يكبر إلى أن ي | 0751IbnQayyimJawziyya.Salat.JK000099-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 66 | 251650 |
| ibnqysamac | الكلام على مسألة السماع | 0751IbnQayyimJawziyya.KalamCalaMasalatSamac.Sham19Y0018318-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 353 | 312251 |
| ibnqysawaiq | الصواعق المرسلة على الجهمية والمعطلة | 0751IbnQayyimJawziyya.SawaciqMursala.JK000101-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 103 | 1020440 |
| ibnqyshifa | شفاء العليل في مسائل القضاء والقدر والحكمة والتعليل | 0751IbnQayyimJawziyya.ShifaCalil.ShamAY0034426-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 109 | 850905 |
| ibnqytabuk | الرسالة التبوكية زاد المهاجر إلى ربه | 0751IbnQayyimJawziyya.RisalaTabukiyya.JK000058-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 13 | 58244 |
| ibnqytafsir | تفسير القرآن الكريم (ابن القيم) | 0751IbnQayyimJawziyya.TafsirQuran.Shamela0023606-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 553 | 785924 |
| ibnqytahdhib | تهذيب سنن أبي داود | 0751IbnQayyimJawziyya.TahdhibSunanAbiDawud.ShamAY0035960-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 38 | 1003120 |
| ibnqytibb | الطب النبوي | 0751IbnQayyimJawziyya.TibbNabawi.JK000010-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 76 | 392735 |
| ibnqytibyan | التبيان في أقسام القرآن | 0751IbnQayyimJawziyya.TibyanFiAqsamQuran.ShamAY0034413-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 151 | 422312 |
| ibnqytuhfa | تحفة المودود بأحكام المولود | 0751IbnQayyimJawziyya.TuhfatMawdud.JK000095-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 145 | 257556 |
| ibnqyturuq | الطرق الحكمية في السياسة الشرعية | 0751IbnQayyimJawziyya.TuruqHukmiyya.ShamAY0034418-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 146 | 427505 |
| ibnqywabil | الوابل الصيب من الكلم الطيب | 0751IbnQayyimJawziyya.WabilSayyib.Shamela0000216-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 165 | 229206 |
| ibnqyzad | زاد المعاد في هدي خير العباد | 0751IbnQayyimJawziyya.ZadMacad.JK000105-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 1067 | 2830701 |
| icro | إعراب القرآن | 0338AbuJacfarNahhas.IcrabQuran.Shamela0023587-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 5853 | 2281655 |
| ikmal | إكمال المعلم بفوائد مسلم | 0544QadiCiyad.IkmalMuclim.Sham19Y0122406-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 1442 | 6998187 |
| iqd | العقد الفريد لابن عبد ربه | 0328IbnCabdRabbih.CiqdFarid.JK009200-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 3002 | 2892426 |
| ishaa | الإشاعة لأشراط الساعة للبرزنجي | 1103IbnCabdRasulBarzanji.Ishaca.Sham19Y0132618-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 321 | 461213 |
| ishq | السيرة النبوية لابن إسحاق (رواية يونس بن بكير) | 0151IbnIshaq.Sira.Shamela0009862-ara2 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 69 | 360306 |
| jarh | الجرح والتعديل لابن أبي حاتم | 0327IbnAbiHatimRazi.JarhWaTacdil.Shamela0002170-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 3549 | 4390213 |
| kaml | الكامل في اللغة والأدب للمبرد | 0285IbnYazidMubarrad.KamilFiLugha.ShamIbadiyya0000642-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 745 | 1017503 |
| kash | الكاشف | 0748Dhahabi.Kashif.Shamela0002171-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 7587 | 1152036 |
| kath | تفسير ابن كثير | 0774IbnKathir.TafsirQuran.JK000161-ara2 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 1904 | 7695998 |
| khtb | الخطب والمواعظ | 0224QasimIbnSallam.KhutabWaMawaciz.Shamela0026510-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 255 | 52220 |
| khuz | صحيح ابن خزيمة — نسخة OpenITI | 0311IbnKhuzaymaNaysaburi.Sahih.JK000132-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 2219 | 1551750 |
| kitsunna | كتاب السنة | 0287IbnAbiCasim.Sunna.JK000630-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 2798 | 441761 |
| lisan | لسان العرب لابن منظور | 0711IbnManzurIfriqi.LisanCarab.JK000880-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 19682 | 16878348 |
| maja | سنن ابن ماجه — نسخة OpenITI | 0273IbnMaja.Sunan.JK000141-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 1576 | 1269355 |
| miraat | مرآة الزمان في تواريخ الأعيان لسبط ابن الجوزي | 0654SibtIbnJawzi.MiratZaman.Sham19Y0023644-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 6237 | 13131087 |
| mishk | مشكاة المصابيح للخطيب التبريزي | 0741KhatibTabrizi.MishkatMasabih.JK007045-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 1020 | 1589155 |
| mqys | معجم مقاييس اللغة لابن فارس | 0395IbnFarisQazwini.MucjamMaqayis.JK008008-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 3907 | 2069859 |
| ms109 | صحيح مسلم — نسخة OpenITI | 0261Muslim.Sahih.JK000109-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 1393 | 2513799 |
| ms1727 | صحيح مسلم — نسخة الشاملة ١٧٢٧ | 0261Muslim.Sahih.ShamAY0033938-ara2 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 1604 | 2834063 |
| mtah | متن العقيدة الطحاوية | 0321Tahawi.MatnCaqida.JK000126-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 106 | 11876 |
| mtb | ديوان المتنبي (بشرح الواحدي) | 0468IbnAhmadWahidiNaysaburi.SharhDiwanMutanabbi.Shamela0000754-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 4 | 1264789 |
| mufhim | المفهم لما أشكل من تلخيص كتاب مسلم | 0656AbuCabbasAnsariQurtubi.Mufhim.Sham19Y0132524-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 1154 | 5216612 |
| muntazam | المنتظم في تاريخ الملوك والأمم لابن الجوزي | 0597IbnJawzi.Muntazam.ShamAY0034611-ara3 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 786 | 2368084 |
| mwt | الموطأ رواية يحيى الليثي | 0179MalikIbnAnas.Muwatta.JK000466-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 766 | 744142 |
| nasi | سنن النسائي — نسخة OpenITI | 0303Nasai.SunanSughra.Shamela0000829-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 8389 | 1846633 |
| nihaya | النهاية في الفتن والملاحم لابن كثير | 0774IbnKathir.NihayaFiFitan.JK009265-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 629 | 871193 |
| nuryaq | نور اليقين في سيرة سيد المرسلين | 1345IbnCafifiKhudari.NurYaqin.Shamela0023692-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 280 | 360646 |
| oib | البداية والنهاية — نسخة OpenITI | 0774IbnKathir.Bidaya.Shamela0004445-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 7108 | 11669805 |
| oih | السيرة النبوية لابن هشام — نسخة OpenITI | 0213IbnHisham.SiraNabawiyya.ShamAY0034440-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 252 | 1393409 |
| oim | مختصر سيرة الرسول ﷺ لمحمد بن عبد الوهاب | 1206IbnCabdWahhab.MukhtasarSira.Shamela0031465-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 200 | 337810 |
| oiq | قصص الأنبياء لابن كثير (نسخة OpenITI) | 0774IbnKathir.QisasAnbiya.Shamela0000932-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 65 | 923416 |
| oiu | سيرة عمر بن عبد العزيز لابن عبد الحكم | 0214IbnCabdHakamMisri.SiratCumarIbnCabdCaziz.Shamela0006656-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 222 | 146469 |
| oja | الطبقات الكبرى لابن سعد | 0230IbnSacd.TabaqatKubra.Shamela0009351-ara2 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 6577 | 4493840 |
| ojb | وفيات الأعيان لابن خلكان | 0681IbnKhallikan.WafayatAcyan.JK001318-ara2 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 124 | 3294635 |
| ojd | السيرة الحلبية (إنسان العيون) | 1044IbnBurhanDinHalabi.SiraHalabiyya.Shamela0009873-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 177 | 3338711 |
| oje | فتوح البلدان للبلاذري | 0279Baladhuri.FutuhBuldan.ShamAY0033821-ara2 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 3 | 657830 |
| ojf | تاريخ الطبري (تاريخ الرسل والملوك) | 0310Tabari.Tarikh.ShamAY0033812-ara2 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 1368 | 7450670 |
| ojh | الكامل في التاريخ لابن الأثير | 0630IbnAthirCizzDin.Kamil.Shamela0021712-ara2 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 1512 | 7526020 |
| oji | العبر في خبر من غبر للذهبي | 0748Dhahabi.CibarFiKhabar.ShamAY0033810-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 580 | 1255588 |
| ojj | تاريخ ابن خلدون (العبر والمقدمة) | 0808IbnKhaldun.Tarikh.ShamAY0033819-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 9 | 7134601 |
| ojl | الأم للشافعي | 0204Shafici.Umm.JK000147-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 1995 | 5947659 |
| ojm | مختصر القدوري | 0428AbuHusaynQuduri.Mukhtasar.Sham19Y0124336-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 119 | 219048 |
| ojn | الأحكام السلطانية للماوردي | 0450AbuHasanMawardi.AhkamSultaniyya.JK001309-ara2 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 31 | 434870 |
| ojo | بداية المبتدي للمرغيناني | 0593BurhanDinFarghaniMarghinani.Bidaya.JK000278-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 9 | 390470 |
| ojp | منهاج الطالبين للنووي | 0676Nawawi.MinhajTalibin.JK001168-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 219 | 392580 |
| ojq | مختصر خليل | 0767KhalilIbnIshaq.MukhtasarKhalil.JK000255-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 115 | 295490 |
| ojr | زاد المستقنع للحجاوي | 0968IbnAhmadAbuNajaHajjawi.ZadMustaqnic.JK000790-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 3 | 146739 |
| ojs | الطب النبوي لابن القيم | 0751IbnQayyimJawziyya.TibbNabawi.JK000010-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 76 | 392735 |
| ojt | الطب النبوي المنسوب للذهبي | 0748Dhahabi.TibbNabawi.ShamAY0033562BK1-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 101 | 201731 |
| oju | المنهل الروي في الطب النبوي لابن طولون | 0953IbnTulun.TibbNabawi.ShamAY0033561-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 159 | 338289 |
| ojv | الطب النبوي لأبي نعيم الأصبهاني | 0430AbuNucaymIsbahani.TibbNabawi.Shamela0026429-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 1594 | 287556 |
| ojw | أربعون حديثًا من كتاب الطب لأبي نعيم | 0430AbuNucaymIsbahani.ArbacunaMinTibb.Shamela0029766-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 78 | 14369 |
| ojx | طب النبي للمستغفري | 0432Mustaghfiri.TibbNabi.ShamAY0035237-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 157 | 11371 |
| ojy | كتاب الأمراض والكفارات والطب والرقيات للمقدسي | 0643DiyaDinMaqdisi.AmradWaKaffarat.Shamela0009618-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 211 | 24972 |
| ojz | أحاديث الحجامة للبوصيري | 0840ShihabDinBusiri.Hijama.ShamAY0034314-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 41 | 23778 |
| oka | الجامع لمفردات الأدوية والأغذية لابن البيطار | 0646IbnBaytarAndalusi.JamicLiMufradat.JK009278-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 430 | 2018072 |
| okb | المعتمد في الأدوية المفردة للتركماني | 0696AshrafIbnYusufTurkumani.Muctamid.ShamAY0035929-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 56 | 849039 |
| okc | المنصوري في الطب للرازي | 0313IbnZakariyyaRazi.MansuriFiTibb.ALCorpus00034-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 1242 | 564940 |
| okd | الحاوي في الطب للرازي | 0313IbnZakariyyaRazi.HawiFiTibb.JK007067-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 398 | 6020057 |
| oke | الكليات في الطب لابن رشد | 0595IbnRushdHafid.KulliyyatFiTibb.ALCorpus00021-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 81 | 681175 |
| okf | أدب الطبيب للرهاوي | 0300IshaqRuhawi.AdabTabib.GRAR000078-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 68 | 293342 |
| okg | الجواب الكافي (الداء والدواء) لابن القيم | 0751IbnQayyimJawziyya.DaWaDawa.Shamela0000158-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 118 | 389044 |
| okh | الوابل الصيب من الكلم الطيب لابن القيم | 0751IbnQayyimJawziyya.WabilSayyib.Shamela0000216-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 165 | 229206 |
| olb | السنن الكبرى للبيهقي | 0458Bayhaqi.SunanKubra.JK000484-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 4406 | 10280666 |
| olc | المستدرك على الصحيحين للحاكم | 0405HakimNaysaburi.Mustadrak.JK000467-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 609 | 4041934 |
| old | مصنف عبد الرزاق الصنعاني | 0211CabdRazzaqSancani.Musannaf.Shamela0013174-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 25445 | 4003923 |
| olf | صحيح ابن حبان بترتيب ابن بلبان (الإحسان) | 0739CalaDinIbnBalban.Ihsan.Sham19Y0001729-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 8175 | 4182628 |
| olg | الترغيب والترهيب للمنذري | 0656IbnCabdQawiMundhiri.TarghibWaTarhib.JK000080-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 63 | 2014612 |
| olh | مسند أبي داود الطيالسي | 0204AbuDawudTayalisi.Musnad.JK000470-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 566 | 806775 |
| oli | مسند الحميدي | 0219IbnZubayrHumaydi.Musnad.JK000473-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 189 | 403411 |
| olj | المنتقى لابن الجارود | 0307IbnJarudNaysaburi.Muntaqa.JK000488-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 167 | 365361 |
| olk | شرح معاني الآثار للطحاوي | 0321Tahawi.SharhMacaniAthar.JK000469-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 364 | 2808335 |
| oll | سنن الدارقطني | 0385Daraqutni.Sunan.Shamela0009771-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 6428 | 1578634 |
| olm | بلوغ المرام من أدلة الأحكام لابن حجر | 0852IbnHajarCasqalani.BulughMaram.Shamela0009111-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 1999 | 299033 |
| oln | سبل السلام شرح بلوغ المرام للصنعاني | 1182IbnIsmacilSancani.SubulSalam.JK000123-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 114 | 2336503 |
| olo | نيل الأوطار للشوكاني | 1255Shawkani.NaylAwtar.JK000165-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 1229 | 5859757 |
| olp | تاريخ اليعقوبي | 0292Yacqubi.Tarikh.Shia003468Vols-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 4561 | 1021481 |
| ols | السلوك لمعرفة دول الملوك للمقريزي | 0845Maqrizi.Suluk.JK007071-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 194 | 4544680 |
| olt | النجوم الزاهرة في ملوك مصر والقاهرة | 0874IbnTaghribirdi.NujumZahira.Shamela0011988-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 4336 | 7065691 |
| olu | المدونة الكبرى (فقه مالكي) | 0240SahnunIbnSacid.MudawwanaKubra.JK000227-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 3030 | 4618438 |
| olv | مختصر المزني (فقه شافعي) | 0264IbnYahyaMuzani.Mukhtasar.JK001504-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 51 | 867899 |
| olw | رسالة ابن أبي زيد القيرواني (فقه مالكي) | 0386IbnAbiZaydQayrawani.Risala.JK000171-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 46 | 126094 |
| olx | الكافي لابن عبد البر (فقه مالكي) | 0463IbnCabdBarr.KafiFiFiqh.JK000881-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 389 | 979593 |
| oly | المهذب للشيرازي (فقه شافعي) | 0476AbuIshaqShirazi.MuhadhdhabFiFiqh.JK000272-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 2975 | 2495737 |
| olz | اختلاف الأئمة العلماء لابن هبيرة | 0560WazirIbnHubayraShaybani.IkhtilafAimma.JK009140-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 250 | 602384 |
| oma | الهداية شرح بداية المبتدي (فقه حنفي) | 0593BurhanDinFarghaniMarghinani.HidayaFiSharhBidaya.JK000242-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 229 | 1799350 |
| omb | عمدة الفقه لابن قدامة (فقه حنبلي) | 0620IbnQudamaMaqdisi.CumdatFiqh.JK000287-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 200 | 148047 |
| omc | الكافي لابن قدامة (فقه حنبلي) | 0620IbnQudamaMaqdisi.KafiFiFiqh.JK000254-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 2684 | 2130042 |
| omd | المغني لابن قدامة (فقه حنبلي) | 0620IbnQudamaMaqdisi.Mughni.JK000154-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 2233 | 8886986 |
| ome | روضة الطالبين للنووي (فقه شافعي) | 0676Nawawi.RawdatTalibin.JK000192-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 4752 | 5599435 |
| omf | الإقناع للحجاوي (فقه حنبلي) | 0968IbnAhmadAbuNajaHajjawi.Iqnac.Shamela0007360-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 982 | 1760131 |
| omg | الشرح الكبير للدردير (فقه مالكي) | 1201AhmadDardirAbuBarakat.SharhKabir.JK000193-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 113 | 2517396 |
| omh | المحلى بالآثار لابن حزم (فقه ظاهري) | 0456IbnHazm.MuhallaBiAthar.JK000229-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 2405 | 7173063 |
| omi | المجموع شرح المهذب للنووي (فقه شافعي) | 0676Nawawi.Majmuc.JK000913-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 52 | 7354882 |
| omjsn | حاشية السندي على سنن ابن ماجه (كفاية الحاجة) | 1138IbnCabdHadiNurDinSindi.HashiyaCalaIbnMajah.Shamela0009810-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 3671 | 2662287 |
| omk | المبسوط للسرخسي (فقه حنفي) | 0483IbnAhmadSarakhsi.Mabsut.JK000266-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 801 | 12727218 |
| oml | الحاوي الكبير للماوردي (فقه شافعي) | 0450AbuHasanMawardi.HawiKabir.JK009139-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 13187 | 14903034 |
| omm | حلية الأولياء وطبقات الأصفياء | 0430AbuNucaymIsbahani.HilyatAwliya.JK000022-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 680 | 5811925 |
| omn | المعجم الكبير للطبراني | 0360Tabarani.MucjamKabir.Shamela0001733-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 28012 | 7872573 |
| omo | المعجم الأوسط للطبراني | 0360Tabarani.MucjamAwsat.Shamela0028171-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 11981 | 3538127 |
| omp | الروض الداني (المعجم الصغير) للطبراني | 0360Tabarani.MucjamSaghir.Shamela0013068-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 1393 | 498281 |
| omq | تهذيب الكمال في أسماء الرجال للمزي | 0742Mizzi.TahdhibKamal.Shamela0003722-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 11988 | 13494703 |
| omr | كليلة ودمنة لابن المقفع | 0139IbnMuqaffac.KalilaWaDimna.Shamela0026537-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 21 | 232234 |
| onaw | المنهاج شرح صحيح مسلم للنووي | 0676Nawawi.MinhajFiSharhMuslim.Shamela0001711-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 1168 | 3945998 |
| osndn | سنن النسائي بشرح السيوطي وحاشية السندي | 0911Suyuti.SharhSunanNasai.ShamAY0033910-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 1 | 1756293 |
| otuhf | تحفة الأحوذي بشرح جامع الترمذي | 1353IbnCabdRahimMubarakfuri.TuhfatAhwadhi.JK000201-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 2241 | 7112391 |
| oumd | عمدة القاري شرح صحيح البخاري للعيني | 0855BadrDinCayni.CumdatQari.Shamela0005756-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 4249 | 24698159 |
| qurt | تفسير القرطبي (الجامع لأحكام القرآن) | 0671AbuCabdAllahQurtubi.JamicLiAhkamQuran.JK000160-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 3250 | 10662532 |
| sadi | تيسير الكريم الرحمن في تفسير كلام المنان للسعدي | 1376CabdRahmanSacdi.TaysirKarimRahman.Tafsir10098-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 1871 | 2950673 |
| sham | الشمائل المحمدية للترمذي | 0279Tirmidhi.ShamailMuhammadiyya.Shamela0023647-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 479 | 150056 |
| shamjk | الشمائل المحمدية — نسخة الجليمي (نسخة مرجعية) | 0279Tirmidhi.ShamailMuhammadiyya.JK000139-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 58 | 118444 |
| tabaqat_huffaz | طبقات الحفاظ للسيوطي (ليس للذهبي) | 0911Suyuti.TabaqatHuffaz.Shamela0005823-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 1213 | 386838 |
| tabt | جامع البيان في تأويل القرآن للطبري | 0310Tabari.JamicBayan.JK000164-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 4061 | 14400263 |
| tadhkira | التذكرة بأحوال الموتى وأمور الآخرة للقرطبي | 0671AbuCabdAllahQurtubi.TadhkiraFiAhwalMawta.Shamela0021536-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 296 | 1167426 |
| tadhkirat | تذكرة الحفاظ للذهبي | 0748Dhahabi.TadhkiratHuffaz.Shamela0001583-ara2 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 1246 | 1696225 |
| taht | تهذيب التهذيب لابن حجر | 0852IbnHajarCasqalani.TahdhibTahdhib.JK000134-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 13553 | 6342800 |
| tirm | جامع الترمذي | 0279Tirmidhi.Sunan.Shamela0007895-ara2 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 8416 | 2014609 |
| tm140 | سنن الترمذي — نسخة OpenITI | 0279Tirmidhi.Sunan.JK000140-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 6247 | 1877942 |
| tqrb | تقريب التهذيب لابن حجر | 0852IbnHajarCasqalani.TaqribTahdhib.JK000121-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 12232 | 953893 |
| umdat | عمدة القاري شرح صحيح البخاري | 0855BadrDinCayni.CumdatQari.Shamela0005756-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 4249 | 24698159 |
| umm | الأم | 0204Shafici.Umm.JK000147-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 1995 | 5947659 |
| usdg | أسد الغابة | 0630IbnAthirCizzDin.UsdGhaba.Shamela0023700-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 8128 | 4786437 |
| usul | ثلاثة الأصول وأدلتها | 1206IbnCabdWahhab.ThalathatUsul.JK006872-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 5 | 13503 |
| uyun | عيون الأثر في فنون المغازي والشمائل والسير | 0734IbnSayyidNas.CuyunAthar.Shamela0023653-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 281 | 1104807 |
| wqdy | مغازي الواقدي | 0207Waqidi.Maghazi.JK009232-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 124 | 1364135 |
| x014 | تلخيص الحبير في تخريج أحاديث الرافعي الكبير | 0852IbnHajarCasqalani.TalkhisHabir.Shamela0001581-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 2747 | 1961664 |
| x016 | مجمع الزوائد ومنبع الفوائد | 0807NurDinHaythami.MajmacZawaid.Shamela0000061-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 22977 | 6506123 |
| x017 | فيض القدير شرح الجامع الصغير | 1031CabdRaufMunawi.FaydQadir.Shamela0021660-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 12731 | 8829785 |
| x018 | كنز العمال في سنن الأقوال والأفعال | 0975MuttaqiHindi.KanzCummal.Shamela0002677-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 43859 | 8330401 |
| x019 | جامع العلوم والحكم | 0795IbnRajabHanbali.JamicCulumWaHikam.Shamela0004268-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 52 | 1007941 |
| x020 | شعب الإيمان | 0458Bayhaqi.ShucabIman.Shamela0010660-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 15324 | 4869211 |
| x022 | الزهد والرقائق | 0181IbnMubarak.Zuhd.Shamela0013028-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 2119 | 714376 |
| x025 | زاد المسير في علم التفسير | 0597IbnJawzi.ZadMasir.Shamela0023619-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 3516 | 4291733 |
| x026 | فتح القدير | 1255Shawkani.FathQadir.Shamela0023623-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 2957 | 8116919 |
| x027 | روح المعاني | 1270ShihabDinAlusi.RuhMacani.Shamela0022835-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 118 | 18778732 |
| x028 | مفاتيح الغيب (التفسير الكبير) | 0606FakhrDinRazi.MafatihGhayb.Shamela0023635-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 5582 | 16156045 |
| x029 | البحر المحيط | 0745AbuHayyanGharnati.TafsirBahrMuhit.JK007053-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 3507 | 11899592 |
| x030 | أنوار التنزيل وأسرار التأويل | 0685NasirDinBaydawi.AnwarTanzil.Shamela0023588-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 4466 | 3179658 |
| x031 | مدارك التنزيل وحقائق التأويل | 0710IbnAhmadHafizDinNasafi.Tafsir.Shamela0001394-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 76 | 3025498 |
| x032 | الكشف والبيان عن تفسير القرآن | 0427AbuIshaqThaclabi.KashfWaBayan.JK000449-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 5248 | 6258217 |
| x033 | النكت والعيون (تفسير الماوردي) | 0450AbuHasanMawardi.NukatWaCuyun.Shamela0008346-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 81 | 3188860 |
| x034 | محاسن التأويل | 1332IbnMuhammadJamalDinQasimi.MahasinTawil.Shamela0023631-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 7256 | 7945882 |
| x035 | الكشاف | 0538JarAllahZamakhshari.Kashshaf.Shamela0023627-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 4461 | 4272449 |
| x036 | الإتقان في علوم القرآن | 0911Suyuti.Itqan.Shamela0011728-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 122 | 1308564 |
| x037 | البرهان في علوم القرآن | 0794BadrDinZarkashi.BurhanFiCulumQuran.Shamela0011436-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 92 | 1738672 |
| x039 | مفردات ألفاظ القرآن | 0502RaghibIsbahani.Mufradat.Shamela0023636-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 2373 | 1226454 |
| x049 | رد المحتار على الدر المختار | 1252IbnCabidinDimashqi.RaddMukhtar.Shamela0021613-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 5018 | 12785138 |
| x052 | المستصفى من علم الأصول | 0505Ghazali.Mustasfa.Shamela0005459-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 295 | 982823 |
| x053 | روضة الناظر وجنة المناظر | 0620IbnQudamaMaqdisi.RawdatNazir.Shamela0012010-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 612 | 542572 |
| x054 | مجموع فتاوى شيخ الإسلام ابن تيمية | 0728IbnTaymiyya.MajmucFatawa.Shamela0007289-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 829 | 15885383 |
| x057 | العقيدة الواسطية — نسخة OpenITI | 0728IbnTaymiyya.CaqidaWasitiyya.Shamela0022665-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 433 | 35265 |
| x058 | كتاب التوحيد وإثبات صفات الرب | 0311IbnKhuzaymaNaysaburi.Tawhid.Shamela0013011-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 698 | 468466 |
| x059 | الأسماء والصفات | 0458Bayhaqi.AsmaWaSifat.JK011293-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 2108 | 835473 |
| x060 | الشريعة | 0360AbuBakrAjurri.Sharica.Shamela0013035-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 3630 | 1239779 |
| x062 | لمعة الاعتقاد | 0620IbnQudamaMaqdisi.LumcatIctiqad.Shamela0030855-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 15 | 19704 |
| x063 | الفقه الأكبر | 0150AbuHanifa.FiqhAkbar.Shamela0006388-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 27 | 8898 |
| x064 | درء تعارض العقل والنقل | 0728IbnTaymiyya.DarTacarud.Shamela0021506-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 1136 | 3609461 |
| x066 | الوفا بأحوال المصطفى | 0597IbnJawzi.WafaBiAhwalMustafa.JK009242-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 740 | 774988 |
| x073 | الإصابة في تمييز الصحابة | 0852IbnHajarCasqalani.IsabaFiTamyiz.ShamAY0038004-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 959 | 5308538 |
| x074 | الاستيعاب في معرفة الأصحاب | 0463IbnCabdBarr.IsticabFiMacrifatAshab.Shamela0012288-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 4094 | 2071119 |
| x085 | إحياء علوم الدين | 0505Ghazali.IhyaCulumDin.JK000001-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 449 | 5143292 |
| x086 | أدب الدنيا والدين | 0450AbuHasanMawardi.AdabDunyaWaDin.Shamela0000765-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 30 | 479681 |
| x087 | عيون الأخبار | 0276IbnQutaybaDinawari.CuyunAkhbar.JK010342-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 10850 | 1209522 |
| x090 | حياة الحيوان الكبرى | 0808MuhammadDamiri.HayatHayawanKubra.Shamela0010664-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 2326 | 2347197 |
| x091 | الجامع لأخلاق الراوي وآداب السامع | 0463KhatibBaghdadi.JamicLiAkhlaqRawiWaAdabSamic.Shamela0013012-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 2296 | 709712 |
| x092 | الآداب الشرعية | 0763IbnMuflihMaqdisi.AdabSharciyya.Shamela0021582-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 511 | 1792778 |
| x093 | الصحاح تاج اللغة وصحاح العربية | 0393IbnHammadJawhari.SihahTajLugha.Shamela0023235-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 6481 | 2985358 |
| x094 | القاموس المحيط | 0817MajdDinFiruzabadi.QamusMuhit.Shamela0007283-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 728 | 3406619 |
| x095 | تاج العروس من جواهر القاموس | 1205MurtadaZabidi.TajCarus.Shamela0007030-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 13219 | 21951796 |
| x096 | تهذيب اللغة | 0370AbuMansurAzhari.TahdhibLugha.Shamela0007031-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 1569 | 7410025 |
| x097 | النهاية في غريب الحديث والأثر | 0606IbnAthirMajdDin.NihayaFiGharib.Shamela0023691-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 5089 | 2682009 |
| x098 | الآجرومية | 0723IbnAjrum.Ajrumiyya.Shamela0011371-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 26 | 10562 |
| x099 | ألفية ابن مالك مع شرح ابن عقيل | 0769IbnCaqilBahaDinMisri.SharhCalaAlfiyya.Shamela0009904-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 402 | 536815 |
| x100 | قطر الندى وبل الصدى | 0761JamalDinIbnHisham.MatnQatrNada.Shamela0011376-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 22 | 21064 |
| x101 | مغني اللبيب عن كتب الأعاريب | 0761JamalDinIbnHisham.MughniLabib.Shamela0006972-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 1375 | 800597 |
| x102 | ملحة الإعراب | 0516IbnCaliHariri.MulhatIcrab.Shamela0007840-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 62 | 19201 |
| x103 | دلائل الإعجاز | 0471CabdQahirJurjani.DalailIcjaz.Shamela0012055-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 1054 | 640220 |
| x104 | الأذكار | 0676Nawawi.Adhkar.Shamela0001956-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 1625 | 611724 |
| x108 | تحفة الأطفال | 1208SulaymanJamzuriAffandi.TuhfatAtfal.Shamela0009632-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 11 | 3510 |
| x109 | المقدمة الجزرية | 0833IbnJazari.ManzumaJazariyya.Shamela0012093-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 19 | 5856 |
| x110 | حرز الأماني ووجه التهاني (الشاطبية) | 0590IbnFirruhShatibi.HirzAmani.Shamela0007754-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 1254 | 81759 |
| x111 | طيبة النشر في القراءات العشر | 0833IbnJazari.MatnTayyibatNashr.Shamela0007795-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 1083 | 59402 |
| x113 | البيقونية في مصطلح الحديث | 1080IbnMuhammadBayquniDimashqi.ManzumaBayquniyya.Shamela0008567-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 37 | 1823 |
| z004 | المستدرك على الصحيحين | 0405HakimNaysaburi.Mustadrak.JK000467-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 609 | 4041934 |
| z043 | زاد المستقنع في اختصار المقنع | 0968IbnAhmadAbuNajaHajjawi.ZadMustaqnic.JK000790-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 3 | 146739 |
| z048 | بدائع الصنائع في ترتيب الشرائع | 0587IbnMascudCalaDinKasani.BadaicSanaic.JK000150-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 872 | 7548428 |
| z077 | وفيات الأعيان وأنباء أبناء الزمان | 0681IbnKhallikan.WafayatAcyan.JK001318-ara2 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 124 | 3294635 |
| z105 | الكلم الطيب | 0728IbnTaymiyya.KalimTayyib.Shamela0000327-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 315 | 63969 |
| z143 | الروض المربع شرح زاد المستقنع | 1051IbnYunusBuhutiHanbali.RawdMurbic.JK000190-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 282 | 801814 |
| z144 | الفصول في اختصار سيرة الرسول | 0774IbnKathir.FusulMinSira.JK000796-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 95 | 196159 |
| z145 | جوامع السيرة | 0456IbnHazm.JawamicSira.Shamela0001036-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 175 | 325960 |
| z146 | فضائل الخلفاء الراشدين | 0430AbuNucaymIsbahani.FadailKhulafaRashidin.Shamela0008237-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 455 | 113073 |
| z147 | التقريب والتيسير لمعرفة سنن البشير النذير (مصطلح الحديث) | 0676Nawawi.Taqrib.JK010178-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 376 | 95118 |
| z148 | التوابين | 0620IbnQudamaMaqdisi.Tawwabin.JK000430-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 70 | 244422 |
| z149 | بستان العارفين | 0676Nawawi.BustanCarifin.JK009329-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 20 | 91179 |
| z151 | الدعاء | 0360Tabarani.Duca.JK000675-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 364 | 792601 |
| z152 | اختلاف الحديث | 0204Shafici.IkhtilafHadith.JK000560-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 (10.5281/zenodo.17767721) · المتن ملك عام · حقوق طبعة المحقق غير مؤكدة | 77 | 267859 |

## كتب موجودة قبل دفعة 2026-12-13 — مقيسة، ومصدرها من أثر الشجرة

| المفتاح | الكتاب | ملف OpenITI | الرخصة/الأثر | أقسام | حروف |
|---|---|---|---|---|---|
| arb40 | الأربعين النووية | 0676Nawawi.ArbacunaNawawiyya.Sham19Y0147927-ara2 | OpenITI — CC BY-NC-SA 4.0 · المصدر: 0676Nawawi.ArbacunaNawawiyya.Sham19Y0147927-ara2 | 66 | 29862 |
| bidayan | البداية والنهاية | 0774IbnKathir.Bidaya.Shamela0004445-ara1 | OpenITI — CC BY-NC-SA 4.0 · المصدر: 0774IbnKathir.Bidaya.Shamela0004445-ara1 | 3870 | 11683044 |
| dalayl | دلائل النبوة للبيهقي | 0458Bayhaqi.DalailNubuwwa.JK006838-ara1 | المؤلف (ت 458هـ) والنص في الملك العام؛ الملف: 0458Bayhaqi.DalailNubuwwa.JK006838-ara1؛ النص الرقمي من مشروع OpenITI (الإ | 759 | 4283826 |
| fathmajid | فتح المجيد شرح كتاب التوحيد | 1285IbnHasanAlShaykh.FathMajid.Shamela0002386-ara1 | OpenITI — CC BY-NC-SA 4.0 · المصدر: 1285IbnHasanAlShaykh.FathMajid.Shamela0002386-ara1 | 67 | 651441 |
| fmughith | فتح المغيث بشرح الفية الحديث للعراقي | 0902Sakhawi.FathMughith.Shamela0005963-ara1 | OpenITI — CC BY-NC-SA 4.0 · المصدر: 0902Sakhawi.FathMughith.Shamela0005963-ara1 | 938 | 1570656 |
| ihkam | الإحكام في أصول الأحكام | 0456IbnHazm.IhkamFiUsulAhkam.JK000122-ara1 | OpenITI — CC BY-NC-SA 4.0 · المصدر: 0456IbnHazm.IhkamFiUsulAhkam.JK000122-ara1 | 158 | 2046833 |
| majmuc | كتب ورسائل وفتاوى شيخ الإسلام ابن تيمية | 0728IbnTaymiyya.MajmucFatawa.JK000381-ara1 | OpenITI — CC BY-NC-SA 4.0 · المصدر: 0728IbnTaymiyya.MajmucFatawa.JK000381-ara1 | 5683 | 15408155 |
| masabih | مصابيح السنة | 0510IbnMascudBaghawi.MasabihSunna.Sham19Y0014119-ara1 | OpenITI — CC BY-NC-SA 4.0 · المصدر: 0510IbnMascudBaghawi.MasabihSunna.Sham19Y0014119-ara1 | 325 | 1048102 |
| misbah | المصباح المنير في غريب الشرح الكبير للرافعي | 0770IbnMuhammadFayyumiHamawi.MisbahMunir.JK001451-ara1 | OpenITI — CC BY-NC-SA 4.0 · المصدر: 0770IbnMuhammadFayyumiHamawi.MisbahMunir.JK001451-ara1 | 33 | 1262138 |
| mizan | ميزان الاعتدال في نقد الرجال للذهبي | 0748Dhahabi.MizanIctidal.Shamela0001692-ara3 | الذهبي (ت 748هـ) والنص في الملك العام؛ الملف: 0748Dhahabi.MizanIctidal.Shamela0001692-ara3؛ النص الرقمي من مشروع OpenITI | 28919 | 2951296 |
| mukhtar | مختار الصحاح | 0666IbnAbiBakrZaynDinRazi.MukhtarSihah.JK000107-ara1 | OpenITI — CC BY-NC-SA 4.0 · المصدر: 0666IbnAbiBakrZaynDinRazi.MukhtarSihah.JK000107-ara1 | 24 | 833508 |
| muwafaqat | الموافقات | 0790IbnMusaGharnatiShatibi.Muwafaqat.JK000279-ara1 | OpenITI — CC BY-NC-SA 4.0 · المصدر: 0790IbnMusaGharnatiShatibi.Muwafaqat.JK000279-ara1 | 468 | 1442461 |
| nihayatsul | النهاية في الفتن والملاحم | 0774IbnKathir.NihayaFiFitan.JK009265-ara1 | ابن كثير (ت 774هـ) والنص في الملك العام؛ الملف: 0774IbnKathir.NihayaFiFitan.JK009265-ara1؛ النص الرقمي من مشروع OpenITI  | 630 | 870913 |
| nuzha | نزهة النظر في توضيح نخبة الفكر في مصطلح أهل الأثر | 0852IbnHajarCasqalani.NuzhatNazar.Shamela0001565-ara1 | OpenITI — CC BY-NC-SA 4.0 · المصدر: 0852IbnHajarCasqalani.NuzhatNazar.Shamela0001565-ara1 | 84 | 100228 |
| oir_hilal | سيرة بني هلال | غير مسجل — محتاج تثبيت | شوقي عبد الحكيم (ت ١٤٢٣هـ) — مؤسسة هنداوي؛ النص الرقمي من مشروع OpenITI (الإصدار 2025.1.9)؛ الرخصة كما أقرّتها ترويسة مل | 21 | 157402 |
| oir_tabacina | سيرة الملوك التَّبَاعِنَة | غير مسجل — محتاج تثبيت | شوقي عبد الحكيم (ت ١٤٢٣هـ) — مؤسسة هنداوي؛ النص الرقمي من مشروع OpenITI (الإصدار 2025.1.9)؛ الرخصة كما أقرّتها ترويسة مل | 32 | 294133 |
| ojc | سير أعلام النبلاء للذهبي | 0748Dhahabi.SiyarAclamNubala.Sham30K0010906-ara1 | المؤلف: الذهبي (ت ٧٤٨هـ)، والنص الأصلي في الملك العام. الملف: 0748Dhahabi.SiyarAclamNubala.Sham30K0010906-ara1. النص الر | 25358 | 17864416 |
| ojg | مروج الذهب ومعادن الجوهر للمسعودي | 0346Mascudi.MurujDhahab.JK010344-ara1 | المؤلف: المسعودي (ت ٣٤٦هـ)، والنص الأصلي في الملك العام. الملف: 0346Mascudi.MurujDhahab.JK010344-ara1. النص الرقمي من مش | 7192 | 2005489 |
| ojk | تاريخ الخلفاء للسيوطي | 0911Suyuti.TarikhKhulafa.ShamAY0033820-ara1 | المؤلف: السيوطي (ت ٩١١هـ)، والنص الأصلي في الملك العام. الملف: 0911Suyuti.TarikhKhulafa.ShamAY0033820-ara1. النص الرقمي  | 3899 | 687960 |
| ola | مسند الإمام أحمد بن حنبل | 0241IbnHanbal.Musnad.ShamAY0033964-ara2 | المؤلف: أحمد بن حنبل (ت 241 هـ)، والنص الأصلي في الملك العام. الملف: 0241IbnHanbal.Musnad.ShamAY0033964-ara2. النص الرقم | 28518 | 8743705 |
| ole | مصنف ابن أبي شيبة | 0235IbnAbiShayba.Musannaf.Shamela0009944-ara1 | المؤلف: ابن أبي شيبة (ت 235 هـ)، والنص الأصلي في الملك العام. الملف: 0235IbnAbiShayba.Musannaf.Shamela0009944-ara1. النص | 45785 | 6253332 |
| olq | تاريخ بغداد للخطيب البغدادي | 0463KhatibBaghdadi.TarikhBaghdad.Shamela0000736-ara2 | المؤلف: الخطيب البغدادي (ت 463 هـ)، والنص الأصلي في الملك العام. الملف: 0463KhatibBaghdadi.TarikhBaghdad.Shamela0000736- | 45904 | 9723666 |
| olr | تاريخ الإسلام ووفيات المشاهير والأعلام للذهبي | 0748Dhahabi.TarikhIslam.Sham30K0004263-ara1 | المؤلف: الذهبي (ت 748 هـ)، والنص الأصلي في الملك العام. الملف: 0748Dhahabi.TarikhIslam.Sham30K0004263-ara1. النص الرقمي  | 33866 | 18517924 |
| rwdat | روضة الناظر وجنة المناظر | 0620IbnQudamaMaqdisi.RawdatNazir.JK000156-ara1 | OpenITI — CC BY-NC-SA 4.0 · المصدر: 0620IbnQudamaMaqdisi.RawdatNazir.JK000156-ara1 | 374 | 364943 |
| shifa | الشفا بتعريف حقوق المصطفى | 0544QadiCiyad.Shifa.Masaha002067Vols-ara1 | المؤلف (ت 544هـ) والنص في الملك العام؛ الملف: 0544QadiCiyad.Shifa.Masaha002067Vols-ara1؛ النص الرقمي من مشروع OpenITI (ا | 198 | 1564197 |
| tadrib | تدريب الراوي | 0911Suyuti.TadribRawi.JK000138-ara1 | OpenITI — CC BY-NC-SA 4.0 · المصدر: 0911Suyuti.TadribRawi.JK000138-ara1 | 76 | 817196 |
| z150 | الزهد الكبير | 0458Bayhaqi.ZuhdKabir.Shamela0013025-ara1 | الزهد الكبير - البيهقي (ت 458هـ) والنص في الملك العام؛ الملف: 0458Bayhaqi.ZuhdKabir.Shamela0013025-ara1؛ النص الرقمي من  | 1321 | 295540 |
| z153 | صفة الصفوة | 0597IbnJawzi.SifatSafwa.JK000067-ara2 | صفة الصفوة - ابن الجوزي (ت 597هـ) والنص في الملك العام؛ الملف: 0597IbnJawzi.SifatSafwa.JK000067-ara2؛ النص الرقمي من مشر | 9377 | 1602229 |
| sadi | تيسير الكريم الرحمن في تفسير كلام المنان | 1376CabdRahmanSacdi.TaysirKarimRahman.Tafsir10098-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 · المؤلف ت ١٩٥٦ ⇒ ملك عام · نسخة ناقصة | 1870 | 2940550 |
| miraat | مرآة الزمان في تواريخ الأعيان لسبط ابن الجوزي | 0654SibtIbnJawzi.MiratZaman.Sham19Y0023644-ara1 | CC BY-NC-SA 4.0 — OpenITI 2025.1.9 · ناقص ~٣٪ (MISSING_SECTIONS) | 6237 | 13131087 |
| oiz | الزير سالم (سيرة شعبية) | ويكي مصدر: الزير سالم | CC BY-SA 4.0 — ويكي مصدر · الأجزاء ١–٣ كاملة ومقتطفات ٤/٦/٧/٩ | 5 | 229448 |
