plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
}

// Variable de entorno, o null si no existe o está vacía (los secretos que no están
// configurados llegan al workflow como texto vacío).
fun env(name: String): String? = System.getenv(name)?.takeIf { it.isNotBlank() }

android {
    namespace = "com.pokevault.scanner"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.pokevault.scanner"
        minSdk = 24
        targetSdk = 36
        versionCode = 13
        versionName = "2.3.0-beta13"

        // Solo procesadores de móviles reales: el APK pesa mucho menos.
        ndk {
            abiFilters += listOf("arm64-v8a", "armeabi-v7a")
        }
    }

    // Llave propia de PokeVault (CN=PokeVault). Si existen las variables POKEVAULT_KEYSTORE*
    // (secretos de GitHub) se usan; si no, la llave de android/pokevault-sideload.keystore.
    // Hay que firmar siempre con la misma llave para que el móvil acepte las actualizaciones
    // sin desinstalar la app.
    signingConfigs {
        create("pokevault") {
            storeFile = file(env("POKEVAULT_KEYSTORE") ?: "../pokevault-sideload.keystore")
            storePassword = env("POKEVAULT_KEYSTORE_PASSWORD") ?: "pokevault"
            keyAlias = env("POKEVAULT_KEY_ALIAS") ?: "pokevault"
            keyPassword = env("POKEVAULT_KEY_PASSWORD") ?: "pokevault"
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("pokevault")
        }
        release {
            // APK normal (no de depuración): Play Protect desconfía de los APK "debuggable".
            signingConfig = signingConfigs.getByName("pokevault")
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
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
    // La mascota (carpeta pet/ de la web) se copia dentro del APK como assets/pet
    sourceSets["main"].assets.srcDir(layout.buildDirectory.dir("generated/petAssets"))
}

val copyPetAssets by tasks.registering(Sync::class) {
    from(rootDir.resolve("../pet")) {
        exclude("LICENSE.md")
    }
    into(layout.buildDirectory.dir("generated/petAssets/pet"))
}
tasks.named("preBuild") { dependsOn(copyPetAssets) }

dependencies {
    implementation(project(":core"))
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui-tooling-preview")
    debugImplementation("androidx.compose.ui:ui-tooling")

    val cameraX = "1.4.1"
    implementation("androidx.camera:camera-core:$cameraX")
    implementation("androidx.camera:camera-camera2:$cameraX")
    implementation("androidx.camera:camera-lifecycle:$cameraX")
    implementation("androidx.camera:camera-view:$cameraX")

    // Lector de texto de Google dentro del móvil (gratis, sin conexión, modelo incluido en el APK)
    implementation("com.google.mlkit:text-recognition:16.0.1")

    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.9.0")

    val room = "2.6.1"
    implementation("androidx.room:room-runtime:$room")
    implementation("androidx.room:room-ktx:$room")
    ksp("androidx.room:room-compiler:$room")

    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation("io.coil-kt:coil-gif:2.7.0")

    // Mirar de vez en cuando si el rival ya ha respondido, con la app cerrada
    implementation("androidx.work:work-runtime-ktx:2.10.0")

    // Mascota (página web incluida en el APK)
    implementation("androidx.webkit:webkit:1.12.1")

    testImplementation(kotlin("test"))
}
