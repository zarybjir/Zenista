plugins {
    id("com.android.application")
}

android {
    namespace = "cz.fotka.widget"
    compileSdk = 34

    defaultConfig {
        applicationId = "cz.fotka.widget"
        // Android 2.3 a novější. Aplikace nepoužívá žádné knihovny AndroidX,
        // takže funguje i na velmi starých telefonech.
        minSdk = 9
        targetSdk = 34
        versionCode = 2
        versionName = "1.1"
    }

    // Podepisování release buildu: hodnoty z proměnných prostředí (GitHub Actions).
    // Když chybí, vznikne debug APK.
    fun prop(name: String): String? = System.getenv(name) ?: (project.findProperty(name) as String?)
    val ksPath = prop("ZENISTA_KEYSTORE")
    if (ksPath != null) {
        signingConfigs {
            create("release") {
                storeFile = file(ksPath)
                storePassword = prop("ZENISTA_KEYSTORE_PASSWORD")
                keyAlias = prop("ZENISTA_KEY_ALIAS")
                keyPassword = prop("ZENISTA_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            if (ksPath != null) signingConfig = signingConfigs.getByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_1_8
        targetCompatibility = JavaVersion.VERSION_1_8
    }

    lint {
        abortOnError = false
    }
}
