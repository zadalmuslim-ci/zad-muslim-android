/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

/**
 * ثوابت فهرس الموضوعات — **مولّدة، ممنوع تتكتب بالإيد.**
 *
 * المولّد: `tools/gen_topic_index_pins.py` بيقرا `app/src/main/assets/topic_index.js` ويكتب الملف ده.
 * `--check` بيرجّع ١ لو الملف متأخر عن الأصل. (٢٠٢٦-١٢-١٤: الرقم كان مكتوب بالإيد، والأصل اتغيّر مرتين
 * والثابت ما اتحركش — ٢٦٠٢٢٠ مقابل ٢٦٠٢٢٤ — فكل `load()` كان بيفشل ويقرا الملف من الأول.)
 */
object TopicIndexPins {
    const val BYTES = 260220
    const val SHA256 = "2c22f91131bdcd69ead52fac7649039a6d86c8a62a0d81069bbe69db3496948c"
}
