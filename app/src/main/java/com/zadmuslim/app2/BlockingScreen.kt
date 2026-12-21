/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString

/**
 * شاشة «الحجب» — إرشاد لإعداد Private DNS في أندرويد نفسه.
 *
 * **ليه إرشاد ومش حجب:** التطبيق ممنوع عليه أي صلاحية إنترنت، ومحجوز عليه VPN، ومفيش فيه روت.
 * والإعداد ده بالذات أندرويد مش بيسمح لتطبيق عادي يقراه ولا يغيّره: الطريقة الوحيدة في المنصة هي
 * `DevicePolicyManager.setGlobalPrivateDnsModeSpecifiedHost`، والـAOSP بيقول «May only be called by the
 * device owner» وبيرمي `SecurityException` لغيره. ومفيش Intent عمومي لصفحة Private DNS في
 * `android.provider.Settings` (اتدوّر في `Settings.java` كامل وفي مرجع أندرويد الرسمي). فاللي التطبيق
 * يقدر يعمله بحق: يقول الخطوات، ويفتح أقرب صفحة إعدادات، وينسخ الاسم للمستخدم.
 *
 * **الاسم اللي بيتنسخ:** بيتحط على الحافظة بس، ومش بيتبعت لأي مكان — مفيش صلاحية إنترنت أصلًا.
 *
 * **اللي الشاشة بتقوله عن نفسها بصراحة:** الإعداد على مستوى الموبايل كله، ومفيش استثناء لتطبيق واحد،
 * والإعلان اللي جاي من نفس سيرفر المحتوى (يوتيوب · فيسبوك · إنستجرام) مش بيتحجب بالـDNS، والتطبيق مش
 * بيقدر يتأكد إن الإعداد شغّال.
 */

/** اسم DNS واحد: الاسم اللي المستخدم بيشوفه، والاسم اللي بيتنسخ، واللي بيحجبه، ومصدره. */
class DnsChoice(
    val id: String,
    val name: String,
    val host: String,
    val blocks: String,
    val source: String,
)

/**
 * الأسماء الموصى بها — كل واحد من صفحة المزوّد نفسه، والتلاتة مجانية بلا حساب:
 *  · AdGuard: adguard-dns.io/en/public-dns.html — «family.adguard-dns.com» بيحجب إعلانات ومتتبعات
 *    ومحتوى إباحي وبيفعّل البحث الآمن.
 *  · Cloudflare: developers.cloudflare.com/1.1.1.1/setup — «family.cloudflare-dns.com» (1.1.1.3)
 *    بيحجب البرمجيات الخبيثة والمحتوى الإباحي، ومش بيحجب الإعلانات.
 *  · CleanBrowsing: cleanbrowsing.org/filters — «family-filter-dns.cleanbrowsing.org» بيحجب المحتوى
 *    الإباحي ومواقع التحايل، ومش بيحجب الإعلانات.
 * الترتيب مقصود: الأول هو الوحيد اللي بيغطي الهدفين اللي محمد طلبهم (إعلانات + إباحية).
 */
object BlockingDns {
    val OPTIONS: List<DnsChoice> = listOf(
        DnsChoice(
            "adguard",
            "AdGuard — حماية العائلة",
            "family.adguard-dns.com",
            "إعلانات ومتتبعات ومواقع إباحية، وبيفعّل البحث الآمن",
            "adguard-dns.io",
        ),
        DnsChoice(
            "cloudflare",
            "Cloudflare — 1.1.1.1 للعائلات",
            "family.cloudflare-dns.com",
            "مواقع إباحية وفيروسات. مش بيحجب الإعلانات",
            "developers.cloudflare.com",
        ),
        DnsChoice(
            "cleanbrowsing",
            "CleanBrowsing — فلتر العائلة",
            "family-filter-dns.cleanbrowsing.org",
            "مواقع إباحية ومواقع تحايل. مش بيحجب الإعلانات",
            "cleanbrowsing.org",
        ),
    )
}

/**
 * فتح أقرب صفحة إعدادات شبكة. مفيش Intent عمومي لصفحة Private DNS نفسها (مش موجودة في
 * `android.provider.Settings`)، فأقرب حاجة «الشبكة والإنترنت»، وبعدها الإعدادات العامة كضمان أخير.
 *
 * النداء مش بيستعمل `resolveActivity`: من أندرويد ١١ الحل بيحتاج رؤية الحزمة، والبديل `startActivity`
 * في `try` — لو مفيش مستقبل بيرمي `ActivityNotFoundException`، واللي بعده بياخد الدور. الإرجاع `null`
 * معناه إن صفحة اتفتحت، وأي نص تاني هو السبب اللي المستخدم بيقراه.
 */
object NetworkSettings {
    private val CANDIDATES = listOf(
        Settings.ACTION_WIRELESS_SETTINGS,
        Settings.ACTION_SETTINGS,
    )

    fun open(ctx: Context): String? {
        for (action in CANDIDATES) {
            try {
                ctx.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                return null
            } catch (e: ActivityNotFoundException) {
                ErrLog.log("BLOCKING", "no activity for " + action + ": " + e.javaClass.simpleName)
            } catch (e: SecurityException) {
                ErrLog.log("BLOCKING", "blocked for " + action + ": " + e.javaClass.simpleName)
            }
        }
        return "مفيش إعدادات شبكة بتفتح على الجهاز ده — افتح «الإعدادات» بإيدك وامشي على الخطوات"
    }
}

/** سطر شرح في الشاشة. دور BODY وحبر السمة، وارتفاع السطر من السلّم مش من رقم هنا. */
@Composable
private fun BlockLine(text: String, d: ZadIdentity.Direction, p: ZadIdentity.Palette, tag: String? = null) {
    ZadType(
        text = text,
        role = ZadIdentity.Role.BODY,
        d = d,
        color = p.ink,
        modifier = Modifier.fillMaxWidth().padding(bottom = dpx(ZadIdentity.space(2))),
        tag = tag,
    )
}

@Composable
fun BlockingScreen(d: ZadIdentity.Direction = ZadIdentity.current) {
    val p = v2Palette(d)
    val ctx = LocalContext.current
    val clip = LocalClipboardManager.current
    // آخر ضغطة «انسخ»: بيفضل على الشاشة لحد ما المستخدم يضغط تاني — مفيش توست بيطير.
    var copyLine by remember { mutableStateOf<String?>(null) }
    var openLine by remember { mutableStateOf<String?>(null) }

    LazyColumn(
        Modifier.fillMaxSize().testTag("blocking_screen"),
        contentPadding = PaddingValues(bottom = dpx(ZadIdentity.space(6))),
    ) {
        item(key = "title") {
            ZadLargeTitle(
                "الحجب",
                d,
                p,
                tag = "blocking_title",
                sub = "بيتظبط من إعدادات أندرويد — التطبيق مش بيحجب، هو بيوصّلك",
            )
        }
        item(key = "why") {
            ZadGroup(d, p, title = "إيه الحكاية", tag = "blocking_why") {
                Boxed(d) {
                    BlockLine(
                        "التطبيق أوفلاين ومفيهوش صلاحية إنترنت، يعني مفيش إعلانات جوّاه من الأساس. اللي في " +
                            "الشاشة دي بيحمي الموبايل كله: أندرويد بيسأل سيرفر أسماء نضيف بدل سيرفر الشبكة، " +
                            "والسيرفر ده بيرفض عناوين الإعلانات والمواقع الإباحية.",
                        d,
                        p,
                        tag = "blocking_why_line",
                    )
                }
            }
        }
        item(key = "steps") {
            ZadGroup(d, p, title = "الخطوات", tag = "blocking_steps") {
                Boxed(d) {
                    BlockLine("١) دوس «افتح إعدادات الشبكة» تحت.", d, p, tag = "blocking_step_1")
                    BlockLine("٢) اختار «DNS الخاص» (Private DNS).", d, p, tag = "blocking_step_2")
                    BlockLine("٣) اختار «اسم مضيف مزوّد DNS الخاص».", d, p, tag = "blocking_step_3")
                    BlockLine("٤) الصق اسم من القايمة تحت، ودوس حفظ.", d, p, tag = "blocking_step_4")
                    BlockLine(
                        "لو مش لاقي «DNS الخاص» في «الشبكة والإنترنت»، دوّر عليه جوّه «الاتصال والمشاركة» " +
                            "أو «المزيد من الإعدادات» — المكان بيختلف شوية من روم لروم.",
                        d,
                        p,
                        tag = "blocking_step_path",
                    )
                    BlockLine(
                        "الإعداد ده موجود في أندرويد ٩ وفوق، والتطبيق بيشتغل من ١٣ وفوق — يعني موجود عندك. " +
                            "الأسماء كلها مجانية وبلا حساب، وبتشتغل على الواي فاي وبيانات الموبايل.",
                        d,
                        p,
                        tag = "blocking_step_versions",
                    )
                    ZadFilledButton(
                        onClick = {
                            // السطر بيتكتب في الحالتين: نجاح الصفحة اللي اتفتحت، أو سبب مش اتفتحت.
                            // زر بيسيب الشاشة زي ما هي بعد الضغط بيبقى زر ميت في القياس (سويب الأزرار
                            // بيرفضه بالاسم)، والمستخدم كذلك مش عارف حصل حاجة ولا لأ.
                            openLine = NetworkSettings.open(ctx)
                                ?: "اتفتحت إعدادات الشبكة — دوّر على «DNS الخاص»"
                        },
                        modifier = Modifier.fillMaxWidth().padding(top = dpx(ZadIdentity.space(1)))
                            .testTag("blocking_open_settings"),
                        kind = HapticKind.COMMIT,
                    ) { Text("افتح إعدادات الشبكة") }
                    openLine?.let {
                        ZadType(
                            it,
                            ZadIdentity.Role.CAPTION,
                            d,
                            p.inkMuted,
                            modifier = Modifier.padding(top = dpx(ZadIdentity.space(1))),
                            tag = "blocking_open_line",
                        )
                    }
                }
            }
        }
        item(key = "dns") {
            ZadGroup(d, p, title = "الأسماء", tag = "blocking_dns") {
                Boxed(d) {
                    // السطر ده هو اللي البروب بيقراه: العدد من القايمة نفسها، مش رقم مكتوب في الشاشة.
                    ZadType(
                        ar(BlockingDns.OPTIONS.size) + " أسماء DNS، كل واحد بمصدره",
                        ZadIdentity.Role.CAPTION,
                        d,
                        p.inkMuted,
                        modifier = Modifier.padding(bottom = dpx(ZadIdentity.space(2))),
                        tag = "blocking_dns_count",
                    )
                    BlockingDns.OPTIONS.forEachIndexed { i, o ->
                        if (i > 0) {
                            ZadRule(d, p, insetStartDp = 0f, tag = "blocking_rule_" + o.id)
                        }
                        Column(
                            Modifier.fillMaxWidth().padding(vertical = dpx(ZadIdentity.space(2)))
                                .testTag("blocking_dns_" + o.id)
                        ) {
                            ZadType(o.name, ZadIdentity.Role.TITLE, d, p.ink, tag = "blocking_name_" + o.id)
                            ZadType(
                                o.host,
                                ZadIdentity.Role.BODY,
                                d,
                                p.ink,
                                modifier = Modifier.padding(top = dpx(ZadIdentity.space(1))),
                                tag = "blocking_host_" + o.id,
                            )
                            ZadType(
                                o.blocks,
                                ZadIdentity.Role.CAPTION,
                                d,
                                p.inkMuted,
                                modifier = Modifier.padding(top = dpx(ZadIdentity.space(1))),
                                tag = "blocking_blocks_" + o.id,
                            )
                            ZadType(
                                "المصدر: " + o.source,
                                ZadIdentity.Role.CAPTION,
                                d,
                                p.inkMuted,
                                modifier = Modifier.padding(top = dpx(ZadIdentity.space(1))),
                                tag = "blocking_source_" + o.id,
                            )
                            Row(Modifier.fillMaxWidth().padding(top = dpx(ZadIdentity.space(2)))) {
                                ZadOutlinedButton(
                                    onClick = {
                                        clip.setText(AnnotatedString(o.host))
                                        copyLine = "اتنسخ: " + o.host
                                    },
                                    modifier = Modifier.testTag("blocking_copy_" + o.id),
                                ) { Text("انسخ") }
                                Spacer(Modifier.width(dpx(ZadIdentity.space(2))))
                            }
                        }
                    }
                    copyLine?.let {
                        ZadType(
                            it,
                            ZadIdentity.Role.CAPTION,
                            d,
                            p.inkMuted,
                            modifier = Modifier.padding(top = dpx(ZadIdentity.space(1))),
                            tag = "blocking_copy_line",
                        )
                    }
                }
            }
        }
        item(key = "limits") {
            ZadGroup(d, p, title = "اللي بيتحجب واللي مش بيتحجب", tag = "blocking_limits") {
                Boxed(d) {
                    BlockLine(
                        "بيتحجب: أي عنوان في قايمة الحجب — إعلانات المواقع اللي بتحمّل من سيرفرات إعلانات معروفة.",
                        d,
                        p,
                        tag = "blocking_limits_yes",
                    )
                    BlockLine(
                        "مش بيتحجب: الإعلان اللي جاي من نفس سيرفر المحتوى — إعلان جوه فيديو يوتيوب، أو بوست " +
                            "مدفوع في فيسبوك وإنستجرام. العنوان واحد فالـDNS مش بيفرّق.",
                        d,
                        p,
                        tag = "blocking_limits_no_content",
                    )
                    BlockLine(
                        "ومش بيتحجب: تطبيق بيسأل سيرفر أسماء بطريقته (سيرفر مكتوب جوّاه أو DNS مشفّر خاص بيه).",
                        d,
                        p,
                        tag = "blocking_limits_no_app",
                    )
                }
            }
        }
        item(key = "notes") {
            ZadGroup(d, p, title = "حاجات لازم تعرفها", tag = "blocking_notes") {
                Boxed(d) {
                    BlockLine(
                        "الإعداد للموبايل كله، مفيش استثناء لتطبيق واحد.",
                        d,
                        p,
                        tag = "blocking_note_whole",
                    )
                    BlockLine(
                        "لو الاسم اتكتب غلط، أو الشبكة قافلة البورت ٨٥٣ (شبكات الفنادق والمطاعم)، الموبايل " +
                            "ممكن يقول «مفيش إنترنت». الحل: رجّع الاختيار لـ«تلقائي».",
                        d,
                        p,
                        tag = "blocking_note_break",
                    )
                    BlockLine(
                        "مفيش صلاحية زيادة، ومفيش VPN، ومفيش سيرفر بيدير الحجب.",
                        d,
                        p,
                        tag = "blocking_note_permissions",
                    )
                }
            }
        }
        item(key = "footer") {
            Column(Modifier.fillMaxWidth().padding(horizontal = dpx(d.rowPadDp), vertical = dpx(ZadIdentity.space(2)))) {
                ZadType(
                    "الشاشة دي إرشاد. التطبيق مش بيقدر يقرا الإعداد ده ولا يغيّره — أندرويد بيمنع ده على أي " +
                        "تطبيق عادي. اللي بيثبت إنه شغّال إنك تجرّب تفتح عنوان من اللي المفروض يتقفل.",
                    ZadIdentity.Role.CAPTION,
                    d,
                    p.inkMuted,
                    tag = "blocking_footer",
                )
                ZadType(
                    "المصادر: adguard-dns.io/en/public-dns · developers.cloudflare.com/1.1.1.1/setup · cleanbrowsing.org/filters",
                    ZadIdentity.Role.CAPTION,
                    d,
                    p.inkMuted,
                    modifier = Modifier.padding(top = dpx(ZadIdentity.space(1))),
                    tag = "blocking_sources",
                )
            }
        }
    }
}

/** هامش داخلي موحّد لكارت المجموعة — نفس المسافة اللي شاشة الإعدادات بتستعملها. */
@Composable
private fun Boxed(d: ZadIdentity.Direction, content: @Composable () -> Unit) {
    androidx.compose.foundation.layout.Box(Modifier.padding(dpx(ZadIdentity.space(4)))) { content() }
}
