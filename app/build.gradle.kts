plugins {
    id("com.android.application")
}

// Yayın imzası yalnızca ortam değişkenlerinden (CI gizli anahtarları). Anahtar yoksa release derlemesi DURUR.
val ksFile = System.getenv("KEYSTORE_FILE")

android {
    namespace = "tr.com.tks.odapanel"
    compileSdk = 35

    defaultConfig {
        applicationId = "tr.com.tks.odapanel"
        minSdk = 26
        targetSdk = 35
        versionCode = (System.getenv("VERSION_CODE") ?: "1").toInt()
        versionName = System.getenv("VERSION_NAME") ?: "0.1.0"
    }

    signingConfigs {
        if (ksFile != null) {
            create("release") {
                storeFile = file(ksFile)
                storePassword = System.getenv("KEYSTORE_PASSWORD")
                keyAlias = System.getenv("KEY_ALIAS")
                keyPassword = System.getenv("KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (ksFile != null) signingConfig = signingConfigs.getByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    lint {
        warningsAsErrors = true
        abortOnError = true
        checkReleaseBuilds = true
        // Sürüm güncelleme hatırlatmaları derlemeyi kırmasın (bağımlılıklar bilinçli sabitlendi)
        disable += setOf("GradleDependency", "NewerVersionAvailable", "AndroidGradlePluginVersion", "OldTargetApi")
    }
}

tasks.matching { it.name == "assembleRelease" || it.name == "bundleRelease" }.configureEach {
    doFirst {
        if (ksFile == null) throw GradleException("İmza anahtarı yok (KEYSTORE_FILE). Release derlemesi durduruldu.")
    }
}

dependencies {
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    testImplementation("junit:junit:4.13.2")
}
