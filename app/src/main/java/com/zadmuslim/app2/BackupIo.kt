/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import com.zadmuslim.app2.deeds.DeedsBackup
import com.zadmuslim.app2.deeds.DeedsStore

import android.content.Context
import zadcore.Hifz
import zadcore.Khatma

/**
 * الطبقة اللي بتوصل الملف بالمخازن الحقيقية. هي المكان الوحيد اللي بيلمس Store وHifzStore وPrayerSettings…
 * وكل المنطق القابل للاختبار (الصيغة · الدمج · الرسائل) برّه هنا، نقي على JVM.
 *
 * قاعدة واحدة بتحكم كل الدوال دي: **القراءة كلها الأول، والكتابة في الآخر ومرة واحدة**.
 * أي ملف مرفوض بيرجع رسالة من غير ما يلمس أي مخزن، فمستحيل ملف تالف يمسح اللي موجود.
 */
object BackupIo {

    /** ليه الاستيراد مش ممكن دلوقتي، أو null لو ممكن. */
    fun blocked(): String? = when {
        SafeMode.on -> "الوضع الآمن: لا يمكن الحفظ الآن"
        KeyHolder.readOnly -> KeyHolder.why
        else -> null
    }

    // ───────────── لقطة الحالة ─────────────

    /** الحالة الحالية كما هي في المخازن — قراءة فقط، مش بتكتب حاجة. */
    fun snapshot(): BackupState = BackupState(
        reading = ReadingState(
            lastRead = Store.lastRead,
            bookmarks = Store.bookmarks.toList(),
            resume = Store.resume.toMap(),
        ),
        hifz = HifzStore.loadDeck(),
        khatma = HifzStore.loadPlan(),
        prayer = appContext()?.let { PrayerSettings.load(it) }?.toState(),
        settings = SettingsState(
            theme = Themes22.Chosen.name,
            viewMode = DisplayModes.read().id,
            appIcon = AppIcons.current.toString(),
            uiDir = ZadIdentity.current.id,
            muezzin = appContext()?.let { Muezzins.chosen(it) } ?: PrayerSettings.DEFAULT_VOICE,
            clockMin = AppClock.get(),
            liTab = LibTabs.read().toString(),
            boostLine = ZadBoost.savedLine ?: "",
            hijriOffset = CalSettings.get(),
            gregOffset = CalSettings.getGregorian(),
        ),
        notes = familyValues(BackupSchema.NOTES),
        readers = familyValues(BackupSchema.READERS),
        // خزنة الأعمال: عقدها في DeedsBackup (مفتاح واحد + دمج اتحاد). قبل كده كانت بره النسخة خالص،
        // فمستخدم بيغيّر جهاز كان بيخسر سجل أعماله وهو متأكد إنه أخد نسخة.
        userdata = familyValues(BackupSchema.USERDATA) +
            (appContext()?.let { mapOf(DeedsBackup.KEY to DeedsBackup.export(DeedsStore.load(it))) } ?: emptyMap()),
    )

    /** الأوضاع الافتراضية اللي الدمج بيقيس عليها «المستخدم غيّر ولا لسه؟». */
    fun defaults(): BackupState = BackupState(
        reading = ReadingState(),
        hifz = emptyList(),
        khatma = null,
        prayer = PrayerSettings.DEFAULT.toState(),
        settings = SettingsState(
            theme = Themes22.SPEC[0].name,
            viewMode = DisplayModes.Mode.Scroll.id,
            appIcon = AppIcons.DEFAULT.toString(),
            uiDir = ZadIdentity.A.id,
            muezzin = PrayerSettings.DEFAULT_VOICE,
            clockMin = AppClock.DEFAULT,
            liTab = "0",
            boostLine = "",
            hijriOffset = Calendars.HijriOffset.DEFAULT,
            gregOffset = Calendars.GregorianOffset.DEFAULT,
        ),
        notes = emptyMap(),
        readers = emptyMap(),
        userdata = emptyMap(),
    )

    // ───────────── التصدير ─────────────

    /** الملف كامل كنص UTF-8. [password] اختياري: من غيره الملف مقروء، وبيه حاوية مشفّرة. */
    fun exportBody(password: CharArray? = null): String = Backup.export(
        state = snapshot(),
        createdAt = java.time.Instant.now().toString(),
        appVersion = appVersion(),
        password = password,
    )

    // ───────────── الاستيراد ─────────────

    /**
     * بيقرا الملف، يتحقق منه، يدمجه مع اللي موجود، وبعدين يكتب. بيرجع السطر اللي المستخدم بيشوفه.
     * لو الملف مرفوض: رسالة عربية، ومفيش أي كتابة.
     */
    fun importBody(text: String, ctx: Context? = null, password: CharArray? = null): String {
        // 2026-12-11 (red team، 2c): الاستيراد بيكتب، والكتابة مرفوضة والحالة مقفولة. الرسالة بتقول ده
        // بدل ما تقول «تم الاستيراد» على كتابة ما حصلتش.
        if (CryptoStore.locked) return "الحالة مقفولة، فمفيش استيراد. استخدم «إعادة تهيئة» أو «استرجاع من نسخة احتياطية»."
        blocked()?.let { return it }
        val read = Backup.read(text, password)
        if (read is Backup.Outcome.Rejected) return read.reason
        val ok = read as Backup.Outcome.Ok
        val file = ok.state

        val local = snapshot()
        val (merged, counts) = BackupMerge.merge(local, file, defaults())
        val refused = apply(ctx ?: appContext(), local, merged)
        val done = BackupMessages.importDone(counts) + (if (refused > 0) " " + BackupMessages.refusedKeys(refused) else "")
        val from = ok.migratedFrom
        return if (from == null) done else done + " " + BackupMessages.migratedNote(from)
    }

    // ───────────── الكتابة ─────────────

    /**
     * بيكتب اللي اتغيّر بس، وكل كتابة في حارسها. الترتيب مقصود: المخزن اللي بيفشل ما بيوقفش الباقي —
     * المستخدم لازم ياخد أكبر قدر ممكن من ملفه، والرسالة بتقول اللي حصل.
     */
    private fun apply(ctx: Context?, local: BackupState, merged: BackupState): Int {
        val c = ctx ?: appContext()
        // عدد المفاتيح اللي الملف جابها واسمها مش صالح للحفظ، أو الكتابة بتاعتها فشلت. بتتقال للمستخدم، مش بتتسكت.
        var refused = 0

        if (merged.reading != local.reading) {
            androidx.compose.runtime.snapshots.Snapshot.withMutableSnapshot {
                Store.bookmarks.clear()
                Store.bookmarks.addAll(Backup.saneBookmarks(merged.reading.bookmarks))
                Store.lastRead = merged.reading.lastRead
                Store.resume.clear()
                Store.resume.putAll(merged.reading.resume)
            }
            // 2026-12-13: الكتابة اللي فشلت بتتعدّ «مرفوضة» وتتقال للمستخدم، مش تتبلع.
            if (!Guard.safe("bak-apply-reading", false) { Store.persistNow() }) refused++
        }

        if (merged.hifz != local.hifz) if (!Guard.safe("bak-apply-hifz", false) { HifzStore.saveDeck(merged.hifz) }) refused++
        if (merged.khatma != local.khatma) if (!Guard.safe("bak-apply-khatma", false) { HifzStore.savePlan(merged.khatma) }) refused++

        val mp = merged.prayer
        if (c != null && mp != null && mp != local.prayer) {
            if (!Guard.safe("bak-apply-prayer", false) { PrayerSettings.save(c, mp.toS()) }) refused++
        }

        val ms = merged.settings
        val ls = local.settings
        if (ms.theme != ls.theme && Themes22.Chosen.isPaintable(ms.theme)) {
            if (!Guard.safe("bak-apply-theme", false) { Themes22.Chosen.select(ms.theme) }) refused++
        }
        if (ms.viewMode != ls.viewMode) {
            if (!Guard.safe("bak-apply-view", false) { DisplayModes.write(DisplayModes.byId(ms.viewMode)) }) refused++
        }
        if (c != null && ms.appIcon != ls.appIcon) {
            if (!Guard.safe("bak-apply-icon", false) { AppIcons.select(c, ms.appIcon.toIntOrNull() ?: AppIcons.DEFAULT) }) refused++
        }
        if (ms.uiDir != ls.uiDir) if (!Guard.safe("bak-apply-dir", false) { ZadIdentity.select(ms.uiDir) }) refused++
        if (c != null && ms.muezzin != ls.muezzin) {
            if (!Guard.safe("bak-apply-muezzin", false) { Muezzins.choose(c, ms.muezzin) }) refused++
        }
        if (c != null && ms.clockMin != ls.clockMin) if (!Guard.safe("bak-apply-clock", false) { AppClock.save(c, ms.clockMin) }) refused++
        if (ms.liTab != ls.liTab) if (!Guard.safe("bak-apply-libtab", false) { LibTabs.write(ms.liTab.toIntOrNull() ?: 0) }) refused++
        if (c != null && ms.hijriOffset != ls.hijriOffset) {
            if (!Guard.safe("bak-apply-hijri", false) { CalSettings.save(c, ms.hijriOffset) }) refused++
        }
        if (c != null && ms.gregOffset != ls.gregOffset) {
            if (!Guard.safe("bak-apply-greg", false) { CalSettings.saveGregorian(c, ms.gregOffset) }) refused++
        }

        for ((name, value) in merged.notes) {
            if (local.notes[name] == value) continue
            val rest = name.removePrefix("note:")
            val book = rest.substringBefore(":")
            val ref = rest.substringAfter(":", "")
            if (book.isEmpty()) continue
            // 2026-12-11 (red team): مفتاح جاي من الملف = مسار محتمل؛ المخزن بيرفضه، ونسجّل الرفض صريحًا.
            if (!noteNameOk(name)) { ErrLog.log("BAK", "note key refused: " + LogRedact.clean(name).take(80)); refused++; continue }
            if (!Guard.safe("bak-apply-note", false) { Notes.write(book, ref, value) }) refused++
        }
        for ((name, value) in merged.readers) {
            if (local.readers[name] == value) continue
            if (!readerNameOk(name)) { ErrLog.log("BAK", "reader key refused: " + LogRedact.clean(name).take(80)); refused++; continue }
            // إعدادات القارئ بتتكتب على نفس المفتاح؛ النسخة اللي في ذاكرة العملية بتتحدّث مع أول إعادة فتح.
            if (!Guard.safe("bak-apply-reader", false) { applyReader(name, value) }) refused++
        }
        for ((name, value) in merged.userdata) {
            if (local.userdata[name] == value) continue
            // خزنة الأعمال: الاستيراد دمج اتحاد — يوم مسجَّل ما بيتمسحش، وتكرار الاستيراد بنفس النتيجة.
            if (name == DeedsBackup.KEY) {
                if (c != null) {
                    val next = DeedsBackup.import(value, DeedsStore.load(c))
                    if (!Guard.safe("bak-apply-deeds", false) { DeedsStore.save(c, next) }) refused++
                }
                continue
            }
            if (!name.startsWith(UserData.PREFIX)) { ErrLog.log("BAK", "ud key refused"); refused++; continue }
            // 2026-12-11 (G22): نفس السبب — التفويض لخيط `crypto-writer` بلا executor جديد. بنستنى كل كتابة
            // عشان الاستيراد ما يرجّعش قبل ما القيم تتفلش، والشاشة اللي بعدها تقرا اللي اتكتب فعلًا.
            // 2026-12-13: النتيجة كانت بتترمي — الاستيراد كان بيرجّع «نجح» ومفاتيح المستخدم ما اتكتبتش.
            if (!Guard.safe("bak-apply-ud", false) { CryptoStore.writeWait(name, value.toByteArray(Charsets.UTF_8)) }) refused++
        }
        return refused
    }

    // ───────────── أدوات ─────────────

    /** قيم عائلة مفاتيح من المخزن المشفّر (ملاحظات · إعدادات قارئ). */
    private fun familyValues(kind: String): Map<String, String> {
        if (!CryptoStore.ready) return emptyMap()
        val files = Guard.safe("bak-family-list", emptyList<java.io.File>()) {
            CryptoStore.dir.listFiles()?.toList() ?: emptyList()
        }
        val out = LinkedHashMap<String, String>()
        for (f in files) {
            if (!f.isFile) continue
            // الملفات القديمة بالاسم المنطقي الخام بتتنقل لاسمها المشتق مع أول قراءة؛ ما بتتحسبش مرتين.
            if (!CryptoStore.isCanonical(f.name)) continue
            val name = CryptoStore.logicalName(f.name)
            val mine = when (kind) {
                BackupSchema.NOTES -> name.startsWith("note:")
                BackupSchema.USERDATA -> name.startsWith(UserData.PREFIX)
                else -> isReaderKey(name)
            }
            if (!mine) continue
            val text = Guard.safe("bak-family-read", "") { CryptoStore.read(name)?.let { String(it) } ?: "" }
            if (text.isNotEmpty()) out[name] = text
        }
        return out
    }

    /* 2026-12-11 (red team، 1-B): التحقق عند الحدود. المخزن بيقبل كل اسم الكود بينتجه، والتحقق الضيق هنا
       على الأسماء الوحيدة غير الموثوقة: اللي جاية من ملف نسخة احتياطية. العائلات المعلنة بس، وأى اسم تانى
       بيترفض بعدّ ورسالة — فمفيش ملف مستورد يقدر يكتب فوق `state` أو `prayer` أو أى حالة حقيقية. */
    fun readerNameOk(name: String): Boolean = when {
        name == "rf" || name == "rn" -> true
        name.startsWith("rb_") || name.startsWith("rp_") -> name.length > 3 && CryptoStore.nameOk(name)
        else -> false
    }

    /** `note:<book>:<ref>` بعائلاتها: الجزئين مش فاضيين، والاسم كله صالح. */
    fun noteNameOk(name: String): Boolean {
        if (!name.startsWith("note:")) return false
        val rest = name.removePrefix("note:")
        val book = rest.substringBefore(":")
        val ref = rest.substringAfter(":", "")
        if (book.isEmpty() || ref.isEmpty()) return false
        return CryptoStore.nameOk(name)
    }

    /** كتابة إعداد قارئ واحد (rf · rn · rb_* · rp_*). العائلة معلنة في BackupSchema.DYNAMIC_WRITE_SITES. */
    private fun applyReader(name: String, value: String): Boolean {
        if (!readerNameOk(name)) { ErrLog.log("BAK", "reader key refused: " + LogRedact.clean(name).take(80)); return false }
        if (CryptoStore.writeWait(name, value.toByteArray(Charsets.UTF_8))) return true
        WriteFaults.fail("bak-reader-" + LogRedact.clean(name).take(40))
        return false
    }

    private fun isReaderKey(name: String): Boolean =
        name.startsWith("rb_") || name.startsWith("rp_") || name == "rf" || name == "rn"

    private fun appVersion(): String {
        val ctx = appContext() ?: return ""
        return Guard.safe("bak-version", "") {
            val pm = ctx.packageManager
            @Suppress("DEPRECATION")
            pm.getPackageInfo(ctx.packageName, 0).versionName ?: ""
        }
    }

    /**
     * سياق التطبيق للقراءة بس (الإصدار واسم المؤذن). لو ما اتسابش (تست JVM)، بيرجع null والقراءة
     * بتكمّل من غير اللي محتاج سياق — مش بترمي.
     */
    private fun appContext(): Context? = App.ctx

    private fun PrayerSettings.S.toState(): PrayerState =
        PrayerState(lat, lng, method, on, voice, manualMin, dstAuto)

    private fun PrayerState.toS(): PrayerSettings.S =
        PrayerSettings.S(lat, lng, method, on, voice, manualMin, dstAuto)
}
