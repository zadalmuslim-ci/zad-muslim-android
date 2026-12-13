/* © زاد المسلم · 2026 */
package com.zadmuslim.app2.dailyhadith

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.zadmuslim.app2.AyahCardGenerator
import com.zadmuslim.app2.ErrLog

/**
 * بطاقة الحديث كصورة — لل مشاركة: متن الحديث، ودرجته، ومصدره، واسم التطبيق.
 *
 * الرسم كله في الذاكرة، والمشاركة بـFileProvider على ملف في الكاش (نفس مسار بطاقة الآية)،
 * فمفيش صلاحية تخزين ولا صلاحية جديدة.
 *
 * النص هو نفسه اللي على الشاشة ([DailyHadithEntry.text] أو متنه المستخرج)، مفيش نص مكتوب هنا
 * غير العناوين: «حديث اليوم» واسم التطبيق والرخصة.
 */
object HadithCardImage {

    const val W = 1080
    const val H = 1350

    private const val PAPER = 0xFFFBF6EA.toInt()
    private const val INK = 0xFF1E2430.toInt()
    private const val GOLD = 0xFF9C7A2E.toInt()
    private const val MUTED = 0xFF5A5F6A.toInt()

    fun render(ctx: Context, entry: DailyHadithEntry): Bitmap? {
        val bmp = try { Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888) } catch (e: Throwable) {
            ErrLog.log("HADITH-CARD", "createBitmap failed: " + e.javaClass.simpleName); return null
        }
        val c = Canvas(bmp)
        c.drawColor(PAPER)

        val type = try { Typeface.createFromAsset(ctx.assets, "fonts/NotoNaskhArabicVar.ttf") }
        catch (e: Throwable) { ErrLog.log("HADITH-CARD", "font fallback: " + e.javaClass.simpleName); Typeface.SERIF }

        frame(c)

        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = GOLD; textSize = 46f; textAlign = Paint.Align.CENTER; typeface = Typeface.create(type, Typeface.BOLD)
        }
        c.drawText("حديث اليوم", W / 2f, 150f, titlePaint)

        val inset = 110f
        val boxW = (W - 2 * inset).toInt()
        val top = 230f
        val bottom = H - 360f
        val boxH = bottom - top

        val body = matnOf(entry)
        var size = 62f
        var layout = buildLayout(body, type, INK, size, boxW)
        while (layout.height > boxH && size > 26f) { size -= 2f; layout = buildLayout(body, type, INK, size, boxW) }
        c.save()
        c.translate(inset, top + (boxH - layout.height) / 2f)
        layout.draw(c)
        c.restore()

        // فاصل ذهبي رفيع
        val y = H - 330f
        c.drawRect(inset, y, W - inset, y + 2f, Paint().apply { color = GOLD })

        val srcPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = MUTED; textSize = 36f; textAlign = Paint.Align.CENTER; typeface = type
        }
        c.drawText(entry.source, W / 2f, y + 66f, srcPaint)
        val gradePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = GOLD; textSize = 38f; textAlign = Paint.Align.CENTER; typeface = Typeface.create(type, Typeface.BOLD)
        }
        c.drawText("الدرجة: " + entry.grade, W / 2f, y + 126f, gradePaint)
        val basisPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = MUTED; textSize = 28f; textAlign = Paint.Align.CENTER; typeface = type
        }
        c.drawText(entry.gradeBasis, W / 2f, y + 172f, basisPaint)

        val brandPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = GOLD; textSize = 32f; textAlign = Paint.Align.CENTER; typeface = Typeface.create(type, Typeface.BOLD)
        }
        c.drawText("زاد المسلم", W / 2f, H - 60f, brandPaint)
        return bmp
    }

    private fun buildLayout(text: String, type: Typeface, ink: Int, sizePx: Float, boxW: Int): StaticLayout {
        val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ink; textSize = sizePx; typeface = type
        }
        return StaticLayout.Builder.obtain(text, 0, text.length, tp, boxW)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setLineSpacing(0f, 1.45f)
            .setIncludePad(false)
            .build()
    }

    /** الإطار: مستطيل مزدوج، ومعينات في الأركان — زخرفة هندسية بلا صور. */
    private fun frame(c: Canvas) {
        val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = GOLD; style = Paint.Style.STROKE; strokeWidth = 5f
        }
        c.drawRect(40f, 40f, W - 40f, H - 40f, stroke)
        stroke.strokeWidth = 2f
        stroke.color = GOLD
        c.drawRect(58f, 58f, W - 58f, H - 58f, stroke)
        val diamond = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = GOLD; style = Paint.Style.STROKE; strokeWidth = 4f }
        val r = 26f
        for ((cx, cy) in listOf(40f to 40f, W - 40f to 40f, 40f to H - 40f, W - 40f to H - 40f)) {
            val p = Path().apply {
                moveTo(cx, cy - r); lineTo(cx + r, cy); lineTo(cx, cy + r); lineTo(cx - r, cy); close()
            }
            c.drawPath(p, diamond)
        }
        // سطر ذهبي رفيع تحت العنوان
        c.drawRect(W / 2f - 150f, 190f, W / 2f + 150f, 192f, Paint().apply { color = GOLD })
    }

    /** يحفظ الصورة في الكاش ويرجّع مسار المشاركة. null = فشل (والسبب مسجّل). */
    fun saveToCache(ctx: Context, entry: DailyHadithEntry): Uri? {
        val bmp = render(ctx, entry) ?: return null
        return AyahCardGenerator.writeToCache(ctx, bmp, "hadith_" + entry.id)
    }

    fun share(ctx: Context, entry: DailyHadithEntry): Boolean {
        val uri = saveToCache(ctx, entry) ?: return false
        return AyahCardGenerator.share(ctx, uri)
    }
}
