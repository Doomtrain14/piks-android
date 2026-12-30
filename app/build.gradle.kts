import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("com.google.devtools.ksp")
}

val versionPropsFile = rootProject.file("version.properties")
val versionProps = Properties().apply {
    if (versionPropsFile.exists()) {
        versionPropsFile.inputStream().use { load(it) }
    }
}

val versionMajor = (versionProps.getProperty("VERSION_MAJOR") ?: "0").toInt()
val versionMinor = (versionProps.getProperty("VERSION_MINOR") ?: "0").toInt()
var versionBuild = (versionProps.getProperty("VERSION_BUILD") ?: "0").toInt()

val shouldBumpVersion = (project.findProperty("bumpVersion")?.toString()?.toBoolean() == true)

if (shouldBumpVersion) {
    versionBuild += 1
    versionProps.setProperty("VERSION_MAJOR", versionMajor.toString())
    versionProps.setProperty("VERSION_MINOR", versionMinor.toString())
    versionProps.setProperty("VERSION_BUILD", versionBuild.toString())
    versionPropsFile.outputStream().use { versionProps.store(it, "Auto-managed Piks Android version (major.minor.build)") }
}

val keystorePropsFile = rootProject.file("keystore.properties")
val keystoreProps = Properties().apply {
    if (keystorePropsFile.exists()) {
        keystorePropsFile.inputStream().use { load(it) }
    }
}
val hasReleaseKeystore = keystorePropsFile.exists() &&
    !keystoreProps.getProperty("storeFile").isNullOrBlank() &&
    !keystoreProps.getProperty("storePassword").isNullOrBlank() &&
    !keystoreProps.getProperty("keyAlias").isNullOrBlank() &&
    !keystoreProps.getProperty("keyPassword").isNullOrBlank()

val computedVersionName = "$versionMajor.$versionMinor.$versionBuild"
val computedVersionCode = maxOf(1, versionMajor * 100_000 + versionMinor * 1_000 + versionBuild)
val piksCloudUrl = (project.findProperty("piksCloudUrl")?.toString()?.trim()?.ifEmpty { null }
    ?: "https://piks.doomtrain.org").trimEnd('/')

android {
    namespace = "com.piks.android"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.piks.android"
        minSdk = 26
        targetSdk = 35
        versionCode = computedVersionCode
        versionName = computedVersionName

        buildConfigField("String", "PIKS_CLOUD_URL", "\"$piksCloudUrl\"")

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    applicationVariants.all {
        val variantName = name
        val vName = versionName
        outputs.all {
            val outputImpl = this as? com.android.build.gradle.internal.api.BaseVariantOutputImpl
            outputImpl?.outputFileName = "Piks-v${vName}-${variantName}.apk"
        }
    }

    signingConfigs {
        if (hasReleaseKeystore) {
            create("release") {
                storeFile = rootProject.file(keystoreProps.getProperty("storeFile"))
                storePassword = keystoreProps.getProperty("storePassword")
                keyAlias = keystoreProps.getProperty("keyAlias")
                keyPassword = keystoreProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            // Uses keystore.properties when present; falls back to debug keystore for local sideloading
            // while running full AOT non-debuggable Compose performance.
            signingConfig = if (hasReleaseKeystore) {
                signingConfigs.getByName("release")
            } else {
                signingConfigs.getByName("debug")
            }
            isDebuggable = false
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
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

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1,versions/9/OSGI-INF/MANIFEST.MF}"
        }
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2025.02.00")
    implementation(composeBom)
    androidTestImplementation(composeBom)

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.activity:activity-compose:1.10.1")

    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    // Backdrop blur ("Liquid Glass") for translucent header & floating bottom chrome (reused from Sanka)
    implementation("dev.chrisbanes.haze:haze:1.1.1")
    debugImplementation("androidx.compose.ui:ui-tooling")

    // Persistence
    implementation("androidx.room:room-runtime:2.6.1")
    implementation("androidx.room:room-ktx:2.6.1")
    ksp("androidx.room:room-compiler:2.6.1")
    implementation("androidx.datastore:datastore-preferences:1.1.3")

    // Background uploads
    implementation("androidx.work:work-runtime-ktx:2.10.0")

    // Networking & Serialization
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.8.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.1")

    // Images & Video
    implementation("io.coil-kt.coil3:coil-compose:3.1.0")
    implementation("io.coil-kt.coil3:coil-network-okhttp:3.1.0")
    implementation("androidx.media3:media3-exoplayer:1.5.1")
    implementation("androidx.media3:media3-ui:1.5.1")
    implementation("androidx.media3:media3-datasource-okhttp:1.5.1")
    implementation("androidx.media3:media3-transformer:1.5.1")
    implementation("androidx.media3:media3-effect:1.5.1")
    implementation("androidx.exifinterface:exifinterface:1.3.7")

    // Argon2id KDF (pure JVM/Android, matches Piks web Argon2id parameters)
    implementation("org.bouncycastle:bcprov-jdk18on:1.80")

    // Biometric authentication for App Lock
    implementation("androidx.biometric:biometric:1.1.0")

    // Native Google Sign-In via Android Credential Manager (matches Sanka)
    implementation("androidx.credentials:credentials:1.5.0")
    implementation("androidx.credentials:credentials-play-services-auth:1.5.0")
    implementation("com.google.android.libraries.identity.googleid:googleid:1.1.1")

    // Vector Places map powered by MapLibre Native + OpenFreeMap (zero API key, zero Google Play Services)
    implementation("org.maplibre.gl:android-sdk:13.8.0")

    // On-device uncensored Smart Search (MobileCLIP-S0 ONNX Runtime + offline ML Kit OCR & QR/Barcode)
    implementation("com.microsoft.onnxruntime:onnxruntime-android:1.20.0")
    implementation("com.google.mlkit:text-recognition:16.0.1")
    implementation("com.google.mlkit:barcode-scanning:17.3.0")
    // On-device AI Face Detection for Library -> People (100% private, zero cloud calls)
    implementation("com.google.mlkit:face-detection:16.1.7")

    // Unit testing
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.10.1")
    testImplementation("com.squareup.okhttp3:mockwebserver:4.12.0")
}
