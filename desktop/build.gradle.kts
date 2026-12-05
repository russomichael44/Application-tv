import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    kotlin("jvm") version "2.1.0"
    id("org.jetbrains.kotlin.plugin.compose") version "2.1.0"
    id("org.jetbrains.compose") version "1.7.3"
}

// Numéro de version Windows : 1.0.<numéro de compilation GitHub>.
val buildNumber = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull()?.coerceIn(0, 65535) ?: 0
version = "1.0.$buildNumber"

// Java 17 ou plus récent.
java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}
kotlin {
    compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
}

// Le code commun avec l'application Android (playlists, Xtream, M3U, favoris…)
// est repris tel quel ; les quelques classes Android qu'il utilise sont
// remplacées par des équivalents dans src/main/kotlin/android.
kotlin.sourceSets.getByName("main").kotlin.apply {
    srcDir("../app/src/main/java/com/applicationtv/iptv/data")
    // Saisie des identifiants depuis le téléphone (QR code) : même serveur que sur Android.
    srcDir("../app/src/main/java/com/applicationtv/iptv/remote")
    exclude("**/LocalNetwork.kt") // version Android ; voir desktop/remote/DesktopNetwork.kt
}

// Page de saisie ouverte sur le téléphone (la même que sur Android).
tasks.named<ProcessResources>("processResources") {
    from("../app/src/main/assets") { include("saisie_telephone.html") }
}

dependencies {
    implementation(compose.desktop.currentOs)
    implementation(compose.material3)
    implementation(compose.materialIconsExtended)
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-swing:1.9.0")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("com.google.code.gson:gson:2.10.1")
    implementation("org.json:json:20240303")
    // QR code de saisie depuis le téléphone.
    implementation("com.google.zxing:core:3.5.3")
    // Lecture vidéo avec VLC (fourni avec l'installateur).
    implementation("uk.co.caprica:vlcj:4.8.2")

    testImplementation(kotlin("test"))
    testImplementation("junit:junit:4.13.2")
}

compose.desktop {
    application {
        mainClass = "com.applicationtv.iptv.desktop.MainKt"
        jvmArgs += listOf("-Xmx1024m", "-Dfile.encoding=UTF-8")

        nativeDistributions {
            targetFormats(TargetFormat.Exe)
            packageName = "TVPro"
            packageVersion = project.version.toString()
            description = "TVPro – lecteur IPTV"
            vendor = "TVPro"
            copyright = "TVPro"
            // VLC (libvlc + modules) est copié dans resources/windows/vlc par la compilation GitHub.
            appResourcesRootDir.set(project.layout.projectDirectory.dir("resources"))
            includeAllModules = true

            windows {
                iconFile.set(project.file("icons/tvpro.ico"))
                menuGroup = "TVPro"
                shortcut = true
                menu = true
                dirChooser = true
                // Installation sans droits administrateur, dans le dossier de l'utilisateur.
                perUserInstall = true
                // Identifiant fixe : une nouvelle version remplace l'ancienne.
                upgradeUuid = "5b8a7c2e-3f41-4d0a-9e6b-7c1d2a9f4e10"
            }
        }
    }
}
