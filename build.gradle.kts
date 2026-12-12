plugins {
  id("com.android.application") version "8.5.2" apply false
  // 2026-12-13: :benchmark بيطلب com.android.test بلا رقم، وهو مش معلن في أي مكان (لا root ولا
  // pluginManagement ولا buildSrc) ⇒ كل إعداد Gradle بيفشل قبل أي تاسك. الرقم نفسه بتاع application.
  id("com.android.test") version "8.5.2" apply false
  id("org.jetbrains.kotlin.android") version "2.0.21" apply false
  id("org.jetbrains.kotlin.jvm") version "2.0.21" apply false
  id("org.jetbrains.kotlin.plugin.compose") version "2.0.21" apply false
}
