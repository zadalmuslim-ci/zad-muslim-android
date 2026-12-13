/* © زاد المسلم · 2026 */
package com.zadmuslim.app2.muhasaba

import android.content.Context
import com.zadmuslim.app2.CryptoStore
import com.zadmuslim.app2.ErrLog

/**
 * تخزين محاسبة النفس — على الجهاز بس، **مشفّر** بنفس خزنة الحالة (AES-256-GCM بمفتاح الكيستور).
 *
 * صفر ملفات جديدة برّه الخزنة، وصفر مشاركة: السجل ما بيتقراش ولا بيتبعت لحتة. التصدير
 * بيتم بمبادرة المستخدم من الشاشة (نص واحد بيتشارك من قائمة مشاركة النظام).
 */
object MuhasabaStore {
    /** الاسم في الخزنة المشفّرة. */
    const val ENC = "muhasaba"

    fun load(ctx: Context): MuhasabaLog {
        val raw = try { CryptoStore.read(ENC) } catch (e: Exception) {
            ErrLog.log("MUHASABA", "read failed: " + e.javaClass.simpleName)
            null
        } ?: return MuhasabaLog()
        val log = MuhasabaCodec.decode(String(raw, Charsets.UTF_8))
        if (log == null) ErrLog.log("MUHASABA", "stored log is not decodable — starting empty, nothing overwritten")
        return log ?: MuhasabaLog()
    }

    /** true = اتكتبت. false = الخزنة رفضت (وضع آمن/مقفولة) — الشاشة لازم تقولها. */
    fun save(ctx: Context, log: MuhasabaLog): Boolean =
        try { CryptoStore.writeWait(ENC, MuhasabaCodec.encode(log).toByteArray(Charsets.UTF_8)) }
        catch (e: Exception) { ErrLog.log("MUHASABA", "write failed: " + e.javaClass.simpleName); false }

    /** النهارده بتوقيت الجهاز كرقم يوم — التحويل الوحيد من الزمن لليوم. */
    fun today(nowMillis: Long = System.currentTimeMillis()): Int =
        com.zadmuslim.app2.deeds.DeedCalendar.epochDayOfMillis(nowMillis, java.util.TimeZone.getDefault())
}
