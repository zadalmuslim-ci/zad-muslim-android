# رؤوس المجموعات في فهرس المكتبة (`kind: "heading"`)

**الحالة: البيانات جاهزة ومشحونة · تعديل الواجهة غير مطبَّق في الشجرة — مكتوب هنا كپاتش للوكيل الذي يكمبايل.**

## ليه

كتاب «الأذكار» (`x104`) فيه ١٥ عنوانًا من نوع «كتاب …» بلا متن في المصدر (النووي بيجمّع أبوابًا تحت كل عنوان).
الواجهة الحالية بتحذف أي قسم متنه فاضي (`all.filter { it.text.isNotBlank() }`) وبتكتب «N عنوانًا بلا نص — مخفي»،
فالعنوان بيختفي من الفهرس بدل ما يبقى رأس مجموعة.

القرار (المالك، ١٢ ديسمبر ٢٠٢٦): العنوان يفضل ويتوسّم، ويتعرض رأس مجموعة (expand/collapse) مش صفحة فاضية.

## شكل البيانات المشحون

`vol/data/oi_lz/x104_idx.lzma` → بعد فك الضغط:

```
window.DB=window.DB||{};DB.oiIdx=DB.oiIdx||{};DB.oiIdx["x104"]=[{"id": 1, "secs": [...374 عنوانًا...], "kinds": [...374 قيمة: "heading" أو "section"...]}];
```

`kinds` مصفوفة موازية لـ`secs` بنفس الطول والترتيب. **القارئ الحالي بيتجاهلها بأمان** (`parseVolumes` بيقرا `id` و`secs` بس،
و`secs` لازم تفضل نصوص — تحويل عناصرها لكائنات بيكسر الكتاب كله لأن `parseVolumes` بيرجع `null`).
أي كتاب بلا `kinds` سلوكه ما بيتغيّرش.

## الپاتش المقترح (٣ مواضع)

**١) `app/src/main/java/com/zadmuslim/app2/Books.kt:23`** — بارامتر رابع بقيمة افتراضية، فكل مواضع الاستدعاء الحالية تفضل زي ما هي:

```kotlin
class BookVolume(val id: Int, val name: String, val secs: List<String>, val kinds: List<String> = emptyList())
```

**٢) `app/src/main/java/com/zadmuslim/app2/OiLib.kt:143` — `parseVolumes`** — قراءة المصفوفة الموازية بشرط الطول، وإلا فاضية:

```kotlin
val id = num(v["id"]); val s = v["secs"]
if (id == null || s !is List<*>) return null
val secs = ArrayList<String>(); for (t in s) { if (t !is String) return null; secs.add(t) }
val kraw = v["kinds"]
val kinds = if (kraw is List<*> && kraw.size == secs.size && kraw.all { it is String }) kraw.map { it as String } else emptyList()
out.add(BookVolume(id, "", secs, kinds))
```

**٣) `OiLib.kt:444-452` — قائمة الفصول في `OiView.Sections`** — الرأس يتعرض ولا يتفتح، وترقيم `_sec_N` يفضل على الأقسام الحقيقية بس (مايكسرش أي تست قائم):

```kotlin
val all = cur.secs
if (all == null) Text("ملف الجزء ده مش متاح دلوقتي", Modifier.testTag("${tag}_missing2"))
else {
    val kinds = cur.v.kinds
    // صف لكل قسم حقيقي + صف رأس لكل عنوان موسوم heading. بلا وسوم: نفس السلوك القديم بالحرف.
    val rows = remember(all, kinds) {
        var ord = -1
        val tagged = kinds.size == all.size
        all.mapIndexedNotNull { i, s ->
            val kind = if (tagged) kinds[i] else if (s.text.isNotBlank()) "section" else "empty"
            when {
                kind == "heading" -> Triple("heading", s, -1)
                s.text.isNotBlank() -> { ord++; Triple("section", s, ord) }
                else -> null
            }
        }
    }
    val hidden = all.size - rows.size
    if (hidden > 0) Text("$hidden عنوانًا بلا نص — مخفي", Modifier.testTag("${tag}_hidden_count"))
    LazyColumn {
        items(rows.size, key = { rows[it].second.title + "#" + it }) { i ->
            val (kind, s, ord) = rows[i]
            if (kind == "heading") {
                Text(
                    s.title.ifBlank { "${cur.b.name}، عنوان" },
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.padding(top = dpx(ZadIdentity.space(2))).testTag("${tag}_head_$i"),
                )
            } else {
                ListItem(headlineContent = { Text(s.title.ifBlank { "${cur.b.name}، مقطع ${ord + 1}" }) },
                    modifier = Modifier.zadClickable { view = OiView.Reader(cur.cat, cur.books, cur.b, cur.v, s) }.testTag("${tag}_sec_$ord"))
            }
        }
    }
}
```

## قبل الدمج

1. `compileDebugUnitTestKotlin` الأول (قاعدة القياس رقم ٨: مفيش قياس على شجرة مش بتترجم).
2. تست كاناري: احذف `kinds` من نسخة الفهرس واتأكد إن الكتاب بيرجع للسلوك القديم («N عنوانًا بلا نص — مخفي») بلا كسر.
3. لقطة شاشة للفهرس: ٢٣ رأس «كتاب» ظاهرة، والضغط على واحد منها مش بيفتح قارئ فاضي.

**التعديل ده مش مطبَّق في الشجرة.** البيانات (`kinds`) متشحونة، والكود لسه زي ما هو.
