plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// İmza: CI'da KALEM_KEYSTORE_DOSYA ve KALEM_KEYSTORE_PAROLA verilirse kalıcı anahtar kullanılır.
// Verilmezse repodaki herkese açık geliştirme anahtarı kullanılır (docs/KARARLAR.md, K-09).
val kaliciKeystore = System.getenv("KALEM_KEYSTORE_DOSYA")?.takeIf { it.isNotBlank() && file(it).exists() }

android {
    namespace = "io.github.iwillcodesomething.kalem"
    compileSdk = 35

    defaultConfig {
        applicationId = "io.github.iwillcodesomething.kalem"
        minSdk = 29
        targetSdk = 35
        versionCode = (System.getenv("KALEM_SURUM_KODU") ?: "1").toInt()
        versionName = System.getenv("KALEM_SURUM_ADI") ?: "0.0.1-yerel"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        create("kalem") {
            if (kaliciKeystore != null) {
                storeFile = file(kaliciKeystore)
                storePassword = System.getenv("KALEM_KEYSTORE_PAROLA")
                keyAlias = System.getenv("KALEM_KEYSTORE_TAKMA_AD") ?: "kalem"
                keyPassword = System.getenv("KALEM_KEYSTORE_PAROLA")
            } else {
                storeFile = file("imza/gelistirme.p12")
                storePassword = "kalem-gelistirme"
                keyAlias = "kalem-gelistirme"
                keyPassword = "kalem-gelistirme"
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("kalem")
        }
        debug {
            signingConfig = signingConfigs.getByName("kalem")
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
        resources.excludes += listOf("META-INF/{AL2.0,LGPL2.1}", "META-INF/*.kotlin_module")
    }
    lint {
        // INTERNET izninin yokluğu ayrıca CI'da APK üzerinden denetlenir.
        abortOnError = false
    }
}

dependencies {
    implementation(project(":core"))

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    debugImplementation("androidx.compose.ui:ui-tooling")

    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test:core-ktx:1.6.1")
    androidTestImplementation(platform("androidx.compose:compose-bom:2024.12.01"))
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
