plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.floatyou.app"
    compileSdk = 34
    defaultConfig {
        applicationId = "com.floatyou.app"
        minSdk = 26
        targetSdk = 34
        // versionCode naik otomatis di GitHub Actions (-Pvc=nomor run) supaya selalu bisa menimpa versi lama
        val vc = (project.findProperty("vc") as String?)?.toIntOrNull() ?: 1
        versionCode = vc
        versionName = "1.$vc"
    }
    // Kunci tanda tangan tetap: tanpa ini setiap build GitHub memakai kunci acak dan harus uninstall dulu
    signingConfigs {
        create("fixed") {
            storeFile = file("fixed.p12")
            storePassword = "floatyou123"
            keyAlias = "floatyou"
            keyPassword = "floatyou123"
            storeType = "pkcs12"
        }
    }
    buildTypes {
        getByName("debug") { signingConfig = signingConfigs.getByName("fixed") }
        getByName("release") {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("fixed")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
    implementation("androidx.recyclerview:recyclerview:1.3.2")
    implementation("androidx.coordinatorlayout:coordinatorlayout:1.2.0")
}
