import com.android.build.api.dsl.ManagedVirtualDevice

plugins {
    id("com.android.test")
    id("org.jetbrains.kotlin.android")
}

/**
 * موديول القياس: بيتثبّت جنب التطبيق على نفس الجهاز/المحاكي، وبيسجّل أرقام الإقلاع والإطارات
 * من غير ما يلمس كود التطبيق.
 *
 * التوقيع: لازم يكون بنفس مفتاح التطبيق الهدف، وإلا الـinstrumentation ما يقدرش يتحكم فيه.
 * التطبيق في الشجرة دي بيتوقّع بمفتاح الـCI المؤقت (`ZAD_CI_STORE_FILE`)، فالموديول ده بيقرا
 * نفس المتغيّرات. مفيش مفتاح جديد، ومفيش سر بيتحفظ.
 */
android {
    namespace = "com.zadmuslim.app2.benchmark"
    compileSdk = 36

    defaultConfig {
        minSdk = 33
        targetSdk = 36
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions { jvmTarget = "17" }

    signingConfigs {
        create("benchmark") {
            val ks = System.getenv("ZAD_CI_STORE_FILE")
            val pwf = System.getenv("ZAD_CI_STORE_PW_FILE")
            if (ks != null && pwf != null && file(ks).isFile && file(pwf).isFile) {
                storeFile = file(ks)
                storePassword = file(pwf).readText().trim()
                keyAlias = System.getenv("ZAD_CI_KEY_ALIAS") ?: "zad-ci"
                keyPassword = storePassword
            }
        }
    }

    buildTypes {
        // لازم يطابق اسم build type التطبيق الهدف.
        create("benchmark") {
            isDebuggable = true
            signingConfig = signingConfigs.getByName("benchmark")
            matchingFallbacks += listOf("ciTest", "release")
        }
    }

    targetProjectPath = ":app"
    // مفيش جهاز مُدار (Managed Device) هنا عن قصد: المحاكي شغّال أصلًا في الـjob،
    // وGradle Managed Devices بتنزّل صورة نظام كاملة كل مرة — دقايق من الحصة بلا داعي.
    experimentalProperties["android.experimental.self-instrumenting"] = true
}

dependencies {
    implementation("androidx.test.ext:junit:1.2.1")
    implementation("androidx.test.uiautomator:uiautomator:2.3.0")
    implementation("androidx.benchmark:benchmark-macro-junit4:1.5.0")
}
