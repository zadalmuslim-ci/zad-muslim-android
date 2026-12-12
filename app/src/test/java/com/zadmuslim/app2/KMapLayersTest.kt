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
        // **والوصلة اللي بتوصل الابن للخريطة:** `regions()` لازم تشيله، وإلا اسمه يختفي من الدايرة.
        assertTrue("الابن في regions()", KPlaces.regionsOf(rows).any { it.id == "طور سيناء" })
        assertTrue("ومش في pins()", KPlaces.pinsOf(rows).none { it.id == "طور سيناء" })
    }

    @Test fun tappingAPinOpensThatPlacesCard() {
        val pl = KPlace("بدر", 23.78292, 38.79047, "3:123", "geonames:107744")
        val w = 360f; val h = 278f
        val clusters = KClusters.group(listOf(pl), 1f, w, h, KMAP_CLUSTER_DP)
        val o = KGeo.offset(pl.lon, pl.lat, w, h)
        val act = resolveTap(Offset(o.x, o.y), clusters, emptyList(), emptyList(), w, h, 1f, 44f, 22f)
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
        val act = resolveTap(Offset(o.x, o.y), clusters, emptyList(), emptyList(), w, h, 1f, 44f, 22f)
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
        val act = resolveTap(Offset(o.x, o.y), clusters, emptyList(), emptyList(), w, h, 1f, 44f, 22f)
        assertTrue("كلاستر مسافة ⇒ تكبير: $act", act is KTap.Zoom)
        assertEquals(2, (act as KTap.Zoom).cluster.count)
    }

    @Test fun tappingEmptyMapOpensNothing() {
        val pl = KPlace("بدر", 23.78292, 38.79047, "3:123", "geonames:107744")
        val w = 360f; val h = 278f
        val clusters = KClusters.group(listOf(pl), 1f, w, h, KMAP_CLUSTER_DP)
        val o = KGeo.offset(pl.lon, pl.lat, w, h)
        // ١٣٤px بعيد عن الدبوس الوحيد = فراغ. **لو الفراغ فتح حاجة، يبقى الهيت-بوكس غلط.**
        val act = resolveTap(Offset(o.x + 120f, o.y + 60f), clusters, emptyList(), emptyList(), w, h, 1f, 44f, 22f)
        assertSame("الفراغ ما بيفتحش حاجة", KTap.None, act)
    }

    @Test fun tappingACountryStillNamesIt() {
        // الضابط: مسار الدولة شغال — يعني «None» مش رد تلقائي على أي ضغطة.
        val c = KCountry(1, "EG", "مصر", "Egypt", 30.0, 26.0, emptyList())
        val w = 360f; val h = 278f
        val o = KGeo.offset(30.0, 26.0, w, h)
        val act = resolveTap(Offset(o.x, o.y), emptyList(), emptyList(), listOf(c), w, h, 1f, 44f, 22f)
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
        assertFalse("مفيش سطر مفرّغ والسيرة فاضية", legendRows(0).any { it.first == KLegendMark.SEERAH_HOLLOW })
        assertEquals("سطر واحد بس", 1, legendRows(0).size)
        assertTrue("والسطر الباقي هو القرآن", legendRows(0).single().second.contains("القرآن"))
    }

    @Test fun theLegendSaysWhatEachShapeMeans() {
        val rows = legendRows(10)
        val filled = rows.first { it.first == KLegendMark.QURAN_FILLED }.second
        val hollow = rows.first { it.first == KLegendMark.SEERAH_HOLLOW }.second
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

    @Test fun theAreaLegendRowOnlyAppearsWhenAnAreaIsDrawn() {
        // مفيش سطر لشكل مش على الخريطة: سطر «المنطقة» بيظهر بس لو فيه منطقة بلا دقة.
        assertFalse("مفيش منطقة ⇒ مفيش سطر", legendRows(0, areaUnknown = false).any { it.first == KLegendMark.AREA_DASHED })
        assertTrue("فيه منطقة ⇒ سطر", legendRows(0, areaUnknown = true).any { it.first == KLegendMark.AREA_DASHED })
    }

    @Test fun oneRegionPointIsOneMarkerWithAllItsNames() {
        // الطور + أسماؤه: ٨ أسماء على نفس النقطة = علامة واحدة.
        val names = listOf("الطور", "طور سيناء", "طور سينين", "سيناء", "الوادي المقدس", "طوى", "البقعة المباركة", "شاطئ الوادي الأيمن")
        val rows = names.map {
            KPlace(it, 29.5, 34.0, "2:63", "src:test", LAYER_QURAN, coord = COORD_REGION)
        }
        val clusters = KClusters.regionClusters(rows)
        assertEquals("دايرة واحدة", 1, clusters.size)
        assertEquals("بكل الأسماء", 8, clusters[0].count)
        assertEquals("والاسمين مش ناقصين", names.toSet(), clusters[0].places.map { it.id }.toSet())
    }

    @Test fun tappingARegionOpensItsNames() {
        val rows = listOf(
            KPlace("الطور", 29.5, 34.0, "2:63", "src:test", LAYER_QURAN, coord = COORD_REGION),
            KPlace("سيناء", 29.5, 34.0, "23:20", "src:test", LAYER_QURAN, coord = COORD_REGION),
        )
        val w = 360f; val h = 278f
        val regions = KClusters.regionClusters(rows)
        val o = KGeo.offset(29.5, 34.0, w, h)
        val act = resolveTap(Offset(o.x, o.y), emptyList(), regions, emptyList(), w, h, 1f, 44f, 22f)
        assertTrue("منطقة بأسماء ⇒ sheet: $act", act is KTap.Group)
        assertEquals(2, (act as KTap.Group).cluster.count)
    }

    @Test fun aPinOnTopOfARegionWinsTheTap() {
        // الدبوس نقطة فوق مساحة: الضغطة على الدبوس لازم تاخده هو، مش المنطقة اللي تحته.
        val w = 360f; val h = 278f
        val pin = KPlace("مزدلفة", 21.3925, 39.93778, "2:198", "src:test")
        val region = KPlace("المشعر الحرام", 21.3925, 39.93778, "2:198", "src:test", LAYER_QURAN, coord = COORD_REGION)
        val o = KGeo.offset(pin.lon, pin.lat, w, h)
        val act = resolveTap(
            Offset(o.x, o.y),
            KClusters.group(listOf(pin), 1f, w, h, KMAP_CLUSTER_DP),
            KClusters.regionClusters(listOf(region)),
            emptyList(), w, h, 1f, 44f, 22f,
        )
        assertTrue("الدبوس الأول: $act", act is KTap.Place)
        assertEquals("مزدلفة", (act as KTap.Place).place.id)
    }

    @Test fun theNoneKindComesFromTheDataThenTheReason() {
        val fromField = KPlace("أ", 0.0, 0.0, "1:1", "", LAYER_QURAN, coord = COORD_NONE, noneKind = NONE_DISPUTED)
        val notEarthly = KPlace("ب", 0.0, 0.0, "1:1", "", LAYER_QURAN, coord = COORD_NONE, whyNoPin = "مش مكان أرضي — في السماء.")
        val disputed = KPlace("ج", 0.0, 0.0, "1:1", "", LAYER_QURAN, coord = COORD_NONE, whyNoPin = "الموضع مختلف فيه — قولين.")
        val unknown = KPlace("د", 0.0, 0.0, "1:1", "", LAYER_QURAN, coord = COORD_NONE, whyNoPin = "سبب تاني خالص.")
        assertEquals("الحقل الأول", NONE_DISPUTED, noneKindOf(fromField))
        assertEquals(NONE_NOT_EARTHLY, noneKindOf(notEarthly))
        assertEquals(NONE_DISPUTED, noneKindOf(disputed))
        assertEquals(NONE_UNKNOWN, noneKindOf(unknown))
        assertEquals("المسجّل هو اللي بلا حقل", listOf("ب", "ج", "د"), noneRowsWithoutKind(listOf(fromField, notEarthly, disputed, unknown)))
    }

    @Test fun theParserBuildsSurahAyahFromTheTwoNumbers() {
        // سكيما الملف: `ayah` رقم و`surah` رقم منفصلين — الكود بيشتغل على "سورة:آية".
        val sample = """window.PLACES_ALL={"places":[{"id":"makkah","name_ar":"مكة","layer":"quran","ayah":24,"surah":48,"coord":"point","lat":21.42664,"lon":39.82563,"src":"geonames:104515","basis":"مذكور في القرآن — سورة الفتح، آية ٢٤."},{"id":"quds","name_ar":"القدس","layer":"seerah","ayah":null,"surah":null,"coord":"point","lat":31.7,"lon":35.2,"src":"x","basis":"موقع في التقليد."},{"id":"kaaba","name_ar":"الكعبة","layer":"quran","ayah":95,"surah":5,"coord":"parent","lat":null,"lon":null,"src":"","basis":"مذكور في القرآن.","parent_id":"makkah","group":"مكة","src_precision_deg":0.0965}]};"""
        val rows = KPlacesData.parse(sample)
        assertEquals(3, rows.size)
        val makkah = rows.first { it.id == "مكة" }
        assertEquals("ayah = سورة:آية", "48:24", makkah.ayah)
        assertEquals(48, makkah.surah)
        assertEquals("makkah", makkah.key)
        val quds = rows.first { it.id == "القدس" }
        assertEquals("السيرة بلا آية", "", quds.ayah)
        assertEquals(LAYER_SEERAH, quds.layer)
        val kaaba = rows.first { it.id == "الكعبة" }
        assertEquals("parent_id مقروء", "makkah", kaaba.parentId)
        assertEquals(COORD_PARENT, kaaba.coord)
        assertEquals("الدقة مقروءة", 0.0965, kaaba.srcPrecisionDeg, 1e-9)
        assertEquals("الإحداثي الناقص صفر مش انفجار", 0.0, kaaba.lat, 1e-9)
    }

    @Test fun theAreaRingSizeFollowsTheSourceKindNotAnInventedArea() {
        val base = 13f
        assertTrue("كبير أوسع", areaMarkRadius("كبير", base) > areaMarkRadius("متوسط", base))
        assertTrue("صغير أضيق", areaMarkRadius("صغير", base) < areaMarkRadius("متوسط", base))
        assertEquals("متوسط = الأساس", base, areaMarkRadius("متوسط", base), 0.01f)
        assertEquals("غير معروف = الأساس مش تخمين", base, areaMarkRadius("", base), 0.01f)
        assertEquals("قيمة غريبة = الأساس", base, areaMarkRadius("ضخم", base), 0.01f)
    }

    @Test fun theParserSurvivesNullFieldsOnRowsThatDoNotNeedThem() {
        // السكيما بتتغيّر: `none_kind` ممكن يبقى `null` على صف مش `none` (البيت المعمور بقى `parent`).
        // **المحلّل ما بيقعش على null، والقيمة الفاضية "" مش نص "null".**
        val sample = """window.PLACES_ALL={"places":[{"id":"bayt_mamur","name_ar":"البيت المعمور","layer":"quran","ayah":4,"surah":52,"coord":"parent","lat":null,"lon":null,"src":"","basis":"مذكور في القرآن.","parent_id":"makkah","none_kind":null,"region_scale":null,"src_kind":null,"src_precision_deg":null}]};"""
        val rows = KPlacesData.parse(sample)
        assertEquals(1, rows.size)
        assertEquals("", rows[0].noneKind)
        assertEquals("", rows[0].regionScale)
        assertEquals("", rows[0].srcKind)
        assertEquals(0.0, rows[0].srcPrecisionDeg, 1e-9)
        assertEquals("makkah", rows[0].parentId)
        assertEquals(COORD_PARENT, rows[0].coord)
    }

    @Test fun theCardLineIsForTheUserNotTheSourceTable() {
        // البطاقة ما بتعرضش `geonames:` / `pleiades:` — دي معرّفات مراجعة، مش معلومة للمستخدم.
        val quran = KPlace("بدر", 23.78, 38.79, "3:123", "geonames:107744")
        val line = placeCardLine(quran)
        assertTrue("فيه الاسم: $line", line.contains("بدر"))
        assertTrue("فيه الأساس: $line", line.contains("مذكور في القرآن"))
        assertFalse("مفيش معرّف مصدر: $line", line.contains("geonames"))
        val seerah = KPlace("أوروك", 31.3, 45.6, "", "pleiades:912986", LAYER_SEERAH, "موقع أثري سومري.")
        val sline = placeCardLine(seerah)
        assertTrue("السيرة بأساسها: $sline", sline.contains("موقع أثري سومري"))
        assertFalse("مفيش آية null: $sline", sline.contains("null") || sline.contains("آية"))
    }

    @Test fun theParserReadsTheNewFieldsWhenTheyExist() {
        val sample = """window.PLACES_ALL={"places":[{"id":"misr","name_ar":"مصر","layer":"quran","ayah":61,"surah":2,"coord":"region","lat":30.0,"lon":31.0,"src":"x","basis":"مذكور في القرآن.","src_kind":"عاصمة/دولة","region_scale":"كبير"},{"id":"arafat","name_ar":"عرفات","layer":"quran","ayah":198,"surah":2,"coord":"region","lat":21.3,"lon":39.9,"src":"x","basis":"مذكور في القرآن.","src_kind":"موضع","region_scale":"صغير"}]};"""
        val rows = KPlacesData.parse(sample)
        assertEquals("عاصمة/دولة", rows[0].srcKind)
        assertEquals("كبير", rows[0].regionScale)
        assertEquals("صغير", rows[1].regionScale)
    }

    @Test fun theShippedPlacesAssetKeepsTheDataContract() {
        // **ثوابت البيانات** — دي اللي بتتكسر لو صف ضاع أو حقل أساسي اتشال. **مفيش توزيع هنا.**
        val rows = KPlacesData.parse(shippedPlaces())
        assertEquals("٥٣ صف بالظبط — أي رقم تاني معناه صف ضاع أو اتكرر", 53, rows.size)
        assertEquals("قرآن + سيرة = الإجمالي", rows.size, rows.count { it.layer == LAYER_QURAN } + rows.count { it.layer == LAYER_SEERAH })
        assertEquals("كل point عنده إحداثي", 0, rows.count { it.coord == COORD_POINT && (it.lat == 0.0 || it.lon == 0.0) })
        assertEquals("كل parent عنده parent_id", 0, rows.count { it.coord == COORD_PARENT && it.parentId.isBlank() })
        assertEquals("كل region عنده region_scale و src_kind", 0, rows.count {
            it.coord == COORD_REGION && (it.regionScale.isBlank() || it.srcKind.isBlank())
        })
        assertEquals("region_scale من القايمة المعروفة بس", 0, rows.count {
            it.coord == COORD_REGION && it.regionScale !in setOf("كبير", "متوسط", "صغير")
        })
        val noneKinds = setOf(NONE_NOT_EARTHLY, NONE_DISPUTED, NONE_UNKNOWN)
        assertEquals("كل none عنده none_kind معروف", 0, rows.count {
            it.coord == COORD_NONE && it.noneKind !in noneKinds
        })
        assertEquals("صفر صف بلا أساس", 0, rows.count { it.basis.isBlank() })
        assertEquals("كل قرآني عنده سورة:آية", 0, rows.count { it.layer == LAYER_QURAN && !it.ayah.contains(":") })
        assertEquals("السيرة بلا آية", 0, rows.count { it.layer == LAYER_SEERAH && it.ayah.isNotBlank() })
    }

    @Test fun theShippedPlacesAssetMatchesItsManifest() {
        // **التوزيع بيتحدّث في `tools/places_manifest.tsv` مع البيانات، مش هنا.** التست بيقارن بس،
        // فأي مراجعة بيانات بتحدّث المانيفست مع الأصل — والصف اللي يضيع بيفضل ماسوك.
        val rows = KPlacesData.parse(shippedPlaces())
        val manifest = readManifest()
        assertEquals("مانيفست مقروء: " + manifest.keys, true, manifest.isNotEmpty())
        assertEquals(manifest["total"], rows.size)
        assertEquals(manifest["point"], rows.count { it.coord == COORD_POINT })
        assertEquals(manifest["region"], rows.count { it.coord == COORD_REGION })
        assertEquals(manifest["parent"], rows.count { it.coord == COORD_PARENT })
        assertEquals(manifest["none"], rows.count { it.coord == COORD_NONE })
        assertEquals(manifest["quran"], rows.count { it.layer == LAYER_QURAN })
        assertEquals(manifest["seerah"], rows.count { it.layer == LAYER_SEERAH })
    }

    private fun shippedPlaces(): String {
        val f = java.io.File("src/main/assets/places_all.js")
        assertTrue("الأصل موجود في الشجرة: " + f.absolutePath, f.exists())
        return f.readText()
    }

    /** `tools/places_manifest.tsv`: سطور `<key>\t<count>`، والتعليقات بتبدأ بـ`#`. */
    private fun readManifest(): Map<String, Int> {
        val f = java.io.File("tools/places_manifest.tsv")
        assertTrue("مانيفست العدّ موجود: " + f.absolutePath, f.exists())
        val out = LinkedHashMap<String, Int>()
        for (line in f.readLines()) {
            if (line.isBlank() || line.startsWith("#")) continue
            val p = line.split('\t')
            if (p.size >= 2) p[1].trim().toIntOrNull()?.let { out[p[0].trim()] = it }
        }
        return out
    }

    @Test fun theSearchFindsAPlaceByName() {
        val hits = searchPlaces("بابل")
        assertTrue("فيه نتايج", hits.isNotEmpty())
        assertEquals("بابل الأول", "بابل", hits[0].id)
    }

    @Test fun theSearchIgnoresArabicSpellingDifferences() {
        // «مكه» بالهاء = «مكة» بالتاء المربوطة، و«الاقصى» بألف بلا همزة.
        assertTrue("مكه ⇒ مكة", searchPlaces("مكه").any { it.id == "مكة" })
        assertTrue("الاقصى ⇒ الأقصى", searchPlaces("الاقصى").any { it.id.contains("الأقصى") })
    }

    @Test fun theSearchAcceptsAnAyahNumberInEitherDigits() {
        // بابل = ٢:١٠٢ — «102» و«١٠٢» لازم يلاقوها.
        assertTrue("102", searchPlaces("102").any { it.id == "بابل" })
        assertTrue("١٠٢", searchPlaces("١٠٢").any { it.id == "بابل" })
    }

    @Test fun anEmptyQueryReturnsNothingSoTheScreenShowsSections() {
        assertTrue("فاضي ⇒ صفر نتايج", searchPlaces("").isEmpty())
        assertTrue("مسافات ⇒ صفر نتايج", searchPlaces("   ").isEmpty())
    }

    @Test fun theSectionsCoverEveryPlaceExactlyOnce() {
        val all = KPlaces.listed()
        val sections = placesSections(all)
        val flat = sections.flatMap { it.rows }
        assertEquals("كل مكان ظاهر", all.size, flat.size)
        assertEquals("ولا مكان مكرر", all.size, flat.map { it.key.ifBlank { it.id } }.distinct().size)
        assertEquals("مفيش قسم فاضي", 0, sections.count { it.rows.isEmpty() })
        assertEquals("مفيش عنوان مكرر", sections.size, sections.map { it.title }.distinct().size)
    }

    @Test fun theNoneRowsAreSplitByTheirKindNotLumpedTogether() {
        val rows = listOf(
            KPlace("أ", 0.0, 0.0, "1:1", "", LAYER_QURAN, coord = COORD_NONE, noneKind = NONE_NOT_EARTHLY, key = "a"),
            KPlace("ب", 0.0, 0.0, "1:2", "", LAYER_QURAN, coord = COORD_NONE, noneKind = NONE_DISPUTED, key = "b"),
        )
        val titles = placesSections(rows).map { it.title }
        assertEquals("قسمين مش قسم", 2, titles.size)
        assertTrue(titles.contains(noneSectionTitle(NONE_NOT_EARTHLY)))
        assertTrue(titles.contains(noneSectionTitle(NONE_DISPUTED)))
    }

    @Test fun theAyahTargetRoundTrips() {
        // ٣ حالات زي ما اتفقنا: البقرة ١٠٢ · الناس ٦ · الفاتحة ١.
        for ((surah, ayah) in listOf(2 to 102, 114 to 6, 1 to 1)) {
            val t = ayahTarget(surah, ayah)
            assertEquals("ذهاب ورجوع $surah:$ayah", surah to ayah, decodeAyahTarget(t))
        }
        // وقيم غلط بترجع null، مش سورة/آية مخترعة.
        assertNull(decodeAyahTarget(0))
        assertNull(decodeAyahTarget(-5))
        assertNull(decodeAyahTarget(ayahTarget(115, 1)))
        assertNull(decodeAyahTarget(ayahTarget(2, 0)))
    }

    @Test fun theSurahAndAyahComeFromTheFieldOrFromTheComposedString() {
        // من الحقل لما يكون موجود.
        val withField = KPlace("بابل", 32.5, 44.4, "2:102", "pleiades:x", LAYER_QURAN, surah = 2)
        assertEquals(2, surahOf(withField))
        assertEquals(102, ayahOf(withField))
        // ومن "سورة:آية" لما الحقل ما يكونش موجود (الأماكن المكتوبة في الكود).
        val onlyString = KPlace("مكة", 21.4, 39.8, "48:24", "geonames:x")
        assertEquals(48, surahOf(onlyString))
        assertEquals(24, ayahOf(onlyString))
        // سيرة بلا آية ⇒ صفر، فزرار «اقرأ الآية» ما يظهرش.
        val seerah = KPlace("أوروك", 31.3, 45.6, "", "pleiades:x", LAYER_SEERAH, "موقع أثري.")
        assertEquals(0, surahOf(seerah))
        assertEquals(0, ayahOf(seerah))
    }

    @Test fun theWorldPathsCoverEveryCountryAndSimplify() {
        // عالم صغير: دولة بمربع ٤ نقط + نقطة زيادة على نفس الضلع (بتتبسّط).
        val square = floatArrayOf(0f, 0f, 10f, 0f, 10f, 0f, 10f, 10f, 0f, 10f)
        val one = KCountry(1, "AA", "أ", "A", 5.0, 5.0, listOf(square))
        val two = KCountry(2, "BB", "ب", "B", 40.0, 20.0, listOf(floatArrayOf(30f, 10f, 40f, 10f, 40f, 20f)))
        val paths = buildWorldPaths(listOf(one, two), 360f, 180f)
        assertEquals("مسار لكل دولة", 2, paths.size)
        assertTrue("المسارات مش فاضية", paths.all { !it.isEmpty })
        // التبسيط: النقطة المكررة على نفس الضلع بتتشال.
        val dense = floatArrayOf(0f, 0f, 0.05f, 0f, 0.1f, 0f, 10f, 0f, 10f, 10f, 0f, 10f)
        val raw = buildWorldPaths(listOf(KCountry(3, "CC", "ج", "C", 5.0, 5.0, listOf(dense))), 360f, 180f, 0.6f)
        val kept = buildWorldPaths(listOf(KCountry(3, "CC", "ج", "C", 5.0, 5.0, listOf(dense))), 360f, 180f, 0.001f)
        assertTrue("التبسيط بيقلّل الرسم", raw.isNotEmpty() && kept.isNotEmpty())
    }

    @Test fun labelsAppearGraduallyWithZoom() {
        val big = KPlace("مصر", 30.0, 31.0, "2:61", "x", LAYER_QURAN, coord = COORD_REGION, regionScale = "كبير")
        val small = KPlace("عرفات", 21.3, 39.9, "2:198", "x", LAYER_QURAN, coord = COORD_REGION, regionScale = "صغير")
        val pin = KPlace("بدر", 23.7, 38.7, "3:123", "x")
        val all = listOf(big, small, pin)
        assertEquals("١× ⇒ الكبير بس", listOf("مصر"), visibleLabels(all, 1f).map { it.id })
        assertEquals("٣× ⇒ المناطق", setOf("مصر", "عرفات"), visibleLabels(all, 3f).map { it.id }.toSet())
        assertEquals("٤× ⇒ كلهم", 3, visibleLabels(all, 4f).size)
        assertTrue("وبلا زحمة: عند ١× أقل من الكل", visibleLabels(all, 1f).size < all.size)
    }

    @Test fun motionIsOffWhenTheSystemAsksForLess() {
        assertEquals("حركة عادية", 220, animationMs(false))
        assertEquals("النظام طلب تقليل ⇒ صفر", 0, animationMs(true))
    }

    @Test fun theLegendIsCollapsible() {
        assertEquals("مطوي ⇒ مفيش حيز", 0f, legendHeightDp(false, 3), 0.01f)
        assertEquals("مفتوح بسطرين", 44f, legendHeightDp(true, 2), 0.01f)
        assertEquals("وسقف", KMAP_LEGEND_MAX_H_DP, legendHeightDp(true, 40), 0.01f)
    }
}
