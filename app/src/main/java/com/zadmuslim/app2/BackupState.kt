/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import zadcore.Hifz
import zadcore.Khatma

/**
 * الحالة اللي بتتصدّر وتتستورد — نموذج نقي (Kotlin + zadcore، بلا أندرويد وبلا Compose) عشان
 * الترميز والدمج يتختبروا على JVM زي ما هما، والطبقة الوحيدة اللي بتلمس المخازن الحقيقية هي [BackupIo].
 *
 * الأقسام السبعة هي كل اللي بيتحفظ للمستخدم في المخزن المشفّر:
 * القراءة (موضع + إشارات + مواضع السور) · الحفظ بالتباعد · خطة الختمة · إعدادات الصلاة ·
 * الإعدادات العامة · ملاحظات القارئ · إعدادات القارئ.
 * تفضيل القفل بالبصمة **مش** هنا: إعداد أمان خاص بالجهاز، ونقله لجهاز تاني قرار أمني مش نسخة احتياطية.
 */

/** موضع القراءة والإشارات ومواضع السور — من Store. */
data class ReadingState(
    val lastRead: Int = 0,
    val bookmarks: List<Int> = emptyList(),
    val resume: Map<Int, Int> = emptyMap(),
)

/** إعدادات الصلاة والأذان — مرآة [PrayerSettings.S] حقلًا بحقل. */
data class PrayerState(
    val lat: Double,
    val lng: Double,
    val method: String,
    val on: List<String>,
    val voice: Map<String, String>,
    val manualMin: Int,
    val dstAuto: Boolean,
)

/** الإعدادات العامة — كل واحدة مفتاح مستقل في المخزن المشفّر. */
data class SettingsState(
    val theme: String = "",
    val viewMode: String = "",
    val appIcon: String = "",
    val uiDir: String = "",
    val muezzin: String = "",
    val clockMin: Int = 0,
    val liTab: String = "",
    val boostLine: String = "",
    val hijriOffset: Int = 0,
    val gregOffset: Int = 0,
)

/** كل اللي الملف بيحمله. */
data class BackupState(
    val reading: ReadingState = ReadingState(),
    val hifz: List<Hifz.Item> = emptyList(),
    val khatma: Khatma.Plan? = null,
    val prayer: PrayerState? = null,
    val settings: SettingsState = SettingsState(),
    val notes: Map<String, String> = emptyMap(),
    val readers: Map<String, String> = emptyMap(),
    /** شاشات بيانات المستخدم: مفتاح `ud:<id>` ⇄ محتواه (سجل/مفاتيح/مدخلات). */
    val userdata: Map<String, String> = emptyMap(),
)

/** أرقام الرسالة اللي المستخدم بيشوفها بعد الاستيراد — كلها محسوبة من الدمج، مش تقدير. */
data class MergeCounts(
    val bookmarksAdded: Int = 0,
    val resumeUpdated: Int = 0,
    val hifzMerged: Int = 0,
    val khatmaAdvanced: Boolean = false,
    val prayerFields: Int = 0,
    val settingsFields: Int = 0,
    val notesAdded: Int = 0,
    val readersAdded: Int = 0,
    val positionApplied: Boolean = false,
) {
    val changed: Boolean
        get() = bookmarksAdded + resumeUpdated + hifzMerged + prayerFields + settingsFields +
            notesAdded + readersAdded > 0 || khatmaAdvanced || positionApplied
}

/**
 * ترميز/فك ترميز الحالة. الترتيب هو ترتيب الحالة نفسها: نفس الحالة بتطلع نفس البايتات بالظبط،
 * فالبصمة قابلة للمقارنة، والاستيراد بيرجّع الحالة بنفس ترتيبها (الاختبار بيثبت ده بالمساواة الكاملة).
 *
 * فك الترميز بيرجع null لو الشكل مش مطابق. مش بيخمّن ومش بيصلّح بالصمت: الملف اللي مش سليم بيترفض
 * برسالة، مش بيتحوّل لحالة نصّها صح.
 */
object BackupStateCodec {

    const val K_READING = "reading"
    const val K_HIFZ = "hifz"
    const val K_KHATMA = "khatma"
    const val K_PRAYER = "prayer"
    const val K_SETTINGS = "settings"
    const val K_NOTES = "notes"
    const val K_READERS = "readers"
    const val K_USERDATA = "userdata"

    fun encode(s: BackupState): BVal.Obj = bObj(
        K_READING to bObj(
            "lastRead" to bInt(s.reading.lastRead),
            "bookmarks" to BVal.Arr(s.reading.bookmarks.map { bInt(it) }),
            "resume" to bObjOf(s.reading.resume.entries.map { it.key.toString() to bInt(it.value) }),
        ),
        K_HIFZ to BVal.Arr(s.hifz.map { c ->
            bObj(
                "id" to bStr(c.id),
                "kind" to bStr(c.kind.id),
                "title" to bStr(c.title),
                "ref" to bStr(c.ref),
                "due" to bInt(c.due),
                "added" to bInt(c.added),
                "ease" to bDouble(Hifz.saneEase(c.ease)),
                "interval" to bInt(c.interval),
                "reps" to bInt(c.reps),
                "lapses" to bInt(c.lapses),
                "lastGrade" to bInt(c.lastGrade),
                "lastDay" to bInt(c.lastDay),
            )
        }),
        K_KHATMA to (s.khatma?.let {
            bObj(
                "targetDay" to bInt(it.targetDay),
                "nextPage" to bInt(it.nextPage),
                "maxDailyPages" to bInt(it.maxDailyPages),
            )
        } ?: BVal.Null),
        K_PRAYER to (s.prayer?.let {
            bObj(
                "lat" to bDouble(it.lat),
                "lng" to bDouble(it.lng),
                "method" to bStr(it.method),
                "on" to BVal.Arr(it.on.map { p -> bStr(p) }),
                "voice" to bObjOf(it.voice.entries.map { e -> e.key to bStr(e.value) }),
                "manualMin" to bInt(it.manualMin),
                "dstAuto" to bBool(it.dstAuto),
            )
        } ?: BVal.Null),
        K_SETTINGS to bObj(
            "theme" to bStr(s.settings.theme),
            "viewMode" to bStr(s.settings.viewMode),
            "appIcon" to bStr(s.settings.appIcon),
            "uiDir" to bStr(s.settings.uiDir),
            "muezzin" to bStr(s.settings.muezzin),
            "clockMin" to bInt(s.settings.clockMin),
            "liTab" to bStr(s.settings.liTab),
            "boostLine" to bStr(s.settings.boostLine),
            "hijriOffset" to bInt(s.settings.hijriOffset),
            "gregOffset" to bInt(s.settings.gregOffset),
        ),
        K_NOTES to bObjOf(s.notes.entries.map { it.key to bStr(it.value) }),
        K_READERS to bObjOf(s.readers.entries.map { it.key to bStr(it.value) }),
        K_USERDATA to bObjOf(s.userdata.entries.map { it.key to bStr(it.value) }),
    )

    fun decode(o: BVal.Obj): BackupState? {
        val readingObj = o.obj(K_READING) ?: return null
        val bookmarks = readingObj.arr("bookmarks")?.items?.map { it.asInt() ?: return null } ?: return null
        val reading = ReadingState(
            lastRead = (readingObj.int("lastRead") ?: return null).coerceIn(0, Khatma.FINISHED_PAGE),
            bookmarks = bookmarks,
            resume = intMap(readingObj.obj("resume") ?: return null) ?: return null,
        )

        val hifzArr = o.arr(K_HIFZ) ?: return null
        val hifz = ArrayList<Hifz.Item>(hifzArr.items.size)
        for (raw in hifzArr.items) {
            val c = raw.asObj() ?: return null
            hifz.add(decodeItem(c) ?: return null)
        }

        val khatma = when (val k = o.field(K_KHATMA)) {
            null, is BVal.Null -> null
            else -> {
                val c = k.asObj() ?: return null
                val target = c.int("targetDay") ?: return null
                val next = c.int("nextPage") ?: return null
                val maxDaily = c.int("maxDailyPages") ?: return null
                Khatma.Plan(
                    targetDay = target,
                    nextPage = next.coerceIn(1, Khatma.FINISHED_PAGE),
                    maxDailyPages = maxDaily.coerceIn(1, Khatma.MAX_DAILY_PAGES),
                )
            }
        }

        val prayer = when (val p = o.field(K_PRAYER)) {
            null, is BVal.Null -> null
            else -> {
                val c = p.asObj() ?: return null
                val lat = c.double("lat") ?: return null
                val lng = c.double("lng") ?: return null
                if (!lat.isFinite() || !lng.isFinite() || lat !in -90.0..90.0 || lng !in -180.0..180.0) return null
                PrayerState(
                    lat = lat,
                    lng = lng,
                    method = c.str("method") ?: return null,
                    on = c.arr("on")?.items?.map { it.asStr() ?: return null } ?: return null,
                    voice = strMap(c.obj("voice") ?: return null) ?: return null,
                    manualMin = c.int("manualMin") ?: return null,
                    dstAuto = c.bool("dstAuto") ?: return null,
                )
            }
        }

        val set = o.obj(K_SETTINGS) ?: return null
        val settings = SettingsState(
            theme = set.str("theme") ?: return null,
            viewMode = set.str("viewMode") ?: return null,
            appIcon = set.str("appIcon") ?: return null,
            uiDir = set.str("uiDir") ?: return null,
            muezzin = set.str("muezzin") ?: return null,
            clockMin = set.int("clockMin") ?: return null,
            liTab = set.str("liTab") ?: return null,
            boostLine = set.str("boostLine") ?: return null,
            hijriOffset = set.int("hijriOffset") ?: return null,
            gregOffset = set.int("gregOffset") ?: return null,
        )

        return BackupState(
            reading = reading,
            hifz = hifz,
            khatma = khatma,
            prayer = prayer,
            settings = settings,
            notes = strMap(o.obj(K_NOTES) ?: return null) ?: return null,
            readers = strMap(o.obj(K_READERS) ?: return null) ?: return null,
            userdata = strMap(o.obj(K_USERDATA) ?: return null) ?: return null,
        )
    }

    /**
     * فك ترميز متساهل لملف من إصدار أقدم (v1..v2). القاعدة:
     * - القسم اللي مش موجود في الملف بياخد قيمته الافتراضية، والحقل اللي مش موجود جوه قسم موجود
     *   بياخد الافتراضي كمان. الملف القديم ما بيضيعش عشان التطبيق زوّد قسم أو حقل بعد كتابته.
     * - **الحفظ استثناء**: أي عنصر تالف جوه `hifz` يرفض الملف كله. بيانات الحفظ مش قابلة للتخمين،
     *   وسطر ناقص فيها أسوأ من رفض صريح.
     * - القيمة اللي نوعها غلط (مش ناقصة) = تلف ⇒ null، مش افتراضي.
     */
    fun decodeLenient(o: BVal.Obj): BackupState? {
        val reading = when (val r = o.field(K_READING)) {
            null, is BVal.Null -> ReadingState()
            else -> {
                val c = r.asObj() ?: return null
                val lastRead = when (val lr = c.field("lastRead")) {
                    null, is BVal.Null -> 0
                    else -> (lr.asInt() ?: return null).coerceIn(0, Khatma.FINISHED_PAGE)
                }
                val bookmarks = when (val b = c.field("bookmarks")) {
                    null, is BVal.Null -> emptyList()
                    else -> Backup.saneBookmarks(b.asArr()?.items?.map { it.asInt() ?: return null } ?: return null)
                }
                val resume = when (val m = c.field("resume")) {
                    null, is BVal.Null -> emptyMap()
                    else -> intMap(m.asObj() ?: return null) ?: return null
                }
                ReadingState(lastRead = lastRead, bookmarks = bookmarks, resume = resume)
            }
        }

        // الحفظ: مفيش تساهل جوه العنصر الواحد — عنصر تالف = الملف كله يترفض.
        val hifz = when (val h = o.field(K_HIFZ)) {
            null, is BVal.Null -> emptyList()
            else -> {
                val arr = h.asArr() ?: return null
                val out = ArrayList<Hifz.Item>(arr.items.size)
                for (raw in arr.items) {
                    val c = raw.asObj() ?: return null
                    out.add(decodeItem(c) ?: return null)
                }
                out
            }
        }

        val khatma = when (val k = o.field(K_KHATMA)) {
            null, is BVal.Null -> null
            else -> {
                val c = k.asObj() ?: return null
                Khatma.Plan(
                    targetDay = c.int("targetDay") ?: return null,
                    nextPage = (c.int("nextPage") ?: return null).coerceIn(1, Khatma.FINISHED_PAGE),
                    maxDailyPages = (c.int("maxDailyPages") ?: return null).coerceIn(1, Khatma.MAX_DAILY_PAGES),
                )
            }
        }

        val prayer = when (val p = o.field(K_PRAYER)) {
            null, is BVal.Null -> null
            else -> {
                val c = p.asObj() ?: return null
                val lat = c.double("lat") ?: return null
                val lng = c.double("lng") ?: return null
                if (!lat.isFinite() || !lng.isFinite() || lat !in -90.0..90.0 || lng !in -180.0..180.0) return null
                PrayerState(
                    lat = lat,
                    lng = lng,
                    method = c.str("method") ?: "",
                    on = c.arr("on")?.items?.map { it.asStr() ?: return null } ?: emptyList(),
                    voice = when (val v = c.field("voice")) {
                        null, is BVal.Null -> emptyMap()
                        else -> strMap(v.asObj() ?: return null) ?: return null
                    },
                    manualMin = c.int("manualMin") ?: 0,
                    dstAuto = c.bool("dstAuto") ?: true,
                )
            }
        }

        val settings = when (val st = o.field(K_SETTINGS)) {
            null, is BVal.Null -> SettingsState()
            else -> {
                val c = st.asObj() ?: return null
                SettingsState(
                    theme = c.str("theme") ?: "",
                    viewMode = c.str("viewMode") ?: "",
                    appIcon = c.str("appIcon") ?: "",
                    uiDir = c.str("uiDir") ?: "",
                    muezzin = c.str("muezzin") ?: "",
                    clockMin = c.int("clockMin") ?: 0,
                    liTab = c.str("liTab") ?: "",
                    boostLine = c.str("boostLine") ?: "",
                    hijriOffset = c.int("hijriOffset") ?: 0,
                    gregOffset = c.int("gregOffset") ?: 0,
                )
            }
        }

        val notes = when (val n = o.field(K_NOTES)) {
            null, is BVal.Null -> emptyMap()
            else -> strMap(n.asObj() ?: return null) ?: return null
        }
        val readers = when (val rd = o.field(K_READERS)) {
            null, is BVal.Null -> emptyMap()
            else -> strMap(rd.asObj() ?: return null) ?: return null
        }
        // نسخة قديمة (v3) مفيهاش قسم userdata: بيتقرا فاضي، مش خطأ.
        val userdata = when (val u = o.field(K_USERDATA)) {
            null, is BVal.Null -> emptyMap()
            else -> strMap(u.asObj() ?: return null) ?: return null
        }

        return BackupState(
            reading = reading,
            hifz = hifz,
            khatma = khatma,
            prayer = prayer,
            settings = settings,
            notes = notes,
            readers = readers,
            userdata = userdata,
        )
    }

    /** كارت واحد، بنفس تشدّد [zadcore.HifzCodec]: قيمة غلط ⇒ null (السطر كله بيترفض). */
    private fun decodeItem(c: BVal.Obj): Hifz.Item? {
        val id = c.str("id") ?: return null
        if (id.isBlank()) return null
        val kind = Hifz.Kind.byId(c.str("kind") ?: return null) ?: return null
        val title = c.str("title") ?: return null
        val ref = c.str("ref") ?: return null
        val due = c.int("due") ?: return null
        val added = c.int("added") ?: return null
        val ease = c.double("ease") ?: return null
        if (!ease.isFinite()) return null
        val interval = c.int("interval") ?: return null
        val reps = c.int("reps") ?: return null
        val lapses = c.int("lapses") ?: return null
        val lastGrade = c.int("lastGrade") ?: return null
        val lastDay = c.int("lastDay") ?: return null
        if (lastGrade < Hifz.NEVER || lastGrade > Hifz.TOP_GRADE) return null
        return Hifz.Item(
            id = id,
            kind = kind,
            title = title,
            ref = ref,
            due = due,
            added = added,
            ease = Hifz.saneEase(ease),
            interval = if (interval < 0) 0 else interval,
            reps = if (reps < 0) 0 else reps,
            lapses = if (lapses < 0) 0 else lapses,
            lastGrade = lastGrade,
            lastDay = lastDay,
        )
    }

    private fun intMap(o: BVal.Obj): Map<Int, Int>? {
        val out = LinkedHashMap<Int, Int>(o.fields.size * 2)
        for ((k, v) in o.fields) out[k.toIntOrNull() ?: return null] = v.asInt() ?: return null
        return out
    }

    private fun strMap(o: BVal.Obj): Map<String, String>? {
        val out = LinkedHashMap<String, String>(o.fields.size * 2)
        for ((k, v) in o.fields) out[k] = v.asStr() ?: return null
        return out
    }
}
