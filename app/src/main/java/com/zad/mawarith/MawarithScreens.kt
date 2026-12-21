package com.zad.mawarith

/**
 * ربط الشاشتين بمحرك الحساب.
 *
 * b20Mawarith  — شاشة الحاسبة: جدول الأنصباء + الطبقات الأربع + التحذيرات.
 * b8MirathTree — شاشة شجرة الميراث: عقد الورثة وحالة كل وارث (وارث/محجوب/محروم/موقوف).
 *
 * هاتان الدالتان هما العقد الذي تستهلكه الشاشتان: لا تحسب الشاشة أي رقم بنفسها،
 * بل تعرض مخرجات المحرك كما هي، ومعها مصدر كل حكم.
 */
/** السطر الموحّد لأي مسألة فيها خلاف: مفيش رقم، ومفيش رسالة خطأ. */
const val REVIEW_LINE = "المسألة فيها خلاف، راجع عالم"

object MawarithScreens {

    // ---------------- b20Mawarith ----------------

    class Row(
        val heirName: String,
        val shareText: String,      // "1/2"
        val percent: String,        // "50"
        val perHeadText: String,    // نصيب الفرد عند التعدد
        val count: Int,
        val basisText: String,      // فرض / تعصيب / رد / ذوو الأرحام / موقوف
        val layers: List<Layer>,
        val held: Boolean,
        /** سهام الفرد الواحد بعد تصحيح المسألة (فارغ إذا لم يقع تصحيح). */
        val unitsText: String = ""
    )

    class CalculatorState(
        val rows: List<Row>,
        val aslText: String,          // أصل المسألة
        val awlText: String?,         // "عالت من 6 إلى 8"
        val raddApplied: Boolean,
        val arhamApplied: Boolean,
        val statusText: String,       // "تم الحساب" أو "تحتاج مراجعة شرعية"
        /** السطر المعروض للمستخدم: «المسألة فيها خلاف، راجع عالم» أو سطر الخزينة في «لا وارث». */
        val statusLine: String = statusText,
        val statusIsWarning: Boolean,
        val reason: String,
        val warnings: List<String>,
        val divergences: List<Divergence>,
        val sourcesSummary: String,
        /** نص التصحيح: «المسألة صحيحة من 24 (أصلها 8 × 3 للتصحيح)». */
        val tashihText: String = "",
        /** حجب النقصان: كل وارث انتقل من فرض إلى أقل منه، بسببه ومادته. */
        val hajbNuqsan: List<HajbNuqsan> = emptyList()
    )

    /**
     * سطر الحالة المعروض للمستخدم. قاعدة المالك: مسألة فيها خلاف ⇒ «المسألة فيها خلاف، راجع عالم»
     * بلا رقم وبلا رسالة خطأ. ومسألة «لا وارث» ليست خلافاً: م٤ تحسمها، فتُعرض بالخزينة العامة.
     */
    fun NO_HEIR_OR_REVIEW(o: Outcome): String =
        if (o.shares.isEmpty() && o.reason.contains("الخزانة"))
            "لا وارث مستحق — التركة إلى الخزانة العامة (م٤)"
        else REVIEW_LINE

    fun b20(o: Outcome): CalculatorState {
        val rows = o.shares.map { s ->
            Row(
                s.heir.ar, s.frac.toString(), s.frac.percent(),
                if (s.count > 1) s.perHead.toString() else "",
                s.count, s.basis.ar, Layers.forShare(s), s.basis == Basis.MAUQUF,
                if (o.tashih.needsCorrection && s.count > 1)
                    "سهم الفرد بعد التصحيح: " + (o.tashih.perHeadUnits[s.heir] ?: 0L) + " من " + o.tashih.total
                else ""
            )
        }
        // التصحيح يظهر مع أصل المسألة في نفس السطر: «أصل المسألة: 8 — المسألة صحيحة من 24 (8 × 3 للتصحيح)».
        val asl = "أصل المسألة: " + o.asl + " — " + o.tashih.text()
        val awl = if (o.awlFrom != null && o.awlTo != null) "عالت من " + o.awlFrom + " إلى " + o.awlTo else null
        val status = if (o.status == Status.OK) "تم الحساب" else NO_HEIR_OR_REVIEW(o)
        val warn = ArrayList<String>()
        for (n in o.notes) if (n.startsWith("محجوب") || n.contains("مفقود") || n.contains("حمل") || n.contains("خنثى")) warn.add(n)
        for (h in o.hajbNuqsan) warn.add("حجب نقصان: " + h.heir.ar + " من " + h.from + " إلى " + h.to + " — " + h.cause)
        return CalculatorState(
            rows, asl, awl, o.raddApplied, o.arhamApplied, status, status, o.status == Status.NEEDS_REVIEW,
            o.reason, warn, o.divergences,
            "المصادر: " + Sources.all().size + " نصاً مسجلاً (آيات وأحاديث ومواد قانون ونصوص حنفية)",
            o.tashih.text(), o.hajbNuqsan
        )
    }

    // ---------------- b8MirathTree ----------------

    class Node(
        val id: String,
        val label: String,
        val detail: String,       // النصيب أو سبب الحجب
        val state: NodeState,
        val group: String,        // الفروع / الأصول / الحواشي / الزوجية
        val layers: List<Layer>
    )

    // 2026-12-21: `MawarithUi.kt:241` بيقرا `n.state.ar` — الوسم العربي كان موجود في `68e332af`
    // واتشال في `2cae8b51`، فبقى مرجع ميت بيكسر الترجمة. رجّعته بنفس النص الحرفي من `68e332af`.
    enum class NodeState(val ar: String) {
        WARITH("وارث"),
        MAHJOOB("محجوب"),
        MAHRUM("محروم"),
        MAUQUF("موقوف")
    }

    class TreeState(
        val rootLabel: String,
        val nodes: List<Node>,
        val statusIsWarning: Boolean,
        val reason: String,
        /** السطر المعروض للمستخدم: «المسألة فيها خلاف» أو سطر الخزينة في مسألة «لا وارث». */
        val statusLine: String = ""
    )

    fun b8(o: Outcome, deceasedLabel: String = "المتوفى"): TreeState {
        val nodes = ArrayList<Node>()
        var i = 0
        for (s in o.shares) {
            nodes.add(Node("n" + (i++), s.heir.ar,
                s.basis.ar + " — " + s.frac + (if (s.count > 1) " (لكل فرد " + s.perHead + ")" else ""),
                if (s.basis == Basis.MAUQUF) NodeState.MAUQUF else NodeState.WARITH,
                groupOf(s.heir), Layers.forShare(s)))
        }
        for (e in o.excluded) {
            nodes.add(Node("n" + (i++), e.heir.ar,
                if (e.mahrum) "محروم: " + e.reason else "محجوب بـ" + e.reason,
                if (e.mahrum) NodeState.MAHRUM else NodeState.MAHJOOB,
                groupOf(e.heir), emptyList()))
        }
        return TreeState(deceasedLabel, nodes, o.status == Status.NEEDS_REVIEW, o.reason, NO_HEIR_OR_REVIEW(o))
    }

    fun groupOf(h: Heir): String = when (h) {
        Heir.SON, Heir.DAUGHTER, Heir.SON_SON, Heir.SON_DAUGHTER -> "الفروع"
        Heir.FATHER, Heir.MOTHER, Heir.GRANDFATHER, Heir.GRANDMOTHER_MAT, Heir.GRANDMOTHER_PAT -> "الأصول"
        Heir.HUSBAND, Heir.WIFE -> "الزوجية"
        Heir.KHANTHA, Heir.UNBORN -> "الفروع"
        Heir.DAUGHTER_SON, Heir.DAUGHTER_DAUGHTER, Heir.FALSE_GRANDFATHER, Heir.FALSE_GRANDMOTHER,
        Heir.MAT_NEPHEW, Heir.SISTER_SON, Heir.SISTER_DAUGHTER, Heir.BROTHER_DAUGHTER,
        Heir.PAT_UNCLE_MAT, Heir.PAT_AUNT, Heir.MAT_UNCLE, Heir.MAT_AUNT,
        Heir.T2_MALE, Heir.T2_FEMALE, Heir.PAT_COUSIN_DAUGHTER,
        Heir.T3_PAT_M, Heir.T3_PAT_F, Heir.T3_MAT_M, Heir.T3_MAT_F,
        Heir.T5_PAT_M, Heir.T5_PAT_F, Heir.T5_MAT_M, Heir.T5_MAT_F,
        Heir.T6_PAT_M, Heir.T6_PAT_F, Heir.T6_MAT_M, Heir.T6_MAT_F,
        Heir.FALSE_GRANDFATHER_PAT, Heir.FALSE_GRANDMOTHER_PAT,
        Heir.FALSE_GRANDFATHER_MAT, Heir.FALSE_GRANDMOTHER_MAT,
        Heir.T2_PAT_M, Heir.T2_PAT_F, Heir.T2_MAT_M, Heir.T2_MAT_F -> "ذوو الأرحام"
        else -> "الحواشي"
    }
}
