# © زاد المسلم · 2026
#
# R8 rules for the `ship` build (app/build.gradle.kts:177 — isMinifyEnabled = true, shrinkResources = false).
#
# ما يُحفظ هنا هو أقل قدر ممكن، وكل سطر له سبب مقيس. التطبيق **ما بيستخدمش انعكاسًا (reflection) خالص**:
# فحص الشجرة = صفر مطابقة لـ Class.forName / getMethod / getDeclaredMethod / getDeclared (grep + power_audit).
# يعني ما فيش كلاس بيتنادى بالاسم من نص، فما فيش حاجة «لازم» تتخفى من التشويش بسبب الانعكاس.
# الملف موجود لأن `proguardFiles(...)` بيسمّيه: ملف غايب = تحذير/فشل في R8.

# المكوّنات اللي النظام بينشئها بالاسم من المانيفست (MainActivity من الـlauncher intent، والمستقبلان
# والودجت من المانيفست). AGP بيولّد قواعد حفظ لهم أصلًا؛ السطور دي تأمين مضاعف رخيص، وضررها صفر:
# قاعدة keep بتزيد الحجم ومستحيل تكسر سلوكًا.
-keep class com.zadmuslim.app2.MainActivity { *; }
-keep class com.zadmuslim.app2.AlarmReceiver { *; }
-keep class com.zadmuslim.app2.BootReceiver { *; }
-keep class com.zadmuslim.app2.ZadWidget { *; }

# وحدات :core و:zpk بتتنادى مباشرة من الكود (مفيش انعكاس)، والحفظ هنا احتياط ضد إعادة تسمية رمز
# عابر للوحدات، وتكلفته بضعة كيلوبايت.
-keep class zadcore.** { *; }
-keep class zpk.** { *; }

# سطور الأخطاء في errors.log بتتقرا بالبشر: بلا LineNumberTable الرقم بيضيع ويبقى الاسم بس.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# ملاحظة: مفيش -dontwarn هنا بقصد. أي تحذير «missing class» من R8 بيتكتب ويتبعت، وأنا بضيف سببه.
# كتم تحذير بلا سبب هو بالظبط الطريقة اللي بيضيع بيها عيب حقيقي.
