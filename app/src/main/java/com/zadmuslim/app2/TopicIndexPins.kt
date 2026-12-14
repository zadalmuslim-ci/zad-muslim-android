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
    const val BYTES = 260224
    const val SHA256 = "235a4c882e7b95df27509107ddbd78c2eecce3d139ad06b52f0fdaf8e1aa2d82"
}
