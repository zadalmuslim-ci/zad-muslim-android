/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 2026-12-11: قرار تخطي هاش الـ٣٣٩ ميجا. الست حالات اللي بتحمي التعديل.
 *
 * الحالة ٣ (تعديل في نفس ثانية الختم) موجودة لأن `StructStat.st_ctime` في أندرويد ثواني بلا كسور —
 * أول نسخة من الكود ده استخدمت `st_ctime_nsec` اللي مش موجود في الـSDK، وكسرت البناء الرسمي.
 */
class CorpusFastPathTest {
    private val pin = "da2488b15b584ee48ae676dddbce383ee3b12ff5b10c7780c926529b3b4774e4"
    private val t0 = 1_700_000_000_000L

    @Test fun unchangedFileTrustsTheStamp() {
        assertEquals(CorpusFastPath.Verdict.TRUST_STAMP,
            CorpusFastPath.verdict(pin, 339_132_509, t0, 339_132_509, t0 - 5000, pin))
    }

    @Test fun contentChangedAfterTheStampGoesToFullHash() {
        assertEquals(CorpusFastPath.Verdict.FULL_HASH,
            CorpusFastPath.verdict(pin, 339_132_509, t0, 339_132_509, t0 + 1000, pin))
    }

    @Test fun changeInTheSameSecondAsTheStampGoesToFullHash() {
        // ثانية واحدة بالظبط مش كفاية: st_ctime بلا كسور، فتعديل في نفس الثانية لازم يروح للهاش الكامل.
        assertEquals(CorpusFastPath.Verdict.FULL_HASH,
            CorpusFastPath.verdict(pin, 339_132_509, t0, 339_132_509, t0, pin))
    }

    @Test fun differentLengthGoesToFullHash() {
        assertEquals(CorpusFastPath.Verdict.FULL_HASH,
            CorpusFastPath.verdict(pin, 339_132_509, t0, 339_132_508, t0 - 5000, pin))
    }

    @Test fun packAndSidecarReplacedTogetherGoesToFullHash() {
        // أخطر حالة: الحزمة والـsidecar اتستبدلوا مع بعض، والختم شايل بصمة المهاجم مش بصمة البناء.
        val attackerSha = "0".repeat(64)
        assertEquals(CorpusFastPath.Verdict.FULL_HASH,
            CorpusFastPath.verdict(attackerSha, 339_132_509, t0, 339_132_509, t0 - 5000, pin))
    }

    @Test fun missingStampGoesToFullHash() {
        assertEquals(CorpusFastPath.Verdict.FULL_HASH,
            CorpusFastPath.verdict(null, 0, 0, 339_132_509, t0, pin))
    }
}
