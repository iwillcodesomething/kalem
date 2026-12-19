// Eklenti sürümleri burada; her modül kendi eklentisini uygular.
pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
    plugins {
        id("com.android.application") version "8.7.3"
        id("org.jetbrains.kotlin.android") version "2.0.21"
        id("org.jetbrains.kotlin.jvm") version "2.0.21"
        id("org.jetbrains.kotlin.plugin.compose") version "2.0.21"
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "kalem"

// Görüntü işleme ve yazı üretme çekirdeği saf Kotlin/JVM: telefon ve Android SDK olmadan test edilir.
include(":core")

// Android SDK'sı olmayan bir makinede yalnızca çekirdeği derlemek için:
// KALEM_SADECE_CEKIRDEK=1 gradle :core:test
if (System.getenv("KALEM_SADECE_CEKIRDEK") == null) {
    include(":app")
}
