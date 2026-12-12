/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun AyahShareScreen(surah: Int, ayah: Int, tag: String = "ayahshare") {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val pal = zadPalette(ZadIdentity.current)
    var template by remember { mutableStateOf(AyahFrameStore.Chosen.id) }
    var size by remember { mutableStateOf(CardSize.PORTRAIT) }
    var card by remember { mutableStateOf<Bitmap?>(null) }
    var note by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }

    fun build() {
        busy = true
        scope.launch {
            val r = withContext(Dispatchers.Default) {
                AyahCardGenerator.render(ctx, AyahCardSpec(surah, ayah, template, size))
            }
            busy = false
            when (r) {
                is CardResult.Ok -> { card = r.bitmap; note = r.caption }
                is CardResult.Failed -> { card = null; note = r.reason }
            }
        }
    }

    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/png")) { uri ->
        val bmp = card
        if (uri == null) {
            note = "لم يتم اختيار ملف"
        } else if (bmp == null) {
            note = "مفيش صورة تحفظها"
        } else {
            scope.launch {
                val ok = withContext(Dispatchers.IO) {
                    Guard.safe("ayah-card-save", false) {
                        ctx.contentResolver.openOutputStream(uri)?.use { o ->
                            bmp.compress(Bitmap.CompressFormat.PNG, 100, o)
                        } != null
                    }
                }
                note = if (ok) "تم حفظ صورة الآية" else "فشل الحفظ"
            }
        }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(dpx(ZadIdentity.space(4))),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        V2Type("مشاركة الآية كصورة", V2.Role.H1, pal.ink, tag = tag + "_title")
        Row(horizontalArrangement = Arrangement.spacedBy(dpx(ZadIdentity.space(3)))) {
            CardSize.values().forEach { s ->
                ZadTextButton(
                    onClick = { size = s },
                    modifier = Modifier.testTag(tag + "_size_" + s.name),
                ) {
                    Text(
                        if (s == CardSize.PORTRAIT) "طولية" else "مربعة",
                        color = if (size == s) pal.primary else pal.ink,
                    )
                }
            }
        }

        Row(
            Modifier.fillMaxWidth().padding(vertical = dpx(ZadIdentity.space(2))),
            horizontalArrangement = Arrangement.spacedBy(dpx(ZadIdentity.space(1))),
        ) {
            MushafFrames.names.forEach { (id, _) ->
                ZadTextButton(
                    onClick = { template = id; AyahFrameStore.select(id) },
                    modifier = Modifier.testTag(tag + "_t" + id),
                ) { Text(ar(id), color = if (template == id) pal.primary else pal.ink) }
            }
        }
        val bmp = card
        if (bmp != null) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = "بطاقة الآية",
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxWidth()
                    .aspectRatio(bmp.width.toFloat() / bmp.height.toFloat())
                    .testTag(tag + "_preview"),
            )
        } else {
            V2Type(note, V2.Role.BODY, pal.inkMuted, tag = tag + "_note")
        }

        Spacer(Modifier.height(dpx(DesignTokens.AYAH_SHARE_GAP_DP)))
        Row(horizontalArrangement = Arrangement.spacedBy(dpx(DesignTokens.AYAH_SHARE_GAP_DP))) {
            ZadFilledButton(
                onClick = {
                    val b = card
                    if (b != null) {
                        scope.launch {
                            val uri = withContext(Dispatchers.IO) {
                                AyahCardGenerator.writeToCache(ctx, b, "ayah-" + surah + "-" + ayah + ".png")
                            }
                            if (uri == null) note = "مش قادر أجهّز الصورة"
                            else if (!AyahCardGenerator.share(ctx, uri)) note = "مفيش تطبيق بيقبل مشاركة الصور"
                        }
                    }
                },
                modifier = Modifier.testTag(tag + "_share"),
                enabled = card != null && !busy,
            ) { Text("شارك") }
            ZadTextButton(
                onClick = { save.launch("ayah-" + surah + "-" + ayah + ".png") },
                modifier = Modifier.testTag(tag + "_save"),
                enabled = card != null,
            ) { Text("احفظ في الجهاز") }
        }
        if (card != null) {
            Spacer(Modifier.height(dpx(ZadIdentity.space(2))))
            V2Type(note, V2.Role.CAPTION, pal.inkMuted, tag = tag + "_caption")
        }
    }
    LaunchedEffect(surah, ayah, template, size) { build() }
}
