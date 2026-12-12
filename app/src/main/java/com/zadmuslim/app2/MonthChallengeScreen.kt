/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import com.zadmuslim.app2.deeds.DeedCalendar
import com.zadmuslim.app2.deeds.DeedsStore
import com.zadmuslim.app2.deeds.MonthChallenge

/**
 * الهدف الشهري محفوظ في SharedPreferences بسيطة — رقم واحد، صفر صلاحيات وصفر شبكة.
 * مش في الخزنة المشفّرة لأنه مش سر: لو حد شافه مش هيبان عنه حاجة.
 */
object ChallengeStore {
    private const val PREFS = "challenge"
    private const val KEY = "goal"

    fun load(ctx: Context): Int = MonthChallenge.goalOr(
        ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getInt(KEY, MonthChallenge.DEFAULT_GOAL)
    )

    fun save(ctx: Context, goal: Int) {
        ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putInt(KEY, MonthChallenge.goalOr(goal)).apply()
    }
}

/**
 * تحدّي الشهر: هدف لعدد الأيام الكاملة، والتقدّم من السجل نفسه.
 *
 * الشاشة بتقول الحقيقة في الحالتين: لو الهدف خلص، ولو بقى أيام أقل من المطلوب فمستحيل.
 * مفيش جملة تحفيز — أرقام واختيار هدف.
 */
@Composable
fun MonthChallengeScreen(tag: String = "challenge") {
    val ctx = LocalContext.current
    val d = ZadIdentity.current
    var goal by remember { mutableIntStateOf(ChallengeStore.load(ctx)) }
    val log = remember { DeedsStore.load(ctx) }
    val today = remember { DeedsStore.today() }
    val civil = remember { DeedCalendar.civilOf(today) }
    val prog = remember(log, goal, today) {
        MonthChallenge.progress(log, civil.year, civil.month, goal, today)
    }

    Column(Modifier.fillMaxSize().padding(dpx(ZadIdentity.space(4)))) {
        Text(
            "تحدّي الشهر",
            style = ZadStyle(ZadIdentity.Role.HEADLINE, d),
            modifier = Modifier.padding(bottom = dpx(ZadIdentity.space(2))).testTag(tag + "_title"),
        )
        Text(
            MonthChallenge.monthName(civil.month) + " " + ar(civil.year),
            style = ZadStyle(ZadIdentity.Role.BODY, d),
            modifier = Modifier.testTag(tag + "_month"),
        )
        Text(
            ar(prog.done) + " / " + ar(prog.goal) + " يوم كامل",
            style = ZadStyle(ZadIdentity.Role.TITLE, d),
            modifier = Modifier.padding(vertical = dpx(ZadIdentity.space(2))).testTag(tag + "_progress"),
        )
        Text(
            "باقي " + ar(prog.daysLeft) + " يوم في الشهر · " + ar(prog.percent) + "٪ · "
                + ar(prog.recordedDays) + " يوم فيه عمل مسجَّل",
            style = ZadStyle(ZadIdentity.Role.CAPTION, d),
            modifier = Modifier.testTag(tag + "_left"),
        )
        Row(Modifier.padding(vertical = dpx(ZadIdentity.space(2)))) {
            MonthChallenge.GOALS.forEach { g ->
                ZadTextButton(
                    { goal = g; ChallengeStore.save(ctx, g) },
                    modifier = Modifier.testTag(tag + "_goal_" + g),
                ) { Text(if (g == prog.goal) "[" + ar(g) + "]" else ar(g)) }
            }
        }
        if (prog.met) {
            Text(
                "الهدف خلص: " + ar(prog.done) + " يوم كامل.",
                style = ZadStyle(ZadIdentity.Role.BODY, d),
                modifier = Modifier.testTag(tag + "_met"),
            )
        } else if (!prog.reachable) {
            Text(
                "الهدف ده مش ممكن الشهر ده: باقي " + ar(prog.daysLeft) + " يوم، ومحتاج "
                    + ar(prog.goal - prog.done) + ".",
                style = ZadStyle(ZadIdentity.Role.BODY, d),
                modifier = Modifier.testTag(tag + "_warn"),
            )
        }
    }
}
