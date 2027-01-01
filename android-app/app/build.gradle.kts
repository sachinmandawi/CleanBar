plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.cleanbar.hider"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.cleanbar.hider"
        minSdk = 26
        targetSdk = 35
        versionCode = 32
        versionName = "1.15.2-test"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        create("cleanbarRelease") {
            storeFile = file("../cleanbar.jks")
            storePassword = "cleanbarpassword"
            keyAlias = "cleanbar"
            keyPassword = "cleanbarpassword"
            enableV1Signing = true
            enableV2Signing = true
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("cleanbarRelease")
            manifestPlaceholders["admobAppId"] = "ca-app-pub-3940256099942544~3347511713"
        }
        release {
            signingConfig = signingConfigs.getByName("cleanbarRelease")
            manifestPlaceholders["admobAppId"] = "ca-app-pub-5003266731020231~9895815976"
            isMinifyEnabled = true
            isShrinkResources = true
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
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.fragment)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.material.icons.extended)

    // Shizuku Integration
    implementation(libs.shizuku.api)
    implementation(libs.shizuku.provider)

    // AdMob ads + UMP consent
    implementation(libs.play.services.ads)
    implementation(libs.user.messaging.platform)

    // Unit Testing
    testImplementation(libs.junit)
}
