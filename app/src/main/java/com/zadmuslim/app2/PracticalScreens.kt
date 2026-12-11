package com.zadmuslim.app2

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import zadcore.PracticalTools
import com.zadmuslim.app2.ui.Pad

/**
 * شاشة الإعدادات. الشكل نفسه انتقل لـ[ZadSettingsScreen] (SettingsV2.kt) عشان يبقى من نفس نظام
 * الهوية الواحد (اتجاه أ/ب)، والمدخل هنا بيفضل بنفس الاسم والتاج settings_hub — فمفيش سطر اتصال اتغيّر
 * في السجل ولا في التستات.
 */
@Composable
fun SettingsHub() {
    ZadSettingsScreen()
}



