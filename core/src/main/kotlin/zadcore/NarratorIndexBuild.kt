/* © زاد المسلم · 2026 */
package zadcore

import java.io.File
import java.util.Locale

/**
 * مولّد فهرس الرواة — بيتشغّل وقت البناء مش على الجهاز.
 *
 * بيمشي على كتب الحديث المشحونة بنفس [IsnadParser] اللي التطبيق بيستخدمه، وبيطلع ملف واحد
 * بيتقرا بـ[NarratorIndex.read]. أي تعديل في البارس أو التطبيع لازم يعيد توليد الملف،
 * عشان مفاتيح الفهرس تطابق اللي الشاشة بتحسبه في اللحظة.
 *
 * التشغيل:  java -cp ... zadcore.NarratorIndexBuild <مجلد had_*.js> <ملف الخروج>
 */
object NarratorIndexBuild {

    private fun str(x: Any?): String? = x as? String
    private fun int(x: Any?): Int? = (x as? Double)?.toInt() ?: (x as? Long)?.toInt()

    private fun rowsOf(node: Any?): List<Pair<Int, String>> {
        val hs = node as? List<*> ?: return emptyList()
        val out = ArrayList<Pair<Int, String>>(hs.size)
        for (r in hs) {
            val a = r as? List<*> ?: continue
            val t = str(a.getOrNull(3)) ?: continue
            out.add(Pair(int(a.getOrNull(0)) ?: 0, t))
        }
        return out
    }

    private fun parseFile(f: File, varName: String): Map<*, *>? {
        val s = f.readText()
        val k = s.indexOf("window.$varName=")
        val from = if (k >= 0) k + "window.$varName=".length else s.indexOf('{')
        if (from < 0) return null
        return Json(s.substring(from)).parsePrefix() as? Map<*, *>
    }

    /** كل نصوص الأحاديث في مكتبة مشحونة، بترتيب ثابت (اسم الملف ثم الصف). */
    /** أسماء الكتب بترتيب الفهرس نفسه — هي اللي بتتشحن جوه الملف عشان التطبيق ما يخمّنش. */
    fun bookLabels(dir: File): List<String> {
        val files = dir.listFiles { f -> f.name.matches(Regex("had_[a-z0-9]+\\.js")) }?.sortedBy { it.name } ?: emptyList()
        return files.map { f ->
            val base = f.name.removeSuffix(".js")
            val varName = "HAD_" + base.substringAfter("had_").uppercase(Locale.US)
            (parseFile(f, varName)?.get("name") as? String) ?: base
        }
    }

    fun corpus(dir: File): List<Pair<Int, List<Pair<Int, String>>>> {
        val files = dir.listFiles { f -> f.name.matches(Regex("had_[a-z0-9]+\\.js")) }?.sortedBy { it.name } ?: emptyList()
        val out = ArrayList<Pair<Int, List<Pair<Int, String>>>>(files.size)
        for ((bookIndex, f) in files.withIndex()) {
            val base = f.name.removeSuffix(".js")
            val varName = "HAD_" + base.substringAfter("had_").uppercase(Locale.US)
            val root = parseFile(f, varName) ?: continue
            val all = ArrayList<Pair<Int, String>>()
            all.addAll(rowsOf(root["h"]))
            val parts = int(root["parts"]) ?: 1
            for (p in 2..parts) {
                val pf = File(dir, base + "__p" + p.toString().padStart(2, '0') + ".js")
                if (!pf.exists()) continue
                val pr = parseFile(pf, varName + "__p" + p.toString().padStart(2, '0')) ?: continue
                all.addAll(rowsOf(pr["h"]))
            }
            out.add(Pair(bookIndex, all))
        }
        return out
    }

    /** صفوف (كتاب، صف، اسم راوٍ) لكل راوٍ في كل حديث عنده سند. */
    fun entries(dir: File): Sequence<NarratorHit> = sequence {
        for ((book, rows) in corpus(dir)) {
            for ((i, row) in rows.withIndex()) {
                val p = IsnadParser.parse(row.second)
                if (!p.hasChain) continue
                for (n in p.narrators) yield(NarratorHit(book, i, row.first, n.name))
            }
        }
    }

    @JvmStatic fun main(args: Array<String>) {
        val dir = File(args[0])
        val out = File(args[1])
        val bytes = NarratorIndex.build(bookLabels(dir), entries(dir))
        out.writeBytes(bytes)
        val idx = NarratorIndex.read(bytes)
        println("NARRATOR_INDEX file=" + out.name + " bytes=" + bytes.size +
            " keys=" + idx.keyCount + " entries=" + idx.entryCount)
    }
}
