/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

/**
 * موضع القراءة في كتاب من المكتبة — مفتاح مستقل في المخزن المشفّر ([CryptoStore])، **مش في `Store`
 * ولا في سكيمة الباك أب** (طلب main 2026-12-13).
 *
 * ليه: «متابعة القراءة» على الرئيسية كانت بترجّع المصحف بس (`Store.lastRead` ١..١١٤)، ومفيش أي حفظ
 * لموضع كتاب — فالقارئ كان بيرجع لأول الكتاب كل مرة.
 *
 * الصيغة: خمس خانات مفصولة بـ`\u001F` (مش بيظهر في نص عربي): cat · key · vol · sec · title.
 * أي صيغة بايظة بترجع `null` بهدوء — نفس قاعدة [LibTabs]: قيمة غلط = الافتراضي، مش كراش.
 */
object BookResume {
    private const val KEY = "book_resume"
    private const val SEP = '\u001F'

    class Pos(val cat: String, val key: String, val vol: Int, val sec: Int, val title: String)

    fun encode(p: Pos): String = p.cat + SEP + p.key + SEP + p.vol + SEP + p.sec + SEP + p.title

    fun decode(raw: String?): Pos? {
        if (raw.isNullOrBlank()) return null
        val f = raw.split(SEP)
        if (f.size < 5) return null
        val vol = f[2].toIntOrNull() ?: return null
        val sec = f[3].toIntOrNull() ?: return null
        if (f[1].isBlank() || vol <= 0 || sec < 0) return null
        return Pos(f[0], f[1], vol, sec, f.drop(4).joinToString(SEP.toString()))
    }

    fun read(): Pos? = Guard.safe<Pos?>("book-resume-read", null) {
        decode(CryptoStore.read(KEY)?.let { String(it, Charsets.UTF_8) })
    }

    /**
     * 2026-12-13 (G22): كانت كتابة **متزامنة على خيط الرسم** — تشفير AES-GCM + قرص في `onDispose`
     * يعني هنة في آخر الكتاب. بقت على `CryptoStore.writeAsync` اللي بتفوّض لخيط `crypto-writer`
     * الوحيد. **مش executor رابع**: `LibTabs` و`Store` و`CryptoStore` كل واحد فيهم عامل executor
     * خاص بيه، وأربعة خيوط بتكتب نفس المخزن في نفس اللحظة سباق حقيقي — الواحد المشترك هو الصح.
     */
    fun write(p: Pos): Boolean {
        // 2026-12-13: آخر موضع قراءة — لو ما اتحفظش، المستخدم بيرجع لأول صفحة بلا سبب مفهوم.
        if (CryptoStore.writeWait(KEY, encode(p).toByteArray(Charsets.UTF_8))) return true
        WriteFaults.fail("book-resume")
        return false
    }
}

/**
 * طلب فتح مقطع محدد جوّه المكتبة — نفس فكرة [QuranOpen]: الطلب بيتحط قبل `Nav.go("library", 1)`،
 * و[OiLibScreen] بياخده مرة واحدة ويفضّيه، ففتحة عادية بعدها بتبدأ من أول المكتبة زي ما كانت.
 */
object BookOpen {
    @Volatile private var pending: BookResume.Pos? = null

    fun request(p: BookResume.Pos) { pending = p }

    fun consume(): BookResume.Pos? {
        val v = pending
        pending = null
        return v
    }
}
