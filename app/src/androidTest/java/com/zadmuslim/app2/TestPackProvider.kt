/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import java.io.File

/**
 * بيخدم `zad_corpus.pack` للاختبار على المحاكي.
 *
 * ليه محتاجينه: التطبيق اللي بيتقاس (نسخة `ship`) بيستورد الباك بـ`contentResolver.openInputStream(uri)`
 * — نفس مسار SAF بالحرف. على المحاكي مفيش منتقي ملفات بنقدر نتحكم فيه، فالـprovider ده بيدّي نفس نوع
 * الـ`content://` URI اللي منتقي الملفات بيدّيه، **والكود اللي بيتقاس هو نفسه** (نسخ + تحقق sha256 + ختم).
 *
 * المسار بيجي في الـquery: `content://com.zadmuslim.app2.testpack/pack?path=/sdcard/Download/zad_corpus.pack`
 * لو مفيش، بيرجع للمسار الافتراضي. الملف مش موجود ⇒ `FileNotFoundException` صريح، مش صفر بايت.
 */
class TestPackProvider : ContentProvider() {

    override fun onCreate(): Boolean = true

    private fun fileFor(uri: Uri): File {
        val p = uri.getQueryParameter("path") ?: DEFAULT
        return File(p)
    }

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        val f = fileFor(uri)
        if (!f.isFile) throw java.io.FileNotFoundException("الباك مش على الجهاز: " + f.absolutePath)
        return ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY)
    }

    override fun getType(uri: Uri): String = "application/octet-stream"
    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, args: Array<out String>?, sort: String?): Cursor? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, args: Array<out String>?): Int = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<out String>?): Int = 0

    private companion object {
        const val DEFAULT = "/sdcard/Download/zad_corpus.pack"
    }
}
