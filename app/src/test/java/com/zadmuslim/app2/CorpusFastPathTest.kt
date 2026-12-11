/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Test

/** 2026-12-11: قرار تخطي هاش الـ٣٣٩ ميجا. الخمس حالات اللي بتحمي التعديل. */
class CorpusFastPathTest {
    private val pin = "da2488b15b584ee48ae676dddbce383ee3b12ff5b10c7780c926529b3b4774e4"
    private val t0 = 1_700_000_000_000L

    @Test fun unchangedFileTrustsTheStamp() {
        assertEquals(CorpusFastPath.Verdict.TRUST_STAMP,
            CorpusFastPath.verdict(pin, 339_132_509, t0, 339_132_509, t0 - 1000, pin))
    }

    @Test fun contentChangedAfterTheStampGoesToFullHash() {
        // ctime أحدث من الختم: الملف اتكتب بعد التحقق ⇒ ما ينفعش نثق، والهاش هو اللي يقرر
        assertEquals(CorpusFastPath.Verdict.FULL_HASH,
            CorpusFastPath.verdict(pin, 339_132_509, t0, 339_132_509, t0 + 1, pin))
    }

    @Test fun differentLengthGoesToFullHash() {
        assertEquals(CorpusFastPath.Verdict.FULL_HASH,
            CorpusFastPath.verdict(pin, 339_132_509, t0, 339_132_508, t0 - 1000, pin))
    }

    @Test fun packAndSidecarReplacedTogetherGoesToFullHash() {
        // أخطر حالة: الحزمة والـsidecar اتستبدلوا مع بعض، والختم مكتوب من جديد ببصمة المهاجم.
        // الختم موقّع بمفتاح الجهاز، فمين يقدر يكتبه؟ ده اللي بيتحقق منه `CorpusStamp.authentic` قبلنا.
        // اللي بتضمنه الدالة دي: حتى لو الختم مكتوب، لازم يحمل بصمة البناء نفسها.
        val attackerSha = "0".repeat(64)
        assertEquals(CorpusFastPath.Verdict.FULL_HASH,
            CorpusFastPath.verdict(attackerSha, 339_132_509, t0, 339_132_509, t0 - 1000, pin))
    }

    @Test fun missingStampGoesToFullHash() {
        assertEquals(CorpusFastPath.Verdict.FULL_HASH,
            CorpusFastPath.verdict(null, 0, 0, 339_132_509, t0, pin))
    }
}
