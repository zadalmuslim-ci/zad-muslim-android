/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** نصوص فشل الحفظ: مكان واحد، وكل شاشة بتعرض نفس الكلام. */
class SaveNoteTest {
    @Test fun successHasNoMessage() {
        assertNull(SaveNote.of(true))
        assertNull(SaveNote.prefs(true))
    }

    @Test fun aFailedItemSaveSaysItIsNotSaved() {
        assertEquals("تعذّر الحفظ — اللي كتبته مش محفوظ على الجهاز. جرّب تاني.", SaveNote.of(false))
    }

    @Test fun aFailedPrefSaveSaysTheSettingWentBack() {
        assertEquals("تعذّر الحفظ — الإعداد رجع زي ما كان. جرّب تاني.", SaveNote.prefs(false))
    }

    @Test fun theRetryLabelIsTheButtonText() {
        assertEquals("أعد المحاولة", SaveNote.RETRY)
    }
}
