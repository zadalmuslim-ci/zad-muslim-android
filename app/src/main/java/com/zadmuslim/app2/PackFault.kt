/*
 * زاد المسلم — © 2026
 * جميع الحقوق محفوظة لصاحب المشروع. الكود ده ملكه الشخصي، ومينسخش ولا يتوزع من غير إذنه.
 */
package com.zadmuslim.app2

/**
 * Level: PackFault. سبب فشل الباك بيتحدد من نوع الاستثناء، مش من رسالة عامة.
 *
 * قبل كده مسارات الباك التلاتة كانت بتعدي على `orNull` (KBank.kt)، واللى بيمسك `Exception` ويبلّغ
 * «kbank.search / تعذّر البحث»: مفتاح ناقص، ومانيفست مقطوع، وشريحة مضروبة كانوا بيوصلوا للمستخدم
 * وللسجل بنفس الكلام. دلوقتي كل نوع له سطر، والسجل بيسمّي النوع من غير ما يقرا الرسالة.
 */
object PackFault {
    /** الباك سليم والمفتاح مش موجود: مش تلف، ومش لازم المستخدم يعيد التثبيت. */
    const val NO_KEY = "المفتاح مش متاح على الجهاز — المحتوى مقفول والملف سليم"
    const val MANIFEST = "مرجع الباك (المانيفست) مش مطابق — المحتوى مقفول"
    const val OUT_OF_RANGE = "الباك فيه مدى أكبر من اللى التطبيق يقدر يقراه"
    const val SEALED = "المحتوى مش بيفتح: المفتاح مش بتاعه أو بايتات الشريحة اتغيّرت"
    const val CORRUPT = "ملف الباك تالف"
    /** 2026-12-11 (V5): الحزمة سليمة، بس فيها كتاب أكبر من ذاكرة الجهاز — سطر يفرّق عن «تالف». */
    const val TOO_LARGE = "الحزمة فيها كتاب أكبر من ذاكرة الجهاز — التطبيق بيقفله ويفتح الباقى"
    const val UNKNOWN = "تعذّر فتح المحتوى"

    /** سطر المستخدم للنوع ده، أو null لو الخطأ مش بتاع الباك. */
    fun of(e: Throwable): String? = when (e) {
        is zpk.ZpkNoKeyException -> NO_KEY
        is zpk.ZpkManifestException -> MANIFEST
        is zpk.ZpkRangeException -> OUT_OF_RANGE
        is zpk.ZpkTooLargeException -> TOO_LARGE
        is zpk.ZpkSealException -> SEALED
        is zpk.ZpkCorruptException -> CORRUPT
        else -> null
    }

    /** تاج ثابت للسجل: بلاغ واحد يبقى فيه النوع من غير تحليل الرسالة. */
    fun tag(e: Throwable): String = when (e) {
        is zpk.ZpkNoKeyException -> "no-key"
        is zpk.ZpkManifestException -> "manifest"
        is zpk.ZpkRangeException -> "range"
        is zpk.ZpkTooLargeException -> "too-large"
        is zpk.ZpkSealException -> "seal"
        is zpk.ZpkCorruptException -> "corrupt"
        else -> "other"
    }
}
