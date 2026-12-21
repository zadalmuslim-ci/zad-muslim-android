/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.ui.platform.LocalContext
import zadcore.AsmaOrder
import zadcore.PracticalTools

/**
 * سجل الشاشات الموصوفة: كل شاشة هنا وصف واحد ([ScreenSpec])، ومنه بتتولّد [ScreenDef] كاملة.
 *
 * الشاشة اليدوية القديمة كانت بتتكتب في `Screens.kt` بالشكل ده:
 * `ScreenDef(id, title, { probe }) { body }` — نفس الشاشة كان فيها عنوانها مرة في السجل ومرة في
 * جسمها، وتاجها مرة في التست ومرة في الكود. هنا كل ده في مكان واحد: الوصف.
 *
 * الـprobe بيفضل بنفس قاعدة السجل: نص من البيانات نفسها، مش نص مكتوب بالإيد.
 */
private fun firstOf(v: Any?, key: String): String =
    Casts.mapOr(Casts.listOr(v)?.firstOrNull())?.get(key)?.toString() ?: "—"

private fun firstStr(v: Any?): String = Casts.listOr(v)?.firstOrNull()?.toString() ?: "—"

/** صفوف محتوى `Data.content[key]`: العنوان للعرض، والنص للتفصيل. */
private fun rowsOfSpec(v: Any?): List<SpecRow> =
    Casts.listOr(v)?.mapNotNull { Casts.mapOr(it) }?.map { SpecRow("${it["t"]}", null, "${it["b"]}") } ?: emptyList()

object SpecRegistry {

    /**
     * صفوف الطوارئ المعروضة من `emergency_v3.json` (١٤٣ صف ← **١١٨** معروض، ٢٢ قسم).
     * الفلتر في `EmergencyV3.displayed` نفسه: بلا مصدر نصّي (٢٣) والمتعارض (٢) مش بيتعرضوا.
     * `Data.emergency` (ملف v1، ١٢ رقم) اتشال مع الملف وبصمته في نفس الكوميت — مفيش نسختين.
     */
    /** سبب آخر فشل قراءة لصفوف الطوارئ — `null` = نجحت. */
    @Volatile var lastEmergencyError: String? = null
        private set

    private fun emergencyRowsV3(): List<EmergencyV3.Row> {
        // 2026-12-14: نص فاضي كان بيبان «ملف فاضي»، والاتنين نتيجتهم صفر صف بلا سبب يقول للمستخدم.
        val txt = Assets.emergencyV3
        if (txt.isBlank()) {
            val msg = "صفوف الطوارئ — emergency_v3.json مش مقروء أو فاضي"
            lastEmergencyError = msg
            ErrLog.log("READ", msg)
            return emptyList()
        }
        val rows = Guard.safe("emergency-v3", emptyList()) { EmergencyV3.displayed(EmergencyV3.parse(txt)) }
        lastEmergencyError = if (rows.isEmpty()) "صفوف الطوارئ — الملف اتقرأ ومفيش صف معروض" else null
        return rows
    }

    /** بحث بالمعرّف — التسجيل في `Screens.kt` بيحتاج الكائن نفسه، ومكانش فيه دالة بحث.
     *  (2026-12-12: من غيرها `tools` كان بلا طريقة تتسجّل إلا بتخمين الفهرس.) */
    fun byId(id: String): ScreenSpec? = ALL.firstOrNull { it.id == id }

    private val ALL: List<ScreenSpec> = listOf(

        // ===== أدوات: هَب بعنوان ومجموعة صفوف تنقّل =====
        ScreenSpec(
            id = "tools",
            title = "أدوات",
            probe = { "أدوات" },
            glass = true,
            layout = SpecLayout.LazyDock,
            coverage = "toolsHubOpensEachOfItsFourTools",
            blocks = listOf(
                SpecBlock.Title("أدوات", tag = "tools_title", sub = "أربع أدوات حسابية تعمل بلا إنترنت"),
                SpecBlock.Group(
                    title = "أدوات حسابية",
                    tag = "tools_group",
                    rows = {
                        listOf(
                            // 2026-12-14: الصفوف التلاتة دي اتشالت في كوميت مجمَّع (62623678) رسالته ما بتقولش
                            // كلمة عن الأدوات، والشاشات نفسها لسه موجودة ومسجّلة (Screens.kt:160-162) ومقيسة
                            // شغالة في السويت. من غيرهم هَب «أدوات» بيعرض السبحة لوحدها والعنوان فوقه لسه
                            // بيقول «أربع أدوات». راجعين.
                            SpecRow("الحاسبة", "جمع وطرح وضرب وقسمة على الأعداد", tag = "tools_calc", icon = "calc", go = "calc"),
                            SpecRow("الفرق بين تاريخين", "عدد الأيام بين تاريخين ميلاديين", tag = "tools_datecalc", icon = "datecalc", go = "datecalc"),
                            SpecRow("اتجاه القبلة الحسابي", "الزاوية من إحداثيات المدينة المحفوظة", tag = "tools_qibla", icon = "qibla", go = "qibla"),
                            SpecRow("السبحة الإلكترونية", "عدّاد بسيط، لا يُربط بعدد شرعي محدد", tag = "tools_tasbih", icon = "tasbih", go = "tasbih"),
                        )
                    },
                ),
            ),
        ),

        // ===== حاسبة: حقول إدخال + اختيار عملية + زر تنفيذ + نتيجة =====
        ScreenSpec(
            id = "calc",
            title = "الحاسبة",
            probe = { "الحاسبة" },
            glass = true,
            layout = SpecLayout.ColumnPad,
            choiceDefault = "+",
            coverage = "calcComputesAllFourOpsAndRejectsBadInput",
            blocks = listOf(
                SpecBlock.Title("الحاسبة", large = false),
                SpecBlock.Field("first", "العدد الأول", "calc_first", 100),
                SpecBlock.Choice("op", listOf("+", "−", "×", "÷"), "calc_op_"),
                SpecBlock.Field("second", "العدد الثاني", "calc_second", 100),
                SpecBlock.Run("احسب", "calc_run") { f, op ->
                    PracticalTools.calculate(f["first"] ?: "", f["second"] ?: "", op)?.let { ar(it) }
                        ?: "أدخل عددين صحيحين أو عشريين، ولا تقسم على صفر."
                },
                SpecBlock.Answer("calc_result"),
            ),
        ),

        // ===== الفرق بين تاريخين: ستة حقول + زر + نتيجة =====
        ScreenSpec(
            id = "datecalc",
            title = "الفرق بين تاريخين",
            probe = { "الفرق بين تاريخين ميلاديين" },
            glass = true,
            layout = SpecLayout.LazyPad,
            coverage = "dateCalcCountsDaysAndFlagsBadDate",
            blocks = listOf(
                SpecBlock.Title("الفرق بين تاريخين ميلاديين", large = false),
                SpecBlock.Field("y1", "سنة البداية", "date_y1", 4),
                SpecBlock.Field("m1", "شهر البداية", "date_m1", 2),
                SpecBlock.Field("d1", "يوم البداية", "date_d1", 2),
                SpecBlock.Field("y2", "سنة النهاية", "date_y2", 4),
                SpecBlock.Field("m2", "شهر النهاية", "date_m2", 2),
                SpecBlock.Field("d2", "يوم النهاية", "date_d2", 2),
                SpecBlock.Run("احسب الفرق", "date_run") { f, _ ->
                    val a = PracticalTools.date(f["y1"] ?: "", f["m1"] ?: "", f["d1"] ?: "")
                    val b = PracticalTools.date(f["y2"] ?: "", f["m2"] ?: "", f["d2"] ?: "")
                    if (a == null || b == null) "راجع التاريخين: السنة من ١ إلى ٩٩٩٩، واليوم والشهر يجب أن يكونا صحيحين."
                    else "الفرق: ${ar(PracticalTools.daysBetween(a, b).toString())} يومًا. الإشارة السالبة تعني أن النهاية تسبق البداية."
                },
                SpecBlock.Answer("date_result", SpecText.Plain),
            ),
        ),

        // ===== القبلة: نص ثابت + قيمة محسوبة + زر تنقّل =====
        ScreenSpec(
            id = "qibla",
            title = "اتجاه القبلة",
            probe = { "اتجاه القبلة" },
            glass = true,
            layout = SpecLayout.ColumnPad,
            coverage = "qiblaShowsTheBearingComputedFromTheSavedCity",
            blocks = listOf(
                SpecBlock.Title("اتجاه القبلة", large = false),
                SpecBlock.SpecTextData("الحساب من إحداثيات المدينة المحفوظة في إعدادات الأذان."),
                SpecBlock.Computed("qibla_coords") {
                    val c = PrayerSettings.load(LocalContext.current)
                    "خط العرض: ${arNum(c.lat)}، خط الطول: ${arNum(c.lng)}"
                },
                SpecBlock.Computed("qibla_bearing", SpecText.Value) {
                    val c = PrayerSettings.load(LocalContext.current)
                    val deg = PracticalTools.qiblaBearing(c.lat, c.lng)
                    if (deg == null) "لا يمكن تحديد اتجاه واحد من هذه النقطة."
                    else arNum(String.format(java.util.Locale.US, "%.1f", deg)) + "° من الشمال الحقيقي، مع اتجاه عقارب الساعة."
                },
                SpecBlock.SpecTextData("هذا اتجاه حسابي، وليس بوصلة حية. تدوير الهاتف لا يغيّر القراءة. لا تُطلب صلاحية موقع أو حساسات."),
                SpecBlock.Nav("تغيير المدينة", "qibla_city", "muezzin"),
            ),
        ),

        // @feature asmaOrder | ترتيب الأسماء | core/src/main/kotlin/zadcore/AsmaOrder.kt::fun byLetters | app/src/main/java/com/zadmuslim/app2/SpecRegistry.kt::asma_sort_letters | wired | شريط ترتيب فوق قائمة الأسماء: المصحف · الحروف · المعنى
        // ===== الأسماء: قائمة مسطّحة من البيانات =====
        ScreenSpec(
            id = "asma",
            title = "الأسماء",
            probe = { "1. " + firstOf(Data.asma, "n") },
            search = ScreenSearch("asma", "أسماء الله"),
            glass = false,
            layout = SpecLayout.Template,
            coverage = "asmaListsAll99FromData",
            blocks = listOf(
                // 2026-12-12 (طلب محمد، `asmaOrder`): الأسماء تتترتب بالحروف أو بالمعنى، مش
                // بترتيب المصحف بس. الترتيب بيحصل على نفس الصفوف، والترقيم بيتحسب بعده،
                // فمفيش اسم بيتكرر ولا بيروح — العدد ٩٩ ثابت في التلات ترتيبات.
                SpecBlock.Rows(
                    sorts = listOf(
                        SpecSort("المصحف", "asma_sort_mushaf") { it },
                        SpecSort("الحروف", "asma_sort_letters") { rows ->
                            AsmaOrder.byLetters(rows.map { it.title }).map { rows[it] }
                        },
                        SpecSort("المعنى", "asma_sort_meaning") { rows ->
                            AsmaOrder.byMeaning(rows.map { it.title }, rows.map { it.sub ?: "" }).map { rows[it] }
                        },
                    ),
                ) {
                    Data.asma.mapNotNull { Casts.mapOr(it) }.map { x -> SpecRow("" + (x["n"] ?: ""), "${x["m"]}") }
                },
            ),
        ),

        // ===== الأذكار: تصنيفات ← أذكار ← نص =====
        ScreenSpec(
            id = "azkar",
            title = "الأذكار",
            probe = { firstStr(Data.azkar["order"]) },
            search = ScreenSearch("azkar", "الأذكار"),
            glass = false,
            layout = SpecLayout.Template,
            coverage = "azkarCategoryOpensItsItems",
            blocks = listOf(
                SpecBlock.Cats(
                    tag = "",
                    cats = {
                        val cats = Casts.mapOr(Data.azkar["cats"]) ?: emptyMap<Any?, Any?>()
                        (Casts.listOr(Data.azkar["order"]) ?: emptyList<Any?>()).map { SpecRow(it?.toString() ?: "", "${Casts.listOr(cats[it])?.size ?: 0}") }
                    },
                    items = { c ->
                        val cats = Casts.mapOr(Data.azkar["cats"]) ?: emptyMap<Any?, Any?>()
                        (Casts.listOr(cats[c.title]) ?: emptyList<Any?>()).mapNotNull { Casts.mapOr(it) }
                            .map { x -> SpecRow("${x["z"]}", "(${x["c"]})", "${x["z"]}") }
                    },
                ),
            ),
        ),

        // ===== الطوارئ: قائمة مسطّحة — من `emergency_v3.json` (المصدر الوحيد، 2026-12-12) =====
        ScreenSpec(
            id = "emergency",
            title = "الطوارئ",
            probe = { emergencyRowsV3().firstOrNull()?.number ?: "" },
            glass = false,
            layout = SpecLayout.Template,
            coverage = "emergencyListsLastEntryFromData",
            blocks = listOf(
                SpecBlock.Rows { emergencyRowsV3().map { r -> SpecRow(r.number, r.entity) } },
            ),
        ),

        // ===== المدن: قائمة بعنوان وسطر إحداثيات =====
        ScreenSpec(
            id = "cities",
            title = "المدن",
            probe = { firstOf(Data.cities, "n") },
            search = ScreenSearch("cities", "المدن"),
            glass = false,
            layout = SpecLayout.Template,
            coverage = "citiesListsLastCityFromData",
            blocks = listOf(
                SpecBlock.Rows {
                    Data.cities.mapNotNull { Casts.mapOr(it) }.map { x -> SpecRow("${x["n"]}", "${x["lat"]}, ${x["lng"]}") }
                },
            ),
        ),

        // ===== قصص الأنبياء: تصنيفات ← تفصيل =====
        ScreenSpec(
            id = "qisas",
            title = "قصص الأنبياء",
            probe = { firstOf(Data.content["qisas"], "t") },
            search = ScreenSearch("qisas", "قصص"),
            glass = false,
            layout = SpecLayout.Template,
            coverage = "qisasItemOpensItsBody",
            blocks = listOf(
                SpecBlock.Cats(tag = "", cats = { rowsOfSpec(Data.content["qisas"]) }, items = { listOf(it) }),
            ),
        ),

        // ===== السنن: تصنيفات ← تفصيل =====
        ScreenSpec(
            id = "sunan",
            title = "السنن",
            probe = { firstOf(Data.content["sunan"], "t") },
            search = ScreenSearch("sunan", "السنن"),
            glass = false,
            layout = SpecLayout.Template,
            coverage = "sunanItemOpensItsBody",
            blocks = listOf(
                SpecBlock.Cats(tag = "", cats = { rowsOfSpec(Data.content["sunan"]) }, items = { listOf(it) }),
            ),
        ),
    )

    private val BY_ID: Map<String, ScreenDef> = ALL.associate { s ->
        s.id to ScreenDef(
            s.id,
            s.title,
            s.probe,
            s.search,
        ) { if (s.glass) ZadGlassPage { SpecScreen(s) } else SpecScreen(s) }
    }

    /** الشاشة من وصفها — التسجيل في [Registry] بيستخدم الدالة دي، فمفيش تعريف تاني للشاشة. */
    fun of(id: String): ScreenDef = BY_ID[id] ?: error("لا يوجد وصف لهذه الشاشة: " + id)

    /** وصف شاشة واحدة — للتست اللي بيرسمها مباشرة من غير السجل. */
    fun spec(id: String): ScreenSpec = ALL.firstOrNull { it.id == id } ?: error("لا يوجد وصف لهذه الشاشة: " + id)

    /** أوصاف الشاشات — للتست اللي بيتأكد إن كل وصف كامل ومغطّى. */
    fun specs(): List<ScreenSpec> = ALL
}
