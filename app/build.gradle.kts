import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Keystore location and passwords live in signing/release.properties, which is
// git-ignored. Leaving the file out still builds, just unsigned.
fun com.android.build.api.dsl.ApkSigningConfig.configureReleaseSigning() {
    val props = Properties()
    val f = rootProject.file("signing/release.properties")
    if (f.exists()) {
        f.inputStream().use { stream -> props.load(stream) }
    }
    storeFile = props.getProperty("storeFile")?.let { path: String -> rootProject.file(path) }
    storePassword = props.getProperty("storePassword")
    keyAlias = props.getProperty("keyAlias")
    keyPassword = props.getProperty("keyPassword")
}

android {
    namespace = "com.sshterm"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.sshterm"
        minSdk = 24
        targetSdk = 35
        versionCode = 3
        versionName = "1.2"
    }
    signingConfigs {
        create("release") { configureReleaseSigning() }
    }
    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("release")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures {
        compose = true
    }
    packaging {
        resources {
            excludes += setOf(
                "META-INF/versions/9/OSGI-INF/MANIFEST.MF",
                "META-INF/versions/**/OSGI-INF/MANIFEST.MF",
                "META-INF/LICENSE*",
                "META-INF/NOTICE*"
            )
        }
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
    implementation("com.hierynomus:sshj:0.39.0")
    implementation("org.bouncycastle:bcprov-jdk18on:1.78.1")
    // FIDO2 / CTAP2 protocol for hardware security keys (pure Java)
    implementation("com.yubico.yubikit:core:3.3.0")
    implementation("com.yubico.yubikit:fido:3.3.0")
    // Compose
    implementation(platform("androidx.compose:compose-bom:2024.10.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    // App lock (device biometric / credential auth)
    implementation("androidx.biometric:biometric:1.1.0")
    implementation("androidx.fragment:fragment-ktx:1.8.5")
}
