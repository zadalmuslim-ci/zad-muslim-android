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

object AyahCardGenerator {

    /** نص الآية من بيانات التطبيق نفسها. null = الآية مش موجودة (مش بنرسم صورة فاضية). */
    fun ayahText(surah: Int, ayah: Int): String? =
        Data.quran.getOrNull(surah - 1)?.verses?.getOrNull(ayah - 1)?.trim()?.takeIf { it.isNotEmpty() }

    fun surahName(surah: Int): String = Data.quran.getOrNull(surah - 1)?.name ?: ""

    fun caption(surah: Int, ayah: Int): String =
        "سورة " + surahName(surah) + " · الآية " + ar(ayah)

    fun render(ctx: Context, spec: AyahCardSpec): CardResult {
        val text = ayahText(spec.surah, spec.ayah)
            ?: return CardResult.Failed("الآية " + ar(spec.ayah) + " من سورة " + ar(spec.surah) + " مش موجودة")
        if (!MushafFrames.valid(spec.template)) return CardResult.Failed("قالب غير معروف: " + spec.template)

        val frame = runCatching {
            ctx.assets.open(MushafFrames.assetPath(spec.template)).use { BitmapFactory.decodeStream(it) }
        }.getOrNull() ?: return CardResult.Failed("ملف الإطار مش موجود: " + MushafFrames.assetPath(spec.template))

        val w = spec.size.w
        val h = spec.size.h
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        c.drawColor(Color.WHITE)
        c.drawBitmap(frame, null, android.graphics.Rect(0, 0, w, h), Paint(Paint.FILTER_BITMAP_FLAG))

        val type = runCatching {
            Typeface.createFromAsset(ctx.assets, "fonts/KFGQPCUthmanicScriptHAFS.ttf")
        }.getOrNull() ?: Typeface.SERIF

        val cap = caption(spec.surah, spec.ayah)
        val capPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#F0DFA6")
            textSize = h * 0.030f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(type, Typeface.BOLD)
        }
        c.drawText(cap, w / 2f, h * 0.111f, capPaint)

        val inset = w * 0.078f
        val top = h * 0.17f
        val bottom = h * (if (spec.tafsir.isNullOrBlank()) 0.80f else 0.70f)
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
                color = Color.parseColor("#4A4A4A")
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

    fun writeToCache(ctx: Context, bmp: Bitmap, name: String): Uri? = runCatching {
        val dir = File(ctx.cacheDir, "ayah_cards").apply { mkdirs() }
        val f = File(dir, name)
        f.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        FileProvider.getUriForFile(ctx, ctx.packageName + ".fileprovider", f)
    }.getOrNull()

    fun share(ctx: Context, uri: Uri): Boolean = runCatching {
        val i = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        ctx.startActivity(Intent.createChooser(i, "مشاركة صورة الآية").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    }.getOrDefault(false)
}
