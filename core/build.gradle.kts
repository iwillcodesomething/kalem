plugins {
    id("org.jetbrains.kotlin.jvm")
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

// Çekirdeğin dış bağımlılığı yok: yalnızca Kotlin standart kütüphanesi.
dependencies {
    testImplementation(kotlin("test"))
    testImplementation("org.junit.jupiter:junit-jupiter:5.11.3")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.test {
    useJUnitPlatform()
    systemProperty("java.awt.headless", "true")
    maxHeapSize = "2g"
    testLogging {
        events("passed", "failed", "skipped")
        showStandardStreams = true
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
    }
}

// Benzerlik ölçümü: 6 açık lisanslı el yazısı yazı tipini "yazar" sayar, tüm hattı uçtan uca çalıştırır.
// Örnek: ./gradlew :core:degerlendir   (sonuç: core/build/degerlendirme/)
tasks.register<JavaExec>("degerlendir") {
    group = "kalem"
    description = "Benzerlik ve sağlamlık ölçümünü çalıştırır, tabloyu ve örnek görüntüleri yazar"
    classpath = sourceSets["test"].runtimeClasspath
    mainClass.set("kalem.cekirdek.DegerlendirmeKt")
    systemProperty("java.awt.headless", "true")
    maxHeapSize = "2g"
    args(layout.buildDirectory.dir("degerlendirme").get().asFile.path)
}

// Gerçek fotoğraf tanısı: ./gradlew :core:tani -Pfoto=gercek-ornekler/sayfa.jpg  (sonuç: core/build/tani/)
tasks.register<JavaExec>("tani") {
    group = "kalem"
    description = "Bir örnek sayfa fotoğrafından kesilen harfleri ve atanan karakterleri gösterir"
    classpath = sourceSets["test"].runtimeClasspath
    mainClass.set("kalem.cekirdek.TaniKt")
    systemProperty("java.awt.headless", "true")
    systemProperty("kalem.tani", "1")
    systemProperty("kalem.cikar", (project.findProperty("cikar") as String?) ?: "")
    maxHeapSize = "2g"
    args(
        rootProject.file((project.findProperty("foto") as String?) ?: "gercek-ornekler/sayfa.jpg").path,
        layout.buildDirectory.dir("tani").get().asFile.path,
    )
}

// Kotlin–Python çapraz denetimi (yalnızca sentetik sayfalar): ./gradlew :core:capraz -Pdizin=/tmp/kalem-capraz
tasks.register<JavaExec>("capraz") {
    group = "kalem"
    description = "Beceri (Python) ile .klm ve yazıcı çıktısının aynı olduğunu denetlemek için referans dosyaları yazar"
    classpath = sourceSets["test"].runtimeClasspath
    mainClass.set("kalem.cekirdek.CaprazKt")
    systemProperty("java.awt.headless", "true")
    maxHeapSize = "2g"
    args((project.findProperty("dizin") as String?) ?: "/tmp/kalem-capraz")
}

// Harf kalitesi tanısı (V2.1): ./gradlew :core:kalite -Pfoto=gercek-ornekler/sayfa.jpg
tasks.register<JavaExec>("kalite") {
    group = "kalem"
    description = "Bir örnek sayfa fotoğrafında hangi yazılışların otomatik ayrıldığını yazar"
    classpath = sourceSets["test"].runtimeClasspath
    mainClass.set("kalem.cekirdek.KaliteTaniKt")
    systemProperty("java.awt.headless", "true")
    maxHeapSize = "2g"
    args(rootProject.file((project.findProperty("foto") as String?) ?: "gercek-ornekler/ekrem-1.jpg").path)
}

// Bitişik yazı ölçümü (V3): ./gradlew :core:bitisik   (sonuç: core/build/bitisik/)
tasks.register<JavaExec>("bitisik") {
    group = "kalem"
    description = "Bitişik yazı tiplerinde harflerin doğru bölünme oranını ölçer"
    classpath = sourceSets["test"].runtimeClasspath
    mainClass.set("kalem.cekirdek.SahteBitisikKt")
    systemProperty("java.awt.headless", "true")
    if (System.getenv("KALEM_AYRINTI") != null) systemProperty("kalem.tani", "1")
    System.getenv("KALEM_TUR")?.let { systemProperty("kalem.tur", it) }
    System.getenv("KALEM_UZANTI")?.let { systemProperty("kalem.uzanti", it) }
    System.getenv("KALEM_UZANTI_PAYI")?.let { systemProperty("kalem.uzantiPayi", it) }

    System.getenv("KALEM_IKI_YANLI")?.let { systemProperty("kalem.ikiYanli", it) }
    System.getenv("KALEM_TEK_YAN_PENCERE")?.let { systemProperty("kalem.tekYanPencere", it) }
    maxHeapSize = "3g"
    args(layout.buildDirectory.dir("bitisik").get().asFile.path)
}

tasks.register<JavaExec>("yazilisModeli") {
    group = "kalem"
    description = "V4 yazılış modelini ölçer: yenilik, gerçekten ayırt edilememe, yazar tanıma, süre"
    classpath = sourceSets["test"].runtimeClasspath
    mainClass.set("kalem.cekirdek.ModelOlcumKt")
    systemProperty("java.awt.headless", "true")
    System.getenv("KALEM_KAT")?.let { systemProperty("kalem.kat", it) }
    System.getenv("KALEM_FOTO")?.let { systemProperty("kalem.foto", rootProject.file(it).path) }
    System.getenv("KALEM_KATLANMA")?.let { systemProperty("kalem.katlanma", it) }
    maxHeapSize = "3g"
    args(layout.buildDirectory.dir("model").get().asFile.path)
}

tasks.register<JavaExec>("vurus") {
    group = "kalem"
    description = "V5 vuruş sırası doğruluğunu ve vektör çizimin özgün harften farkını ölçer"
    classpath = sourceSets["test"].runtimeClasspath
    mainClass.set("kalem.cekirdek.VurusOlcumKt")
    systemProperty("java.awt.headless", "true")
    System.getenv("KALEM_TEKRAR")?.let { systemProperty("kalem.tekrar", it) }
    System.getenv("KALEM_KATMAN")?.let { systemProperty("kalem.katman", it) }
    if (System.getenv("KALEM_AYRINTI") != null) systemProperty("kalem.ayrinti", "1")
    maxHeapSize = "3g"
    args(layout.buildDirectory.dir("vurus").get().asFile.path)
}

// Geliştirme tanısı: KALEM_YAZAR=Sacramento KALEM_HARF=. ./gradlew :core:bitisikTani
tasks.register<JavaExec>("bitisikTani") {
    classpath = sourceSets["test"].runtimeClasspath
    mainClass.set("kalem.cekirdek.BitisikTaniKt")
    systemProperty("java.awt.headless", "true")
    maxHeapSize = "3g"
}

// Hız ölçümü: ./gradlew :core:hiz [-Pfoto=...]
tasks.register<JavaExec>("hiz") {
    group = "kalem"
    description = "Ayrıştırma, yazma, model ve damga sürelerini ölçer"
    classpath = sourceSets["test"].runtimeClasspath
    mainClass.set("kalem.cekirdek.HizOlcumKt")
    systemProperty("java.awt.headless", "true")
    maxHeapSize = "3g"
    args(listOfNotNull((project.findProperty("foto") as String?)?.let { rootProject.file(it).path }))
}

// 2.2.0 benzerlik ölçümü (gerçek fotoğrafla): ./gradlew :core:benzerlik -Pfoto=gercek-ornekler/ekrem-1.jpg
tasks.register<JavaExec>("benzerlik") {
    group = "kalem"
    description = "Üretilen yazının gerçek sayfaya benzerliğini ölçer (fotoğraf depoda değil)"
    classpath = sourceSets["test"].runtimeClasspath
    mainClass.set("kalem.cekirdek.BenzerlikOlcumKt")
    systemProperty("java.awt.headless", "true")
    System.getenv("KALEM_TOHUM")?.let { systemProperty("kalem.tohum", it) }
    maxHeapSize = "3g"
    args(listOfNotNull((project.findProperty("foto") as String?)?.let { rootProject.file(it).path }))
}
