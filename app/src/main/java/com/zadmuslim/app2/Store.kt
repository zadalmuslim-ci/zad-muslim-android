/*
 * زاد المسلم — © 2026
 * جميع الحقوق محفوظة لصاحب المشروع. الكود ده ملكه الشخصي، ومينسخش ولا يتوزع من غير إذنه.
 */
package com.zadmuslim.app2

import com.zadmuslim.app2.ui.Pad

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.runtime.snapshots.Snapshot

/** Reading positions (resume_<n> in the JS app), saved in SharedPreferences. */
object Store {
    val resume = mutableStateMapOf<Int, Int>()
    val bookmarks = mutableStateListOf<Int>()
    var lastRead by mutableIntStateOf(0)
    /**
     * 2026-12-12 (استثناء مالك محدود): رقم أول آية ظاهرة في السورة المفتوحة. صفر = اتفتحت ومحدش قرا.
     * بيتكتب من شاشة السورة على نفس مسار [lastRead]، وبيتصفّر لما السورة تتغيّر.
     */
    var lastAyah by mutableIntStateOf(0)
    /** State is written encrypted (CryptoStore, AES-256-GCM) as "lastread=n;bm=a,b;r=n:a,n:a". */
    /** V47: الحالة بتتكتب مشفّرة (AES-GCM + ملف + rename)، والكتابة كانت على الخيط الرئيسى مع كل تمرير آية.
     *  دلوقتى على خيط واحد منفصل وبالترتيب، واللقطة بتتاخد وقت النداء فمفيش فقدان لآخر تغيير. */
    private val writer = java.util.concurrent.Executors.newSingleThreadExecutor { r ->
        Thread(r, "store-writer").apply { isDaemon = true }
    }
    private fun encodeState(): ByteArray =
        ("lastread=$lastRead;ayah=$lastAyah;bm=${bookmarks.joinToString(",")};r=${resume.entries.sortedBy { it.key }.joinToString(",") { "${it.key}:${it.value}" }}").toByteArray()
    fun persist() {
        val b = encodeState()
        writer.execute {
            // 2026-12-13: خيط الخلفية مالوش مستدعي يقرا النتيجة — العدّاد في CryptoStore.commit
            // بيغطي المسار ده، والسطر ده بيسجله باسم الحالة.
            if (!Guard.safe("store-write", false) { CryptoStore.write("state", b) }) {
                ErrLog.log("STATE", "reader state not saved")
            }
        }
    }
    /** كتابة فورية: للاستيراد والاختبارات — ما ترجعش قبل ما الملف يتكتب. `false` = مش محفوظ. */
    fun persistNow(): Boolean = CryptoStore.write("state", encodeState())
    // SAFE-MAIN: منادى وحيد: LaunchedEffect في QuranScreens.kt:36 — على الـmain
    fun saveLastRead(n: Int) {
        if (n != lastRead) lastAyah = 0
        lastRead = n
        persist()
    }

    /** أول آية ظاهرة — بيتجاهل لو السورة اتغيّرت، وبيكتب بس لما الرقم يتغيّر فعلًا. */
    fun saveLastAyah(surah: Int, ayah: Int) {
        if (surah != lastRead || ayah < 1 || lastAyah == ayah) return
        lastAyah = ayah
        persist()
    }
    /** bookmarkSurah in views.js: max 500, no duplicates, newest first. Returns the message shown. */
    fun addBookmark(n: Int): String {
        if (SafeMode.on) return "الوضع الآمن: لا يمكن الحفظ الآن"
        if (KeyHolder.readOnly) return KeyHolder.why
        if (bookmarks.size >= 500) return "بلغت الحد الأقصى للعلامات (٥٠٠) — احذف من القديم أولًا"
        if (n in bookmarks) return "موجودة بالفعل في علاماتك"
        bookmarks.add(0, n); persist()
        return "حُفظت سورة ${Data.quran.getOrNull(n - 1)?.name ?: ""} في علاماتك"
    }
    fun init(ctx: android.content.Context) {
        Snapshot.withMutableSnapshot { resume.clear(); bookmarks.clear(); lastRead = 0; lastAyah = 0 }
        val raw = CryptoStore.read("state") ?: return
        Guard.safe("state-parse", Unit) {
            // Stored state is parsed defensively: a number that is not a number, or an index outside 1..114, is
            // dropped and logged instead of throwing at start-up (a saved preference must never crash the app).
            for (part in String(raw).split(";")) { val k = part.substringBefore("="); val v = part.substringAfter("=")
                when (k) {
                    "lastread" -> { val n = v.toIntOrNull(); if (n == null || n !in 0..114) ErrLog.log("STORE", "bad lastread '$v' dropped") else Snapshot.withMutableSnapshot { lastRead = n } }
                    "ayah" -> { val a = v.toIntOrNull(); if (a == null || a !in 0..286) ErrLog.log("STORE", "bad ayah '$v' dropped") else Snapshot.withMutableSnapshot { lastAyah = a } }
                    "bm" -> v.split(",").filter { it.isNotEmpty() }.forEach { val n = it.toIntOrNull()
                        if (n == null || n !in 1..114) ErrLog.log("STORE", "bad bookmark '$it' dropped") else bookmarks.add(n) }
                    "r" -> v.split(",").filter { it.isNotEmpty() }.forEach { val p2 = it.split(":", limit = 2)
                        val n = p2.getOrNull(0)?.toIntOrNull(); val a = p2.getOrNull(1)?.toIntOrNull()
                        if (n == null || a == null || n !in 1..114) ErrLog.log("STORE", "bad resume '$it' dropped") else resume[n] = a } } } }
    }
    /** null = اتكتبت. نص = الكتابة اترفضت وده السطر اللي المستخدم بيقراه.
     *  قبل كده كانت return فاضية والشاشة بتقول «حُفظت» — تأكيد لحفظ ما حصلش. */
    var lastRefusal: String? = null
    /** ياخد سبب الرفض مرة واحدة (وبيفضّيه) — الشاشة اللي بتفتح بعد الرفض هي اللي بتعرضه. */
    fun takeRefusal(): String? { val r = lastRefusal; lastRefusal = null; return r }
    fun setResume(n: Int, a: Int): String? {
        val why = WriteRefusal.reason(SafeMode.on, KeyHolder.readOnly, KeyHolder.why)
        if (why != null) { lastRefusal = why; ErrLog.log("STORE", "resume write refused: $why"); return why }
        // 2026-12-14: `persist()` بيكتب على خيط في الخلفية ومفيش مستدعي يقرا نتيجتها — فالشاشة
        // كانت بتقول «حُفظت» والكتابة ممكن تكون فشلت. `persistNow()` بترجّع الحقيقة، وبنرجّعها للمستدعي.
        val before = resume[n]
        resume[n] = a
        if (!persistNow()) {
            if (before == null) resume.remove(n) else resume[n] = before
            lastRefusal = SaveNote.FAILED
            ErrLog.log("STORE", "resume write failed")
            return SaveNote.FAILED
        }
        lastRefusal = null
        return null
    }
}

@Composable
fun Bookmarks() {
    val keys = Store.resume.keys.sorted()
    Column(Modifier.fillMaxSize()) {
    Text("علاماتي في المصحف", Modifier.padding(Pad.s16), style = MaterialTheme.typography.titleMedium)
    // A bookmark number past the loaded list used to index out of bounds and kill the screen (V81).
    for (n in Store.bookmarks) { val s = Data.quran.getOrNull(n - 1) ?: continue
        // 2026-12-13 (جرد الزراير): الصف كان بيُعرض بلا onClick — المستخدم شايف علاماته وما يقدرش يروحها.
        // الفتح بيمر على نفس مسار الشجرة (AyahNav.goTo → QuranOpen.request + Nav.go("surah"))، مش نسخة تانية.
        ListItem(
            modifier = Modifier.zadClickable { AyahNav.goTo(1, n) },
            headlineContent = { Text("سورة ${s.name}") },
            supportingContent = { Text("${s.type} • ${Digits.num(ar(s.total))} ${Digits.num(plural(s.total, "آية", "آيتان", "آيات"))}") },
        ) }
    if (keys.isEmpty() && Store.bookmarks.isEmpty()) Text("لا علامات بعد. افتح أي سورة واضغط رقم أي آية لتحفظ مكانك.", Modifier.padding(Pad.s16))
    else LazyColumn(Modifier.fillMaxSize()) { items(keys, key = { it }) { n ->
        ListItem(
            // نفس العيب في قايمة «آخر موضع»: صفوف بلا onClick. بتفتح السورة على الآية المحفوظة نفسها.
            modifier = Modifier.zadClickable { AyahNav.goTo(Store.resume[n] ?: 1, n) },
            headlineContent = { Text("سورة ${Data.quran.getOrNull(n - 1)?.name ?: "—"}") },
            supportingContent = { Text("آخر موضع: الآية ${Store.resume[n]}") },
        ) } }
    }
}
