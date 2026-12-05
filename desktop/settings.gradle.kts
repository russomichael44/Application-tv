// Version Windows de TVPro (projet Gradle séparé de l'application Android).
// Compilation : ./gradlew -p desktop packageExe   (sous Windows)
pluginManagement {
    repositories {
        gradlePluginPortal()
        mavenCentral()
        google()
    }
}

dependencyResolutionManagement {
    repositories {
        mavenCentral()
        google()
    }
}

rootProject.name = "TVPro-Windows"
