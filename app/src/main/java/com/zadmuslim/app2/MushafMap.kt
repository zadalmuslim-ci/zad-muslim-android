/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.content.Context
import org.json.JSONObject

/**
 * خريطة المصحف: ٦٠٤ صفحة و٦٢٣٦ آية، مفتاح «سورة:آية» → [صفحة، جزء، حزب، ربع، سجدة].
 * الترقيم هنا ترقيم مصحف المدينة، مش تقسيم بالسورة: صفحة ١ الفاتحة لوحدها، وصفحة ٢ البقرة ١–٥.
 *
 * البيانات في assets/quran_pages.json ومابتتغيّرش في الكود. الملف ده بقراها مرة واحدة ويحفظها.
 * لو الملف مش موجود، الدوال بترجّع فراغ واللي بيستخدمها بيرجع للسلوك القديم.
 */

/** علامات الآية من الخريطة: الجزء والحزب والربع، وهل هي آية سجدة. */
class AyahMeta(val juz: Int, val hizb: Int, val rub: Int, val sajda: Boolean)

/** آية على صفحة: السورة ورقمها وعلاماتها. */
class PageAyahRef(val surah: Int, val ayah: Int, val meta: AyahMeta)

/** علامات الصفحة للهامش: الجزء والحزب والربع اللي الصفحة بتفتح بيهم، وآيات السجدة فيها. */
class PageMarks(val juz: Int, val hizb: Int, val rub: Int, val sajda: List<Int>)

object MushafMap {

    const val ASSET = "quran_pages.json"
    const val PAGES = 604
    const val AYAT = 6236

    // 2026-12-14: بتتكتب من مسار التحميل وبتتقرا من الرسم، فالتزامن مقصود — `@Volatile` تثبّت الرؤية.
    @Volatile private var raw: HashMap<String, IntArray>? = null
    private var byPage: Array<ArrayList<PageAyahRef>>? = null

    fun isLoaded(): Boolean = raw != null

    /** قراءة الخريطة من نص JSON. */
    /** الصفوف اللي اتسقّطت في آخر [load] — بأسمائها، مش عدّاد. العدد = .size. */
    @Volatile var loadRejected: List<String> = emptyList()

    fun load(json: String) {
        val o = JSONObject(json)
        val m = HashMap<String, IntArray>(AYAT * 2)
        val rejected = ArrayList<String>()
        val it = o.keys()
        while (it.hasNext()) {
            val k = it.next()
            val a = o.optJSONArray(k)
            if (a == null || a.length() < 5) { rejected.add(k + ": " + (a?.length() ?: -1) + " أعمدة"); continue }
            // 2026-12-14: a.getInt بترمي JSONException على قيمة نص أو null، والرمية كانت بتتبلع في
            // ensure (catch Throwable) وترجّع false => خريطة فاضية بصمت. دلوقتي الصف بيتسقّط باسمه،
            // والصفوف الناقصة معلومة، والخريطة الفاضية خطأ ظاهر في السجل مش صمت.
            val row = try {
                intArrayOf(a.getInt(0), a.getInt(1), a.getInt(2), a.getInt(3), a.getInt(4))
            } catch (e: Exception) { rejected.add(k + ": قيمة مش رقم"); null }
            // arity:5 src:intArrayOf(a.getInt(0), a.getInt(1), a.getInt(2), a.getInt(3), a.getInt(4))
            if (row != null) {
                // 2026-12-14: صفحة بره ١..٦٠٤ كانت بتتسقّط **بصمت** في page() (`if (pg in 1..PAGES)`)،
                // فالصفحة ترسم ناقصة آية والخريطة تقول إنها صالحة — نفس عيب الصفحة الناقصة من باب تاني.
                // القياس على الأصول المشحونة: ٦٢٣٦ صفًا كلها ١..٦٠٤ ⇒ الرفض مايطلعش غلط.
                if (row[0] !in 1..PAGES) rejected.add(k + ": صفحة " + row[0] + " بره 1.." + PAGES)
                else m[k] = row
            }
        }
        loadRejected = rejected
        // 2026-12-14 (أمر المالك · المراجعة المستقلة): صف واحد مرفوض ⇒ **الخريطة كلها غير صالحة**.
        // قبل كده كانت بتتحمّل ناقصة و`ensure()` ترجّع true، فالصفحة بترسم بخرم: آية ناقصة بلا أي رسالة،
        // وfallback النص الكامل مايشتغلش. صفحة قرآن ناقصة أخطر من أي رسالة خطأ — المستخدم يقرا قرآن
        // غلط وهو مش عارف. صفر صفحة جزئية مهما كان عدد الصفوف المرفوضة.
        // مُتحقَّق على الأصول المشحونة: ٦٢٣٦ مفتاحًا كلها s:a، كل صف ٥ أعمدة أرقام ⇒ أي رفض = عطل حقيقي.
        raw = m.takeIf { rejected.isEmpty() && it.isNotEmpty() }
        byPage = null
        if (raw == null) {
            ErrLog.log("MUSHAFMAP", "خريطة غير صالحة: " + rejected.size + " صف مرفوض من " + o.length() +
                " مفتاح — الخريطة كلها مرفوضة، النص الكامل هو المسار" + (if (rejected.isEmpty()) " (صفر صف مقروء)" else " (" + rejected.first() + ")"))
        }
    }

    /** تحميل من الأصول مرة واحدة. أي فشل بيسيب الخريطة فاضية، واللي بيستخدمها بيتعامل. */
    fun ensure(ctx: Context): Boolean {
        // 2026-12-14: `raw` خاصية mutable، فالكوتلن مش بيسمح بالـsmart cast عليها. قراءة واحدة في متغيّر.
        val loaded = raw
        if (loaded != null) return loaded.isNotEmpty()
        return try {
            val txt = AssetIo.open(ctx, ASSET).use { String(readCapped(it, MAX_ASSET_BYTES), Charsets.UTF_8) }
            load(txt)
            raw != null
        } catch (t: Throwable) {
            // الخريطة بتفضل فاضية والمستهلك بيتعامل — بس «الخريطة مش مقروءة» كانت مجهولة السبب تمامًا.
            ErrLog.log("MUSHAFMAP", "ensure failed: " + t.javaClass.simpleName)
            false
        }
    }

    /**
     * 2026-12-11 (fix 12): the mushaf screen called ensure() from inside its first composition, so a 156 KB JSON was
     * read, parsed into 6,236 entries and the 604-page index built while the frame was being drawn. The loader calls
     * this on its background thread now, and it builds the page index too (the first page() would otherwise pay for
     * it on the main thread).
     */
    fun preload(ctx: Context) {
        if (!ensure(ctx)) return
        page(1)
    }

    fun clear() {
        raw = null
        byPage = null
    }

    /** صفحة الآية، أو ٠ لو مش في الخريطة. */
    fun pageOf(surah: Int, ayah: Int): Int = raw?.get("$surah:$ayah")?.get(0) ?: 0

    fun of(surah: Int, ayah: Int): AyahMeta? {
        val v = raw?.get("$surah:$ayah") ?: return null
        // assertion مش إصلاح: المنتج (load) بيضمن ٥ أعمدة، فالسطر ده بيثبت العقد فقط.
        return AyahMeta(v[1], v[2], v[3], v[4] == 1)
    }

    /** آيات الصفحة بترتيبها. */
    fun page(p: Int): List<PageAyahRef> {
        val src = raw ?: return emptyList()
        var arr = byPage
        if (arr == null) {
            val built = Array(PAGES + 1) { ArrayList<PageAyahRef>(16) }
            for ((k, v) in src) {
                val c = k.indexOf(':')
                if (c <= 0) continue
                val s = k.substring(0, c).toIntOrNull() ?: continue
                val a = k.substring(c + 1).toIntOrNull() ?: continue
                val pg = v[0]
                if (pg in 1..PAGES) built[pg].add(PageAyahRef(s, a, AyahMeta(v[1], v[2], v[3], v[4] == 1)))
            }
            for (l in built) l.sortWith(compareBy({ it.surah }, { it.ayah }))
            byPage = built
            arr = built
        }
        return arr?.getOrNull(p) ?: emptyList()
    }

    /** علامات هامش الصفحة. */
    fun pageMarks(p: Int): PageMarks? {
        val list = page(p)
        if (list.isEmpty()) return null
        val first = list.first().meta
        return PageMarks(first.juz, first.hizb, first.rub, list.filter { it.meta.sajda }.map { it.ayah })
    }

    /** أول سورة في الصفحة وآخرها — لاسم السورة في الهامش وشريط العنوان. */
    fun surahsOn(p: Int): List<Int> = page(p).map { it.surah }.distinct()
}
