plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// La versión la fija el flujo de GitHub (etiqueta vX.Y.Z); en local vale 1.0.0
val versionNombre = (project.findProperty("versionName") as String?) ?: "1.0.0"
val versionCodigo = (project.findProperty("versionCode") as String?)?.toIntOrNull() ?: 1

android {
    namespace = "app.ayuntamiento.movil"
    compileSdk = 34

    defaultConfig {
        applicationId = "app.ayuntamiento.movil"
        minSdk = 26
        targetSdk = 34
        versionCode = versionCodigo
        versionName = versionNombre
        // Servidor por defecto y repositorio donde se publican las versiones
        buildConfigField("String", "SERVIDOR", "\"https://ayuntamiento.triventosoft.es\"")
        buildConfigField("String", "REPO_GITHUB", "\"juaniruela/Ayuntamiento\"")
    }

    // Firma fija (incluida en el repositorio) para que las actualizaciones se instalen sobre la versión anterior.
    signingConfigs {
        create("publicacion") {
            storeFile = file("../firma/ayuntamiento.jks")
            storePassword = "ayuntamiento"
            keyAlias = "ayuntamiento"
            keyPassword = "ayuntamiento"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("publicacion")
        }
        debug {
            signingConfig = signingConfigs.getByName("publicacion")
        }
    }

    buildFeatures { buildConfig = true }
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
    implementation("androidx.swiperefreshlayout:swiperefreshlayout:1.1.0")
    implementation("androidx.work:work-runtime-ktx:2.9.1")
}
