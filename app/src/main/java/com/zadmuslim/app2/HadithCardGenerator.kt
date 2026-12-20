/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.core.content.FileProvider
import com.zadmuslim.app2.ui.Pad
import java.io.File

/**
 * مولّد بطاقة مشاركة الحديث — **٤٢ حديثًا، كلهم يطلعوا بطاقة**.
 *
 * قرار المالك 2026-12-21 (وموافقته 2026-12-13): البطاقة بتتعمل من `assets/had_arbaeen.js`
 * (الأربعون النووية المشحونة) بنفس منهج [AyahCardGenerator]: رسم في الذاكرة بـCanvas + StaticLayout،
 * صفر مكتبات خارجية، صفر إنترنت، صفر صلاحيات — المشاركة بـFileProvider على ملف في cacheDir.
 *
 * **صفر نص مكتوب بالإيد:** نص الحديث حرفيًا من الملف، ورقمه من ترتيبه فيه.
 * اسم الدار **مش موجود في الأصل**، فمش بنخترعه: السطر السفلي بيقول الكتاب والرقم.
 */
object HadithCardGenerator {

    class Hadith(val n: Int, val text: String)

    const val BOOK = "الأربعون النووية"
    const val NO_DATA = "نص الأحاديث مش متحمّل على الجهاز"

    private const val INK = 0xFF1A2340.toInt()
    private const val PARCHMENT = 0xFFF7F1E3.toInt()

    /** الأحاديث من الأصل المشحون: `window.HAD_ARBAEEN={"h":[[kit,bab,?,نص],…]}`. */
    fun all(ctx: Context?): List<Hadith> {
        val raw = ctx?.let {
            runCatching {
                AssetIo.openOrNull(it, "had_arbaeen.js")?.use { s -> String(s.readBytes(), Charsets.UTF_8) }
            }.getOrNull()
        } ?: return emptyList()
        return parse(raw)
    }

    /** قارئ نقي: نص الملف ← الأحاديث. بيتقاس بتست عادي بلا أندرويد. */
    fun parse(raw: String): List<Hadith> {
        val k = raw.indexOf('=')
        if (k < 0) return emptyList()
        val json = raw.substring(k + 1).trim().removeSuffix(";")
        val root = runCatching { zadcore.Jx.map(zadcore.Json(json).parse()) }.getOrNull() ?: return emptyList()
        val arr = zadcore.Jx.list(root["h"]) ?: return emptyList()
        val out = ArrayList<Hadith>(arr.size)
        for ((i, e) in arr.withIndex()) {
            val row = zadcore.Jx.list(e) ?: continue
            val text = (row.getOrNull(3)?.let { zadcore.Jx.str(it) } ?: "").trim()
            if (text.isEmpty()) continue
            out.add(Hadith(i + 1, text))
        }
        return out
    }

    fun caption(h: Hadith): String = "زاد المسلم · " + BOOK + " · الحديث " + ar(h.n)

    fun render(ctx: Context, h: Hadith, w: Int = 1080): CardResult {
        if (h.text.isBlank()) return CardResult.Failed("الحديث " + ar(h.n) + " نصه فاضي في الأصل")
        val type = try {
            Typeface.createFromAsset(ctx.assets, "fonts/NotoNaskhArabicVar.ttf")
        } catch (e: Throwable) {
            ErrLog.log("HADITH", "naskh font unavailable: " + e.javaClass.simpleName)
            Typeface.SERIF
        }
        val head = TextPaint().apply {
            isAntiAlias = true; color = INK; textSize = w * 0.042f; typeface = type; textAlign = Paint.Align.RIGHT
        }
        val body = TextPaint().apply {
            isAntiAlias = true; color = INK; textSize = w * 0.045f; typeface = type
        }
        val foot = TextPaint().apply {
            isAntiAlias = true; color = 0xFF6B6357.toInt(); textSize = w * 0.030f; typeface = type; textAlign = Paint.Align.RIGHT
        }
        val inset = (w * 0.075f).toInt()
        val boxW = w - 2 * inset
        val layout = StaticLayout.Builder.obtain(h.text, 0, h.text.length, body, boxW)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(w * 0.012f, 1f)
            .setIncludePad(true)
            .build()
        val headH = (w * 0.10f).toInt()
        val footH = (w * 0.13f).toInt()
        val hgt = inset + headH + layout.height + footH + inset
        val out = runCatching { Bitmap.createBitmap(w, hgt, Bitmap.Config.ARGB_8888) }.getOrNull()
            ?: return CardResult.Failed("مش قادر أخصص صورة " + ar(w) + "×" + ar(hgt))
        val c = Canvas(out)
        c.drawColor(PARCHMENT)
        c.drawText(BOOK + " — الحديث " + ar(h.n), (w - inset).toFloat(), inset + headH * 0.7f, head)
        c.save()
        c.translate(inset.toFloat(), (inset + headH).toFloat())
        layout.draw(c)
        c.restore()
        c.drawText(
            "زاد المسلم · " + BOOK + " · الحديث " + ar(h.n),
            (w - inset).toFloat(), (hgt - inset).toFloat(), foot,
        )
        return CardResult.Ok(out, caption(h))
    }

    fun writeToCache(ctx: Context, bmp: Bitmap, name: String): Uri? = try {
        val dir = File(ctx.cacheDir, "hadith_cards").apply { mkdirs() }
        val f = File(dir, name)
        f.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        FileProvider.getUriForFile(ctx, ctx.packageName + ".fileprovider", f)
    } catch (e: Throwable) {
        ErrLog.log("HADITH", "writeToCache " + name + " failed: " + e.javaClass.simpleName)
        null
    }

    fun share(ctx: Context, uri: Uri): Boolean = try {
        val i = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        ctx.startActivity(Intent.createChooser(i, "مشاركة صورة الحديث").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (e: Throwable) {
        ErrLog.log("HADITH", "share failed: " + e.javaClass.simpleName)
        false
    }
}


/** شاشة «بطاقات الحديث»: قايمة الـ٤٢ حديثًا، وكل واحد بيتحوّل بطاقة صورة تتشارك. */
@Composable
fun HadithCardsScreen() {
    val ctx = LocalContext.current
    val all = remember { HadithCardGenerator.all(ctx) }
    var last by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().padding(Pad.s12).testTag("hadith_cards_root")) {
        Text("بطاقات الحديث — " + ar(all.size.toString()) + " حديثًا", style = MaterialTheme.typography.titleLarge)
        Text(
            "كل حديث بيتحوّل صورة: النص + «زاد المسلم · الأربعون النووية · الحديث N».",
            style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("hadith_cards_rule"),
        )
        Text(last, style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("hadith_cards_note"))
        LazyColumn(Modifier.fillMaxWidth().testTag("hadith_cards_list")) {
            items(all) { h ->
                ZadTextButton({
                    last = when (val r = HadithCardGenerator.render(ctx, h)) {
                        is CardResult.Ok -> {
                            val uri = HadithCardGenerator.writeToCache(ctx, r.bitmap, "hadith_" + h.n + ".png")
                            if (uri == null) "مش قادر أكتب الصورة" else { HadithCardGenerator.share(ctx, uri); r.caption }
                        }
                        is CardResult.Failed -> r.reason
                    }
                }, Modifier.testTag("hadith_card_" + h.n)) { Text("بطاقة الحديث " + ar(h.n.toString())) }
            }
        }
    }
}
