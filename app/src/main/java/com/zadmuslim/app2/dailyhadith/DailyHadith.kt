/* © زاد المسلم · 2026 */
package com.zadmuslim.app2.dailyhadith

import zadcore.search.ArabicNorm

/**
 * «حديث اليوم» — المحرّك النقي: قراءة الأصل، واختيار اليوم، والأرشيف، والبحث.
 *
 * الأصل `assets/daily_hadith.json` مولَّد من حزمة الحديث المشحونة نفسها بـ`tools/gen_daily_hadith.py`:
 * **نص الحديث منسوخ حرفيًا**، ومعاه مرجعه (الكتاب ورقم الباب ورقم الحديث) ودرجته. مفيش حرف مكتوب بالإيد،
 * ومفيش نداء شبكة ولا API: الملف جوّه الحزمة، والاختيار حتمي بالتاريخ.
 *
 * الاختيار: (رقم اليوم mod عدد الأحاديث) — نفس اليوم بيرجّع نفس الحديث على أي جهاز، والأرشيف بيتحسب
 * من نفس القاعدة فمش محتاج تخزين: الأيام اللي فاتت بتتفكّ من التاريخ نفسه.
 *
 * الدرجة: [DailyHadithEntry.gradeKind] بيقول مصدرها، و[gradeBasis] بيشرحه للمستخدم:
 *  · `sahih` — الكتاب اللي أخرجه مصنَّف في الصحيح (صحيح البخاري / صحيح مسلم).
 *  · `unstated` — الدرجة غير مذكورة في المصدر المشحون (الحزمة ما بتحملش أحكام المحققين).
 * مفيش درجة بتتولّد من الكود.
 */
class DailyHadithEntry(
    val id: Int,
    val book: String,
    val bookTitle: String,
    val kit: String,
    val bab: String,
    val num: Int,
    val text: String,
    val grade: String,
    val gradeKind: String,
    val gradeBasis: String,
    val source: String,
)

object DailyHadith {

    const val FILE = "daily_hadith.json"
    const val EMPTY = "مفيش أحاديث محمّلة"
    const val KIND_SAHIH = "sahih"
    const val KIND_UNSTATED = "unstated"

    /** حد أقصى لقراءة الأصل — الملف ~١٤٠ كيلوبايت، والسقف حارس مش تقدير. */
    private const val MAX_BYTES = 2 * 1024 * 1024

    @Volatile private var list: List<DailyHadithEntry> = emptyList()
    @Volatile private var lic: String = ""
    @Volatile var loaded = false
    @Volatile var lastError: String = ""

    fun parse(json: String): List<DailyHadithEntry> {
        val root = try { zadcore.Jx.map(zadcore.Json(json).parse()) } catch (e: Exception) {
            lastError = "json: " + e.javaClass.simpleName
            return emptyList()
        }
        lic = zadcore.Jx.str(root?.get("license")) ?: ""
        val rows = zadcore.Jx.list(root?.get("entries")) ?: run { lastError = "no entries"; return emptyList() }
        val out = ArrayList<DailyHadithEntry>(rows.size)
        for (r in rows) {
            val m = zadcore.Jx.map(r) ?: continue
            val text = zadcore.Jx.str(m["text"]) ?: continue
            val source = zadcore.Jx.str(m["source"]) ?: continue
            if (text.isBlank() || source.isBlank()) continue
            out.add(
                DailyHadithEntry(
                    id = zadcore.Jx.int(m["id"]) ?: 0,
                    book = zadcore.Jx.str(m["book"]) ?: "",
                    bookTitle = zadcore.Jx.str(m["bookTitle"]) ?: "",
                    kit = zadcore.Jx.str(m["kit"]) ?: "",
                    bab = zadcore.Jx.str(m["bab"]) ?: "",
                    num = zadcore.Jx.int(m["num"]) ?: 0,
                    text = text,
                    grade = zadcore.Jx.str(m["grade"]) ?: "",
                    gradeKind = zadcore.Jx.str(m["gradeKind"]) ?: KIND_UNSTATED,
                    gradeBasis = zadcore.Jx.str(m["gradeBasis"]) ?: "",
                    source = source,
                )
            )
        }
        return out
    }

    /** ترتيب ثابت (id) عشان الاختيار ما يتغيّرش مع ترتيب الملف. */
    fun adopt(entries: List<DailyHadithEntry>) {
        list = entries.sortedBy { it.id }
        loaded = true
    }

    fun load(ctx: android.content.Context): List<DailyHadithEntry> {
        if (loaded) return list
        synchronized(this) {
            if (loaded) return list
            val text = try {
                ctx.applicationContext.assets.open(FILE).use { String(readCapped(it, MAX_BYTES), Charsets.UTF_8) }
            } catch (e: Exception) {
                lastError = "assets: " + e.javaClass.simpleName
                loaded = true
                return list
            }
            adopt(parse(text))
            return list
        }
    }

    private fun readCapped(ins: java.io.InputStream, cap: Int): ByteArray {
        val buf = java.io.ByteArrayOutputStream()
        val chunk = ByteArray(16 * 1024)
        var total = 0
        while (true) {
            val n = ins.read(chunk)
            if (n < 0) break
            total += n
            if (total > cap) throw IllegalStateException("asset over cap")
            buf.write(chunk, 0, n)
        }
        return buf.toByteArray()
    }

    fun all(): List<DailyHadithEntry> = list
    fun count(): Int = list.size
    fun license(): String = lic

    /** حديث [epochDay]. حتمي، وبيلف على القايمة كلها. null = مفيش محتوى. */
    fun ofDay(epochDay: Int): DailyHadithEntry? {
        if (list.isEmpty()) return null
        val i = Math.floorMod(epochDay.toLong(), list.size.toLong()).toInt()
        return list[i]
    }

    /** الأرشيف: [days] يومًا تنتهي بالنهارده، الأحدث الأول. */
    fun archive(today: Int, days: Int = 30): List<Pair<Int, DailyHadithEntry>> {
        if (list.isEmpty() || days <= 0) return emptyList()
        val out = ArrayList<Pair<Int, DailyHadithEntry>>(days)
        for (i in 0 until days) {
            val day = today - i
            val e = ofDay(day) ?: continue
            out.add(day to e)
        }
        return out
    }

    /** بحث في الأحاديث: تطبيع عربي واحد على المتن والباب والكتاب، وترتيب ثابت بالمعرّف. */
    fun search(query: String, limit: Int = 40): List<DailyHadithEntry> {
        val q = ArabicNorm.normalize(query)
        if (q.isEmpty()) return emptyList()
        val out = ArrayList<DailyHadithEntry>()
        for (e in list) {
            val hay = ArabicNorm.normalize(e.text + " " + e.bab + " " + e.kit + " " + e.bookTitle + " " + e.source)
            if (hay.contains(q)) out.add(e)
            if (out.size >= limit) break
        }
        return out
    }

    fun forget() { synchronized(this) { list = emptyList(); loaded = false; lastError = ""; lic = "" } }
}
