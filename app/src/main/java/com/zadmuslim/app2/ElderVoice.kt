/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.content.Context
import android.speech.tts.TextToSpeech
import java.util.Locale

/**
 * النطق لكبار السن: التطبيق يقرا الشاشة بصوت عالي.
 *
 * **العيب اللي الملف ده بيقفله:** المفتاح `b12Elder` كان بيتخزن في [UserData] وما كانش فيه ولا سطر
 * واحد في التطبيق بيقراه — يعني وعد معلّق لكبار السن، وهم أكتر ناس بتعتمد على الصوت.
 *
 * القاعدة: المفتاح بيتقرا من نفس المخزن اللي الشاشة بتكتب فيه ([enabled])، والنطق بيحصل فعلًا عبر
 * محرك النظام ([TextToSpeech]) — مش صوت ثابت ولا مؤثر. لو الجهاز مش عليه محرك، المفتاح بيرجع
 * مقفول والنص بيقول السبب بدل ما يفضل مفتوح على الفاضي.
 *
 * [seam] للتست بس: بيقيس إن النص وصل لمسار النطق من غير ما نشغّل محرك حقيقي في بيئة التست.
 */
object ElderVoice {
    /** اختبار فقط: مسار بديل للنطق. */
    @Volatile var seam: ((String) -> Unit)? = null

    @Volatile private var tts: TextToSpeech? = null

    /** آخر حالة للمحرك — للعرض والتشخيص. */
    @Volatile var status: String = "لسه ما اتشغّلش"

    fun enabled(context: Context): Boolean = Guard.safe("elder:on", false) {
        UserData.flags("b12Elder")["on"] == true
    }

    private fun ensure(context: Context): TextToSpeech? {
        tts?.let { return it }
        return try {
            val e = TextToSpeech(context.applicationContext) { st ->
                status = if (st == TextToSpeech.SUCCESS) "جاهز" else "المحرك مش متاح"
            }
            tts = e
            e
        } catch (e: Exception) {
            status = "المحرك مش متاح"
            ErrLog.log("ELDER", "tts init failed: " + e.javaClass.simpleName + ": " + (e.message ?: "").take(120))
            null
        }
    }

    /** بينطق نصًا. بيرجّع false لو مفيش محرك أو النطق فشل. */
    fun speak(context: Context, text: String): Boolean {
        if (text.isBlank()) return false
        val s = seam
        if (s != null) { s(text); return true }
        val engine = ensure(context) ?: return false
        return try {
            // العربية لو المحرك بيدعمها؛ لو لأ، النظام بيقرا باللي عنده بدل ما يرفض.
            runCatching { if (engine.isLanguageAvailable(Locale("ar")) >= 0) engine.language = Locale("ar") }
            engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, "zad-elder")
            true
        } catch (e: Exception) {
            ErrLog.log("ELDER", "speak failed: " + e.javaClass.simpleName); false
        }
    }

    /** المسار اللي الشاشات بتناديه: بينطق بس لما المفتاح مفتوح. */
    fun speakIfEnabled(context: Context, text: String): Boolean =
        if (!enabled(context)) false else speak(context, text)

    fun stop() { runCatching { tts?.stop() } }

    /** قلب المفتاح. `null` = نفّذ، ونص = ما اتنفّذش (والمفتاح بيرجع مقفول). */
    fun set(context: Context, on: Boolean): String? {
        if (!on) {
            // 2026-12-13: اللي ما اتحفظش ما بيتعرضش كأنه محفوظ — والنص بيقول السبب.
            if (!UserData.setFlag("b12Elder", "on", false)) return SaveNote.PREFS_FAILED
            stop()
            return null
        }
        if (!UserData.setFlag("b12Elder", "on", true)) return SaveNote.PREFS_FAILED
        val ok = speak(context, "النطق مفتوح — التطبيق هيقرا الشاشات بصوت عالي")
        if (!ok) {
            if (!UserData.setFlag("b12Elder", "on", false)) return SaveNote.PREFS_FAILED
            return "مفيش محرك نطق على الجهاز — نزّل محرك النطق (Google TTS) من إعدادات أندرويد وارجع افتح المفتاح"
        }
        return null
    }
}
