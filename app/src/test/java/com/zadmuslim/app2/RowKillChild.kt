/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import java.io.File

/**
 * طفل بيتقتل: بيكتب سطورًا **سطر-بسطر** عبر [RowsFile] (كل سطر ذرّي) وبيعلن كل سطر خلص على stdout.
 * الأب بيقتله في النص ويقارن: اللي على القرص لازم يساوي اللي اتعلن (بفارق سطر واحد كأقصى،
 * لو القتل وقع بين الكتابة والإعلان).
 */
object RowKillChild {
    @JvmStatic
    fun main(args: Array<String>) {
        val file = File(args[0])
        val total = args.getOrNull(1)?.toIntOrNull() ?: 5000
        for (n in 1..total) {
            if (!RowsFile.append(file, "row\t$n")) {
                println("FAIL $n"); System.out.flush(); return
            }
            println("ROW $n")
            System.out.flush()
        }
        println("DONE $total")
        System.out.flush()
    }
}
