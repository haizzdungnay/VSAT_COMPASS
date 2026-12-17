import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
}

val keystorePropertiesFile = rootProject.file("keystore.properties")
val keystoreProperties = Properties()

if (keystorePropertiesFile.exists()) {
    keystoreProperties.load(keystorePropertiesFile.inputStream())
}

val prodApiUrl = (project.findProperty("VSAT_PROD_API_URL") as String?)
    ?.takeIf { it.isNotBlank() }
    ?: System.getenv("VSAT_PROD_API_URL")?.takeIf { it.isNotBlank() }
    ?: "https://api.vsatcompass.vn/api/v1/"
val escapedProdApiUrl = prodApiUrl.replace("\\", "\\\\").replace("\"", "\\\"")

android {
    signingConfigs {
        if (keystorePropertiesFile.exists()) {
            create("release") {
                storeFile = file(keystoreProperties["storeFile"] as String)
                storePassword = keystoreProperties["storePassword"] as String
                keyAlias = keystoreProperties["keyAlias"] as String
                keyPassword = keystoreProperties["keyPassword"] as String
            }
        }
    }

    namespace = "com.example.v_sat_compass"
    compileSdk = 36

    defaultConfig {
        applicationId = "vn.vsatcompass.app"
        minSdk = 28
        targetSdk = 36
        versionCode = 6
        versionName = "1.0.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        debug {
            buildConfigField("String", "BASE_URL_CLOUD", "\"$escapedProdApiUrl\"")
            buildConfigField("String", "LOCAL_LAN_HOST", "\"127.0.0.1\"")
            buildConfigField("String", "LOCAL_BACKEND_PORT", "\"18080\"")
            buildConfigField("boolean", "USE_LOCAL_BACKEND", "true")
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            buildConfigField("String", "BASE_URL_CLOUD", "\"$escapedProdApiUrl\"")
            buildConfigField("String", "LOCAL_LAN_HOST", "\"\"")
            buildConfigField("String", "LOCAL_BACKEND_PORT", "\"8080\"")
            buildConfigField("boolean", "USE_LOCAL_BACKEND", "false")
            if (keystorePropertiesFile.exists()) {
                signingConfig = signingConfigs.getByName("release")
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    testOptions {
        unitTests {
            // Android stubs return default values instead of throwing in JVM unit tests
            isReturnDefaultValues = true
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        viewBinding = true
        buildConfig = true
    }
}

dependencies {
    implementation(libs.appcompat)
    implementation(libs.material)
    implementation(libs.activity)
    implementation(libs.constraintlayout)
    // Networking
    implementation(libs.retrofit)
    implementation(libs.retrofit.gson)
    implementation(libs.okhttp)
    implementation(libs.okhttp.logging)
    implementation(libs.gson)
    // Image loading
    implementation(libs.glide)
    // Architecture (MVVM)
    implementation(libs.lifecycle.viewmodel)
    implementation(libs.lifecycle.livedata)
    implementation(libs.fragment)
    // UI
    implementation(libs.swiperefreshlayout)
    implementation(libs.viewpager2)
    // Navigation
    implementation(libs.navigation.fragment)
    implementation(libs.navigation.ui)
    // CircleImageView
    implementation(libs.circleimageview)
    // WorkManager — F8 local reminder
    implementation(libs.work.runtime)
    // Security Crypto
    implementation(libs.security.crypto)

    testImplementation(libs.junit)
    testImplementation(libs.mockitoCore)
    testImplementation(libs.mockwebserver)
    testImplementation(libs.archCoreTesting)
    androidTestImplementation(libs.ext.junit)
    androidTestImplementation(libs.espresso.core)
}
