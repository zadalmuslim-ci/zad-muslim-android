/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 2026-12-11 (F18): النشاط المصدَّر كان بيورث affinity الباكدج، فمهمة تانية تقدر تنضم له
 * (task hijacking). الإصلاح سطر فى المانيفست، والبوابة هنا: لو حد شاله، التست بيحمرّ.
 */
class ManifestTaskAffinityTest {
    private val manifest = File("src/main/AndroidManifest.xml").readText()

    @Test fun theLauncherActivityDoesNotInheritThePackageAffinity() {
        val tag = Regex("<activity[^>]*android:name=\"\\.MainActivity\"[^>]*>").find(manifest)?.value
        assertNotNull("لازم يكون فيه <activity android:name=\".MainActivity\"> فى المانيفست", tag)
        assertTrue("taskAffinity فاضى مطلوب، لقيت: $tag", tag!!.contains("android:taskAffinity=\"\""))
    }

    @Test fun noComponentDeclaresAnAffinityOfItsOwn() {
        val affinities = Regex("android:taskAffinity=\"([^\"]*)\"").findAll(manifest).map { it.groupValues[1] }.toList()
        assertTrue("مفيش affinity غير فاضى: $affinities", affinities.all { it.isEmpty() })
    }
}
