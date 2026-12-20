/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.WindowManager

/**
 * 2026-12-11: القفل البيومتري بيمنع القراءة على الشاشة، لكنه ما كانش بيمنع الصورة. القارئ المقفول كان
 * بيتصوَّر في الريكنتس (thumbnail) وفى أى مسجّل شاشة، فالقفل كان شكليًا من ناحية الصورة.
 * FLAG_SECURE بيتفعّل مع القفل وينطفى معاه — نفس اللحظة اللى المستخدم بيدوس فيها «قفل».
 */
object SecureScreen {
    const val FLAG = WindowManager.LayoutParams.FLAG_SECURE

    fun activityOf(ctx: Context): Activity? {
        var c: Context? = ctx
        while (c is ContextWrapper) { if (c is Activity) return c; c = c.baseContext }
        return null
    }

    fun apply(ctx: Context, on: Boolean) {
        val w = activityOf(ctx)?.window ?: return
        if (on) w.addFlags(FLAG) else w.clearFlags(FLAG)
    }

    fun isOn(ctx: Context): Boolean = ((activityOf(ctx)?.window?.attributes?.flags ?: 0) and FLAG) != 0
}
