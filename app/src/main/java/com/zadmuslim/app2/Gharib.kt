/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import zadcore.Json

/**
 * «تفسير بالكلمة» — معنى الكلمة من كتب غريب القرآن المشحونة (`data/gharib6.js` في الباك).
 *
 * ثلاث قواعد حاكمة، وكلها مقيسة في GharibTest:
 *  ١. **مفيش معنى مخترع.** لو الكلمة مش في الملف، [meaning] بترجّع null والشاشة بتقول [NOT_FOUND].
 *     مفيش توليد ولا «قريب من» ولا ترجمة من عندنا.
 *  ٢. **الشكل مش متعاقد عليه.** الملف مش من عندنا، فالقارئ بيمشي على أي شكل (قاموس مفتاح→نص،
 *     قائمة [كلمة، معنى]، قائمة كائنات، مفتاح→كائن) وبيعدّ: شاف كام مدخل، وقبل كام، ورفض كام.
 *     أي شكل مش متوقّع بيطلع «صفر مقبول» بأرقامه، مش بمعاني غلط.
 *  ٣. **المطابقة على الكلمة نفسها.** تطبيع (بلا تشكيل، أ/ا، ى/ي، ة/ه) ثم شيل سابقة واحدة أو اتنين
 *     (و ف ب ك ل ال). لو مفيش مفتاح مطابق ⇒ null. مفيش مطابقة جذر تقريبي: الغريب معنى، والتقريب بيغلط.
 *
 * النداء من الشاشة: ضغط الكلمة في قارئ السورة (`QuranScreens.SurahScreen` → [WordTapText])
 * بيفتح [WordMeaningDialog]. وفي شاشة مستقلة `gharib` بحث في المعجم كله.
 */
object Gharib {

    class Entry(val head: String, val body: String)

    /** تقرير الشكل: بيتطبع على الشاشة وفي التست، فالشكل الغلط بيبان رقم مش بيتخبّى. */
    class Stats(val root: String, val seen: Int, val accepted: Int, val dropped: Int, val note: String) {
        val ok: Boolean get() = accepted > 0
    }

    const val FILE = "data/gharib6.js"
    /** سقف النص المقروء (٤ ميجا). الحجم الفعلى للملف بيتاخد من `corpus.lock` (مصدر واحد لحقيقة الحزمة)،
     *  مش رقم مكتوب بالإيد هنا. السقف واسع للملف وضيّق على أي قراءة غلط. */
    const val MAX_BYTES = 4_000_000
    const val NOT_FOUND = "مفيش معنى لهذه الكلمة في كتب الغريب المشحونة"
    const val NOT_LOADED = "ملف الغريب مش مقروء"

    /** مصدر النص: الباك في التطبيق، ونص مزروع في التست. */
    @Volatile var source: (String) -> String? = { p -> BookPack.volumeJs(p) }

    @Volatile private var list: List<Entry> = emptyList()
    @Volatile private var index: Map<String, Entry> = emptyMap()
    @Volatile private var stats: Stats = Stats("—", 0, 0, 0, "لم يُقرأ بعد")
    @Volatile var loaded = false
        private set

    /** قراءة مرة واحدة. فشل القراءة مش استثناء: بيقول السبب في [stats]. */
    fun load(): List<Entry> {
        if (loaded) return list
        synchronized(this) {
            if (loaded) return list
            val js = try { source(FILE) } catch (e: Exception) { ErrLog.log("gharib.source", FILE + ": " + e.javaClass.simpleName + " — " + e.message); null }
            if (js == null) {
                stats = Stats("—", 0, 0, 0, "الملف غير موجود: " + FILE)
                loaded = true
                return list
            }
            // سقف الحجم: الملف المشحون ١,١٣٤,١٦١ بايت. أي حاجة أكبر بكتير معناها إن المصدر رجّع
            // حاوية كاملة بدل المجلد — بنرفضها بالرقم بدل ما نفهرسها ونعلّق الشاشة.
            if (js.length > MAX_BYTES) {
                stats = Stats("—", 0, 0, 0, "الملف أكبر من السقف: " + js.length + " حرف (السقف " + MAX_BYTES + ")")
                loaded = true
                ErrLog.log("GHARIB", "refused oversized source: " + js.length + " chars")
                return list
            }
            adopt(parse(js))
            adoptExcluded(js)
            return list
        }
    }

    /** بناء الفهرس من قايمة (نقي، للاختبار). */
    fun adopt(entries: List<Entry>) {
        val map = LinkedHashMap<String, Entry>(entries.size * 2)
        for (e in entries) {
            val k = norm(e.head)
            if (k.isNotEmpty() && !map.containsKey(k)) map[k] = e
        }
        list = entries
        index = map
        loaded = true
    }

    fun entries(): List<Entry> = load()

    /** تقرير الشكل الحالي. **ما بيقراش الملف**: كان بينادي load() لما الأرقام أصفار، فـstats() في تست
     *  بقت قراءة باك كامل — وده اللي وقّف GharibTest. اللي عايز قراءة بينادي [load] صريح. */
    fun stats(): Stats = stats

    /**
     * مفاتيح مستبعدة من مطابقة **الكلمة الواحدة** بس. مولَّدة آليًا (جدولها `data/gharib_excluded.tsv`):
     * مفتاح شكله بعد التطبيع = شكل كلمة قرآنية تانية بتتكرر ٥٠+ مرة. النص ما اتغيّرش — المفتاح موجود
     * فى القاموس وبيظهر فى [search]، بس مش بيرد على ضغطة كلمة فى الآية (كان بيعرض معنى آية تانية).
     */
    private var excluded: Set<String> = emptySet()

    private fun adoptExcluded(js: String) {
        val m = Regex("DB\\.gharibExcluded\\s*=\\s*(\\[[^\\]]*\\])").find(js) ?: return
        val arr = try { Json(m.groupValues[1]).parsePrefix() } catch (e: Exception) { null } as? List<*> ?: return
        val set = LinkedHashSet<String>(arr.size * 2)
        for (x in arr) if (x is String) set.add(norm(x))
        excluded = set
    }

    /** معنى الكلمة، أو null لو مش موجودة أو مستبعدة من مطابقة الكلمة الواحدة. مفيش تخمين. */
    fun meaning(word: String): Entry? {
        if (index.isEmpty()) load()
        if (index.isEmpty()) return null
        for (k in keysFor(word)) if (k !in excluded) index[k]?.let { return it }
        return null
    }

    /** سطر الشاشة تحت الكلمة: معنى من المصدر، أو الرفض الصريح. */
    fun lineFor(word: String): String {
        val e = meaning(word) ?: return if (entries().isEmpty()) NOT_LOADED else NOT_FOUND
        return e.body
    }

    /**
     * نص الحالة لكلمة: معناها، أو **سبب** عدم وجودها.
     *
     * **التفريق اللي كان ناقص:** «ملف الغريب مش مقروء» ≠ «الكلمة مش في المعجم». الأول عطل في تحميل
     * الباك، والتاني معلومة. لما الاتنين يطلعوا `NOT_FOUND`، المستخدم بيفتكر المعجم ناقص وهو مش محمّل،
     * وده نفي كاذب في تطبيق ديني.
     */
    fun statusFor(word: String): String {
        val e = meaning(word)
        if (e != null) return e.body
        return if (entries().isEmpty()) NOT_LOADED else NOT_FOUND
    }

    /** بحث في المعجم: مطابقة بادئة على الكلمة أو على المعنى، بحد أقصى [limit]. */
    fun search(q: String, limit: Int = 60): List<Entry> {
        val all = entries()
        val nq = norm(q)
        if (nq.isEmpty()) return all.take(limit)
        val out = ArrayList<Entry>(limit)
        for (e in all) {
            if (norm(e.head).contains(nq) || norm(e.body).contains(nq)) {
                out.add(e)
                if (out.size >= limit) break
            }
        }
        return out
    }

    /**
     * المفاتيح اللي بنجرّبها لكلمة من نص المصحف — في الاتجاهين:
     *  ١. هي، وبعد شيل سابقة أو اتنين: «وبالصبر» ⇒ الصبر ⇒ صبر.
     *  ٢. وبزيادة سابقة: «صبر» ⇒ الصبر · وصبر · بالصبر … لأن القاموس بيرتّب على الرسم القرآني اللي
     *     بيغلب فيه «ال»، والكلمة في النص ساعات بتيجي مجرّدة. من غير الاتجاه التاني «صبر» كانت مش بتلاقي
     *     «الصبر» — وده اللي فشّل meaningIsExactAndStripsOneOrTwoPrefixes.
     * عدد المحاولات محدود (≤ ٣×٨ مفتاح)، فالتكلفة ثابتة مهما كبر المعجم.
     */
    internal fun keysFor(word: String): List<String> {
        val out = LinkedHashSet<String>()
        val base = norm(word)
        if (base.isEmpty()) return out.toList()
        out.add(base)
        var w = base
        for (i in 0 until 2) {
            val cut = stripPrefix(w) ?: break
            w = cut
            if (w.length >= 2) out.add(w)
        }
        for (b in out.toList()) {
            if (b.startsWith("ال")) continue
            for (pre in ADD_PREFIX) out.add(pre + b)
        }
        return out.toList()
    }

    /** السوابق اللي بتتزوّد للكلمة المجرّدة (الاتجاه التاني). */
    private val ADD_PREFIX = listOf("ال", "و", "ب", "ف", "ك", "ل", "وال", "بال")

    /** سابقة واحدة بس: «ال» أو حرف جر/عطف. الشيل بيحصل على خطوات عشان المفاتيح الوسيطة تفضل متاحة. */
    internal fun stripPrefix(w: String): String? {
        if (w.length > 3 && w.startsWith("ال")) return w.substring(2)
        if (w.length > 2 && (w[0] == 'و' || w[0] == 'ف' || w[0] == 'ب' || w[0] == 'ك' || w[0] == 'ل')) {
            return w.substring(1)
        }
        return null
    }

    /** تطبيع الكلمة: بلا تشكيل ولا تطويل، ووحدة الألف والياء والتاء المربوطة. */
    fun norm(s: String): String {
        val b = StringBuilder(s.length)
        for (c in s) {
            val x = c.code
            if (x in 0x064B..0x0652 || x == 0x0670 || x == 0x0640 || x in 0x06D6..0x06ED || x in 0x08D3..0x08FF) continue
            when (x) {
                0x0623, 0x0625, 0x0622, 0x0671 -> b.append('ا')
                0x0649 -> b.append('ي')
                // 2026-12-22: `ة` ما بتتحوّلش لـ`ه`. التحويل ده كان بيخلط كلمات مختلفة:
                // «ٱلصَّلَوٰةَ» (رسم قرآنى بواو) كانت بتطلع «صلوه» وتطابق مدخل «صَلُّوهُ:
                // أَدْخِلُوهُ وَأَحْرِقُوهُ» — يعنى معنى آية غلط. الشكل الأصلى بيفرّقهم.
                0x0624 -> b.append('و')
                0x0626 -> b.append('ي')
                else -> b.append(c)
            }
        }
        return b.toString().trim()
    }

    /**
     * قراءة نص الملف بلا تعاقد على شكله.
     * بيرجّع المداخل المقبولة، و[stats] بتقول شاف كام وقبل كام ورفض كام.
     */
    fun parse(js: String): List<Entry> {
        val out = ArrayList<Entry>(4096)
        val c = intArrayOf(0, 0)
        val start = firstJsonStart(js)
        if (start < 0) {
            stats = Stats("—", 0, 0, 0, "مفيش JSON في الملف")
            return out
        }
        val root = try {
            Json(js.substring(start)).parsePrefix()
        } catch (e: Exception) {
            ErrLog.log("GHARIB", "parse failed: " + e.javaClass.simpleName)
            null
        }
        if (root == null) {
            stats = Stats("—", 0, 0, 0, "الملف مش JSON صالح")
            return out
        }
        val rootName = when (root) {
            is Map<*, *> -> "map(" + root.size + ")"
            is List<*> -> "list(" + root.size + ")"
            else -> root.javaClass.simpleName
        }
        walk(root, out, 0, c)
        val note = if (out.isEmpty()) "صفر مقبول: الشكل غير متوقّع" else "مقروء من " + FILE
        stats = Stats(rootName, c[0], out.size, c[1], note)
        if (out.isEmpty()) ErrLog.log("GHARIB", "no entries accepted from " + FILE + " root=" + rootName)
        return out
    }

    private fun firstJsonStart(js: String): Int {
        val from = js.lastIndexOf("*/").let { if (it < 0) 0 else it + 2 }
        for (i in from until js.length) {
            if (js[i] == '{' || js[i] == '[') return i
        }
        return -1
    }

    private fun walk(node: Any?, out: MutableList<Entry>, depth: Int, c: IntArray) {
        if (depth > 8) return
        when (node) {
            is Map<*, *> -> {
                // ١) كائن مدخل واحد: مفتاح رأس معروف + متن.
                val known = knownHead(node)
                if (known != null) {
                    val body = bodyOf(node) ?: firstLongString(node, 0)
                    if (body != null) {
                        c[0]++
                        if (accept(known, body)) out.add(Entry(known, body)) else c[1]++
                        return
                    }
                }
                // ٢) قاموس: كل القيم نصوص ⇒ مفتاح→معنى.
                var allStrings = node.isNotEmpty()
                for ((_, v) in node) if (v !is String) { allStrings = false; break }
                if (allStrings) {
                    for ((k, v) in node) {
                        val head = k?.toString()?.trim() ?: continue
                        val body = (v as String).trim()
                        c[0]++
                        if (accept(head, body)) out.add(Entry(head, body)) else c[1]++
                    }
                    return
                }
                // ٣) مفتاح → كائن/قائمة: المفتاح رأس، وأول نص طويل جوّاه هو المعنى.
                for ((k, v) in node) {
                    val ks = (k as? String)?.trim()
                    if (ks != null && (v is Map<*, *> || v is List<*>)) {
                        val b = firstLongString(v, 0)
                        if (b != null) {
                            c[0]++
                            if (accept(ks, b)) out.add(Entry(ks, b)) else c[1]++
                            continue
                        }
                    }
                    walk(v, out, depth + 1, c)
                }
            }
            is List<*> -> {
                for (x in node) {
                    // زوج صريح [كلمة، معنى]
                    if (x is List<*> && x.size >= 2 && x[0] is String && x[1] is String) {
                        val head = (x[0] as String).trim()
                        val body = (x[1] as String).trim()
                        c[0]++
                        if (accept(head, body)) out.add(Entry(head, body)) else c[1]++
                        continue
                    }
                    // كائن مدخل جوه قائمة: مفتاح رأس معروف بس (مش تخمين)
                    if (x is Map<*, *>) {
                        val known = knownHead(x)
                        if (known != null) {
                            val body = bodyOf(x) ?: firstLongString(x, 0)
                            if (body != null) {
                                c[0]++
                                if (accept(known, body)) out.add(Entry(known, body)) else c[1]++
                                continue
                            }
                        }
                    }
                    walk(x, out, depth + 1, c)
                }
            }
            else -> {}
        }
    }

    private val HEAD_KEYS = setOf("w", "word", "k", "kalima", "head", "key", "كلمة", "اللفظ", "لفظ")
    private val BODY_KEYS = setOf("m", "meaning", "mana", "maana", "def", "sh", "sharh", "b", "text", "v", "معنى", "شرح", "تفسير")

    /** رأس من مفتاح معروف بس. مفيش «أقصر نص» هنا: التخمين هو اللي بيدخّل غلط. */
    private fun knownHead(m: Map<*, *>): String? {
        for ((k, v) in m) {
            val ks = k?.toString()?.lowercase() ?: continue
            if (ks in HEAD_KEYS && v is String && v.trim().length in 2..40) return v.trim()
        }
        return null
    }

    /** متن من كائن: أول نص طويل في مفتاح معروف، وإلا أطول نص. */
    private fun bodyOf(m: Map<*, *>): String? {
        for ((k, v) in m) {
            val ks = k?.toString()?.lowercase() ?: continue
            if (ks in BODY_KEYS && v is String && v.trim().length >= 8) return v.trim()
        }
        var best: String? = null
        for ((_, v) in m) {
            if (v is String) {
                val t = v.trim()
                if (t.length >= 8 && (best == null || t.length > best.length)) best = t
            }
        }
        return best
    }

    private fun firstLongString(node: Any?, depth: Int): String? {
        if (depth > 4) return null
        when (node) {
            is String -> return node.trim().takeIf { it.length >= 8 }
            is Map<*, *> -> {
                val b = bodyOf(node)
                if (b != null) return b
                for ((_, v) in node) firstLongString(v, depth + 1)?.let { return it }
            }
            is List<*> -> for (x in node) firstLongString(x, depth + 1)?.let { return it }
            else -> {}
        }
        return null
    }

    /** القبول: رأس معقول + متن فيه حروف عربية + مش نسخة من الرأس. غير كده بيتعدّ مرفوض. */
    private fun accept(head: String, body: String): Boolean {
        val h = norm(head)
        if (h.length < 2 || h.length > 40) return false
        if (h.count { it == ' ' } > 3) return false
        if (!hasArabic(h)) return false
        if (body.length < 8 || body.length > 4000) return false
        if (!hasArabic(body)) return false
        if (norm(body) == h) return false
        return true
    }

    private fun hasArabic(s: String): Boolean = s.any { it in '\u0621'..'\u064A' }

    /** للاختبار: يفكّ الحالة. */
    fun forget() {
        synchronized(this) {
            list = emptyList(); index = emptyMap(); excluded = emptySet(); loaded = false
            stats = Stats("—", 0, 0, 0, "لم يُقرأ بعد")
        }
    }
}

/** معنى كلمة واحدة في نافذة: الكلمة، معناها، ومن أين. ولو مش موجودة بتقول كده بالنص. */
@Composable
fun WordMeaningDialog(
    word: String,
    onDismiss: () -> Unit,
    /** إجراء إضافي تحت المعنى (حفظ علامة عند الآية مثلًا). الشاشة اللي بتفتحه هي اللي بتحدده. */
    extraLabel: String? = null,
    onExtra: (() -> Unit)? = null,
    /** موضع الكلمة: (سورة، آية) تفتح بطاقة النوع والجذر من MAQAM. صفر = مفيش بطاقة (زي شاشة الكتاب). */
    surah: Int = 0,
    ayah: Int = 0,
) {
    // 2026-12-13 (توصيل — الموجة ١): «قاموسي الشخصي» كان بيتخزن ومحدش بيقراه.
    // مدخل المستخدم بيظهر قبل المعجم، والتطبيع بنفس دالة المعجم (تشكيل/تطويل/ألف/ياء/تاء).
    val mine = remember(word) {
        val q = Gharib.norm(word)
        if (q.isBlank()) null else UserData.rows("myGloss").firstOrNull {
            val t = Gharib.norm(it.title)
            t == q || (t.isNotEmpty() && q.isNotEmpty() && (t.contains(q) || q.contains(t)))
        }
    }
    val e = remember(word) { Gharib.meaning(word) }
    val st = remember(word) { Gharib.stats() }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = zadPalette(ZadIdentity.current).surface,
        title = { Text(word, modifier = Modifier.testTag("word_dialog_head"), fontWeight = FontWeight.Bold) },
        text = {
            Column(Modifier.testTag("word_dialog_body")) {
                // 2026-12-13 (`DEC-2033`): بطاقة النوع والجذر من MAQAM — **معلومة منفصلة** فوق المعنى،
                // ومش ملزوقة في نص الآية. الوسم من الملف كما هو؛ «—» معناها مش موجود، مش تخمين.
                val mq = remember(word, surah, ayah) {
                    if (surah > 0 && ayah > 0) MaqamWords.tag(surah, ayah, word) else null
                }
                if (mq != null) {
                    Text(mq.line(), modifier = Modifier.testTag("word_card_maqam"))
                    Spacer(Modifier.height(dpx(ZadIdentity.space(3))))
                }
                val m = mine
                if (m != null) {
                    Text("من قاموسك: " + m.text.ifBlank { m.title }, modifier = Modifier.testTag("word_dialog_mine"))
                    Spacer(Modifier.height(dpx(ZadIdentity.space(3))))
                }
                if (e == null) {
                    // سبب عدم الوجود، مش نص واحد للاتنين: «مش محمّل» عطل، و«مش في المعجم» معلومة.
                    Text(Gharib.statusFor(word), modifier = Modifier.testTag("word_dialog_none"))
                    if (!st.ok) {
                        Spacer(Modifier.height(dpx(ZadIdentity.space(3))))
                        Text("القارئ: " + st.note + " · شاف " + st.seen + " · قبل " + st.accepted + " · رفض " + st.dropped,
                            fontSize = spx(DesignTokens.MIN_TEXT_SP.toFloat()), modifier = Modifier.testTag("word_dialog_stats"))
                    }
                } else {
                    Text(e.body, modifier = Modifier.testTag("word_dialog_meaning"))
                    Spacer(Modifier.height(dpx(ZadIdentity.space(3))))
                    Text("من: " + Gharib.FILE + " · مادة: " + e.head, fontSize = spx(DesignTokens.MIN_TEXT_SP.toFloat()),
                        modifier = Modifier.testTag("word_dialog_src"))
                }
            }
        },
        confirmButton = {
            Row {
                if (extraLabel != null && onExtra != null) {
                    ZadTextButton(onExtra, Modifier.testTag("word_dialog_extra")) { Text(extraLabel) }
                    Spacer(Modifier.width(dpx(ZadIdentity.space(3))))
                }
                ZadTextButton(onDismiss, Modifier.testTag("word_dialog_close")) { Text("تم") }
            }
        },
    )
}

/** شاشة «معجم الغريب»: بحث في كل مواد الملف، والعداد فوقها. */
@Composable
fun GharibScreen() {
    val d = ZadIdentity.current
    val p = v2Palette(d)
    var q by remember { mutableStateOf("") }
    // القراءة على خيط خلفي: الملف ١٫١ ميجا جوه الباك، وفكّه مش شغل الـmain.
    var all by remember { mutableStateOf<List<Gharib.Entry>>(emptyList()) }
    var st by remember { mutableStateOf<Gharib.Stats?>(null) }
    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) { Gharib.load() }
        all = Gharib.entries()
        st = Gharib.stats()
    }
    val hits = remember(q, all) { Gharib.search(q) }
    Column(Modifier.fillMaxSize().padding(dpx(ZadIdentity.space(4)))) {
        ZadLargeTitle("معجم الغريب", d, p, tag = "gharib_title",
            sub = "معنى الكلمة من كتب غريب القرآن المشحونة. اللي مش موجود بيتقال إنه مش موجود.")
        val s0 = st
        Text(
            if (s0 == null) "بجهّز المعجم…"
            else "مواد: " + ar(s0.accepted) + " · مرفوض: " + ar(s0.dropped) + " · " + s0.note,
            fontSize = spx(DesignTokens.MIN_TEXT_SP.toFloat()),
            modifier = Modifier.fillMaxWidth().padding(vertical = dpx(ZadIdentity.space(2))).testTag("gharib_stats"),
        )
        OutlinedTextField(
            value = q,
            onValueChange = { q = it },
            singleLine = true,
            label = { Text("اكتب كلمة أو جزءًا من المعنى") },
            modifier = Modifier.zadFieldGlass().fillMaxWidth().testTag("gharib_field"),
        )
        if (all.isEmpty()) {
            // لسه بيقرا: مفيش رسالة فشل. خلص وطلع صفر: بنقول السبب بالنص.
            if (st != null) Text(Gharib.NOT_LOADED, modifier = Modifier.padding(top = dpx(ZadIdentity.space(4))).testTag("gharib_empty"))
            return@Column
        }
        Text(if (hits.isEmpty()) "مفيش نتيجة" else ar(hits.size.toString()) + " نتيجة",
            fontSize = spx(DesignTokens.MIN_TEXT_SP.toFloat()), modifier = Modifier.padding(vertical = dpx(ZadIdentity.space(2))).testTag("gharib_count"))
        LazyColumn(Modifier.fillMaxSize().testTag("gharib_list")) {
            items(hits.size) { i ->
                val e = hits[i]
                Column(Modifier.fillMaxWidth().padding(vertical = dpx(ZadIdentity.space(2))).testTag("gharib_row_$i")) {
                    Text(e.head, color = p.primary, fontSize = spx(ScreenTokens.SEARCH_RESULT_SP), fontWeight = FontWeight.Bold)
                    Text(e.body, fontSize = spx(ScreenTokens.SEARCH_RESULT_SP), maxLines = 4)
                }
            }
        }
    }
}
