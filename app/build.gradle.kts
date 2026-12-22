import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

// Release signing comes either from a git-ignored keystore.properties file or from the
// ZENITH_* environment variables used by CI. With neither present the release build is
// signed with the debug key so the artifact can still be installed for testing.
val keystoreProperties =
    Properties().apply {
        val file = rootProject.file("keystore.properties")
        if (file.exists()) file.inputStream().use { load(it) }
    }

fun signingValue(
    property: String,
    environment: String,
): String? = keystoreProperties.getProperty(property) ?: System.getenv(environment)

android {
    namespace = "app.zenithboard"
    compileSdk = 35

    defaultConfig {
        applicationId = "app.zenithboard"
        minSdk = 26
        targetSdk = 35
        versionCode = 24
        versionName = "2.17.0"
    }

    signingConfigs {
        val storePath = signingValue("storeFile", "ZENITH_KEYSTORE_PATH")
        if (storePath != null) {
            create("release") {
                storeFile = rootProject.file(storePath)
                storePassword = signingValue("storePassword", "ZENITH_KEYSTORE_PASSWORD")
                keyAlias = signingValue("keyAlias", "ZENITH_KEY_ALIAS")
                keyPassword = signingValue("keyPassword", "ZENITH_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            // R8 is back on for 2.1.0 with the full keep-rule set: the 2.0.1 crash
            // response shipped unminified; from here on the release users install is
            // shrunk again, and the rules cover every reflective surface the app
            // actually has (the WorkManager worker, Hilt entry points, enums, metadata).
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
        }
    }

    // One APK per ABI keeps downloads small; the universal APK covers everything else.
    splits {
        abi {
            isEnable = true
            reset()
            include("arm64-v8a", "armeabi-v7a", "x86_64")
            isUniversalApk = true
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
    }
    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(project(":core"))
    implementation(project(":settings"))
    implementation(project(":engine"))
    implementation(project(":voice"))
    implementation(project(":ui"))
    implementation(project(":packs"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.kotlinx.coroutines.android)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.coil.compose)
    implementation(libs.mlkit.text.recognition)
    // On-device Tesseract for scripts ML Kit does not ship (Bengali). The vendored
    // AAR carries prebuilt libtesseract for every ABI we release; the `ben` language
    // data lives in src/main/assets/tessdata.
    implementation(fileTree(mapOf("dir" to "libs", "include" to listOf("*.aar"))))
    implementation(libs.androidx.work.runtime)
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    debugImplementation(libs.androidx.compose.ui.tooling)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}
