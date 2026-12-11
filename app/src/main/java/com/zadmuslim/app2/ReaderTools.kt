package com.zadmuslim.app2

import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.CancellationSignal
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.Locale

/**
 * الأدوات الأربعة اللى كانت ناقصة: القراءة الصوتية الحقيقية، تنبيه البصمة، وضع الورق، وضع الحبر.
 *
 * قاعدة واحدة حاكمة هنا: **مفيش وعد بلا تنفيذ.** [Speaker] بيستخدم `TextToSpeech` بتاع النظام فعلاً،
 * ولو المحرك مش موجود أو الصوت العربي مش مثبّت بيقول السبب بالنص ومش بيدّعى إنه بيقرأ.
 * [BiometricGate] بيستخدم `BiometricPrompt` بتاع النظام (٣٠+)، وتحته بيرجع للطريقة الآمنة (يسمح)
 * عشان القفل الاختيارى ما يمنعش القراءة أبدًا.
 */

// ───── ٦ · القراءة الصوتية (TextToSpeech حقيقى، بلا شبكة) ─────────────
/**
 * قارئ صوتى أوفلاين. النص بيتقسم بجمل بـ`zadcore.Speech.pieces` (نفس سقف ٣٨٠ حرف)، وكل مقطع بيتكلم
 * لوحده عشان الإيقاف يبقى على حدود جملة، ومعاها إزاحة المقطع جوه الفقرة الأصلية عشان تتبع الكلمة.
 */
class Speaker(private val ctx: Context) {
    enum class State { IDLE, PREPARING, SPEAKING }

    var state by mutableStateOf(State.IDLE)
        private set

    /** سبب واضح لو الصوت مش متاح — بيتعرض للمستخدم بدل ما يفضل يستنى صوت مش جاى. */
    var reason by mutableStateOf("")
        private set

    private var tts: TextToSpeech? = null
    private val main = Handler(Looper.getMainLooper())
    /** ردائف TTS بترجع على خيط الـbinder، وكتابة حالة Compose لازم تبقى على الـmain. */
    private fun post(block: () -> Unit) { main.post(block) }

    /** مقطع واحد في طابور القراءة: نصه، والفقرة اللي جاي منها، وإزاحته داخل الفقرة. */
    private class Seg(val para: Int, val text: String, val offset: Int)

    private var queue: List<Seg> = emptyList()
    private var cursor = 0
    private var wordSink: (Int, IntRange) -> Unit = { _, _ -> }
    private var finished: () -> Unit = {}
    private var starting = false

    /** يقرأ نصًّا واحدًا كاملًا — نفس السلوك القديم لمن يقرأ شاشة كاملة. */
    fun start(text: String) = startParagraphs(listOf(text), 0)

    /**
     * يقرأ من الفقرة [from] لآخر النص، مقطعًا مقطعًا على حدود الجمل.
     * مع [onWord] الكلمة اللي المحرك وصلها بترجع كحدود **جوه الفقرة الأصلية**، فالتظليل بيقع على
     * الكلمة الصح من غير ما يتغيّر حرف من النص.
     */
    fun startParagraphs(paras: List<String>, from: Int, onWord: (Int, IntRange) -> Unit = { _, _ -> },
                        onDone: () -> Unit = {}) {
        val q = ArrayList<Seg>()
        for (i in from.coerceAtLeast(0) until paras.size) {
            val t = paras[i]
            if (t.isBlank()) continue
            for (p in zadcore.Speech.pieces(t)) q.add(Seg(i, p.text, p.start))
        }
        if (q.isEmpty()) { post { reason = "لا يوجد نص للقراءة في هذه الشاشة" }; return }
        queue = q
        cursor = 0
        wordSink = onWord
        finished = onDone
        post { reason = "" }
        withEngine { e -> speakNext(e) }
    }

    private fun withEngine(ready: (TextToSpeech) -> Unit) {
        val e = tts
        if (e != null) { ready(e); return }
        if (starting) return
        starting = true
        post { state = State.PREPARING }
        tts = TextToSpeech(ctx) { status ->
            starting = false
            val eng = tts
            if (status != TextToSpeech.SUCCESS || eng == null) {
                post { reason = "محرك القراءة الصوتية غير متاح على هذا الجهاز"; state = State.IDLE }
                return@TextToSpeech
            }
            val lang = Guard.safe("tts-lang", TextToSpeech.LANG_NOT_SUPPORTED) { eng.setLanguage(Locale("ar")) }
            if (lang == TextToSpeech.LANG_MISSING_DATA || lang == TextToSpeech.LANG_NOT_SUPPORTED) {
                post { reason = "الصوت العربي غير مثبّت في إعدادات الجهاز"; state = State.IDLE }
                return@TextToSpeech
            }
            eng.setOnUtteranceProgressListener(progress())
            speakNext(eng)
        }
    }

    private fun progress(): UtteranceProgressListener = object : UtteranceProgressListener() {
        override fun onStart(utteranceId: String) { post { state = State.SPEAKING } }

        /** API 26+: المحرك بيقول أول وآخر حرف من المقطع اللي بينطقه دلوقتي. */
        override fun onRangeStart(utteranceId: String, start: Int, end: Int, frame: Int) {
            val i = utteranceId.substringAfterLast(':').toIntOrNull() ?: return
            val seg = queue.getOrNull(i) ?: return
            val r = zadcore.Speech.wordAt(seg.text, start) ?: return
            val para = seg.para
            val abs = (seg.offset + r.first)..(seg.offset + r.last)
            post { wordSink(para, abs) }
        }

        override fun onDone(utteranceId: String) {
            val e = tts
            if (e != null) speakNext(e) else post { state = State.IDLE }
        }

        @Deprecated("النسخة القديمة من النظام بتنده الدالة دي")
        override fun onError(utteranceId: String) { post { reason = "تعذّر تشغيل الصوت"; state = State.IDLE } }

        override fun onError(utteranceId: String, errorCode: Int) { post { reason = "تعذّر تشغيل الصوت"; state = State.IDLE } }
    }

    private fun speakNext(engine: TextToSpeech) {
        val i = cursor
        val seg = queue.getOrNull(i)
        if (seg == null) {
            post { state = State.IDLE }
            val done = finished
            post { done() }
            return
        }
        cursor = i + 1
        Guard.safe("tts-speak", Unit) { engine.speak(seg.text, TextToSpeech.QUEUE_FLUSH, null, "zad-reader:" + i) }
        post { state = State.SPEAKING }
    }

    fun stop() {
        queue = emptyList()
        cursor = 0
        Guard.safe("tts-stop", Unit) { tts?.stop() }
        post { state = State.IDLE }
    }

    fun release() {
        queue = emptyList()
        cursor = 0
        Guard.safe("tts-release", Unit) {
            tts?.stop()
            tts?.shutdown()
        }
        tts = null
        post { state = State.IDLE }
    }
}

// ───── ٧ · تنبيه البصمة/الحفظ ─────────────
/**
 * تنبيه اختيارى قبل حفظ علامة أو ملاحظة، لما المستخدم يفتح القفل من الشريط.
 * **مقفول افتراضيًا**، ولو الجهاز مش بيدعم التحقق بيرجع يسمح — القفل ما يمنعش القراءة أبدًا.
 */
object BiometricGate {
    /** هل الجهاز يقدر يطلب تحقق فعلًا؟ (٣٠+ بـBiometricPrompt، وتحته لا). */
    fun canPrompt(ctx: Context): Boolean =
        Guard.safe("bio-can", false) {
            Build.VERSION.SDK_INT >= 30 && BiometricLock.enabled()
        }

    /**
     * يطلب التحقق ثم بينفّذ [ok]. لو التحقق مش متاح: بينفّذ [ok] فورًا (سلوك آمن ومقصود).
     * [fail] بياخد سبب واضح بالعربى عشان يظهر للمستخدم.
     */
    fun confirm(ctx: Context, title: String, ok: () -> Unit, fail: (String) -> Unit) {
        if (Build.VERSION.SDK_INT < 30 || !BiometricLock.enabled()) {
            ok()
            return
        }
        // 2026-12-11 (F10): كان Guard.safe — أى استثناء من البرومبت بيتبلع، فمفيش ok ومفيش fail،
        // والزرار بيفضل ميت بلا كلمة. دلوقتى الاستثناء بيتسجل وبيرجّع سبب للمستخدم.
        try {
            val prompt = android.hardware.biometrics.BiometricPrompt.Builder(ctx)
                .setTitle(title)
                .setNegativeButton("إلغاء", ctx.mainExecutor) { _, _ -> fail("أُلغي التحقق") }
                .build()
            prompt.authenticate(
                CancellationSignal(),
                ctx.mainExecutor,
                object : android.hardware.biometrics.BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: android.hardware.biometrics.BiometricPrompt.AuthenticationResult?) {
                        ok()
                    }

                    override fun onAuthenticationError(errorCode: Int, errString: CharSequence?) {
                        fail(errString?.toString() ?: "تعذّر التحقق")
                    }
                }
            )
        } catch (e: Throwable) {
            ErrLog.log("BIOMETRIC", BioPrompt.logLine(e))
            fail(BioPrompt.unavailable(e))
        }
    }
}

// ───── ٨ و٩ · وضع الورق ووضع الحبر ─────────────
/**
 * وضعان للقراءة فوق وضع الليل:
 *  - [PAPER] ورق دافئ وحبر غامق، أريح للعين في الضوء القوى.
 *  - [INK] أبيض وأسود صريح، أعلى تباين ممكن (٢١:١) لضعف النظر.
 * القيم متقاسة في `spec/reader_modes.csv` مش مكتوبة بالإيد.
 */
object ReaderModes {
    data class Look(val bg: Long, val ink: Long, val rule: Long)

    val PAPER = Look(bg = 0xFFF7F0E3, ink = 0xFF241E17, rule = 0xFF8A7A62)
    val INK = Look(bg = 0xFFFFFFFF, ink = 0xFF000000, rule = 0xFF9A9A9A)

    fun luminance(c: Long): Float {
        fun ch(v: Int): Float {
            val s = v / 255f
            return if (s <= 0.03928f) s / 12.92f else Math.pow(((s + 0.055f) / 1.055f).toDouble(), 2.4).toFloat()
        }
        val r = ch(((c shr 16) and 0xFF).toInt())
        val g = ch(((c shr 8) and 0xFF).toInt())
        val b = ch((c and 0xFF).toInt())
        return 0.2126f * r + 0.7152f * g + 0.0722f * b
    }

    fun contrast(ink: Long, bg: Long): Float {
        val a = luminance(ink)
        val b = luminance(bg)
        return (maxOf(a, b) + 0.05f) / (minOf(a, b) + 0.05f)
    }
}
