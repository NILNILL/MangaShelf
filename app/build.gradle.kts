import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

// Signing material lives outside version control; see keystore.properties.example.
val keystorePropsFile = rootProject.file("keystore.properties")
val keystoreProps = Properties().apply {
    if (keystorePropsFile.exists()) keystorePropsFile.inputStream().use { load(it) }
}
val hasReleaseKeystore = keystoreProps.getProperty("storeFile") != null

android {
    namespace = "com.mangashelf.reader"
    compileSdk = 35
    buildToolsVersion = "35.0.0"

    defaultConfig {
        applicationId = "com.mangashelf.reader"
        minSdk = 26
        targetSdk = 35
        versionCode = 13
        versionName = "1.3.3"
    }

    // Two editions: fully offline, or online with a GitHub release check.
    flavorDimensions += "edition"
    productFlavors {
        create("offline") {
            dimension = "edition"
            buildConfigField("boolean", "ONLINE", "false")
            buildConfigField("String", "UPDATE_API", "\"\"")
        }
        create("online") {
            dimension = "edition"
            buildConfigField("boolean", "ONLINE", "true")
            buildConfigField(
                "String",
                "UPDATE_API",
                "\"https://api.github.com/repos/NILNILL/MangaShelf/releases/latest\"",
            )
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
            // R8 is intentionally off: the app is side-loaded for personal use and
            // keeping class names makes crash reports and future patches simpler.
            isMinifyEnabled = false
            isShrinkResources = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = if (hasReleaseKeystore) {
                signingConfigs.getByName("release")
            } else {
                signingConfigs.getByName("debug")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
        freeCompilerArgs += listOf("-Xjvm-default=all")
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    // Release lint is not needed for a side-loaded personal app and it pins an
    // extra build-tools revision, so keep it off to make builds offline-friendly.
    lint {
        checkReleaseBuilds = false
        abortOnError = false
    }

    packaging {
        resources.excludes += setOf("/META-INF/{AL2.0,LGPL2.1}", "/META-INF/DEPENDENCIES")
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.kotlinx.coroutines.android)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.compose.ui.tooling.preview)
    debugImplementation(libs.androidx.compose.ui.tooling)

    implementation(libs.androidx.datastore.preferences)
    implementation(libs.coil.compose)

    // Archive extraction (zip via the JDK, 7z via commons-compress, rar4 via junrar).
    implementation(libs.junrar)
    implementation(libs.commons.compress)
    implementation(libs.xz)
    implementation(libs.slf4j.api)

    // EPUB (XHTML) parsing for novel support.
    implementation(libs.jsoup)

    testImplementation(libs.junit)
}
