/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * أيقونة التطبيق (2026-12-11): ١١ alias في المانيفست + تبديل حقيقي عبر PackageManager.
 *
 * اللي بيتقاس:
 *  ١. كل بديل في الكتالوج له `activity-alias` باسمه في المانيفست، وكلها بتشاور على `.MainActivity`.
 *  ٢. المشغّل نفسه ما بقاش فيه intent-filter (الـalias هو اللي على شاشة التطبيقات).
 *  ٣. alias واحد بس مفعّل في المانيفست (`android:enabled="true"` مرة واحدة).
 *  ٤. الاختيار بيفعّل الـalias المطلوب ويعطّل الباقي فعليًا عند النظام — مش تخزين رقم وبس.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33, 34])
class AppIconsTest {

    private val manifest = File("src/main/AndroidManifest.xml").readText()

    @Test fun everyIconHasItsOwnAliasPointingAtTheOneActivity() {
        for (i in AppIcons.ALL) {
            assertTrue("alias ناقص: " + i.alias, manifest.contains("android:name=\".${i.alias}\""))
            assertTrue("icon ناقص: " + i.alias, manifest.contains("android:icon=\"@mipmap/ic_launcher_v${i.n}\""))
        }
        assertTrue(manifest.contains("android:name=\".${AppIcons.DEFAULT_ALIAS}\""))
        val aliases = Regex("<activity-alias").findAll(manifest).count()
        assertEquals(1 + AppIcons.ALL.size, aliases)
        assertEquals(aliases, Regex("android:targetActivity=\"\\.MainActivity\"").findAll(manifest).count())
        assertEquals("alias واحد مفعّل في المانيفست", 1, Regex("android:enabled=\"true\"").findAll(manifest).count())
    }

    @Test fun theLauncherEntryIsTheAliasNotTheActivity() {
        // النشاط الأصلي فضل exported=true (نفس سطح الأمان السابق)، واللي اتشال منه هو category LAUNCHER:
        // مش بيظهر على شاشة التطبيقات، لكنه لسه هدف الـaliases ومفعّل دايمًا.
        val activity = Regex("<activity android:name=\"\\.MainActivity\"[^>]*>").find(manifest)?.value ?: ""
        assertTrue("MainActivity لازم تفضل مفعّلة: " + activity, !activity.contains("android:enabled=\"false\""))
        val tail = manifest.substringAfter(activity, "").take(200)
        assertFalse("MainActivity مش هي اللي على شاشة التطبيقات", tail.contains("android.intent.category.LAUNCHER"))
        assertEquals("كل alias على اللانشر", 1 + AppIcons.ALL.size,
            Regex("android.intent.category.LAUNCHER").findAll(manifest).count())
    }

    @Test fun pickingAnIconEnablesExactlyThatAlias() {
        val ctx = RuntimeEnvironment.getApplication()
        KeyHolder.init(ctx); CryptoStore.init(ctx)
        try {
            assertTrue("النداء لازم ينجح", AppIcons.select(ctx, 4))
            assertEquals(4, AppIcons.current)
            assertTrue("LauncherIcon4 مفعّل", AppIcons.enabled(ctx, "LauncherIcon4"))
            assertFalse("الأصلي اتقفل", AppIcons.enabled(ctx, AppIcons.DEFAULT_ALIAS))
            assertFalse("بديل تاني اتقفل", AppIcons.enabled(ctx, "LauncherIcon7"))
            assertEquals("alias واحد مفعّل في أي وقت", 1, AppIcons.enabledCount(ctx))

            assertTrue(AppIcons.select(ctx, AppIcons.DEFAULT))
            assertTrue("الرجوع للأصلية", AppIcons.enabled(ctx, AppIcons.DEFAULT_ALIAS))
            assertEquals(1, AppIcons.enabledCount(ctx))
        } finally {
            AppIcons.forget()
        }
    }
}
