/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import com.googlecode.tesseract.android.TessBaseAPI
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * «قراءة نص من صورة» (OCR) — قراءة ضوئية للحروف العربية **على الجهاز**.
 *
 * القواعد اللي اتبنت عليها (طلب محمد 2026-12-21، وقرار main إن البند يتفتح مش يفضل مؤجل):
 *  · **أوفلاين بالكامل**: المحرّك مضموم جوّه الـAPK (مكتبة أصلية + قاموس الحروف)، ومفيش أي طلب شبكة.
 *  · **صفر صلاحيات**: الصورة بتتاخد من منتقي صور النظام (Photo Picker)، واللي بيرجّع رابطًا
 *    مقروءًا للتطبيق بلا إذن تخزين ولا كاميرا. الشاشة مش بتطلب ولا إذن واحد.
 *  · **عربي فقط**: كل نص الشاشة عربي، والمحرّك مضبوط على لغة واحدة (`ara`).
 *  · المصدر مكتوب في الشاشة، والحدود مكتوبة صريحة — الدقة مش مطلقة والمستخدم لازم يعرف.
 *
 * **ليه المكتبة دي:** `tess-two` (رخصة أباتشي ٢٫٠، مجانية، بلا أي صلاحية في مانيفست المكتبة)
 * موجودة على Maven Central، فمفيش مستودع جديد ولا خطوة تنزيل يدوية في البناء. البديل الأحدث
 * `Tesseract4Android` مش منشور على Maven Central (JitPack بس) ⇒ كان هيدخّل مستودعًا جديدًا في
 * البناء على حساب الثبات. القياس المسجّل ٢١ ديسمبر لمّا اتحسب حجمها: AAR ≈ ١١٫١ ميجا +
 * قاموس ١٢٫٦ ميجا (أفضل نسخة) ⇒ ≈ ٢٤ ميجا زيادة على APK قياسه ٢٤٠٫٦ ميجا وسقفه ٣٥٠.
 */
object OcrEngine {
    // @feature ocr | OCR عربي | app/src/main/java/com/zadmuslim/app2/OcrScreen.kt::object OcrFlow | app/src/main/java/com/zadmuslim/app2/Screens.kt::ScreenDef("ocr" | wired | قراءة نص من صورة على الجهاز: محرّك أصلي + قاموس عربي مشحون، صفر صلاحيات وصفر إنترنت
    /** لغة واحدة، وملف واحد. مفيش قاموس تاني بيتحمّل. */
    const val LANG = "ara"

    /** مسار قاموس الحروف جوّه الأصول. البصمة والطول في [Integrity.FILES] بنفس الاسم ده. */
    const val ASSET = "ocr/ara.traineddata"

    /** مجلد العمل على الجهاز: `filesDir/ocr/tessdata/ara.traineddata`. */
    const val WORK = "ocr"

    fun tessDir(ctx: Context): File = File(File(ctx.filesDir, WORK), "tessdata")

    fun traineddata(ctx: Context): File = File(tessDir(ctx), LANG + ".traineddata")

    /**
     * بينسخ القاموس من الأصول لأول مرة وبس. المحرّك محتاج مسارًا على القرص، مش InputStream.
     * بيرجّع `null` لو الأصل مش في البناء — الشاشة بتقولها للمستخدم بدل ما تنهار.
     */
    fun ensure(ctx: Context): File? {
        val f = traineddata(ctx)
        if (f.isFile && f.length() > 0L) return f
        return try {
            f.parentFile?.mkdirs()
            ctx.assets.open(ASSET).use { ins -> f.outputStream().use { out -> ins.copyTo(out, 1 shl 16) } }
            if (f.length() > 0L) f else null
        } catch (e: Exception) {
            ErrLog.log("OCR", "نسخ قاموس الحروف فشل: " + e.javaClass.simpleName)
            null
        }
    }

    /** حجم القاموس المشحون من البصمة نفسها (مش رقم مكتوب في الشاشة). -١ لو مش في البناء. */
    fun shippedBytes(): Long = Integrity.FILES[ASSET]?.second ?: -1L

    /** السطر اللي الشاشة بتعرضه والبروب بيقرأه — نفس الدالة، فمستحيل يختلفوا. */
    fun summary(): String {
        val b = shippedBytes()
        if (b <= 0L) return "قاموس العربية مش في البناء — القراءة الضوئية مش هتشتغل"
        return "قاموس العربية المشحون: " + ar((b / 1048576L).toString()) + " ميجا · أوفلاين"
    }

    /**
     * تنضيف النص اللي رجع من المحرّك: مسافات آخر السطر، والسطور الفاضية الزيادة، والفراغ في الطرفين.
     * **مفيش أي تغيير في الحروف** — التطبيع (همزات/تاء مربوطة) بيغيّر كلام المستخدم، فمش هنا.
     */
    fun tidy(raw: String): String {
        val lines = raw.lines().map { it.trimEnd() }
        val sb = StringBuilder()
        var blanks = 0
        for (l in lines) {
            if (l.isBlank()) {
                blanks++
                if (blanks > 1) continue
            } else {
                blanks = 0
            }
            if (sb.isNotEmpty()) sb.append('\n')
            sb.append(l)
        }
        return sb.toString().trim()
    }
}

/** نتيجة محاولة قراءة: نص، أو سبب عربي. الاتنين مش بيتحققوا مع بعض. */
class OcrOutcome(val text: String?, val error: String?)

/** مسار القراءة كامل: صورة ⇒ نص. المفروض يشتغل على خيط خلفي (المحرّك أصلي وثقيل). */
object OcrFlow {
    /** أقصى ضلع للصورة اللي بتوصل للمحرّك. أكبر من كده بيستهلك ذاكرة بلا دقة زيادة. */
    const val MAX_SIDE = 2000

    fun decode(ctx: Context, uri: Uri): Bitmap? = try {
        ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
    } catch (e: Exception) {
        ErrLog.log("OCR", "فتح الصورة فشل: " + e.javaClass.simpleName)
        null
    }

    /** تصغير بلا تشويه — نسبة واحدة للعرض والطول. */
    fun fit(src: Bitmap, maxSide: Int = MAX_SIDE): Bitmap {
        val w = src.width
        val h = src.height
        val big = if (w > h) w else h
        if (big <= maxSide || big <= 0) return src
        val s = maxSide.toFloat() / big.toFloat()
        val nw = (w * s).toInt().coerceAtLeast(1)
        val nh = (h * s).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(src, nw, nh, true)
    }

    /**
     * القراءة نفسها. بترمي استثناء لو حاجة ناقصة — [runSafe] هي اللي بتحوّل ده لرسالة.
     * `Throwable` مش `Exception`: مكتبة أصلية ناقصة لمعمارية الجهاز بترمي `UnsatisfiedLinkError`.
     */
    fun run(ctx: Context, uri: Uri): String {
        val bmp = decode(ctx, uri) ?: throw IllegalStateException("الصورة مش مقروءة")
        val data = OcrEngine.ensure(ctx) ?: throw IllegalStateException("قاموس الحروف مش متاح على الجهاز")
        val root = data.parentFile?.parentFile?.absolutePath
            ?: throw IllegalStateException("مجلد المحرّك مش جاهز")
        val api = TessBaseAPI()
        try {
            if (!api.init(root, OcrEngine.LANG)) throw IllegalStateException("المحرّك ما قدرش يقرا القاموس")
            api.setImage(fit(bmp))
            return OcrEngine.tidy(api.utF8Text ?: "")
        } finally {
            api.end()
        }
    }

    /** نسخة ما بترميش: كل فشل بيطلع رسالة عربية تتعرض. */
    fun runSafe(ctx: Context, uri: Uri): OcrOutcome = try {
        OcrOutcome(run(ctx, uri), null)
    } catch (t: Throwable) {
        ErrLog.log("OCR", "قراءة فشلت: " + t.javaClass.simpleName)
        OcrOutcome(null, t.message ?: "سبب غير معروف")
    }
}

@Composable
fun OcrScreen(d: ZadIdentity.Direction = ZadIdentity.current) {
    val p = v2Palette(d)
    val ctx = LocalContext.current
    val clip = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    var text by remember { mutableStateOf("") }
    var line by remember { mutableStateOf<String?>(null) }
    var copied by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }

    // منتقي صور النظام: بيرجّع رابط الصورة بلا إذن تخزين ولا كاميرا.
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        busy = true
        copied = false
        text = ""
        line = "جاري القراءة…"
        scope.launch {
            val out = withContext(Dispatchers.IO) { OcrFlow.runSafe(ctx, uri) }
            busy = false
            val t = out.text
            if (t == null) {
                line = "تعذّرت القراءة: " + (out.error ?: "سبب غير معروف")
            } else if (t.isBlank()) {
                line = "المحرّك ما لقاش حروف في الصورة — جرّب صورة أوضح أو أقرب"
            } else {
                text = t
                line = "خلصت — " + ar(t.length.toString()) + " حرف"
            }
        }
    }

    LazyColumn(
        Modifier.fillMaxSize().testTag("ocr_screen"),
        contentPadding = PaddingValues(bottom = dpx(ZadIdentity.space(6))),
    ) {
        item(key = "title") {
            ZadLargeTitle(
                "قراءة نص من صورة",
                d,
                p,
                tag = "ocr_title",
                sub = "أوفلاين بالكامل · بلا أي صلاحية",
            )
        }
        item(key = "engine") {
            Column(Modifier.fillMaxWidth().padding(horizontal = dpx(d.rowPadDp))) {
                ZadType(
                    OcrEngine.summary(),
                    ZadIdentity.Role.CAPTION,
                    d,
                    p.inkMuted,
                    tag = "ocr_engine_line",
                )
            }
        }
        item(key = "how") {
            ZadGroup(d, p, title = "إيه اللي بيحصل", tag = "ocr_how") {
                OcrBox(d) {
                    OcrLine(
                        "بتختار صورة من الجهاز، والتطبيق بيقرأ الحروف العربية اللي فيها وبيعرضها نص " +
                            "تقدر تنسخه. كل ده جوّه الموبايل: مفيش إنترنت، ومفيش سيرفر، ومفيش صورة بتطلع من الجهاز.",
                        d,
                        p,
                        tag = "ocr_how_line",
                    )
                }
            }
        }
        item(key = "pick") {
            ZadGroup(d, p, title = "الصورة", tag = "ocr_pick_group") {
                OcrBox(d) {
                    ZadFilledButton(
                        onClick = {
                            copied = false
                            pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        modifier = Modifier.fillMaxWidth().testTag("ocr_pick"),
                        kind = HapticKind.COMMIT,
                    ) { Text(if (busy) "بيقرأ…" else "اختار صورة") }
                    line?.let {
                        ZadType(
                            it,
                            ZadIdentity.Role.CAPTION,
                            d,
                            p.inkMuted,
                            modifier = Modifier.padding(top = dpx(ZadIdentity.space(1))),
                            tag = "ocr_status",
                        )
                    }
                    if (text.isBlank() && !busy) {
                        ZadType(
                            "لسه مفيش نص — اختار صورة فيها كلام مطبوع",
                            ZadIdentity.Role.CAPTION,
                            d,
                            p.inkMuted,
                            modifier = Modifier.padding(top = dpx(ZadIdentity.space(2))),
                            tag = "ocr_empty",
                        )
                    }
                    if (text.isNotBlank()) {
                        ZadType(
                            text,
                            ZadIdentity.Role.BODY,
                            d,
                            p.ink,
                            modifier = Modifier.padding(top = dpx(ZadIdentity.space(2))),
                            tag = "ocr_text",
                        )
                        Row(Modifier.fillMaxWidth().padding(top = dpx(ZadIdentity.space(2)))) {
                            ZadOutlinedButton(
                                onClick = {
                                    clip.setText(AnnotatedString(text))
                                    copied = true
                                },
                                modifier = Modifier.testTag("ocr_copy"),
                            ) { Text("انسخ النص") }
                            Spacer(Modifier.width(dpx(ZadIdentity.space(2))))
                        }
                        if (copied) {
                            ZadType(
                                "اتنسخ — الصقه في أي مكان",
                                ZadIdentity.Role.CAPTION,
                                d,
                                p.inkMuted,
                                modifier = Modifier.padding(top = dpx(ZadIdentity.space(1))),
                                tag = "ocr_copied",
                            )
                        }
                    }
                }
            }
        }
        item(key = "limits") {
            ZadGroup(d, p, title = "حدود المحرّك", tag = "ocr_limits") {
                OcrBox(d) {
                    OcrLine(
                        "أحسن نتيجة مع نص مطبوع واضح، مضوّي، ومستقيم. الخط اليدوي، والورق المايل، " +
                            "والتصوير في نور ضعيف بينزّلوا الدقة.",
                        d,
                        p,
                        tag = "ocr_limits_quality",
                    )
                    // القياس القديم (٢١ ديسمبر ٢٠٢٦، على قاموس «الأفضل»): ٩٤٫٧٪ من الحروف صح على صورة
                    // شبه فوتوغرافية، و٩٤٫٧٪ على مسح نضيف. **الرقم مش على الشاشة عن قصد**: هو مش مقيس
                    // على الجهاز ولا على البناء اللي فيه القاموس ده، ورقم على شاشة المستخدم من غير قياس
                    // حالي = ادعاء. اللي على الشاشة وصفي بس.
                    OcrLine(
                        "يقرا نص عربي مطبوع من صورة — والدقة بتختلف حسب وضوح الصورة واستقامتها.",
                        d,
                        p,
                        tag = "ocr_limits_measured",
                    )
                    OcrLine(
                        "النص بيطلع زي ما المحرّك شافه — التطبيق ما بيصلّحش ولا بيضيف كلمة من عنده. " +
                            "راجع النص قبل ما تستخدمه في حاجة مهمة.",
                        d,
                        p,
                        tag = "ocr_limits_no_edit",
                    )
                }
            }
        }
        item(key = "privacy") {
            ZadGroup(d, p, title = "الخصوصية والصلاحيات", tag = "ocr_privacy") {
                OcrBox(d) {
                    OcrLine(
                        "مفيش صلاحية كاميرا، ومفيش صلاحية تخزين، ومفيش صلاحية إنترنت. الصورة بتوصل " +
                            "للتطبيق من منتقي النظام بعد ما تختارها بنفسك، والنص اللي بيطلع بيفضل على الجهاز.",
                        d,
                        p,
                        tag = "ocr_privacy_line",
                    )
                }
            }
        }
        item(key = "source") {
            Column(Modifier.fillMaxWidth().padding(horizontal = dpx(d.rowPadDp), vertical = dpx(ZadIdentity.space(2)))) {
                ZadType(
                    "المحرّك: قراءة ضوئية مفتوحة المصدر برخصة أباتشي ٢٫٠، مضمومة جوّه التطبيق مع " +
                        "قاموس الحروف العربية. مفيش خدمة سحابية ومفيش حساب.",
                    ZadIdentity.Role.CAPTION,
                    d,
                    p.inkMuted,
                    tag = "ocr_source",
                )
            }
        }
    }
}

@Composable
private fun OcrLine(
    text: String,
    d: ZadIdentity.Direction,
    p: ZadIdentity.Palette,
    tag: String? = null,
) {
    ZadType(
        text = text,
        role = ZadIdentity.Role.BODY,
        d = d,
        color = p.ink,
        modifier = Modifier.fillMaxWidth().padding(bottom = dpx(ZadIdentity.space(2))),
        tag = tag,
    )
}

@Composable
private fun OcrBox(d: ZadIdentity.Direction, content: @Composable () -> Unit) {
    androidx.compose.foundation.layout.Box(Modifier.padding(dpx(ZadIdentity.space(4)))) { content() }
}
