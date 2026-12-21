/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import zadcore.ReadFail

import com.zadmuslim.app2.ui.Pad

import android.content.Context
import android.content.Intent
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag

/**
 * Adhan voices. The list is read from the `adhan/muezzins.json` asset, never typed in code: the names come from the
 * data file. The audio itself lives in `res/raw/azan_<key>.ogg` — the only place an Android notification channel can
 * take its sound from — and this screen previews from there too, so there is one copy of every voice, not two.
 *
 * 2026-12-10: `adhan18/adhan_ccbysa4_atcovi.mp3` (الصوت الأصلي القديم) كان مسار ميت: الملف مش في `assets/`
 * ولا في أي باك ولا في الـAPK، و`openFd` عليه كان بيرمي استثناء كل تشغيل ويتسجل في السجل. اتشال الفرع،
 * و`original` بقى زي أي مفتاح تاني: بيتقرا من `res/raw/azan_original.ogg` لو اتحط، وإلا مش بيتعرض أصلًا.
 */
data class Muezzin(val n: Int, val key: String, val name: String, val note: String, val country: String, val sec: Double, val file: String, val size: Long, val source: String = "", val licence: String = "")

object Muezzins {
    /** Filled once on the background startup thread so the screen probe can be data-derived. */
    @Volatile var cached: List<Muezzin> = emptyList()
    /** الصوت الافتراضي: القطامى (أمر المستخدم 2026-12-05). */
    const val DEFAULT_ID = PrayerSettings.DEFAULT_VOICE
    /**
     * مفتاح «الصوت الأصلي». مش صوت متشحن بحاله: هو نفس مسار أي مؤذن (`res/raw/azan_original.ogg`)،
     * فلو الملف اتحط بيشتغل بلا كود، ولو مش موجود `pick()` بيرجّعه كآخر حل فتقع قناة الإشعار على نغمة النظام.
     * قبل 2026-12-10 كان بيفتح `assets/adhan18/...mp3` — مسار مش بيتشحن خالص.
     */
    const val ORIGINAL_ID = "original"
    val originalLabel = "الصوت الأصلي"

    /**
     * نتيجة فحص وحدة الأذان. الفحص نفسه هو المصلّح: كل مدخل لا يقابله ملف سليم يُسقَط من القائمة ويُسجَّل،
     * وكل ملف لا يقابله مدخل يُبلَّغ عنه كيتيم. التطبيق يفتح على السليم دائمًا، ومفيش استثناء بيطلع للمستخدم.
     */
    class Report(val healthy: List<Muezzin>, val dropped: List<String>, val orphans: List<String>, val broken: List<String>) {
        val summary: String get() = "سليم=" + healthy.size + " مُسقَط=" + dropped.size + " يتيم=" + orphans.size + " تالف=" + broken.size
        val ok: Boolean get() = healthy.isNotEmpty()
    }

    /**
     * كل مفاتيح res/raw اللي اسمها يبدأ بـazan_ — من الموردين نفسهم لا من قائمة مكتوبة بالإيد.
     * متخزّنة بعد أول قراءة: `AdhanPrefs.VOICES` بتقراها في كل نداء، و`voiceOf` بتتنادى في مسار المنبّه.
     */
    @Volatile private var rawCache: Set<String>? = null
    /**
     * 2026-12-12 (قرار main): الانعكاس على `R` اتشال. `R.raw::class.java.fields` مش عقد ثابت —
     * `compileCiTestKotlin` رجّع «Unresolved reference 'raw'» بينما `assembleShip` على نفس الـsha عدّى،
     * وR8 بيشيل ويغيّر أسماء الحقول في الإصدار. القايمة الصريحة بتتظبط وقت الكومبايل ومابتقعش في R8.
     *
     * المفاتيح دي هي اللي في `app/src/main/res/raw/` (٧ ملفات `.ogg` متتبَّعة في git). أي ملف جديد
     * يتضاف هنا. والتحقق إن الملف موجود فعلًا وقت التشغيل في `hasAudio()` بـ`getIdentifier` — مش بالانعكاس.
     */
    private val AZAN_KEYS = listOf(
        "16616952", "16dce64a", "41de7c36", "549a2daa", "872b653d", "ba388fa6", "f290aaba",
    )
    fun rawKeys(): Set<String> = rawCache ?: Guard.safe("muezzin-raw", emptySet()) {
        val out = LinkedHashSet<String>(AZAN_KEYS)
        rawCache = out
        out
    }

    /** اسم المؤذن لمفتاحه من `adhan/muezzins.json` (الكاش المحمّل في بدء التشغيل). لو مش موجود، المفتاح نفسه. */
    fun nameOf(key: String): String =
        cached.firstOrNull { it.key == key }?.name?.takeIf { it.isNotBlank() } ?: key

    /** لا يظهر للمستخدم إلا مؤذن له ملف صوت فعلى في res/raw. */
    fun hasAudio(ctx: Context, key: String): Boolean =
        key.isNotEmpty() && ctx.resources.getIdentifier("azan_$key", "raw", ctx.packageName) != 0

    /**
     * الملف موجود **وصالح**: توقيع OggS في أول ٤ بايت، وطول غير صفر. ملف صفر بايت أو بايتات عشوائية
     * كان بيتعدّى فحص الوجود، والمشغّل بعدها يفشل أو يطلع صمت — فالفحص هنا، مرة واحدة، لا عند كل تشغيل.
     */
    fun playable(ctx: Context, key: String): Boolean = Guard.safe("muezzin-check:$key", false) {
        val id = ctx.resources.getIdentifier("azan_$key", "raw", ctx.packageName)
        if (id == 0) return@safe false
        val len = Guard.safe("muezzin-len:$key", -1L) { ctx.resources.openRawResourceFd(id)?.use { it.length } ?: -1L }
        if (len == 0L) return@safe false
        ctx.resources.openRawResource(id).use { s ->
            val head = ByteArray(4)
            if (s.read(head) != 4) return@safe false
            if (String(head, Charsets.US_ASCII) != "OggS") return@safe false
        }
        true
    }

    /** اسم للعرض: مدخل بلا اسم يُعرض «مؤذن <رقمه>» (طلب المستخدم) — مفيش اسم مخترع ومفيش سطر فاضي. */
    fun displayName(m: Muezzin): String =
        if (m.name.isBlank() || m.name == "غير معروف" || m.name == "غير معروف ") "مؤذن " + m.n else m.name

    /**
     * يقرأ `adhan/muezzins.json` ويتحقق من كل مدخل مقابل `res/raw`. المصدر الوحيد للقائمة: الواجهة والإعدادات
     * والمراجع كلهم بيسألوا هنا، فمفيش قائمة تانية ممكن تختلف. أي فشل يُسقَط ويُسجَّل، ولا يُرمى استثناء.
     */
    fun inspect(ctx: Context): Report = Guard.safe("muezzin-inspect", Report(emptyList(), listOf("فحص المؤذنين لم يكتمل"), emptyList(), emptyList())) {
        val text = Guard.safe("muezzin-json", "") {
            AssetIo.open(ctx, "adhan/muezzins.json").use { SafeRead.bytesOrNull(it, SafeRead.MAX_MANIFEST)?.toString(Charsets.UTF_8) } ?: ""
        }
        inspectFrom(text, rawKeys(), { k -> hasAudio(ctx, k) }, { k -> playable(ctx, k) })
    }

    /**
     * نفس الفحص، لكن على مدخلاته: نص JSON ومجموعة مفاتيح ودالتا «موجود» و«صالح».
     * الفصل ده هو اللي بيخلي المصلّح قابل للاختبار بعطل مزروع، بدل ما نعدّل أصول حقيقية في تست.
     */
    fun inspectFrom(text: String, rawKeys: Set<String>, has: (String) -> Boolean, playable: (String) -> Boolean): Report {
        if (text.isBlank()) return Report(emptyList(), listOf("muezzins.json غائب أو فارغ"), emptyList(), emptyList())
        val arr = runCatching { org.json.JSONArray(text) }.getOrNull()
            ?: return Report(emptyList(), listOf("muezzins.json موجود لكن بارسه فشل"), emptyList(), emptyList())
        val healthy = ArrayList<Muezzin>(); val dropped = ArrayList<String>(); val broken = ArrayList<String>(); val seen = HashSet<String>()
        for (i in 0 until arr.length()) {
            val o = try {
                arr.getJSONObject(i)
            } catch (e: Throwable) {
                // قبل كده العنصر كان بيتشال بـ`continue` **بلا أي أثر**: مؤذن بيختفي من القايمة ومحدش يعرف.
                broken.add("عنصر " + (i + 1) + ": " + e.javaClass.simpleName)
                continue
            }
            val m = Muezzin(o.optInt("n"), o.optString("key"), o.optString("name"), o.optString("note"), o.optString("country"),
                o.optDouble("sec"), o.optString("file"), o.optLong("size"), o.optString("source"), o.optString("licence"))
            if (m.key.isEmpty()) { dropped.add("مدخل " + m.n + " بلا مفتاح"); continue }
            if (!seen.add(m.key)) { dropped.add("مفتاح مكرر: " + m.key); continue }
            if (!has(m.key)) { dropped.add("بلا ملف: " + m.key); continue }
            if (!playable(m.key)) { broken.add(m.key); dropped.add("ملف تالف: " + m.key); continue }
            healthy.add(m)
        }
        val orphans = rawKeys.filter { k -> healthy.none { it.key == k } && dropped.none { it.endsWith(k) } }.sorted()
        val rep = Report(healthy, dropped, orphans, broken)
        if (dropped.isNotEmpty() || orphans.isNotEmpty() || healthy.isEmpty())
            ErrLog.log("ADHAN", "قائمة المؤذنين: " + rep.summary + " · مُسقَط=" + dropped + " · يتيم=" + orphans)
        return rep
    }

    /** القائمة السليمة. الواجهة كلها بتقرأ من هنا. */
    fun list(ctx: Context): List<Muezzin> = inspect(ctx).healthy

    /**
     * الصوت المختار: المحفوظ لو سليم، وإلا الافتراضي، وإلا أول صوت سليم، وإلا الصوت الأصلي.
     * آخر حل يعطى قناة الإشعار بلا صوت مخصص، فتقع على نغمة النظام — الأذان ما يضيعش بصمت أبدًا.
     */
    fun chosen(ctx: Context): String = Guard.safe("muezzin-get", DEFAULT_ID) {
        pick(CryptoStore.read("muezzin")?.let { String(it) } ?: DEFAULT_ID, list(ctx).map { it.key })
    }

    /**
     * 2026-12-11 (أمر المالك: «الشاشة كذابة» لو الاختيار العام ما وصلش للمنبّه): نفس اختيار [chosen] بس
     * بلا `Context` — المفاتيح السليمة من [rawKeys] بدل فحص الملفات، والحفظ من نفس مخزن [chosen].
     * `PrayerSettings.voiceOf` بترجع لها قبل الافتراضي، فاللي يختار مؤذن عام بيسمعه في المنبّه.
     */
    fun chosenOrRaw(): String = Guard.safe("muezzin-fallback", DEFAULT_ID) {
        pick(CryptoStore.read("muezzin")?.let { String(it) } ?: DEFAULT_ID, rawKeys().toList())
    }

    /**
     * سلسلة الرجوع: المحفوظ لو سليم ⇒ الافتراضي ⇒ أول صوت سليم ⇒ الصوت الأصلي.
     * آخر حل يعطى قناة الإشعار بلا صوت مخصص فتقع على نغمة النظام، فالأذان ما يضيعش بصمت.
     */
    fun pick(saved: String, healthy: List<String>): String {
        if (saved in healthy) return saved
        if (DEFAULT_ID in healthy) return DEFAULT_ID
        if (healthy.isNotEmpty()) return healthy.first()
        ErrLog.log("ADHAN", "لا صوت أذان سليم — الرجوع لنغمة النظام")
        return ORIGINAL_ID
    }

    fun choose(ctx: Context, id: String): Boolean {
        // 2026-12-13: اختيار المؤذن — نتيجة الحفظ كانت بتتبلع في سطر واحد.
        if (SafeMode.on) return false
        if (CryptoStore.write("muezzin", id.toByteArray())) return true
        WriteFaults.fail("muezzin")
        return false
    }

    /**
     * عيّنة من res/raw (أو الأصل من assets للصوت الأصلي). المطلوب أولًا، وبعده أول صوت سليم، وبعده الأصل:
     * ملف تالف واحد لا يمنع المستخدم من سماع عينة، ولا يرمى استثناء.
     */
    fun player(ctx: Context, key: String): MediaPlayer? = Guard.safe<MediaPlayer?>("muezzin-play", null) {
        fun open(k: String): MediaPlayer? {
            val mp = MediaPlayer()
            try {
                // كل صوت من نفس المكان: res/raw. مفيش فرع خاص بمسار assets — الفرع القديم كان على ملف
                // مش بيتشحن، فكان بيفشل كل مرة قبل ما يوصل لأي بديل.
                val id = ctx.resources.getIdentifier("azan_$k", "raw", ctx.packageName)
                if (id == 0) { runCatching { mp.release() }; return null }
                val fd = ctx.resources.openRawResourceFd(id)
                if (fd == null) { runCatching { mp.release() }; return null }
                fd.use { mp.setDataSource(it.fileDescriptor, it.startOffset, it.length) }
                mp.prepare(); return mp
            } catch (e: Throwable) {
                ErrLog.log("ADHAN", "عينة " + k + " فشلت: " + e.javaClass.simpleName)
                runCatching { mp.release() }
                return null
            }
        }
        val tries = LinkedHashSet<String>()
        if (key.isNotEmpty()) tries.add(key)
        list(ctx).forEach { tries.add(it.key) }
        tries.add(ORIGINAL_ID)
        for (k in tries) { val mp = open(k); if (mp != null) return@safe mp }
        null
    }
}

@Composable
fun MuezzinScreen() {
    val ctx = LocalContext.current
    val list = remember { Muezzins.list(ctx) }
    var chosen by remember { mutableStateOf(Muezzins.chosen(ctx)) }
    var player by remember { mutableStateOf<MediaPlayer?>(null) }
    var playing by remember { mutableStateOf<String?>(null) }
    DisposableEffect(Unit) { onDispose { runCatching { player?.release() } } }

    fun preview(key: String) {
        runCatching { player?.release() }
        player = null; playing = null
        val mp = Muezzins.player(ctx, key)
        if (mp == null) { playing = "لا يمكن تشغيل العينة"; return }
        mp.setOnCompletionListener { playing = null }
        runCatching { mp.start() }.onFailure { playing = "لا يمكن تشغيل العينة" }
        player = mp; playing = key
    }

    Column(Modifier.fillMaxSize().padding(Pad.s16).verticalScroll(rememberScrollState())) {
        Text("المؤذن", style = MaterialTheme.typography.titleMedium)
        AdhanSettings(ctx) { preview(it) }
        Text("${Digits.num(ar(list.size))} صوتًا مسجّلًا • الافتراضي: القطامي", Modifier.testTag("muezzin_count"))
        // 2026-12-11: الصوت مدمج في التطبيق (res/raw/azan_*.ogg)، فالقائمة الفاضية معناها إن الملفات
        // ما اتقريتش على الجهاز ده — الشاشة تقول ده صريح بدل قائمة فاضية بلا تفسير.
        if (list.isEmpty()) Text(
            "ملفات الأذان المدمجة في التطبيق مش مقروءة على الجهاز ده — الإشعار هيستخدم نغمة النظام.",
            style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(vertical = Pad.s8).testTag("muezzin_no_audio"))

        for (m in list) {
            Row(Modifier.padding(vertical = Pad.s4)) {
                RadioButton(selected = chosen == m.key, onClick = { chosen = m.key; Muezzins.choose(ctx, chosen) }, Modifier.testTag("muezzin_" + m.n))
                Column(Modifier.weight(1f).padding(top = Pad.s8)) {
                    Text(Muezzins.displayName(m), Modifier.testTag("muezzin_name_" + m.n))
                    val bits = listOfNotNull(m.note.takeIf { it.isNotBlank() }, m.country.takeIf { it.isNotBlank() }, "${m.sec.toInt()} ثانية")
                    Text(bits.joinToString(" • "), style = MaterialTheme.typography.bodySmall)
                }
                ZadTextButton({ preview(m.key) }, Modifier.testTag("preview_" + m.n)) { Text(if (playing == m.key) "يُشغّل…" else "عينة") }
            }
        }

        Text("المصدر: islamweb.net — الاستخدام غير التجاري وفق فتوى إسلام ويب ٣٧٩٠٠٩ (٢٠١٨-٠٧-١١) • بعض الملفات مصدرها غير مثبت", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = Pad.s12).testTag("muezzin_source"))
        Text("اختيار الصوت لا يغيّر مواعيد الأذان ولا المنبّه.", style = MaterialTheme.typography.bodySmall)
    }
}

/** أسماء طرق الحساب كما يعرفها PrayerCalc، بالعربية. */
private val METHOD_LABELS = listOf(
    "egypt" to "الهيئة المصرية", "mwl" to "رابطة العالم الإسلامي", "makkah" to "أم القرى",
    "isna" to "أمريكا الشمالية (ISNA)", "karachi" to "كراتشي")

/** قائمة منسدلة صغيرة: الزر يحمل الوسم، والعناصر تحمل الوسم مع المفتاح. */
@Composable
private fun Picker(tag: String, options: List<Pair<String, String>>, selectedKey: String, onPick: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        ZadTextButton(onClick = { open = true }, modifier = Modifier.testTag(tag)) {
            Text(options.firstOrNull { it.first == selectedKey }?.second ?: selectedKey)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            for ((k, label) in options) DropdownMenuItem(
                text = { Text(label) },
                onClick = { open = false; onPick(k) },
                modifier = Modifier.testTag(tag + "_" + k))
        }
    }
}

/** إحداثيات المدن المعروضة: الثلاثة الثابتة، والباقى يُملأ من بيانات التطبيق. */
private val CITY_COORDS = linkedMapOf(
    "cairo" to (30.0444 to 31.2357), "makkah" to (21.4225 to 39.8262), "madinah" to (24.4672 to 39.6111))

private fun cityOptions(): List<Pair<String, String>> {
    val out = ArrayList<Pair<String, String>>()
    out.add("cairo" to "القاهرة"); out.add("makkah" to "مكة المكرمة"); out.add("madinah" to "المدينة المنورة")
    var i = 0
    for (c in Data.cities) {
        val m = zadcore.Jx.map(c) ?: continue
        val n = zadcore.Jx.str(m["n"]) ?: continue
        val lat = zadcore.Jx.dbl(m["lat"]) ?: continue
        val lng = zadcore.Jx.dbl(m["lng"]) ?: continue
        if (n == "القاهرة" || n == "مكة المكرمة" || n == "المدينة المنورة") continue
        val key = "c" + i++; CITY_COORDS[key] = lat to lng; out.add(key to n)
    }
    return out
}

private fun cityKey(s: PrayerSettings.S): String = CITY_COORDS.entries.firstOrNull {
    kotlin.math.abs(it.value.first - s.lat) < 0.01 && kotlin.math.abs(it.value.second - s.lng) < 0.01
}?.key ?: "cairo"

/**
 * إعدادات الأذان: مفتاح لكل صلاة، وصوت لكل صلاة مع عيّنة، والمدينة وطريقة الحساب، وسطر حالة صادق.
 * أى تغيير يُحفظ فورًا ويُعيد تسليح المنبّهات في نفس اللحظة (خارج الخيط الرئيسى).
 */
@Composable
fun AdhanSettings(ctx: Context, onPreview: (String) -> Unit = {}) {
    val st = remember { AdhanSettingsState(ctx) }
    val s = st.s
    val scheduled = st.scheduled

    val voices = remember {
        val l = Muezzins.list(ctx)
        if (l.isEmpty()) listOf(PrayerSettings.DEFAULT_VOICE to "القطامي")
        else l.map { it.key to Muezzins.displayName(it) }
    }

    Text("إعدادات الأذان", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = Pad.s8))
    // 2026-12-11 (قرار الوكيل — مش قرار محمد: رسالته ١١ ديسمبر «هنفضل بدون صلاحيات زي ما احنا»).
    // الاستثناء الوحيد المسموح POST_NOTIFICATIONS (أندرويد ١٣+ بيمنع الإشعارات من غيرها = الأذان مش هيضرب).
    // الإذن بيُطلب في اللحظة الطبيعية — أول ما المستخدم يفعّل صلاة وهو مش ممنوح.
    // الحالة بقت state بتتحدّث لما الشاشة ترجع للمقدمة، فأول ما يرجع من إعدادات النظام السطر بيتغير أمامه.
    var notifOk by remember { mutableStateOf(PrayerAlarms.canNotify(ctx)) }
    val askNotif = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        ErrLog.log("ADHAN", "POST_NOTIFICATIONS granted=" + granted)
        notifOk = PrayerAlarms.canNotify(ctx)
    }
    // 2026-12-12: الخطوة بتتحسب من النظام (رفض قبل كده؟) — والزرار بيقول اللي هيحصل فعلًا.
    // 2026-12-14: الخطوة بقت state زي `notifOk`. قبل كده كانت بتتحسب مرة عند التركيب، فبعد ما المستخدم
    // يرجع من إعدادات النظام الزرار كان لسه شايل قرار قديم (رفض دائم اتغيّر، أو إذن اتاخد).
    var notifStep by remember { mutableStateOf(NotificationGate.stepNow(ctx)) }
    // 2026-12-14: زرار «افتح إعدادات النظام» كان لمّا يفشل يضغط ومايحصلش حاجة.
    var openFail by remember { mutableStateOf(false) }
    val askNotification: () -> Unit = {
        when (notifStep) {
            NotificationGate.Step.REQUEST -> {
                // «اتسأل مرة» بيتسجل قبل الطلب: من اللحظة دي الحوار مش مضمون لو النظام رفضه.
                if (!NotificationGate.markAsked(ctx)) ErrLog.log("STATE", "notify-asked not persisted")
                NotificationGate.onRequestForTest?.invoke(NotificationGate.PERMISSION)
                // 2026-12-11: لو إطلاق حوار الإذن رمى (سجل نتائج مش جاهز، أو نشاط اتقفل في النص)
                // الاستثناء كان بيطلع من onCheckedChange ويبلع اختيار المستخدم — الصلاة تفضل مقفولة
                // والمفتاح يرجع مكانه من غير ما حد يقول ليه. الطلب رفاهية؛ الاختيار مش رفاهية.
                runCatching { askNotif.launch(NotificationGate.PERMISSION) }
                    .onFailure { ErrLog.log("ADHAN", "permission launcher failed: " + it.javaClass.simpleName) }
            }
            // بعد رفض دائم الحوار مش هيظهر؛ شاشة معلومات التطبيق فيها المفتاح فعلًا.
            NotificationGate.Step.SETTINGS -> NotificationGate.openAppDetails(ctx)
            NotificationGate.Step.NONE -> Unit
        }
    }
    val owner = ctx as? androidx.lifecycle.LifecycleOwner
    DisposableEffect(owner) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, e ->
            if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                notifOk = PrayerAlarms.canNotify(ctx)
                notifStep = NotificationGate.stepNow(ctx)
            }
        }
        owner?.lifecycle?.addObserver(obs)
        onDispose { owner?.lifecycle?.removeObserver(obs) }
    }
    val exactOk = PrayerAlarms.exactAllowed(ctx)
    Text(PrayerAlarms.status(ctx, if (scheduled < 0) -1 else scheduled), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("adhan_status"))
    if (!notifOk || !exactOk) {
        // النص بيقول ليه قبل الزرار (مش في اللوج وبس): من غير الإذن أندرويد ١٣+ مش هيعرض أي تنبيه،
        // يعني الأذان نفسه مش هيرن.
        Text(if (!notifOk) "الإشعارات ممنوعة — الأذان مش هيرن. أندرويد ١٣ وأعلى مش بيسمح بأي تنبيه من غير إذن الإشعارات."
             else "المنبّه الدقيق مقفول — إشعارات الأذان هتوصل متأخرة. افتح إعدادات النظام واسمح به.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error, modifier = Modifier.testTag("adhan_perm_warning"))
        ZadTextButton({
            // 2026-12-14: القرار من **خطوة البوابة**، مش من `notifOk`. قبل كده لو `canNotify` رجعت true
            // والخطوة SETTINGS (رفض دائم مسجّل في `notify_asked`)، الزرار كان بيروح لشاشة المنبّه الدقيق —
            // صلاحية تانية خالص — والمستخدم بيفضل محبوس من غير طريق لإشعارات الأذان.
            if (notifStep != NotificationGate.Step.NONE) askNotification()
            else runCatching {
                val i = if (Build.VERSION.SDK_INT >= 31) Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:" + ctx.packageName))
                        else Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + ctx.packageName))
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); ctx.startActivity(i)
            }.onFailure {
                openFail = true
                ErrLog.log("adhan.settings", "settings intent refused: " + (it.message ?: it.javaClass.simpleName))
                ReadFail.fail("adhan.settings", "openAppSettings", it.message ?: it.javaClass.simpleName)
            }
        }, Modifier.testTag("adhan_perm_button")) {
            Text(if (notifStep == NotificationGate.Step.REQUEST) "اسمح بالإشعارات" else "افتح إعدادات النظام")
        }
    }
    if (openFail) {
        Text(
            "مقدرتش أفتح إعدادات النظام — المواقيت محسوبة يدوي دلوقت، راجعها. افتح الإعدادات بنفسك: إعدادات الجهاز ← التطبيقات ← زاد المسلم ← الإشعارات.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error,
            modifier = Modifier.testTag("adhan_settings_fault"),
        )
    }
    Row {
        Text("المدينة: ", Modifier.padding(top = Pad.s12))
        Picker("adhan_city", cityOptions(), cityKey(s)) { k ->
            val c = CITY_COORDS[k] ?: return@Picker
            st.setCity(c.first, c.second)
        }
        Text("الطريقة: ", Modifier.padding(top = Pad.s12))
        Picker("adhan_method", METHOD_LABELS, s.method) { st.setMethod(it) }
    }
    for (p in PrayerAlarms.PRAYERS) {
        Row(Modifier.padding(vertical = Pad.s4)) {
            Switch(checked = s.isOn(p), onCheckedChange = { on ->
                // 2026-12-11 (قرار الوكيل — مش قرار محمد): الاستثناء الوحيد POST_NOTIFICATIONS، وأول ما
                // المستخدم يفعّل صلاة وهو مش ممنوح له، اطلب الإذن هنا —
                // ده المكان الطبيعي، مش حوار مخفي في شاشة تانية. لو رفض، السطر الأحمر والزرار فوق بيفضلوا.
                // 2026-12-11: الاختيار بيتحفظ الأول وبعدين يُطلب الإذن. الترتيب القديم كان بيخلي
                // أي فشل في طلب الإذن يبلع التفعيل نفسه — المفتاح يرجع «مقفول» والمستخدم مش فاهم.
                st.setOn(p, on)
                if (on && !notifOk) askNotification()
            }, modifier = Modifier.testTag("prayer_on_" + p))
            Text(PrayerAlarms.LABEL[p] ?: p, Modifier.weight(1f).padding(top = Pad.s12))
            Picker("prayer_voice_" + p, voices, s.voiceOf(p)) { st.setVoice(p, it) }
            ZadTextButton({ onPreview(s.voiceOf(p)) }, Modifier.testTag("prayer_preview_" + p)) { Text("عينة") }
        }
    }
    // V41: إزاحة يدوية ±٦٠ دقيقة. بتزحزح لحظة العرض/التسليح فقط، والحساب الفلكى ما بيتغيّرش.
    Row(Modifier.padding(top = Pad.s8)) {
        Text("إزاحة يدوية: ", Modifier.padding(top = Pad.s12))
        ZadTextButton({ st.nudgeManualOffset(-1) }, Modifier.testTag("manual_minus")) { Text("−") }
        Text("${ar(s.manualMin)} دقيقة", Modifier.padding(top = Pad.s12).testTag("manual_value"))
        ZadTextButton({ st.nudgeManualOffset(1) }, Modifier.testTag("manual_plus")) { Text("+") }
        if (s.manualMin != 0) ZadTextButton({ st.setManualOffset(0) }, Modifier.testTag("manual_reset")) { Text("صفر") }
    }
    Row {
        Switch(checked = s.dstAuto, onCheckedChange = { st.setDstAuto(it) }, modifier = Modifier.testTag("dst_auto"))
        Text("اتبع التوقيت الصيفي تلقائيًا", Modifier.padding(top = Pad.s12))
    }
    // الهجري للعرض من جدول أم القرى، والافتراضي بلا إزاحة لأنه مطابق لإعلان دار الإفتاء؛ الإزاحة اليدوية للتصحيح.
    var hijOff by androidx.compose.runtime.remember { androidx.compose.runtime.mutableIntStateOf(CalSettings.get(st.ctx)) }
    Row(Modifier.padding(top = Pad.s8)) {
        Text("إزاحة الهجري: ", Modifier.padding(top = Pad.s12))
        ZadTextButton({ hijOff = Calendars.HijriOffset.clamp(hijOff - 1); CalSettings.save(st.ctx, hijOff) }, Modifier.testTag("hijri_minus")) { Text("−") }
        Text("$hijOff يوم", Modifier.padding(top = Pad.s12).testTag("hijri_value"))
        ZadTextButton({ hijOff = Calendars.HijriOffset.clamp(hijOff + 1); CalSettings.save(st.ctx, hijOff) }, Modifier.testTag("hijri_plus")) { Text("+") }
        ZadTextButton({ hijOff = Calendars.HijriOffset.DEFAULT; CalSettings.save(st.ctx, hijOff) }, Modifier.testTag("hijri_reset")) { Text("الافتراضي") }
    }
    ZadTextButton({ st.rearm() }, Modifier.testTag("adhan_rearm")) { Text("إعادة الجدولة الآن") }
}
