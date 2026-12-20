/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import java.io.File

/**
 * مولّد بطاقة مشاركة الآية.
 *
 * النص بيجي من Data.quran — نفس بيانات quran.js المشحونة في التطبيق، آية بآية، صفر حرف مكتوب
 * بالإيد. الخط خط المصحف نفسه (assets/fonts/KFGQPCUthmanicScriptHAFS.ttf).
 *
 * القوالب العشرة من MushafFrames — نفس زخرفة المصحف، كصور PNG شفافة في assets/mushaf_frames.
 *
 * صفر صلاحيات: الرسم في الذاكرة، والمشاركة بـFileProvider على ملف في cacheDir، والحفظ بـSAF.
 */
enum class CardSize(val w: Int, val h: Int) {
    PORTRAIT(1080, 1350),
    SQUARE(1080, 1080),
}

/** مواصفة البطاقة. tafsir اختياري: لو موجود بيتكتب تحت الآية بمقاس أصغر. */
data class AyahCardSpec(
    val surah: Int,
    val ayah: Int,
    val template: Int = 9,
    val size: CardSize = CardSize.PORTRAIT,
    val tafsir: String? = null,
    val source: String? = null,
)

/** نتيجة التوليد: صورة، أو سبب واضح (آية مش موجودة، إطار مش موجود، …). */
sealed class CardResult {
    class Ok(val bitmap: Bitmap, val caption: String) : CardResult()
    class Failed(val reason: String) : CardResult()
}

private const val INK = 0xFF1A2340.toInt()

/** أرضية الخط كنسبة من عرض الكارت: ٠٫٠٤٥ × ١٠٨٠ ≈ ٤٩px ≈ ١٨sp على شاشة ٤٠٠dp. */
private const val MIN_FONT_RATIO = 0.045f

/** سقف ارتفاع الكارت — أطول آية في المصحف (٢:٢٨٢) محتاجة أقل من كده بكتير. */
private const val MAX_CARD_H = 2400

object AyahCardGenerator {

    /** نص الآية من بيانات التطبيق نفسها. null = الآية مش موجودة (مش بنرسم صورة فاضية). */
    fun ayahText(surah: Int, ayah: Int): String? =
        Data.quran.getOrNull(surah - 1)?.verses?.getOrNull(ayah - 1)?.trim()?.takeIf { it.isNotEmpty() }

    fun surahName(surah: Int): String = Data.quran.getOrNull(surah - 1)?.name ?: ""

    fun caption(surah: Int, ayah: Int): String =
        "سورة " + surahName(surah) + " · الآية " + ar(ayah)

    /** نص صريح لبيانات مش متحمّلة — مختلف عن «الآية مش موجودة»، والفرق بينهم معلومة ونفي كاذب. */
    const val NO_DATA = "نص القرآن مش متحمّل على الجهاز"

    fun render(ctx: Context, spec: AyahCardSpec): CardResult {
        // `Data.quran` بيتملّى من الـActivity، فأي سياق برّه (تست · ويدجت · إشعار · Worker) بيشوفه فاضي.
        // الحالتان كانتا بيرجّعوا نفس الرسالة، والمستخدم لازم يعرف الفرق.
        if (Data.quran.isEmpty()) return CardResult.Failed(NO_DATA)
        val text = ayahText(spec.surah, spec.ayah)
            ?: return CardResult.Failed("الآية " + ar(spec.ayah) + " من سورة " + ar(spec.surah) + " مش موجودة")
        if (!MushafFrames.valid(spec.template)) return CardResult.Failed("قالب غير معروف: " + spec.template)

        // فشل الإطار بيرجع للرسم اليدوي (احتياطي مقصود)، بس السبب بيتسجّل: إطار مش بيتقرأ = شكل مختلف للمستخدم.
        val frame = try {
            AssetIo.open(ctx, MushafFrames.assetPath(spec.template)).use { BitmapFactory.decodeStream(it) }
        } catch (e: Throwable) {
            ErrLog.log("AYAH", "frame decode failed (" + spec.template + "): " + e.javaClass.simpleName)
            null
        }

        val w = spec.size.w

        val type = try {
            Typeface.createFromAsset(ctx.assets, "fonts/KFGQPCUthmanicScriptHAFS.ttf")
        } catch (e: Throwable) {
            // خط المصحف مش مقروء ⇒ الخط العام (احتياطي مقصود) — والسبب مسجّل عشان يبان في التشخيص.
            ErrLog.log("AYAH", "mushaf font unavailable, falling back to SERIF: " + e.javaClass.simpleName)
            null
        } ?: Typeface.SERIF

        // **الطول من النص، والعرض ثابت:** لو النص ما دخلش عند أرضية الخط في الارتفاع الافتراضي،
        // الكارت بيطول. العرض ما بيكبرش — لأن اللي بيحسّن القراءة هو خط أكبر **نسبةً للعرض**.
        // (صندوق النص = ٠٫٦٣ من الارتفاع: من ٠٫١٧ لـ٠٫٨٠.)
        val inset0 = w * 0.078f
        val boxW0 = (w - 2 * inset0).toInt()
        val atMin = buildLayout(text, type, INK, w * MIN_FONT_RATIO, boxW0)
        // نطاق الفوق (٠٫١٢٩) + نطاق التحت (٠٫١٥٨) من العرض + هوامش ٠٫٠٤ ⇒ ٠٫٣٢٧ × العرض مشغولة بالإطار.
        // + ١٢٤px هوامش: ≈٦٢ فوق و≈٦٢ تحت — النص ما يلزقش في البانر ولا في الفوتر.
        val needH = atMin.height + (w * 0.327f).toInt() + 124
        val h = maxOf(spec.size.h, minOf(needH, MAX_CARD_H))

        val out = try {
            Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        } catch (e: Throwable) {
            ErrLog.log("AYAH", "createBitmap " + w + "x" + h + " failed: " + e.javaClass.simpleName)
            null
        } ?: return CardResult.Failed("مش قادر أجهّز مساحة الصورة")
        val c = Canvas(out)
        if (frame != null) {
            c.drawColor(Color.WHITE)
            if (h == spec.size.h) {
                // الارتفاع الافتراضي: الإطار كله بيتحجّم ١٫٥× (٧٢٠×٩٠٠ ⇒ ١٠٨٠×١٣٥٠) — نفس النسبة.
                c.drawBitmap(frame, null, android.graphics.Rect(0, 0, w, h), Paint(Paint.FILTER_BITMAP_FLAG))
            } else {
                // **أطول من الافتراضي:** الأركان والبانر والفوتر **ثابتين**، والجانبين بس هما اللي بيتكرّروا
                // بتبطيط شريحة رفيعة (الحد خرزه متغيّر كل صف، فالمدّ بيطوّل الخرز — التبطيط بيحفظ إيقاعه).
                AyahFramePainter.drawTall(c, w, h, frame)
            }
        } else {
            AyahFramePainter.draw(c, w, h, spec.template)
        }

        val cap = caption(spec.surah, spec.ayah)
        val capPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor(ThemeTokens.AYAH_CARD_CAPTION)
            textSize = h * 0.030f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(type, Typeface.BOLD)
        }
        c.drawText(cap, w / 2f, h * 0.111f, capPaint)

        val inset = w * 0.078f
        // **الصندوق:** في الكارت الافتراضي زي ما هو (٠٫١٧ … ٠٫٨٠) عشان الشكل المعتمد ما يتغيّرش،
        // وفي الكارت الطويل بيتحسب من مكان الإطار الحقيقي — وإلا ٠٫٨٠ من ٢٤٠٠ بياكل المساحة والخط يصغّر.
        val tall = h != spec.size.h
        val top = if (tall) w * 0.149f else h * 0.17f
        val bottom = if (tall) h - w * (if (spec.tafsir.isNullOrBlank()) 0.178f else 0.24f)
        else h * (if (spec.tafsir.isNullOrBlank()) 0.80f else 0.70f)
        val boxW = (w - 2 * inset).toInt()
        val boxH = bottom - top

        // auto-fit: من ٠٫١٤ لـ٠٫٠٦ من ارتفاع البطاقة، وأكبر مقاس بيدخل الصندوق بلا قص.
        // لو حتى ٠٫٠٦ مش داخل (آية طويلة زي ٢:٢٥٥) بنكمّل نصغّر لحد ما تدخل.
        var size = boxH * 0.14f
        var layout = buildLayout(text, type, INK, size, boxW)
        while (layout.height > boxH && size > 16f) {
            size -= 1f
            layout = buildLayout(text, type, INK, size, boxW)
        }
        c.save()
        c.translate(inset, top + (boxH - layout.height) / 2f)
        layout.draw(c)
        c.restore()

        val taf = spec.tafsir
        if (!taf.isNullOrBlank()) {
            val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor(ThemeTokens.AYAH_CARD_TAFSIR)
                textSize = h * 0.024f
            }
            val tl = StaticLayout.Builder.obtain(taf, 0, taf.length, tp, boxW)
                .setAlignment(Layout.Alignment.ALIGN_CENTER).setLineSpacing(0f, 1.4f).build()
            c.save()
            c.translate(inset, bottom + (h * 0.80f - bottom - tl.height) / 2f)
            tl.draw(c)
            c.restore()
        }
        return CardResult.Ok(out, cap)
    }

    private fun buildLayout(text: String, type: Typeface, ink: Int, size: Float, boxW: Int): StaticLayout {
        val p = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ink
            textSize = size
            this.typeface = type
        }
        return StaticLayout.Builder.obtain(text, 0, text.length, p, boxW)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setLineSpacing(0f, 1.6f)
            .setIncludePad(false)
            .build()
    }

    fun writeToCache(ctx: Context, bmp: Bitmap, name: String): Uri? = try {
        val dir = File(ctx.cacheDir, "ayah_cards").apply { mkdirs() }
        val f = File(dir, name)
        f.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        FileProvider.getUriForFile(ctx, ctx.packageName + ".fileprovider", f)
    } catch (e: Throwable) {
        // الشاشة بتقول «مش قادر أجهّز الصورة» — والسبب الحقيقي (قرص/FileProvider) بيتسجّل هنا.
        ErrLog.log("AYAH", "writeToCache " + name + " failed: " + e.javaClass.simpleName)
        null
    }

    fun share(ctx: Context, uri: Uri): Boolean = try {
        val i = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        ctx.startActivity(Intent.createChooser(i, "مشاركة صورة الآية").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (e: Throwable) {
        // «مفيش تطبيق بيقبل مشاركة الصور» مش دايماً السبب — ممكن يكون رفض FileProvider أو ActivityNotFound.
        ErrLog.log("AYAH", "share failed: " + e.javaClass.simpleName)
        false
    }
}

/** ألوان القوالب العشرة: ورق · إطار · ذهبي. تُستخدم لما ملف الإطار مش موجود. */
internal val AYAH_FRAME_COLORS: Array<IntArray> = arrayOf(
    intArrayOf(0xFFF6F1E4.toInt(), 0xFF1B2547.toInt(), 0xFFC9A227.toInt()),
    intArrayOf(0xFFF7F2E6.toInt(), 0xFF0E3B33.toInt(), 0xFFD2B25E.toInt()),
    intArrayOf(0xFFF8EFE2.toInt(), 0xFF4A1220.toInt(), 0xFFC58A5A.toInt()),
    intArrayOf(0xFFF5F3EA.toInt(), 0xFF1E2A4A.toInt(), 0xFFB8B8C0.toInt()),
    intArrayOf(0xFFEEF2F7.toInt(), 0xFF22304F.toInt(), 0xFFA8B6C8.toInt()),
    intArrayOf(0xFFEFF5F3.toInt(), 0xFF14363B.toInt(), 0xFF9FB8AE.toInt()),
    intArrayOf(0xFFF7EEF0.toInt(), 0xFF3A1C2A.toInt(), 0xFFC79AA6.toInt()),
    intArrayOf(0xFFF2F4EA.toInt(), 0xFF2A331C.toInt(), 0xFFA8AE6E.toInt()),
    intArrayOf(0xFFF4EFE2.toInt(), 0xFF1B2547.toInt(), 0xFFC9A227.toInt()),
    intArrayOf(0xFFF3F3F1.toInt(), 0xFF2B2B2B.toInt(), 0xFFA9A9A9.toInt()),
)
/** يرسم إطار بالكود لما أصل PNG مش موجود — ورق + إطار مزدوج + أربع دوائر زوايا. */
object AyahFramePainter {

    /** نطاقات الإطار الأصلي (٧٢٠×٩٠٠): فوق ثابت · شريحة جانبية تتكرر · تحت ثابت. */
    private const val SRC_TOP = 93
    private const val SRC_TILE0 = 100
    private const val SRC_TILE1 = 124
    private const val SRC_FOOT = 114

    /**
     * **إطار بطول متغيّر:** الفوق والتحت (وكل أركان الزخرفة والبانر) بيتحجّموا ١:١ مع العرض،
     * والوسط بيتبلّط بشريحة ٢٤px من الجانبين — فالخرز بيفضل بنفس إيقاعه بدل ما يتمدّد.
     */
    fun drawTall(c: Canvas, w: Int, h: Int, frame: Bitmap) {
        val sx = w.toFloat() / frame.width
        val topH = (SRC_TOP * sx).toInt()
        val footH = (SRC_FOOT * sx).toInt()
        val p = Paint(Paint.FILTER_BITMAP_FLAG)
        c.drawBitmap(frame, android.graphics.Rect(0, 0, frame.width, SRC_TOP),
            android.graphics.Rect(0, 0, w, topH), p)
        c.drawBitmap(frame, android.graphics.Rect(0, frame.height - SRC_FOOT, frame.width, frame.height),
            android.graphics.Rect(0, h - footH, w, h), p)
        val tileSrc = SRC_TILE1 - SRC_TILE0
        val tileH = (tileSrc * sx).toInt().coerceAtLeast(1)
        var y = topH
        while (y < h - footH) {
            val next = minOf(y + tileH, h - footH)
            c.drawBitmap(frame, android.graphics.Rect(0, SRC_TILE0, frame.width, SRC_TILE1),
                android.graphics.Rect(0, y, w, next), p)
            y = next
        }
    }

    fun draw(c: Canvas, w: Int, h: Int, template: Int) {
        val col = AYAH_FRAME_COLORS[(template - 1).coerceIn(0, AYAH_FRAME_COLORS.size - 1)]
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        c.drawColor(col[0])
        val band = w * 0.021f
        p.style = Paint.Style.STROKE
        p.color = col[1]
        p.strokeWidth = band
        c.drawRect(band / 2, band / 2, w - band / 2f, h - band / 2f, p)
        p.color = col[2]
        p.strokeWidth = band * 0.18f
        c.drawRect(band * 1.6f, band * 1.6f, w - band * 1.6f, h - band * 1.6f, p)
        p.style = Paint.Style.FILL
        val r = band * 1.9f
        for (cx in floatArrayOf(band * 1.6f, w - band * 1.6f)) {
            for (cy in floatArrayOf(band * 1.6f, h - band * 1.6f)) {
                c.drawCircle(cx, cy, r, p)
            }
        }
    }
}
