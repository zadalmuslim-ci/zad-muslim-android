/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.zadmuslim.app2.ui.Pad
import kotlin.math.abs
import zadcore.PracticalTools

/**
 * 2026-12-21 (طلب محمد): «بوصلة حية + تصحيح الشمال، بلا صلاحية».
 *
 * الاتجاه الحسابي في [SpecRegistry] كان — ومازال — زاوية ثابتة من إحداثيات المدينة المحفوظة،
 * والشاشة نفسها بتقول إنها مش بوصلة. دي البوصلة: بتقرا `TYPE_ROTATION_VECTOR` (حساس الدوران)
 * وبتطرح اتجاه الموبايل من زاوية القبلة، فالسهم بيلف مع الجهاز.
 *
 * **صلاحيات: صفر.** حساسات الدوران والمجال المغناطيسي في الأندرويد مش محتاجة صلاحية،
 * ومش بنقرا الموقع هنا خالص (الإحداثيات من إعدادات الأذان المحفوظة).
 *
 * ولو الجهاز مش فيه الحساس، أو قرا قراية غير صالحة، الشاشة **بتقول كده بصراحة** وبتسيب
 * الزاوية الحسابية معروضة — مش رقم غلط ولا شاشة فاضية.
 */
object CompassMath {
    /** ٠..٣٦٠ — أي زاوية سالبة أو أكبر من دورة بترجع لدورتها. */
    fun normalize(deg: Double): Double {
        if (!deg.isFinite()) return Double.NaN
        var d = deg % 360.0
        if (d < 0) d += 360.0
        return d
    }

    /** زاوية السهم على الشاشة = القبلة ناقص اتجاه الموبايل. */
    fun needle(bearingDeg: Double, deviceAzimuthDeg: Double): Double =
        normalize(bearingDeg - deviceAzimuthDeg)

    /** هل الاتنين في نفس الاتجاه بسماحية درجات؟ (٥° افتراضيًا: «السهم لفوق»). */
    fun sameWay(a: Double, b: Double, toleranceDeg: Double = 5.0): Boolean {
        val d = abs(normalize(a) - normalize(b))
        if (!d.isFinite()) return false
        return d <= toleranceDeg || 360.0 - d <= toleranceDeg
    }
}

@Composable
fun QiblaCompassScreen() {
    val d = ZadIdentity.current
    val ctx = LocalContext.current
    var azimuth by remember { mutableFloatStateOf(Float.NaN) }
    var hasSensor by remember { mutableFloatStateOf(1f) }

    DisposableEffect(ctx) {
        val sm = ctx.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val rot = sm?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        var listener: SensorEventListener? = null
        if (sm != null && rot != null) {
            val l = object : SensorEventListener {
                private val rm = FloatArray(9)
                private val or = FloatArray(3)
                override fun onSensorChanged(e: SensorEvent) {
                    SensorManager.getRotationMatrixFromVector(rm, e.values)
                    SensorManager.getOrientation(rm, or)
                    azimuth = Math.toDegrees(or[0].toDouble()).toFloat()
                }
                override fun onAccuracyChanged(s: Sensor?, a: Int) {}
            }
            listener = l
            sm.registerListener(l, rot, SensorManager.SENSOR_DELAY_UI)
        } else {
            hasSensor = 0f
        }
        onDispose { if (sm != null && listener != null) sm.unregisterListener(listener) }
    }

    val s = remember(ctx) { PrayerSettings.load(ctx) }
    val bearing = remember(s.lat, s.lng) { PracticalTools.qiblaBearing(s.lat, s.lng) }
    val az = azimuth
    val live = hasSensor == 1f && !az.isNaN()

    Column(Modifier.fillMaxSize().padding(Pad.s12).testTag("compass_root")) {
        Text("بوصلة القبلة", style = ZadStyle(ZadIdentity.Role.TITLE, d))
        if (bearing == null) {
            Text(
                "المدينة المحفوظة واقفة على نقطة مكة نفسها — مفيش اتجاه واحد يتحدد من هنا.",
                Modifier.testTag("compass_no_bearing"),
            )
        } else {
            val needleDeg = if (live) CompassMath.needle(bearing, az.toDouble()) else 0.0
            val rad = Math.toRadians(needleDeg - 90.0)
            Canvas(Modifier.size(240.dp).align(Alignment.CenterHorizontally).testTag("compass_dial")) {
                val c = Offset(size.width / 2f, size.height / 2f)
                val r = size.minDimension / 2f * 0.88f
                drawCircle(Color(0x331B5E20), radius = r, center = c, style = Stroke(width = 4f))
                val tip = Offset(
                    c.x + (r * 0.85f * Math.cos(rad)).toFloat(),
                    c.y + (r * 0.85f * Math.sin(rad)).toFloat(),
                )
                drawLine(Color(0xFF1B5E20), c, tip, strokeWidth = 8f)
                drawCircle(Color(0xFF1B5E20), radius = 6f, center = c)
            }
            Text(
                "اتجاه القبلة: " + arNum(String.format(java.util.Locale.US, "%.1f", bearing)) + "° من الشمال الحقيقي",
                Modifier.testTag("compass_bearing"),
            )
            if (live) {
                Text(
                    "الموبايل دلوقتي على " + arNum(String.format(java.util.Locale.US, "%.0f", CompassMath.normalize(az.toDouble()))) + "°",
                    Modifier.testTag("compass_live"),
                )
            }
            Text("البوصلة بتضبط لما تحرّك الموبايل", Modifier.testTag("compass_hint"))
            if (!live) {
                Text(
                    "حسّاس البوصلة مش متاح — استخدم الاتجاه الحسابي فوق",
                    Modifier.testTag("compass_no_sensor"),
                )
            }
        }
    }
}
