/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

/**
 * خريطة السورة — شاشة **من بيانات** (Compose)، مش صورة (قرار 2026-12-12).
 *
 * السبب: التكبير واللمس والـsemantics والنص العربي كلهم مستحيلين من صورة، والدوسة على موضوع
 * لازم تنفّذ `Nav.go("mushaf", page)` على الآية الصح.
 *
 * **أربع قواعد من المالك، وكلها مقيسة في `SurahMapTest`:**
 * ١. `block.title = null` = **فاصل بلا عنوان**. ممنوع نكتب عنوان أول موضوع مكانه (كان بيطلع عنوانين ورا بعض).
 * ٢. `sunnah` ممكن يكون `null`، ولو `ref` فاضي السطر **مش موجود** — مش سطر فاضي.
 * ٣. نص التفسير **معاينة مقتطفة** من طبعة OpenITI، مش التفسير الكامل. بيتعرض بعلامة صريحة،
 *    والكامل بييجي من كوربس التطبيق.
 * ٤. الدوسة بتفتح على `src_ayah` — الآية اللي العنوان اتنسخ منها — مش على `range[0]`.
 * ٥. `asbab` (أسباب النزول، الواحدي): الحقل بيتعرض بس لما يكون فيه **نص الآية** من المصحف
 *    وكلام الواحدي معاه. مفيش سبب نزول = مفيش سطر، ومفيش سطر فاضي.
 *
 * **الحركة (طلب المالك 2026-12-12):** كل الأرقام من [ZadMotion] و[ZadMotion.delayFor] و[ZadMotion.ENTER_MS]،
 * مفيش مدة مكتوبة بالإيد هنا. الكروت بتدخل متتابعة، واللي بره [MotionSpec.ENTER_BATCH] بيظهر ساكن،
 * وكل حاجة بتتوقف لما النظام يطلب تقليل الحركة ([MotionSpec.reduceMotion]).
 */
object SurahMap {

    /**
     * السور المشحونة: **١١٤ سورة** في `assets/surah_maps/` (2026-12-12).
     * `has()` بتفضل موجودة عن قصد: لو خريطة سورة سقطت يومًا، الزرار يختفي — مش يقول «مفيش خريطة».
     */
    private const val DIR = "surah_maps"
    private val SHIPPED: Set<Int> = (1..114).toSet()

    /** مستويات `verify` اللي مقتطفها متحقق. `loose` مش منهم — بيتعرض إحالة بس. */
    private val TAFSIR_VERIFIED: Set<String> = setOf("full", "strict")

    /**
     * القيم المعرّفة لـ`verify` (قرار ٠٧:٤٩): full/strict = المقتطف متحقق · loose = إحالة بلا مقتطف.
     * 2026-12-14: أي قيمة برّا التلاتة، أو حقل غايب، كانت بتعدّي بصمت كـ«مش متحقق» — فغلطة كتابة
     * بتتحوّل تصنيف محتوى من غير ما حد يشوفها. المقيس على الـ١١٤ ملف المشحونة: strict 1,828 · full 409 ·
     * loose 170 · بلا حقل 114. اللي برّا التلاتة بيتسجّل باسمه.
     */
    private val VERIFY_LEVELS: Set<String> = setOf("full", "strict", "loose")

    // `Locale.ROOT` مقصود: بـlocale عربي `%03d` بيطلع أرقامًا عربية-هندية (٠٠١) والملف مش هيتلاقى.
    private fun fileName(surah: Int): String =
        java.lang.String.format(java.util.Locale.ROOT, "%s/surah_map_%03d.json", DIR, surah)

    /**
     * سبب نزول واحد. `quote` **نص الآية من المصحف** (مش رسم الكتاب)، و`text` كلام الواحدي.
     * الاتنين لازم يكونوا موجودين، وإلا المدخل بيتشال من القايمة قبل العرض.
     */
    class Asbab(val span: String, val quote: String, val text: String)

    class Topic(
        val id: String,
        val title: String,
        val srcAyah: Int,
        val from: Int,
        val to: Int,
        val tafsirBookAr: String,
        val tafsirSpan: String,
        val tafsirText: String,
        /** `verify` = full/strict ⇒ المقتطف متحقق. `loose` ⇒ إحالة بلا مقتطف (قرار ٠٧:٤٩). */
        val tafsirVerified: Boolean,
        /** `null` لما `ref` فاضي أو `sunnah` مش موجود — السطر بيتخفي، مش بيتعرض فاضي. */
        val sunnahRef: String?,
        /** أسباب النزول لنطاق الموضوع. فاضية = مفيش سطر خالص. */
        val asbab: List<Asbab>,
    )

    class Block(val id: String, val title: String?, val from: Int, val to: Int, val topics: List<Topic>)

    class Surah(
        val number: Int,
        val name: String,
        val ayahCount: Int,
        val revelation: String,
        val blocks: List<Block>,
    )

    fun has(surah: Int): Boolean = surah in SHIPPED

    fun load(surah: Int): Surah? {
        if (surah !in SHIPPED) return null
        val file = fileName(surah)
        return Guard.safe("surah-map-$surah", null as Surah?) {
            DataStore.txtG(file)?.let { parse(it) }
        }
    }

    /** قارئ نقي: نص JSON ← كائن. بلا أندرويد وبلا ملفات، عشان يتقاس بتست عادي. */
    fun parse(json: String): Surah {
        val o = JSONObject(json)
        val out = ArrayList<Block>()
        val bs = o.optJSONArray("blocks") ?: JSONArray()
        for (i in 0 until bs.length()) {
            val b = bs.optJSONObject(i) ?: continue
            val br = b.optJSONArray("range")
            val topics = ArrayList<Topic>()
            val ts = b.optJSONArray("topics") ?: JSONArray()
            for (j in 0 until ts.length()) {
                val t = ts.optJSONObject(j) ?: continue
                val tr = t.optJSONArray("range")
                val tf = t.optJSONObject("tafsir")
                val sn = t.optJSONObject("sunnah")
                val ab = t.optJSONArray("asbab")
                val asbab = ArrayList<Asbab>()
                if (ab != null) {
                    for (k in 0 until ab.length()) {
                        val a = ab.optJSONObject(k) ?: continue
                        val quote = a.optString("quote").trim()
                        val txt = a.optString("text").trim()
                        // القاعدة ٥: نص الآية وكلام الواحدي الاتنين شرط — مفيش مدخل نصّه ناقص.
                        if (quote.isEmpty() || txt.isEmpty()) continue
                        asbab.add(Asbab(a.optString("span").trim(), quote, txt))
                    }
                }
                val rawVerify = t.optString("verify")
                if (rawVerify !in VERIFY_LEVELS) ErrLog.log(
                    "SURAHMAP",
                    "verify='" + rawVerify + "' مش من " + VERIFY_LEVELS.joinToString("/") +
                        " — بيتحسب غير متحقق (سورة " + o.optInt("surah") + " · موضوع " + t.optString("id") + ")",
                )
                val ref = if (sn == null || sn.isNull("ref")) "" else sn.optString("ref")
                topics.add(
                    Topic(
                        id = t.optString("id"),
                        title = t.optString("title"),
                        // القاعدة ٤: `src_ayah` هو مفتاح الدوسة.
                        srcAyah = t.optInt("src_ayah", tr?.optInt(0) ?: 1),
                        from = tr?.optInt(0) ?: 0,
                        to = tr?.optInt(1) ?: 0,
                        tafsirBookAr = if (tf == null) "" else tf.optString("book_ar"),
                        tafsirSpan = if (tf == null) "" else tf.optString("span"),
                        tafsirText = if (tf == null) "" else tf.optString("text"),
                        tafsirVerified = t.optString("verify") in TAFSIR_VERIFIED,
                        // القاعدة ٢: فاضي = مش موجود.
                        sunnahRef = ref.ifBlank { null },
                        asbab = asbab,
                    ),
                )
            }
            // القاعدة ١: `null` فاصل بلا عنوان — وممنوع نستعير عنوان أول موضوع.
            val title = if (b.isNull("title")) null else b.optString("title").ifBlank { null }
            out.add(Block(b.optString("id"), title, br?.optInt(0) ?: 0, br?.optInt(1) ?: 0, topics))
        }
        return Surah(
            number = o.optInt("surah"),
            name = o.optString("name"),
            ayahCount = o.optInt("ayah_count"),
            revelation = o.optString("revelation"),
            blocks = out,
        )
    }
}

/** خريطة السورة: محاور، وكل محور كروت مواضيعه، والدوسة تفتح المصحف على `src_ayah`. */
@Composable
fun SurahMapScreen(surah: Int) {
    val d = ZadIdentity.current
    val p = zadPalette(d)
    val map = SurahMap.load(surah)
    val topics = map?.blocks?.sumOf { it.topics.size } ?: 0
    val scope = rememberCoroutineScope()
    var order = 0

    LazyColumn(
        Modifier.fillMaxSize().testTag("surahmap_screen"),
        contentPadding = PaddingValues(bottom = dockReserve()),
    ) {
        item(key = "title") {
            ZadLargeTitle(
                map?.name ?: "خريطة السورة",
                d,
                p,
                tag = "surahmap_title",
                sub = if (map == null) "الخريطة مش متاحة"
                else "${map.ayahCount} آية · ${map.revelation} · ${map.blocks.size} محور · $topics موضوع",
                subTag = "surahmap_meta",
            )
        }
        if (map == null) {
            item(key = "empty") {
                Text(
                    "مفيش خريطة لهذه السورة في النسخة دي.",
                    color = p.inkMuted,
                    fontSize = spx(ScreenTokens.SEARCH_RESULT_SP),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = dpx(ZadIdentity.space(6)), vertical = dpx(ZadIdentity.space(4)))
                        .testTag("surahmap_empty"),
                )
            }
        } else {
            map.blocks.forEachIndexed { bi, block ->
                item(key = "b$bi") {
                    Column(Modifier.fillMaxWidth().padding(horizontal = dpx(ZadIdentity.space(6)), vertical = dpx(ZadIdentity.space(3)))) {
                        if (block.title != null) {
                            // عنوان المحور: الدور مش توكن — `Role.TITLE` بيوصف وظيفة (عنوان) مش رقم.
                            // سقف الدور ١٨–٢٠ حسب الاتجاه، يعني نفس حجم ١٩ اللي كان مكتوب بالإيد.
                            ZadType(
                                block.title,
                                ZadIdentity.Role.TITLE,
                                d,
                                p.ink,
                                tag = "surahmap_block_$bi",
                            )
                            Text(
                                "الآيات ${block.from}–${block.to}",
                                color = p.inkMuted,
                                fontSize = spx(DesignTokens.MIN_TEXT_SP.toFloat()),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        } else {
                            // القاعدة ١: فاصل بلا عنوان — خط رفيع، وصفر نص.
                            Spacer(Modifier.fillMaxWidth().height(dpx(DesignTokens.HAIRLINE_DP)).padding(top = dpx(ZadIdentity.space(4))))
                        }
                        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                            // خط المسار: بيترسم من فوق لتحت مرة واحدة مع أول دخول، ومايتكررش مع التمرير
                            // (الـitem بيتركّب مرة واحدة، والـAnimatable محفوظ بـremember).
                            val rail = remember { Animatable(0f) }
                            // 2026-12-13: رسم خط المسار حركة دخول — بيبقى فوري لما الحركة مقفولة.
                            val reduce = MotionSpec.LocalReduceMotion.current
                            LaunchedEffect(Unit) {
                                rail.animateTo(1f, MotionSpec.motionSpec(reduce, tween(ZadMotion.ENTER_MS, easing = ZadMotion.EASING)))
                            }
                            Box(
                                Modifier
                                    // ⚠️ `space(0)` = **٢dp** مش صفر: `SPACE = [2,4,6,8,12,16,20,24,32,40,48]`.
                                    // الاسم بيقول «الخطوة صفر»، والقيمة ٢ — متقراهاش صفر (2026-12-12).
                                    .width(dpx(ZadIdentity.space(0)))
                                    .fillMaxHeight()
                                    .graphicsLayer {
                                        scaleY = rail.value
                                        transformOrigin = TransformOrigin(0.5f, 0f)
                                    }
                                    .background(p.primary.copy(alpha = 0.35f))
                                    .testTag("surahmap_rail_$bi"),
                            )
                            Column(Modifier.fillMaxWidth().padding(start = dpx(ZadIdentity.space(4)))) {
                                block.topics.forEachIndexed { ti, t ->
                                    val gi = order++
                                    Column(
                                        Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = dpx(ZadIdentity.space(2)))
                                            // الحركة: التتابع والمسافة والمدة من التوكنز، ومفيش حركة بره الدفعة.
                                            .zadEnter(gi)
                                            .testTag("surahmap_topic_${bi}_$ti")
                                            // 2026-12-14: كان هنا `testTag("surahmap_open")` تاني على نفس العقدة،
                                            // والتاني بيكسب ⇒ كل المواضيع بتتسمّى باسم واحد والعداد بيمسكهم «ميت».
                                            .zadClickable {
                                                scope.launch {
                                                    delay(ZadMotion.DUR_FAST_MS.toLong())
                                                    Nav.go(
                                                        "mushaf",
                                                        zadcore.Mushaf.pageOfAyah(Data.quran, Data.pages, surah, t.srcAyah),
                                                    )
                                                }
                                            },
                                    ) {
                                        Text(
                                            t.title,
                                            color = p.ink,
                                            fontSize = spx(ScreenTokens.SEARCH_RESULT_SP),
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.fillMaxWidth(),
                                        )
                                        Text(
                                            "الآيات ${t.from}–${t.to} · من الآية ${t.srcAyah}",
                                            color = p.primary,
                                            fontSize = spx(DesignTokens.MIN_TEXT_SP.toFloat()),
                                            modifier = Modifier.fillMaxWidth().testTag("surahmap_range_${bi}_$ti"),
                                        )
                                        // القاعدة ٢: السطر بيتخفي لما `ref` فاضي.
                                        if (t.sunnahRef != null) {
                                            Text(
                                                t.sunnahRef,
                                                color = p.inkMuted,
                                                fontSize = spx(ScreenTokens.SEARCH_LABEL_SP),
                                                modifier = Modifier.fillMaxWidth()
                                                    .testTag("surahmap_sunnah_${bi}_$ti"),
                                            )
                                        }
                                        // القاعدة ٥: سبب النزول — نص الآية من المصحف، وكلام الواحدي تحته.
                                        t.asbab.forEachIndexed { ai, ab ->
                                            Text(
                                                "سبب النزول — ${ab.span} · الواحدي",
                                                color = p.primary,
                                                fontSize = spx(DesignTokens.MIN_TEXT_SP.toFloat()),
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.fillMaxWidth()
                                                    .padding(top = dpx(ZadIdentity.space(2)))
                                                    .testTag("surahmap_asbab_label_${bi}_${ti}_$ai"),
                                            )
                                            Text(
                                                "﴿${ab.quote}﴾",
                                                color = p.ink,
                                                fontSize = spx(ScreenTokens.CMP_TITLE_SP),
                                                modifier = Modifier.fillMaxWidth()
                                                    .testTag("surahmap_asbab_quote_${bi}_${ti}_$ai"),
                                            )
                                            Text(
                                                ab.text,
                                                color = p.inkMuted,
                                                fontSize = spx(ScreenTokens.SEARCH_LABEL_SP),
                                                maxLines = 4,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.fillMaxWidth()
                                                    .testTag("surahmap_asbab_text_${bi}_${ti}_$ai"),
                                            )
                                        }
                                        if (!t.tafsirVerified && t.tafsirBookAr.isNotEmpty()) {
                                            Text(
                                                "مقتطف مش متحقق — راجعه في ${t.tafsirBookAr} عند ${t.tafsirSpan}",
                                                color = p.inkMuted,
                                                fontSize = spx(ScreenTokens.SEARCH_HINT_SP),
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.fillMaxWidth()
                                                    .testTag("surahmap_tafsir_ref_${bi}_$ti")
                                                    .testTag("surahmap_library").zadClickable { Nav.go("library", 1) },
                                            )
                                        } else if (t.tafsirVerified && t.tafsirText.isNotEmpty()) {
                                            // القاعدة ٣: المعاينة معلَّمة إنها مقتطفة — مش التفسير الكامل.
                                            Text(
                                                "مقتطف متحقق من ${t.tafsirBookAr} (${t.tafsirSpan}) — التفسير الكامل في المكتبة",
                                                color = p.inkMuted,
                                                fontSize = spx(ScreenTokens.SEARCH_HINT_SP),
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.fillMaxWidth()
                                                    .testTag("surahmap_tafsir_label_${bi}_$ti")
                                                    .testTag("surahmap_library2").zadClickable { Nav.go("library", 1) },
                                            )
                                            Text(
                                                t.tafsirText,
                                                color = p.inkMuted,
                                                fontSize = spx(ScreenTokens.SEARCH_LABEL_SP),
                                                modifier = Modifier.fillMaxWidth()
                                                    .testTag("surahmap_tafsir_${bi}_$ti"),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
