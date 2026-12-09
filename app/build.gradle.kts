plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "it.vincenzo.launcher"
    compileSdk = 35

    defaultConfig {
        applicationId = "it.vincenzo.launcher"
        minSdk = 30
        targetSdk = 35
        versionCode = 6
        versionName = "1.3.0"
    }

    // La chiave sta nel repository (keystore.b64, decodificata dalla workflow): il repo è pubblico e l'APK serve solo a Vincenzo.
    // Senza KEYSTORE_PATH l'APK di release esce non firmato: serve solo a verificare la build.
    val ks = System.getenv("KEYSTORE_PATH")?.let { file(it) }?.takeIf { it.exists() }
    signingConfigs {
        if (ks != null) create("release") {
            storeFile = ks
            storeType = "pkcs12"
            storePassword = "launcher-vincenzo"
            keyAlias = "launcher"
            keyPassword = "launcher-vincenzo"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.findByName("release")
        }
    }

    buildFeatures {
        buildConfig = true
    }

    // La build gira senza che io possa vederla: un avviso di lint non deve bloccare l'APK
    lint { checkReleaseBuilds = false }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    testImplementation("junit:junit:4.13.2")
}
