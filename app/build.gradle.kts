plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "dev.antoni.frezzer"
    compileSdk = 35

    defaultConfig {
        applicationId = "dev.antoni.frezzer"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"
    }

    // Clave de firma fija para la versión de depuración, guardada en el repo.
    // Así todos los APK (los tuyos y los de GitHub) llevan la misma firma y se
    // pueden instalar encima unos de otros sin desinstalar la app (cosa que no
    // se puede hacer mientras sea Device Owner). No es una clave secreta.
    signingConfigs {
        getByName("debug") {
            storeFile = file("debug.jks")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    // Shizuku: ejecutar comandos con permisos de adb sin root.
    implementation("dev.rikka.shizuku:api:13.1.5")
    implementation("dev.rikka.shizuku:provider:13.1.5")
}
