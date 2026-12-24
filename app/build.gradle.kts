import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

// Debug and release share one key, so either can update the other without losing the rules.
// keystore.properties is not in git; see "Signing" in the README.
val signingFile = rootProject.file("keystore.properties")
val signingProps = Properties().apply {
    if (signingFile.exists()) signingFile.inputStream().use { load(it) }
}

android {
    namespace = "com.macdonald.hushline"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.macdonald.hushline"
        minSdk = 29
        targetSdk = 37
        versionCode = 10
        versionName = "0.8.1"
    }

    flavorDimensions += "distribution"
    productFlavors {
        create("play") {
            dimension = "distribution"
        }
        create("full") {
            dimension = "distribution"
            applicationIdSuffix = ".full"
            versionNameSuffix = "-full"
        }
    }

    val hushlineKey = if (signingFile.exists()) {
        signingConfigs.create("hushline") {
            storeFile = file(signingProps.getProperty("storeFile"))
            storePassword = signingProps.getProperty("storePassword")
            keyAlias = signingProps.getProperty("keyAlias")
            keyPassword = signingProps.getProperty("keyPassword")
        }
    } else {
        null
    }

    buildTypes {
        debug {
            if (hushlineKey != null) signingConfig = hushlineKey
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            signingConfig = hushlineKey
            vcsInfo {
                include = false
            }
        }
    }

    buildFeatures { compose = true }
}

ksp { arg("room.schemaLocation", "$projectDir/schemas") }

dependencies {
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.material3)
    implementation(libs.activity.compose)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    implementation(libs.coroutines.android)
    ksp(libs.room.compiler)
    testImplementation(libs.junit)
    // Android has its own copy at run time, but unit tests need a real one.
    testImplementation(libs.json)
}
