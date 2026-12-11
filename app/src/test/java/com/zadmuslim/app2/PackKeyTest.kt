/* © زاد المسلم · 2026 */
fun packKeyOk(sealed: Set<String>, open: Set<String>, keys: Set<String>): Boolean =
    sealed.all { it in keys } && keys.all { it in open && it in sealed }

fun main() {
    var pass = 0; var fail = 0
    fun t(name: String, got: Boolean, want: Boolean) {
        val ok = got == want
        if (ok) pass++ else fail++
        println((if (ok) "PASS " else "FAIL ") + name + " got=" + got + " want=" + want)
    }
    // real shipped shape: three sealed packs, three keys, four packs open (oi_new6 plain)
    val open = setOf("zadlib_apk", "zadlib_vol2", "gap252", "oi_new6")
    val sealed = setOf("zadlib_apk", "zadlib_vol2", "gap252")
    val keys = setOf("zadlib_apk", "zadlib_vol2", "gap252")
    t("shipped_state_ok", packKeyOk(sealed, open, keys), true)
    // seed 1: a sealed pack with no key
    t("seed_sealed_without_key", packKeyOk(sealed + "seed_pack", open + "seed_pack", keys), false)
    // seed 2: a key with no pack
    t("seed_key_without_pack", packKeyOk(sealed, open, keys + "seed_orphan"), false)
    // seed 3: a key for a pack that is open but not sealed
    t("seed_key_for_plain_pack", packKeyOk(sealed, open, keys + "oi_new6"), false)
    // a v3 oi_new6 with a key would also pass, so the check is not tied to the current layout
    t("future_v3_with_key_ok", packKeyOk(sealed + "oi_new6", open, keys + "oi_new6"), true)
    println("PASS=" + pass + " FAIL=" + fail)
}
