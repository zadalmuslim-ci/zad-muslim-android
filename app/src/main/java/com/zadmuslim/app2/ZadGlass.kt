package com.zadmuslim.app2

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState

/*
  زجاج واحد للتطبيق كله. الاستخدام جوه Box:
    val glass = rememberZadHaze()
    Box {
      Content(Modifier.zadGlassSource(glass))   // اللي بيتصوّر
      TopBar(Modifier.zadGlass(glass))          // اللي فوقه
    }
  ملاحظة مقيسة: البلور نفسه مايظهرش في سكرين شوت الـJVM (Robolectric) — الـtint والقص بيظهروا.
  شكل البلور لازم يتأكد على جهاز حقيقي.
*/

fun Modifier.zadGlassSource(state: HazeState): Modifier = this.hazeSource(state)

fun Modifier.zadGlass(state: HazeState): Modifier = this.hazeEffect(
  state = state,
  style = HazeStyle(
    backgroundColor = Color.Transparent,
    tints = listOf(HazeTint(Color.White.copy(alpha = 0.14f))),
    blurRadius = 20.dp,
    noiseFactor = 0.08f,
  ),
)

@Composable
fun rememberZadHaze(): HazeState = rememberHazeState()
