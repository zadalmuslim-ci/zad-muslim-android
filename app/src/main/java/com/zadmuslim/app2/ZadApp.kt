/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.app.Application

/**
 * بداية العملية: المحتوى المشحون بيبدأ يتحمّل هنا، قبل أي شاشة.
 *
 * قبل كده المُملّي الوحيد لـ`Data` كان `MainActivity.onCreate`، فالعملية كانت بتفتح بمحتوى فاضي لحد ما
 * الشاشة تفتح وتنادي التحميل — وأي مستهلك بره الشاشة كان بيقرا فاضي، وكل تدوير كان بيعيد التحميل.
 * `startLoad` نداء واحد لكل عملية: الشاشة بتناديه كمان وبيرجع على طول.
 */
class ZadApp : Application() {
    override fun onCreate() {
        super.onCreate()
        startLoad(this)
    }
}
