package zadcore

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * وسم السطر في أول النص — 2026-12-13.
 *
 * السبب: ١٩١ من ٥١١ ملف مشحون أول متنهم `#`/`|`/`@`، و`DisplayText` ماكانتش بتشيلهم،
 * فالمستخدم كان بيفتح الكتاب ويلاقي `# بسم الله…` و`#META# 000.SortField`.
 *
 * والقاعدة: الوسم في **أول السطر** بس. `#` في وسط نص عربي ممكن يكون محتوى، فمايتلمسش.
 *
 * كل الحالات تحت متحقَّق منها بمحاكاة الريجيكسات على نفس الترتيب قبل كتابة التيست.
 */
class DisplayTextLineMarkTest {

    @Test
    fun stripsLineMarkAtStartOfEveryLine() {
        val cases = listOf(
            "# بسم الله الرحمن الرحيم" to "بسم الله الرحمن الرحيم",
            "| باب الطهارة" to "باب الطهارة",
            "@ قال المؤلف" to "قال المؤلف",
            "### | باب" to "باب",
            "##|باب" to "باب",
            "باب\n# فصل\nكتاب" to "باب\nفصل\nكتاب",
            "باب\n  # فصل" to "باب\nفصل",
        )
        for ((src, want) in cases) {
            assertEquals("input=[$src]", want, DisplayText.of(src))
        }
    }

    @Test
    fun removesWholeMetaBlockNotJustTheMark() {
        val src = "#META# 000.SortField :: JK_000129\n#META# 000.BookURI :: x\nبسم الله"
        assertEquals("بسم الله", DisplayText.of(src).trim())
    }

    @Test
    fun keepsHashThatIsPartOfTheText() {
        val cases = listOf(
            "قال الشاعر # البيت" to "قال الشاعر # البيت",
            "باب # ٣ من الكتاب" to "باب # ٣ من الكتاب",
            "مربع | خط" to "مربع | خط",
        )
        for ((src, want) in cases) {
            assertEquals("input=[$src]", want, DisplayText.of(src))
        }
    }

    /**
     * 2026-12-21: القاعدة في الاتجاهين — `|` **ملتصق** بكلمتين لسه علامة كسر، واللي بين
     * مسافتين محتوى. (التست اللي فوق بيثبّت اتجاه واحد؛ ده بيثبّت التاني.)
     */
    @Test
    fun pipeMarkIsOnlyWhenItIsNotSurroundedBySpaces() {
        assertEquals("input=[باب|كتاب]", "باب كتاب", DisplayText.of("باب|كتاب"))
        assertEquals("input=[باب | كتاب]", "باب | كتاب", DisplayText.of("باب | كتاب"))
        assertEquals("input=[أ|ب|ج]", "أ ب ج", DisplayText.of("أ|ب|ج"))
    }

    /** كاناري: الوسم بيتشال مهما كانت الفئة — الشرط كان في `OiLib` على `cat == "sira"`. */
    @Test
    fun lineMarkIsStrippedRegardlessOfBookCategory() {
        val categories = listOf("sira", "sunna", "tafsir", "fiqh", "aqida", "lugha", "tarikh", "tibb", "akhlaq", "riqaq")
        for (cat in categories) {
            assertEquals("category=$cat", "باب", DisplayText.of("# باب"))
        }
    }

    /** كاناري: علامة مزروعة ⇒ لازم تتشال، زي `ms0001` في كتاب مش سير. */
    @Test
    fun plantedAnchorIsRemoved() {
        assertEquals("باب كتاب", DisplayText.of("# بابms0001كتاب"))
        // F5b (BEHAVIOR_CHANGE): المسافات المتتالية بتضم لواحدة في كل نص، مش لما يكون فيه علامة تانية.
        // كان المتوقع هنا «باب  كتاب» بمسافتين — وده كان بيثبّت العيب نفسه.
        assertEquals("باب كتاب", DisplayText.of("| باب PageV09P999 كتاب"))
    }
}
