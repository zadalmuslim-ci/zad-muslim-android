/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

/**
 * 2026-12-11 (F11): مفتاح الجهاز اتغيّر = الحالة القديمة مش مقروءة، مش غير موجودة. بلا أندرويد، مقيس في StatePolicyTest.
 *
 * قبل كده الملف اللى مش بيتفك كان بيرجع null، وده نفسه اللى بيرجع للملف الغائب، فالتطبيق كان بيكتب فوقه
 * حالة جديدة ويقول «أول تشغيل» — ضياع صامت لكل المحفوظات بما فيها القفل. دلوقتى الحالة القديمة بتتحفظ في
 * `enc/stale/` وبتتسجل، والفرق بين «مفيش» و«مش مقروء» بقى صريح.
 */
object StatePolicy {
    enum class Outcome { FRESH, OPENED, LOST }

    fun outcome(existed: Boolean, opened: Boolean): Outcome = when {
        !existed -> Outcome.FRESH
        opened -> Outcome.OPENED
        else -> Outcome.LOST
    }
}
