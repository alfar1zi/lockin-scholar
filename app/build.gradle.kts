import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

val releaseSigningProps = Properties().apply {
    val homeFile = file("${System.getProperty("user.home")}/.lockin-signing/signing.properties")
    if (homeFile.exists()) homeFile.inputStream().use { load(it) }
}
val ksPath = System.getenv("LOCKIN_KEYSTORE_PATH") ?: releaseSigningProps.getProperty("storeFile")
val ksPass = System.getenv("LOCKIN_KEYSTORE_PASSWORD") ?: releaseSigningProps.getProperty("storePassword")
val ksAlias = System.getenv("LOCKIN_KEY_ALIAS") ?: releaseSigningProps.getProperty("keyAlias")
val ksKeyPass = System.getenv("LOCKIN_KEY_PASSWORD") ?: releaseSigningProps.getProperty("keyPassword")

val resolvedVersionName = System.getenv("LOCKIN_VERSION_NAME")?.removePrefix("v")?.ifBlank { null } ?: "2.3.0"
val resolvedVersionCode = System.getenv("LOCKIN_VERSION_CODE")?.toIntOrNull() ?: 20300

android {
    namespace = "com.lockin.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.lockin.app"
        minSdk = 26
        targetSdk = 35
        versionCode = resolvedVersionCode
        versionName = resolvedVersionName

        buildConfigField("String", "GITHUB_UPDATE_REPO", "\"alfar1zi/lockin-scholar\"")

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        ndk {
            abiFilters += listOf("arm64-v8a", "x86_64")
        }
        vectorDrawables {
            useSupportLibrary = true
        }
    }

    signingConfigs {
        if (!ksPath.isNullOrBlank() && file(ksPath).exists() && !ksPass.isNullOrBlank() && !ksAlias.isNullOrBlank() && !ksKeyPass.isNullOrBlank()) {
            create("release") {
                storeFile = file(ksPath)
                storePassword = ksPass
                keyAlias = ksAlias
                keyPassword = ksKeyPass
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            val releaseConfig = signingConfigs.findByName("release")
            val isReleaseTaskRequested = gradle.startParameter.taskNames.any {
                it.contains("release", ignoreCase = true) || it.contains("bundle", ignoreCase = true)
            }
            val isStrictRelease = System.getenv("CI") == "true" || !System.getenv("LOCKIN_KEYSTORE_PATH").isNullOrBlank()
            if (isStrictRelease && isReleaseTaskRequested && releaseConfig == null) {
                throw GradleException("Release signing config is missing in strict/CI mode. Refusing to fall back to debug keystore.")
            }
            signingConfig = releaseConfig ?: signingConfigs.getByName("debug")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
            excludes += "META-INF/DEPENDENCIES"
        }
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.navigation.compose)

    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.work.runtime.ktx)

    implementation(libs.koin.androidx.compose)
    implementation(libs.vico.compose.m3)
    implementation(libs.okhttp)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.pdfbox.android)
    implementation(libs.mlkit.text.recognition)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    debugImplementation(libs.androidx.ui.tooling)
}
