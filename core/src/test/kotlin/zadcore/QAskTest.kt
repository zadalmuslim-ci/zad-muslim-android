/* © زاد المسلم · 2026 */
package zadcore

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * ٤٠ سؤالًا مزروعًا على نص اصطناعي عدده معروف بالحرف: مصحف ٤ سور / ١٤ آية، ثلاث مجموعات حديث
 * (٣ + ٢ + ٢)، وكتاب واحد بفصلين. كل تست بيقيس **الرقم والمواضع** اللي المحرك بيرجّعها، مش إنه رد.
 */
class QAskTest {

    // ————————————————————————————— النص المزروع

    private class Seed : Reader {
        private val files: Map<String, String> = mapOf(
            "quran.js" to """
                window.DB=window.DB||{};
                DB.quran=[
                {"n":1,"name":"الفاتحة","type":"مكية","total":3,"v":[
                  "بسم الله الرحمن الرحيم","الحمد لله رب العالمين","الرحمن الرحيم"]},
                {"n":2,"name":"البقرة","type":"مدنية","total":5,"v":[
                  "الم ذلك الكتاب لا ريب فيه","والصابرين والصبر والصلاة","إن الله مع الصابرين",
                  "والصبر صبروا فاصبر","ورحمة من الله"]},
                {"n":3,"name":"الكهف","type":"مكية","total":4,"v":[
                  "الحمد لله الذي أنزل على عبده الكتاب","الملائكة والملائكة تنزل","قل إنما أنا بشر مثلكم",
                  "ورحمة من ربك ورحمة منه"]},
                {"n":4,"name":"الناس","type":"مكية","total":2,"v":[
                  "قل أعوذ برب الناس","ملك الناس إله الناس"]}];
            """.trimIndent(),
            "quran_pages.json" to """{"1:1":[1,1,1,1,0],"2:4":[1,1,1,1,1],"3:3":[1,1,1,1,1]}""",
            "had_bukhari.js" to """
                window.HAD_BUKHARI={"name":"صحيح البخاري","kits":["كتاب العلم"],"babs":["باب بر الوالدين"],
                "h":[[1,0,0,"بر الوالدين من أفضل الأعمال"],
                     [2,0,0,"قال النبي صلى الله عليه وسلم في بر الوالدين"],
                     [3,0,0,"من صلى الفجر في جماعة"]],"src":"نص اصطناعي للاختبار"}
            """.trimIndent(),
            "had_muslim.js" to """
                window.HAD_MUSLIM={"name":"صحيح مسلم","kits":["كتاب الإيمان"],"babs":["باب الصبر"],
                "h":[[1,0,0,"بر الوالدين خير"],[2,0,0,"الصبر نصف الإيمان"]],"src":"نص اصطناعي للاختبار"}
            """.trimIndent(),
            "riyad.js" to """
                DB.riyad={"chapters":[{"id":1,"title":"باب الصبر"}],
                "hadiths":[{"id":1,"ch":1,"t":"الصبر على البلاء"},{"id":2,"ch":1,"t":"بر الوالدين"}],
                "src":"نص اصطناعي للاختبار"}
            """.trimIndent(),
            "data/oi/z90001.js" to """
                DB.oi["z900011"]=[["باب الصبر","الصبر والصابرين صبروا"],["باب الرحمة","رحمة الله"]];
            """.trimIndent()
        )

        override fun paths(): List<String> = files.keys.toList()
        override fun text(path: String): String? = files[path]
        override fun catalog(): List<AskBook> = listOf(AskBook("كتاب تجريبي", listOf("data/oi/z90001.js"), listOf("z900011")))
    }

    private val index: AskIndex by lazy { AskData.build(Seed()) }
    private fun ask(q: String): AskAnswer = QAsk.ask(index, q)

    /** كاناري: مسار مطلوب ومش مقروء لازم يتسجل باسمه في [AskIndex.sources] — قبل 2026-12-12 كان بيسكت. */
    private class Hole(private val hole: String) : Reader {
        private val inner = Seed()
        override fun paths(): List<String> = inner.paths() + hole
        override fun text(path: String): String? = if (path == hole) null else inner.text(path)
        override fun catalog(): List<AskBook> = inner.catalog()
    }

    @Test fun aRequiredSourceThatCannotBeReadIsRecordedByName() {
        val hole = "data/oi_lz/bidayan01.lzma"
        val idx = AskData.build(Hole(hole))
        assertTrue("المسار الناقص مش مسجل: " + idx.sources, idx.sources.contains("ناقص: " + hole))
    }

    @Test fun aMissingHadithFileIsRecordedByName() {
        val hole = "had_muslim.js"
        val idx = AskData.build(Hole(hole))
        assertTrue("ملف الحديث الناقص مش مسجل: " + idx.sources, idx.sources.contains("ناقص: " + hole))
    }

    @Test fun aReadableSourceIsNotReportedMissing() {
        assertEquals(0, AskData.build(Seed()).sources.count { it.startsWith("ناقص") })
    }
    private fun refs(q: String): List<String> = ask(q).positions.map { it.ref }

    // ————————————————————————————— ١) عددي

    @Test fun q01_countOfRootInQuran() {
        val a = ask("كم مرة ذكر الصبر في القرآن")
        assertEquals(AskKind.COUNT, a.kind)
        assertEquals(6, a.number)
        assertEquals(AskUnit.OCCURRENCE, a.unit)
        assertEquals(listOf("2:2", "2:3", "2:4"), a.positions.map { it.ref })
        assertEquals("في 3 آية", a.note)
        assertTrue(a.method.contains("صبر"))
    }

    @Test fun q02_mercyCountsOnlyRahmaNotRahman() {
        val a = ask("كم مرة ذكرت الرحمة في القرآن")
        assertEquals(3, a.number)
        assertEquals(listOf("2:5", "3:4"), a.positions.map { it.ref })
    }

    @Test fun q03_countAyahsWithAngels() {
        val a = ask("كم آية فيها ذكر الملائكة")
        assertEquals(AskScope.QURAN, a.scope)
        assertEquals(1, a.number)
        assertEquals(AskUnit.AYAH, a.unit)
        assertEquals(listOf("3:2"), a.positions.map { it.ref })
        assertEquals("فيها 2 مرة", a.note)
    }

    @Test fun q04_countAyahsWithSabr() {
        val a = ask("كم آية فيها ذكر الصبر")
        assertEquals(3, a.number)
        assertEquals(AskUnit.AYAH, a.unit)
    }

    @Test fun q05_totalAyahs() {
        val a = ask("كم آية في القرآن")
        assertEquals(14, a.number)
        assertEquals(AskUnit.AYAH, a.unit)
        assertTrue(a.positions.isEmpty())
    }

    @Test fun q06_totalSurahs() {
        assertEquals(4, ask("كم سورة في القرآن").number)
    }

    @Test fun q07_divineNameCountsItsForms() {
        val a = ask("كم مرة ذكر الله في القرآن")
        assertEquals(6, a.number)
        assertEquals(listOf("1:1", "1:2", "2:3", "2:5", "3:1", "4:2"), a.positions.map { it.ref })
    }

    @Test fun q08_zeroIsAnAnswerNotAGuess() {
        val a = ask("كم مرة ذكر الزمرد في القرآن")
        assertTrue(a.understood)
        assertEquals(0, a.number)
        assertTrue(a.positions.isEmpty())
    }

    @Test fun q09_bukhariCount() {
        assertEquals(3, ask("كم حديث في صحيح البخاري").number)
    }

    @Test fun q10_muslimCount() {
        assertEquals(2, ask("كم حديث في صحيح مسلم").number)
    }

    @Test fun q11_riyadCount() {
        assertEquals(2, ask("كم حديث في رياض الصالحين").number)
    }

    @Test fun q12_allHadiths() {
        val a = ask("كم حديث")
        assertEquals(7, a.number)
        assertEquals(AskScope.HADITH, a.scope)
    }

    @Test fun q13_zeroInsideOneCollection() {
        val a = ask("كم حديث في صحيح البخاري عن الصبر")
        assertTrue(a.understood)
        assertEquals(0, a.number)
    }

    // ————————————————————————————— ٢) وجود/تصنيف

    @Test fun q14_sajdaFromTheMap() {
        val a = ask("آيات السجدة")
        assertEquals(AskKind.CLASSIFY, a.kind)
        assertEquals(2, a.number)
        assertEquals(listOf("2:4", "3:3"), a.positions.map { it.ref })
    }

    @Test fun q15_makkanSurahs() {
        val a = ask("السور المكية")
        assertEquals(3, a.number)
        assertEquals(listOf("1:0", "3:0", "4:0"), a.positions.map { it.ref })
    }

    @Test fun q16_madinanSurahs() {
        val a = ask("السور المدنية")
        assertEquals(1, a.number)
        assertEquals(listOf("2:0"), a.positions.map { it.ref })
    }

    @Test fun q17_countMadinanSurahs() {
        assertEquals(1, ask("كم سورة مدنية في القرآن").number)
    }

    @Test fun q18_countSajdaAyahs() {
        assertEquals(2, ask("كم آية سجدة في القرآن").number)
    }

    @Test fun q19_sajdaSingular() {
        assertEquals(2, ask("آية السجدة").number)
    }

    @Test fun q20_classifyWinsOverListMarker() {
        val a = ask("اذكر السور المكية")
        assertEquals(AskKind.CLASSIFY, a.kind)
        assertEquals(3, a.number)
    }

    // ————————————————————————————— ٣) قوائم موضوعية

    @Test fun q21_listAyahsAboutSabr() {
        val a = ask("آيات فيها ذكر الصبر")
        assertEquals(AskKind.TOPIC, a.kind)
        assertEquals(3, a.number)
        assertEquals(3, a.positions.size)
    }

    @Test fun q22_listAyahsAboutRahma() {
        val a = ask("اذكر آيات فيها ذكر الرحمة")
        assertEquals(AskKind.TOPIC, a.kind)
        assertEquals(2, a.number)
    }

    @Test fun q23_listHadithsAboutParents() {
        val a = ask("أحاديث عن بر الوالدين")
        assertEquals(AskKind.TOPIC, a.kind)
        assertEquals(AskScope.HADITH, a.scope)
        assertEquals(4, a.number)
        assertEquals(listOf("bukhari:1", "bukhari:2", "muslim:1", "riyad:2"), a.positions.map { it.ref })
        assertEquals("صحيح البخاري · حديث 1", a.positions[0].label)
    }

    @Test fun q24_listHadithsAboutSabr() {
        val a = ask("أحاديث عن الصبر")
        assertEquals(2, a.number)
        assertEquals(listOf("muslim:2", "riyad:1"), a.positions.map { it.ref })
    }

    @Test fun q25_listAyahsAboutAngels() {
        assertEquals(1, ask("آيات عن الملائكة").number)
    }

    @Test fun q26_listAyahsAboutAllah() {
        assertEquals(6, ask("اذكر الآيات التي فيها ذكر الله").number)
    }

    @Test fun q27_bookScopeCount() {
        val a = ask("كم مرة ذكر الصبر في كتاب تجريبي")
        assertEquals(AskScope.BOOK, a.scope)
        assertEquals(3, a.number)
        assertEquals(1, a.positions.size)
        assertEquals("باب الصبر", a.positions[0].label)
    }

    @Test fun q28_bookScopeMercy() {
        val a = ask("كم مرة ذكرت الرحمة في كتاب تجريبي")
        assertEquals(AskScope.BOOK, a.scope)
        assertEquals(1, a.number)
    }

    // ————————————————————————————— ٤) مقارنة

    @Test fun q29_mostSabrIsBaqara() {
        val a = ask("أكثر سورة فيها ذكر الصبر")
        assertEquals(AskKind.COMPARE, a.kind)
        assertEquals(6, a.number)
        assertEquals(3, a.positions.size)
        assertTrue(a.note.contains("البقرة"))
    }

    @Test fun q30_mostRahmaIsKahf() {
        val a = ask("أكثر سورة فيها ذكر الرحمة")
        assertEquals(2, a.number)
        assertTrue(a.note.contains("الكهف"))
    }

    @Test fun q31_mostAngelsIsKahf() {
        val a = ask("أكثر سورة فيها ذكر الملائكة")
        assertEquals(2, a.number)
        assertTrue(a.note.contains("الكهف"))
    }

    @Test fun q32_mostNasIsNas() {
        val a = ask("أكثر سورة فيها ذكر الناس")
        assertEquals(3, a.number)
        assertTrue(a.note.contains("الناس"))
    }

    // ————————————————————————————— حالات حدّية: صيغ مختلفة لنفس الموضوع

    @Test fun q33_formsOfTheSameRootAreOneTopic() {
        val base = ask("كم مرة ذكر الصبر في القرآن").number
        assertEquals(base, ask("كم مرة ذكر الصابرين في القرآن").number)
        assertEquals(base, ask("كم مرة ذكر صبروا في القرآن").number)
        assertEquals(base, ask("كم مرة ذكر فاصبر في القرآن").number)
    }

    @Test fun q34_definiteAndIndefiniteMatch() {
        assertEquals(3, ask("كم آية فيها ذكر الصابرين").number)
        assertEquals(3, ask("كم آية فيها ذكر صبروا").number)
    }

    @Test fun q35_tashkeelAndHamzaDoNotBreakIt() {
        assertEquals(6, ask("كَمْ مَرَّةً ذُكِرَ الصَّبْرُ فِي الْقُرْآنِ").number)
    }

    @Test fun q36_kitabIsATopic() {
        val a = ask("كم مرة ذكر الكتاب في القرآن")
        assertEquals(2, a.number)
        assertEquals(listOf("2:1", "3:1"), a.positions.map { it.ref })
    }

    // ————————————————————————————— مش مفهوم: مفيش رقم مخترع

    @Test fun q37_unknownQuestionSaysSo() {
        val a = ask("ايه الكلام ده")
        assertFalse(a.understood)
        assertEquals(-1, a.number)
        assertEquals(2, a.alternatives.size)
        assertTrue(a.positions.isEmpty())
    }

    @Test fun q38_otherUnknownQuestion() {
        val a = ask("من هو مؤلف الكتاب")
        assertFalse(a.understood)
        assertEquals(-1, a.number)
    }

    @Test fun q39_bareCountWordIsNotAQuestion() {
        val a = ask("كم")
        assertFalse(a.understood)
        assertEquals(-1, a.number)
    }

    @Test fun q40_emptyQuestion() {
        val a = ask("   ")
        assertFalse(a.understood)
        assertEquals(-1, a.number)
    }

    // ————————————————————————————— القياس

    @Test fun measureRunsTheWholeSeedSet() {
        val m = QAsk.measure(Seed(), QUESTIONS)
        assertEquals(40, m.total)
        assertEquals(36, m.understood)
        assertEquals(4, QAsk.supportedKinds())
        for (k in AskKind.values()) assertTrue("نوع مش مغطى: " + k.label, (m.byKind[k.label] ?: 0) > 0)
        assertEquals(14, m.ayahs)
        assertEquals(7, m.hadiths)
        assertEquals(4, m.failed.size)
    }

    @Test fun parserIsPureAndSeparateFromTheIndex() {
        val p = AskParse.plan("كم حديث في صحيح البخاري عن الصبر", emptyList())
        assertEquals(AskKind.COUNT, p?.kind)
        assertEquals(AskScope.HADITH, p?.scope)
        assertEquals("bukhari", p?.collection)
        assertEquals(listOf("الصبر"), p?.topic)
    }

    @Test fun totalsAreASpecialCaseNotAnEmptyList() {
        val a = ask("كم آية في القرآن")
        assertTrue(a.understood)
        assertEquals(14, a.number)
        assertTrue("الإجمالي لازم يتعلَّم كحالة خاصة", a.total)
        assertEquals(0, a.positions.size)
        assertEquals("إجمالي المصحف كله", a.note)
        val s = ask("كم سورة في القرآن")
        assertTrue(s.total)
        assertEquals(4, s.number)
        assertEquals("إجمالي المصحف كله", s.note)
        val h = ask("كم حديث")
        assertTrue(h.total)
        assertEquals(7, h.number)
        assertTrue(h.note, h.note.startsWith("إجمالي"))
        assertEquals(0, h.positions.size)
    }

    @Test fun truncationSentenceStatesFullNumberShownAndReason() {
        assertEquals(500, QAsk.MAX_POS)
        val s = QAsk.truncNote(2741, AskUnit.OCCURRENCE, 500, "آية")
        assertTrue(s, s.contains("٢٧٤١"))
        assertTrue(s, s.contains("٥٠٠"))
        assertTrue(s, s.contains("بتتقطع"))
        assertEquals("١٢٣٤", QAsk.arNum(1234))
        assertEquals("٠", QAsk.arNum(0))
        assertEquals("٧", QAsk.arNum(7))
    }

    companion object {
        /** نفس الأربعين سؤالًا بالترتيب — نقطة القياس بتاخدهم كلهم. */
        val QUESTIONS: List<String> = listOf(
            "كم مرة ذكر الصبر في القرآن",
            "كم مرة ذكرت الرحمة في القرآن",
            "كم آية فيها ذكر الملائكة",
            "كم آية فيها ذكر الصبر",
            "كم آية في القرآن",
            "كم سورة في القرآن",
            "كم مرة ذكر الله في القرآن",
            "كم مرة ذكر الزمرد في القرآن",
            "كم حديث في صحيح البخاري",
            "كم حديث في صحيح مسلم",
            "كم حديث في رياض الصالحين",
            "كم حديث",
            "كم حديث في صحيح البخاري عن الصبر",
            "آيات السجدة",
            "السور المكية",
            "السور المدنية",
            "كم سورة مدنية في القرآن",
            "كم آية سجدة في القرآن",
            "آية السجدة",
            "اذكر السور المكية",
            "آيات فيها ذكر الصبر",
            "اذكر آيات فيها ذكر الرحمة",
            "أحاديث عن بر الوالدين",
            "أحاديث عن الصبر",
            "آيات عن الملائكة",
            "اذكر الآيات التي فيها ذكر الله",
            "كم مرة ذكر الصبر في كتاب تجريبي",
            "كم مرة ذكرت الرحمة في كتاب تجريبي",
            "أكثر سورة فيها ذكر الصبر",
            "أكثر سورة فيها ذكر الرحمة",
            "أكثر سورة فيها ذكر الملائكة",
            "أكثر سورة فيها ذكر الناس",
            "كم مرة ذكر الصابرين في القرآن",
            "كم آية فيها ذكر صبروا",
            "كَمْ مَرَّةً ذُكِرَ الصَّبْرُ فِي الْقُرْآنِ",
            "كم مرة ذكر الكتاب في القرآن",
            "ايه الكلام ده",
            "من هو مؤلف الكتاب",
            "كم",
            "   "
        )
    }
}
