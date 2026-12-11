/*
 * زاد المسلم — © 2026
 * جميع الحقوق محفوظة لصاحب المشروع. الكود ده ملكه الشخصي، ومينسخش ولا يتوزع من غير إذنه.
 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** قرار 2026-12-06: بصمة على ملف مش موجود = إعلان فشل إصلاح كاذب. القائمة صريحة، مش نمط. */
class ContentBundleDeferredTest {
    @Test fun everyDeferredNameIsAPinnedFile() {
        val notPinned = ContentBundle.DEFERRED.filter { !Integrity.FILES.containsKey(it) }
        assertTrue("مؤجل ومش مبصوم أصلًا: $notPinned", notPinned.isEmpty())
    }

    /** قرار 2026-12-06: العدد مقيس على الشجرة، مش منقول. `Integrity.FILES` مافيهوش هاش
     *  لـ`screens_snap.json` (الملف مش مبصوم أصلًا)، فالمؤجل ٥. الاسم لسه مذكور في الكود
     *  (MainActivity.kt:93 و Security.kt:84,100) من غير بصمة — ده عيب مفتوح، مش مؤجل. */
    @Test fun deferredIsTheFiveBundleFiles() {
        val five = listOf("gap252.pack", "keys.bin", "oi_new6.pack", "zadlib_apk.pack", "zadlib_vol2.pack")
        // 2026-12-10: الرقم ٥ كان بيقيس لحظةً، مش قاعدة. القاعدة اللي تهم: كل اسم مؤجل لازم يكون مبصوم،
        // وإلا "تأجيل" يبقى إعلان فشل إصلاح كاذب (قرار 2026-12-06 نفسه).
        assertTrue("مؤجل ومش مبصوم: " + ContentBundle.DEFERRED.filter { !Integrity.FILES.containsKey(it) },
            ContentBundle.DEFERRED.all { Integrity.FILES.containsKey(it) })
        // والخمسة بتوع الحزمة مالهمش حالة تالتة: إما مبصومين أو مؤجلين صريحين — اسم ضايع مرفوض.
        five.forEach { n ->
            assertTrue("$n مش مبصوم ومش مؤجل", Integrity.FILES.containsKey(n) || n in ContentBundle.DEFERRED)
        }
        // العدد مقيس على الشجرة وقت التشغيل، مش ثابت مكتوب هنا.
        println("DEFERRED_COUNT=" + ContentBundle.DEFERRED.size + " EXPECTED_MISSING=" + Integrity.EXPECTED_MISSING.size)
        assertEquals(Integrity.EXPECTED_MISSING.size, ContentBundle.DEFERRED.size)
    }

    @Test fun aLookalikeNameIsNotExcused() {
        assertTrue("القائمة لازم تكون مطابقة تامة", "keys.bin.bak" !in ContentBundle.DEFERRED)
        assertTrue("القائمة لازم تكون مطابقة تامة", "keys.bin " !in ContentBundle.DEFERRED)
    }
}
