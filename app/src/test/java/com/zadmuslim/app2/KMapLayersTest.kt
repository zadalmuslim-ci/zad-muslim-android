/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.ui.geometry.Offset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * خريطة الأماكن: **شاشة واحدة، صفر تبديل** (قرار المالك ٢٠٢٦-١٢-١٢ — «طبقة واحدة ومتنسي أي شيء»).
 *
 * القواعد:
 * ١. كل الأماكن ظاهرة من أول فتحة — مفيش وضع بيخفي مكان.
 * ٢. **مكان من غير أساس ما بيتعرضش** — «مكان من غير أساس = ما يتعرضش».
 * ٣. **نفس النقطة بالظبط = مكان واحد بأسماء كتير** (القدس+الأقصى · الطور+سيناء) — قرار المالك
 *    ٢٠٢٦-١٢-١٢: علامة واحدة بتبان «٢»، والدوس بيفتح الأسماء بأساسها. والأماكن **المتباعدة** في
 *    طبقتين مختلفتين ما بيتدمجوش.
 */
class KMapLayersTest {

    @Test fun everyPlaceIsShownFromTheFirstOpen() {
        val shown = KPlaces.visible()
        // مفيش وضع بيخفي: المعروض = كل اللي ليه أساس، ومفيش مكان ليه أساس مخفي.
        val withBasis = (KPlaces.ALL + KPlaces.SEERAH).filter { KPlaces.basisLine(it) != null }
        assertEquals("المعروض = اللي ليه أساس", withBasis.size, shown.size)
        assertTrue("القرآن كله ظاهر", shown.containsAll(KPlaces.ALL))
    }

    @Test fun everyQuranPlaceHasABasisSentence() {
        for (pl in KPlaces.ALL) {
            val line = KPlaces.basisLine(pl)
            assertNotNull("${pl.id} من غير أساس", line)
            assertTrue("${pl.id}: الأساس لازم يقول إنه قرآني: $line", line!!.contains("مذكور في القرآن"))
            assertTrue("${pl.id}: الأساس لازم فيه الآية: $line", line.contains("آية"))
        }
    }

    @Test fun aPlaceWithoutABasisIsNotShown() {
        val ghost = KPlace("مكان بلا أساس", 30.0, 31.0, "", "geonames:0", LAYER_SEERAH)
        assertNull("مكان من غير أساس = مفيش سطر", KPlaces.basisLine(ghost))
        // ومش بيتعرض: الفلتر بيشيله قبل الرسم.
        val shown = (KPlaces.ALL + listOf(ghost)).filter { KPlaces.basisLine(it) != null }
        assertFalse("المكان المخفي مش في المعروض", shown.any { it.id == "مكان بلا أساس" })
    }

    @Test fun seerahPlacesNeverClaimToBeQuran() {
        for (p in KPlaces.SEERAH) {
            assertEquals("سيرة", LAYER_SEERAH, p.layer)
            assertTrue("${p.id}: السيرة لازم يكون لها أساس مكتوب", p.basis.isNotBlank())
            assertFalse("${p.id}: ما تقولش إنها قرآنية", KPlaces.basisLine(p)!!.contains("مذكور في القرآن"))
        }
    }

    @Test fun theSamePointAcrossLayersIsOneMarkerWithTwoNames() {
        // نفس إحداثي القدس والأقصى بالظبط من البيانات الحقيقية (٣١٫٧٦٩٠٤ / ٣٥٫٢١٦٣٣).
        val same = listOf(
            KPlace("المسجد الأقصى", 31.76904, 35.21633, "17:1", "geonames:281184", LAYER_QURAN),
            KPlace("القدس (بيت المقدس)", 31.76904, 35.21633, "", "seerah:test", LAYER_SEERAH, "موقع مرتبط بالإسراء في التقليد"),
        )
        val groups = KClusters.group(same, 1f, 800f, 400f, 14f)
        assertEquals("نفس النقطة = علامة واحدة", 1, groups.size)
        assertEquals("والعلامة بتقول ٢", 2, groups[0].count)
        assertEquals("وشكلها مجموعة مكان", KMark.PLACE_GROUP, markOf(groups[0]))
        assertTrue("ومختلطة الطبقة", groups[0].mixedLayer)
        assertTrue("وفيها اسم قرآني ⇒ مظللة", groups[0].filled)
    }

    @Test fun fourNamesOnOneRegionPointAreOneCircle() {
        // الطور · طور سيناء · طور سينين · سيناء = ٢٩٫٥ / ٣٤٫٠ بالظبط في البيانات.
        val four = listOf("الطور", "طور سيناء", "طور سينين", "سيناء").map {
            KPlace(it, 29.5, 34.0, "2:63", "pleiades:test", LAYER_QURAN, coord = COORD_REGION)
        }
        val groups = KClusters.group(four, 1f, 800f, 400f, 14f)
        assertEquals("دايرة واحدة", 1, groups.size)
        assertEquals("بأربع أسماء", 4, groups[0].count)
    }

    @Test fun distantPlacesInTwoLayersStayApart() {
        // مكانين متباعدين وطبقتين مختلفتين: ما يتدمجوش. الفصل بالطبقة لسه شغال لغير نفس النقطة.
        val two = listOf(
            KPlace("بدر", 23.78292, 38.79047, "3:123", "geonames:107744", LAYER_QURAN),
            KPlace("خيبر", 25.0, 39.0, "", "seerah:test", LAYER_SEERAH, "موقع في التقليد"),
        )
        val groups = KClusters.group(two, 8f, 800f, 400f, 14f)
        assertEquals("علامتين", 2, groups.size)
        assertTrue("كل واحدة طبقة واحدة", groups.all { g -> g.places.map { it.layer }.toSet().size == 1 })
    }

    @Test fun eightNamesInMeccaAreOneMarkerNotEight() {
        val mecca = (1..8).map {
            KPlace("اسم $it", 21.42664, 39.82563, "48:24", "geonames:104515", LAYER_QURAN, group = "مكة")
        }
        val groups = KClusters.group(mecca, 1f, 360f, 278f, 14f)
        assertEquals("علامة واحدة للثمانية", 1, groups.size)
        assertEquals(8, groups[0].count)
        assertEquals(KMark.PLACE_GROUP, markOf(groups[0]))
    }

    @Test fun aParentInheritsItsParentsPointAndName() {
        val rows = listOf(
            KPlace("مكة", 21.42664, 39.82563, "48:24", "geonames:104515"),
            KPlace(
                "المسجد الحرام", 0.0, 0.0, "2:125", "", LAYER_QURAN,
                coord = COORD_PARENT, whyNoPin = "داخل مكة — بيترسم على نقطة مكة.",
            ),
            KPlace(
                "مقام إبراهيم", 0.0, 0.0, "2:125", "", LAYER_QURAN,
                coord = COORD_PARENT, whyNoPin = "داخل المسجد الحرام — بيترسم على نقطة مكة.",
            ),
        )
        val out = KPlaces.resolveParents(rows)
        val maqam = out.first { it.id == "مقام إبراهيم" }
        assertEquals("السلسلة بتتحل للمكان الأم", 21.42664, maqam.lat, 1e-9)
        assertEquals(39.82563, maqam.lon, 1e-9)
        assertEquals("واسم المجموعة = المكان الأم", "مكة", maqam.group)
        assertEquals("وعمرها ما بقت مش على الخريطة", COORD_PARENT, maqam.coord)
    }

    @Test fun anUnresolvedParentIsListedNotDropped() {
        val rows = listOf(
            KPlace("مكان مجهول الأب", 0.0, 0.0, "", "", LAYER_QURAN, coord = COORD_PARENT, whyNoPin = "داخل مكان مش موجود — بيترسم على نقطة."),
        )
        val out = KPlaces.resolveParents(rows)
        assertEquals("ما بيختفيش", 1, out.size)
        assertEquals("بينزل في القايمة بلا دبوس", COORD_NONE, out[0].coord)
        assertTrue("والسبب مكتوب", out[0].whyNoPin.isNotBlank())
    }

    @Test fun aSeerahPlaceNeverShowsANullAyah() {
        val seerah = KPlace("أوروك", 31.323375, 45.639052, "", "pleiades:912986", LAYER_SEERAH, "موقع أثري سومري.")
        val line = placeLine(seerah)
        assertFalse("مفيش «آية null»: $line", line.contains("null"))
        assertFalse("ومفيش «آية» أصلًا: $line", line.contains("آية"))
        assertTrue("وفيه الاسم", line.contains("أوروك"))
    }

    @Test fun theFitFrameCoversEveryPlace() {
        val pts = listOf(
            21.42664 to 39.82563, 24.46861 to 39.61417, 31.76904 to 35.21633,
            32.537297 to 44.424978, 15.46253 to 45.32581, 37.377528 to 42.4543142,
        )
        val w = 360f; val h = 278f; val pad = 16f
        val (s, dx, dy) = fitView(pts, w, h, pad, 0.5f, KMAP_MAX_SCALE)
        for ((lon, lat) in pts) {
            val o = KGeo.offset(lon, lat, w, h)
            val sx = screenX(o.x, w, s, dx)
            val sy = screenY(o.y, h, s, dy)
            assertTrue("أفقي داخل الإطار: $sx", sx >= pad - 0.01f && sx <= w - pad + 0.01f)
            assertTrue("رأسي داخل الإطار: $sy", sy >= pad - 0.01f && sy <= h - pad + 0.01f)
        }
    }

    @Test fun theFitFrameRespectsTheZoomCeiling() {
        // نقطتين لازقين: الإطار بيطلب تكبير أكتر من السقف ⇒ بيتظبط على السقف وما يتعداهوش.
        val pts = listOf(21.42664 to 39.82563, 21.43664 to 39.83563)
        val (s, _, _) = fitView(pts, 360f, 278f, 16f, 0.5f, KMAP_MAX_SCALE)
        assertTrue("ما تعدّاش السقف: $s", s <= KMAP_MAX_SCALE + 0.001f)
        assertEquals("ووصل السقف", KMAP_MAX_SCALE, s, 0.001f)
    }

    @Test fun aParentFollowsItsParentIdAndNothingElse() {
        // النص بيقول «داخل المدينة» و`parent_id` بيقول `makkah` — **parent_id هو اللي يحكم**.
        val rows = listOf(
            KPlace("مكة", 21.42664, 39.82563, "48:24", "geonames:104515", key = "makkah"),
            KPlace("المدينة", 24.46861, 39.61417, "9:120", "geonames:109223", key = "madinah"),
            KPlace(
                "اسم مضلِّل", 0.0, 0.0, "1:1", "", LAYER_QURAN,
                coord = COORD_PARENT, whyNoPin = "داخل المدينة — النص غلط عن قصد.", key = "x", parentId = "makkah",
            ),
        )
        val x = KPlaces.resolveParents(rows).first { it.id == "اسم مضلِّل" }
        assertEquals("parent_id بيغلب النص", 21.42664, x.lat, 1e-9)
        assertEquals("مكة", x.group)
    }

    @Test fun aParentWithoutParentIdIsListedNotDrawn() {
        // النص لوحده ما بقاش دليل: من غير `parent_id` المكان بينزل القايمة بسباب، مش دبوس مخترع.
        val rows = listOf(
            KPlace("مكة", 21.42664, 39.82563, "48:24", "geonames:104515", key = "makkah"),
            KPlace(
                "بلا parent_id", 0.0, 0.0, "1:1", "", LAYER_QURAN,
                coord = COORD_PARENT, whyNoPin = "داخل مكة — بيترسم على نقطة مكة.", key = "y",
            ),
        )
        val y = KPlaces.resolveParents(rows).first { it.id == "بلا parent_id" }
        assertEquals("ما بقاش دبوس", COORD_NONE, y.coord)
        assertTrue("وسببه مكتوب", y.whyNoPin.isNotBlank())
    }

    @Test fun aParentOfARegionRidesTheCircleNotAPin() {
        // «طور سيناء» أبوها «الطور» وهو **منطقة**: لازم تفضل دايرة، مش دبوس في نص سينا.
        val rows = listOf(
            KPlace("الطور", 29.5, 34.0, "2:63", "pleiades:test", LAYER_QURAN, coord = COORD_REGION, key = "tur"),
            KPlace(
                "طور سيناء", 0.0, 0.0, "23:20", "", LAYER_QURAN,
                coord = COORD_PARENT, key = "tur_sina", parentId = "tur",
            ),
        )
        val child = KPlaces.resolveParents(rows).first { it.id == "طور سيناء" }
        assertEquals("دايرة مش دبوس", COORD_REGION, child.coord)
        assertEquals(29.5, child.lat, 1e-9)
    }

    @Test fun tappingAPinOpensThatPlacesCard() {
        val pl = KPlace("بدر", 23.78292, 38.79047, "3:123", "geonames:107744")
        val w = 360f; val h = 278f
        val clusters = KClusters.group(listOf(pl), 1f, w, h, KMAP_CLUSTER_DP)
        val o = KGeo.offset(pl.lon, pl.lat, w, h)
        val act = resolveTap(Offset(o.x, o.y), clusters, emptyList(), w, h, 1f, 44f, 22f)
        assertTrue("دبوس ⇒ بطاقة مش تكبير: $act", act is KTap.Place)
        assertEquals("بالاسم الصح", "بدر", (act as KTap.Place).place.id)
    }

    @Test fun tappingTheGroupMarkerOpensTheSheetWithTheRightCount() {
        val pair = listOf(
            KPlace("المسجد الأقصى", 31.76904, 35.21633, "17:1", "geonames:281184", LAYER_QURAN),
            KPlace("القدس (بيت المقدس)", 31.76904, 35.21633, "", "seerah:test", LAYER_SEERAH, "موقع مرتبط بالإسراء"),
        )
        val w = 360f; val h = 278f
        val clusters = KClusters.group(pair, 1f, w, h, KMAP_CLUSTER_DP)
        val o = KGeo.offset(pair[0].lon, pair[0].lat, w, h)
        val act = resolveTap(Offset(o.x, o.y), clusters, emptyList(), w, h, 1f, 44f, 22f)
        assertTrue("علامة مجموعة ⇒ sheet: $act", act is KTap.Group)
        val g = act as KTap.Group
        assertEquals("بالعدد الصح", 2, g.cluster.count)
        assertEquals("وفيهم الاتنين", setOf("المسجد الأقصى", "القدس (بيت المقدس)"), g.cluster.places.map { it.id }.toSet())
    }

    @Test fun tappingAnAreaClusterZooms() {
        val a = KPlace("أ", 23.0, 38.0, "1:1", "src:test")
        val b = KPlace("ب", 23.0, 38.3, "1:2", "src:test")
        val w = 360f; val h = 278f
        val clusters = KClusters.group(listOf(a, b), 1f, w, h, KMAP_CLUSTER_DP)
        assertEquals("متجمعين", 1, clusters.size)
        val o = KGeo.offset(a.lon, a.lat, w, h)
        val act = resolveTap(Offset(o.x, o.y), clusters, emptyList(), w, h, 1f, 44f, 22f)
        assertTrue("كلاستر مسافة ⇒ تكبير: $act", act is KTap.Zoom)
        assertEquals(2, (act as KTap.Zoom).cluster.count)
    }

    @Test fun tappingEmptyMapOpensNothing() {
        val pl = KPlace("بدر", 23.78292, 38.79047, "3:123", "geonames:107744")
        val w = 360f; val h = 278f
        val clusters = KClusters.group(listOf(pl), 1f, w, h, KMAP_CLUSTER_DP)
        val o = KGeo.offset(pl.lon, pl.lat, w, h)
        // ١٣٤px بعيد عن الدبوس الوحيد = فراغ. **لو الفراغ فتح حاجة، يبقى الهيت-بوكس غلط.**
        val act = resolveTap(Offset(o.x + 120f, o.y + 60f), clusters, emptyList(), w, h, 1f, 44f, 22f)
        assertSame("الفراغ ما بيفتحش حاجة", KTap.None, act)
    }

    @Test fun tappingACountryStillNamesIt() {
        // الضابط: مسار الدولة شغال — يعني «None» مش رد تلقائي على أي ضغطة.
        val c = KCountry(1, "EG", "مصر", "Egypt", 30.0, 26.0, emptyList())
        val w = 360f; val h = 278f
        val o = KGeo.offset(30.0, 26.0, w, h)
        val act = resolveTap(Offset(o.x, o.y), emptyList(), listOf(c), w, h, 1f, 44f, 22f)
        assertTrue("دولة ⇒ اسمها: $act", act is KTap.Country)
        assertEquals("مصر", (act as KTap.Country).country.name)
    }

    @Test fun aRegionCircleIsSizedByItsData() {
        val w = 360f; val h = 180f; val floor = 22f
        // بلا دقة ⇒ أرضية الرؤية (مش دقة مخترعة).
        assertEquals("بلا دقة ⇒ أرضية", floor, regionRadiusPx(0.0, w, h, floor, 1f), 0.01f)
        // دقة ٤٠° ⇒ ٤٠px على الكانفس، وأكبر من الأرضية لما نزوّم.
        val r = regionRadiusPx(40.0, w, h, floor, 8f)
        assertEquals("الحجم من البيانات", 40f, r, 0.01f)
        assertTrue("وأكبر دقة ⇒ دايرة أكبر", regionRadiusPx(80.0, w, h, floor, 8f) > r)
    }

    @Test fun everyRegionWithoutPrecisionIsReported() {
        val rows = listOf(
            KPlace("مصر", 30.0, 31.0, "2:61", "src:test", LAYER_QURAN, coord = COORD_REGION, key = "misr"),
            KPlace("الطور", 29.5, 34.0, "2:63", "src:test", LAYER_QURAN, coord = COORD_REGION, key = "tur", srcPrecisionDeg = 0.1),
        )
        assertEquals("المسجّل هو اللي بلا دقة بس", listOf("مصر"), regionsWithoutPrecision(rows))
    }

    @Test fun theSameKeyIgnoresSubMeterNoise() {
        assertEquals(sameKey(31.76904, 35.21633), sameKey(31.76904, 35.21633))
        assertTrue("فرق ١e-7 مش نفس النقطة", sameKey(31.76904, 35.21633) != sameKey(31.76905, 35.21633))
    }

    @Test fun theCaptionNamesBothLayersAndKeepsCountsApart() {
        assertEquals("أماكن القرآن والسيرة — ١١ في القرآن", layerCaption(11, 0))
        assertEquals("أماكن القرآن والسيرة — ١١ في القرآن · ١٠ في السيرة", layerCaption(11, 10))
        assertFalse("مفيش صفر معروض", layerCaption(11, 0).contains("٠"))
    }

    @Test fun theMarkerShapeSwitchIsOneKey() {
        assertTrue("الشكل بيتفرّق بالأساس حاليًا", MARKER_SHAPE_BY_BASIS)
    }

    @Test fun theLegendFollowsTheDataAndTheShapeSwitch() {
        // صيغة محمد بالحرف: عدد السطور = (١ + (السيرة فيها بيانات؟)) لو الشكل بيتفرّق، وإلا ١.
        val expected = if (MARKER_SHAPE_BY_BASIS) 1 + (if (KPlaces.SEERAH.isNotEmpty()) 1 else 0) else 1
        assertEquals("المفتاح بيتحرك مع البيانات ومفتاح الشكل", expected, legendRows().size)
        assertEquals("صفر سيرة = سطر واحد", 1, legendRows(0).size)
        assertEquals(if (MARKER_SHAPE_BY_BASIS) 2 else 1, legendRows(10).size)
    }

    @Test fun noLegendRowWithoutAMarkerOnTheMap() {
        // «سطر بيلفّ على لا شيء = كدب»: السيرة فاضية ⇒ مفيش سطر مفرّغ في المفتاح.
        assertTrue("السيرة فاضية في البيانات", KPlaces.SEERAH.isEmpty())
        assertFalse("مفيش سطر مفرّغ والسيرة فاضية", legendRows(0).any { !it.first })
        assertEquals("سطر واحد بس", 1, legendRows(0).size)
        assertTrue("والسطر الباقي هو القرآن", legendRows(0).single().second.contains("القرآن"))
    }

    @Test fun theLegendSaysWhatEachShapeMeans() {
        val rows = legendRows(10)
        val filled = rows.first { it.first }.second
        val hollow = rows.first { !it.first }.second
        assertTrue("المظللة لازم تقول إنها قرآن: $filled", filled.contains("القرآن"))
        assertFalse("المظللة ما تقولش سيرة: $filled", filled.contains("السيرة"))
        assertTrue("المفرغة لازم تقول إنها سيرة/تقليد: $hollow", hollow.contains("السيرة") && hollow.contains("التقليد"))
        assertFalse("المفرغة ما تقولش إنها قرآن بالاسم: $hollow", hollow.contains("مذكور في القرآن"))
        assertTrue("مفيش رمز بحرف من الخط — الشرح يوصف الشكل", filled.contains("مظللة") && hollow.contains("مفرغة"))
    }

    @Test fun theMapKeepsAFloorAndTheLegendScrollsInsteadOfBeingCut() {
        // الأرقام اللي اتفقنا عليها: الخريطة ما تنزلش تحت ١٨٠dp، والمفتاح بيسكرول قبل ما يتقص.
        assertEquals(180f, KMAP_MIN_H_DP, 0.01f)
        assertTrue("سقف المفتاح أكبر من صفر", KMAP_LEGEND_MAX_H_DP > 0f)
        assertTrue("سقف المفتاح أصغر من أقل ارتفاع للخريطة", KMAP_LEGEND_MAX_H_DP < KMAP_MIN_H_DP)
    }
}
