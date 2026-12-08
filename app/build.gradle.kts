import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.google.services)
}

// ---------------------------------------------------------------------------------------------
// Firma de la versión release.
// Las credenciales NO están en el repositorio: se leen de keystore.properties (ignorado por Git)
// o, en un servidor de integración, de variables de entorno. Ver keystore.properties.example.
// ---------------------------------------------------------------------------------------------
val propiedadesFirma = Properties().apply {
    val archivo = rootProject.file("keystore.properties")
    if (archivo.exists()) archivo.inputStream().use { load(it) }
}

fun credencialFirma(clave: String, variableEntorno: String): String? =
    propiedadesFirma.getProperty(clave) ?: System.getenv(variableEntorno)

val archivoAlmacen: String? = credencialFirma("storeFile", "RECORDATORIOS_STORE_FILE")
val hayFirma = archivoAlmacen != null && rootProject.file(archivoAlmacen).exists()

// Versión de la aplicación: se define en un solo lugar y aparece en BuildConfig y en Ajustes.
val codigoVersion = 4
val nombreVersion = "4.0.0-rc1"

android {
    namespace = "com.teclab.recordatorios"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.teclab.recordatorios"
        minSdk = 26
        targetSdk = 35
        versionCode = codigoVersion
        versionName = nombreVersion
    }

    signingConfigs {
        if (hayFirma) {
            create("release") {
                storeFile = rootProject.file(archivoAlmacen!!)
                storePassword = credencialFirma("storePassword", "RECORDATORIOS_STORE_PASSWORD")
                keyAlias = credencialFirma("keyAlias", "RECORDATORIOS_KEY_ALIAS")
                keyPassword = credencialFirma("keyPassword", "RECORDATORIOS_KEY_PASSWORD")
            }
        }
    }

    // Product Flavors: separan de forma estable el ambiente de desarrollo/pruebas del de la
    // versión candidata, sin editar archivos antes de cada compilación.
    flavorDimensions += "entorno"
    productFlavors {
        create("dev") {
            dimension = "entorno"
            applicationIdSuffix = ".dev"
            versionNameSuffix = "-dev"
            manifestPlaceholders["nombreApp"] = "Recordatorios DEV"
            // Datos de prueba separados: otra raíz en Firestore (users_dev) y herramientas de prueba visibles.
            buildConfigField("String", "RAIZ_USUARIOS", "\"users_dev\"")
            buildConfigField("boolean", "HERRAMIENTAS_PRUEBA", "true")
        }
        create("prod") {
            dimension = "entorno"
            manifestPlaceholders["nombreApp"] = "Recordatorios"
            buildConfigField("String", "RAIZ_USUARIOS", "\"users\"")
            buildConfigField("boolean", "HERRAMIENTAS_PRUEBA", "false")
        }
    }

    buildTypes {
        debug {
            // Se puede instalar junto a la release: no comparten applicationId ni firma.
            isDebuggable = true
        }
        release {
            isDebuggable = false
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            if (hayFirma) signingConfig = signingConfigs.getByName("release")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    kotlinOptions {
        jvmTarget = "11"
    }
    testOptions {
        unitTests.isReturnDefaultValues = true
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

// Room exporta el esquema de la base en app/schemas (sirve para revisar versiones y migraciones).
ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.material.icons.core)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)

    // Persistencia local
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    implementation(libs.androidx.datastore.preferences)

    // Firebase (BaaS): autenticación y Cloud Firestore
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.auth)
    implementation(libs.firebase.firestore)
    implementation(libs.kotlinx.coroutines.play.services)

    debugImplementation(libs.androidx.ui.tooling)

    testImplementation(libs.junit)
    testImplementation(libs.androidx.datastore.preferences.core)
}
