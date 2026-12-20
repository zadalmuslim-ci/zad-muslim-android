plugins {
  // بلجنات Android بلا رقم هنا: إصداراتها معلنة في settings.gradle.kts (pluginManagement.plugins)
  // عشان `:app` و`:benchmark` ياخدوا نفس نسخة AGP بالحرف.
  id("com.android.application") apply false
  id("com.android.test") apply false
  id("org.jetbrains.kotlin.android") version "2.0.21" apply false
  id("org.jetbrains.kotlin.jvm") version "2.0.21" apply false
  id("org.jetbrains.kotlin.plugin.compose") version "2.0.21" apply false
}
