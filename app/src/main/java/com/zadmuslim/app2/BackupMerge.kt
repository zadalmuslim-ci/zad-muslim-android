/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import zadcore.Hifz
import zadcore.Khatma

/**
 * قواعد الدمج — **دمج مش استبدال**، كل قاعدة مكتوبة مرة واحدة ومختبرة على JVM.
 *
 * الحكم اللي بيحكم كل سطر: الاستيراد بيضيف أو يقدّم، وعمره ما بيرجّع حاجة لورا ولا بيمسح حاجة موجودة.
 * الإعدادات هي الحالة الوحيدة اللي محتاجة قاعدة: اختيار المستخدم المحلي بيغلب دايمًا، إلا لو لسه على
 * الوضع الافتراضي — ساعتها الملف بيكمّله. يعني جهاز جديد (كله افتراضي) بياخد إعدادات الملف بالكامل،
 * وجهاز المستخدم بيحتفظ باختياراته هو.
 */
object BackupMerge {

    /** أقصى عدد إشارات في التطبيق نفسه (Store.addBookmark بيرفض بعد ٥٠٠). */
    const val MAX_BOOKMARKS = 500

    fun merge(local: BackupState, file: BackupState, defaults: BackupState): Pair<BackupState, MergeCounts> {
        var counts = MergeCounts()

        // ── مواضع القراءة والإشارات ──
        val bookmarks = local.reading.bookmarks.toMutableList()
        var added = 0
        for (b in file.reading.bookmarks) {
            if (b in 1..114 && b !in bookmarks && bookmarks.size < MAX_BOOKMARKS) {
                bookmarks.add(b); added++
            }
        }
        val resume = LinkedHashMap(local.reading.resume)
        var resumeUpdated = 0
        for ((surah, ayah) in file.reading.resume) {
            if (surah !in 1..114 || ayah < 1) continue
            val had = resume[surah]
            val best = if (had == null) ayah else maxOf(had, ayah)
            if (had == null || best != had) { resume[surah] = best; resumeUpdated++ }
        }
        var positionApplied = false
        val lastRead = if (local.reading.lastRead == 0 && file.reading.lastRead != 0) {
            positionApplied = true; file.reading.lastRead
        } else local.reading.lastRead
        counts = counts.copy(bookmarksAdded = added, resumeUpdated = resumeUpdated, positionApplied = positionApplied)
        val reading = ReadingState(lastRead, bookmarks, resume)

        // ── الحفظ بالتباعد: اتحاد بالمعرّف، وعند التعارض الأحدث مراجعةً بيغلب ──
        val byId = LinkedHashMap<String, Hifz.Item>(local.hifz.size + file.hifz.size)
        for (c in local.hifz) byId[c.id] = c
        var hifzMerged = 0
        for (c in file.hifz) {
            val mine = byId[c.id]
            if (mine == null) { byId[c.id] = c; hifzMerged++ } else {
                val winner = newerCard(mine, c)
                if (winner !== mine) { byId[c.id] = winner; hifzMerged++ }
            }
        }
        counts = counts.copy(hifzMerged = hifzMerged)

        // ── خطة الختمة: نفس الهدف ⇒ ناخد اللي قرأ أكتر؛ هدف مختلف ⇒ خطة الجهاز تفضل ──
        var khatma = local.khatma
        var khatmaAdvanced = false
        val fk = file.khatma
        if (fk != null) {
            val lk = khatma
            if (lk == null) { khatma = fk; khatmaAdvanced = true }
            else if (fk.targetDay == lk.targetDay && fk.nextPage > lk.nextPage) {
                khatma = lk.copy(nextPage = fk.nextPage); khatmaAdvanced = true
            }
        }
        counts = counts.copy(khatmaAdvanced = khatmaAdvanced)

        // ── إعدادات الصلاة ──
        var prayerFields = 0
        val prayer = mergePrayer(local.prayer, file.prayer, defaults.prayer) { prayerFields++ }
        counts = counts.copy(prayerFields = prayerFields)

        // ── الإعدادات العامة ──
        var settingsFields = 0
        val ld = defaults.settings
        val ls = local.settings
        val fs = file.settings
        fun pickS(localV: String, fileV: String, defV: String): String {
            if (localV == defV && fileV != defV) { settingsFields++; return fileV }
            return localV
        }
        fun pickI(localV: Int, fileV: Int, defV: Int): Int {
            if (localV == defV && fileV != defV) { settingsFields++; return fileV }
            return localV
        }
        val settings = SettingsState(
            theme = pickS(ls.theme, fs.theme, ld.theme),
            viewMode = pickS(ls.viewMode, fs.viewMode, ld.viewMode),
            appIcon = pickS(ls.appIcon, fs.appIcon, ld.appIcon),
            uiDir = pickS(ls.uiDir, fs.uiDir, ld.uiDir),
            muezzin = pickS(ls.muezzin, fs.muezzin, ld.muezzin),
            clockMin = pickI(ls.clockMin, fs.clockMin, ld.clockMin),
            liTab = pickS(ls.liTab, fs.liTab, ld.liTab),
            boostLine = pickS(ls.boostLine, fs.boostLine, ld.boostLine),
            hijriOffset = pickI(ls.hijriOffset, fs.hijriOffset, ld.hijriOffset),
            gregOffset = pickI(ls.gregOffset, fs.gregOffset, ld.gregOffset),
        )
        counts = counts.copy(settingsFields = settingsFields)

        // ── الملاحظات وإعدادات القارئ: اتحاد، والمحلي بيغلب عند التعارض ──
        val notes = LinkedHashMap(local.notes)
        var notesAdded = 0
        for ((k, v) in file.notes) if (!notes.containsKey(k)) { notes[k] = v; notesAdded++ }
        val readers = LinkedHashMap(local.readers)
        var readersAdded = 0
        for ((k, v) in file.readers) if (!readers.containsKey(k)) { readers[k] = v; readersAdded++ }
        // شاشات بيانات المستخدم: اتحاد بنفس القاعدة (المحلي بيغلب عند التعارض).
        val userdata = LinkedHashMap(local.userdata)
        for ((k, v) in file.userdata) if (!userdata.containsKey(k)) userdata[k] = v
        counts = counts.copy(notesAdded = notesAdded, readersAdded = readersAdded)

        val merged = BackupState(
            reading = reading,
            hifz = byId.values.toList(),
            khatma = khatma,
            prayer = prayer,
            settings = settings,
            notes = notes,
            readers = readers,
            userdata = userdata,
        )
        return merged to counts
    }

    /** الأحدث مراجعةً؛ وعند التساوي الأكثر تكرارًا؛ وعند التساوي المحلي (الدمج ما بيرجّعش لورا). */
    private fun newerCard(mine: Hifz.Item, theirs: Hifz.Item): Hifz.Item = when {
        theirs.lastDay > mine.lastDay -> theirs
        theirs.lastDay < mine.lastDay -> mine
        theirs.reps > mine.reps -> theirs
        else -> mine
    }

    private fun mergePrayer(
        local: PrayerState?,
        file: PrayerState?,
        defaults: PrayerState?,
        bump: () -> Unit,
    ): PrayerState? {
        if (file == null) return local
        if (local == null) { bump(); return file }
        val d = defaults
        fun pickD(l: Double, f: Double, def: Double): Double =
            if (d != null && l == def && f != def) { bump(); f } else l

        val voice = LinkedHashMap(local.voice)
        for ((p, v) in file.voice) {
            val mine = local.voice[p]
            val defV = d?.voice?.get(p)
            val take = mine == null || (defV != null && mine == defV && v != defV)
            if (take && voice[p] != v) { voice[p] = v; bump() }
        }
        val on = if (d != null && local.on == d.on && file.on != d.on) { bump(); file.on } else local.on
        val method = if (d != null && local.method == d.method && file.method != d.method) { bump(); file.method } else local.method
        val manualMin = if (d != null && local.manualMin == d.manualMin && file.manualMin != d.manualMin) {
            bump(); file.manualMin
        } else local.manualMin
        val dstAuto = if (d != null && local.dstAuto == d.dstAuto && file.dstAuto != d.dstAuto) {
            bump(); file.dstAuto
        } else local.dstAuto
        return PrayerState(
            lat = if (d != null) pickD(local.lat, file.lat, d.lat) else local.lat,
            lng = if (d != null) pickD(local.lng, file.lng, d.lng) else local.lng,
            method = method,
            on = on,
            voice = voice,
            manualMin = manualMin,
            dstAuto = dstAuto,
        )
    }
}
