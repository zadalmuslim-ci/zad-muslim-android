package com.zadmuslim.app2

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.mikepenz.aboutlibraries.Libs
import com.mikepenz.aboutlibraries.ui.compose.m3.LibrariesContainer

/*
  شاشة الرخص: بتتولد من الاعتماديات وقت البناء (بلجن aboutlibraries).
  الـAPI ده متأكد منه بتشغيل فعلي على 11.6.3: Libs.Builder().withJson(String).build()
  وLibrariesContainer(modifier = ..., libraries = libs) — وطلع سكرين شوت فيه أسماء ونسخ ورخص.
*/
@Composable
fun LicensesScreen() {
  val ctx = LocalContext.current
  val libs = remember {
    val json = ctx.resources.openRawResource(R.raw.aboutlibraries).bufferedReader().use { it.readText() }
    Libs.Builder().withJson(json).build()
  }
  LibrariesContainer(modifier = Modifier.fillMaxSize(), libraries = libs)
}
