import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}
android {
    namespace = "app.scpdossier"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }
    defaultConfig {
        applicationId = "app.scpdossier"
        minSdk = 29
        targetSdk = 37
        versionCode = 6
        versionName = rootProject.extra["version"] as String
        ndk { abiFilters += listOf("arm64-v8a", "x86_64") }
    }
    // local.properties: signing.properties=/path/to/keystore.properties. Without it the release build is unsigned.
    fun props(f: File) = Properties().apply { if (f.exists()) f.inputStream().use { load(it) } }
    val signing = props(rootProject.file("local.properties")).getProperty("signing.properties")?.let { props(file(it)) } ?: Properties()
    signingConfigs {
        create("release") {
            if (signing.isNotEmpty()) {
                storeFile = file(signing.getProperty("storeFile"))
                storePassword = signing.getProperty("storePassword")
                keyAlias = signing.getProperty("keyAlias")
                keyPassword = signing.getProperty("storePassword")
            }
        }
    }
    buildTypes {
        // Lives next to the installed app and carries the article check, see tools/check_articles.py.
        debug { applicationIdSuffix = ".debug" }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (signing.isNotEmpty()) signingConfig = signingConfigs.getByName("release")
        }
    }
    
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
dependencies {
    implementation(project(":model"))
    implementation(project(":library"))
    implementation(project(":screens"))
    implementation(platform("androidx.compose:compose-bom:2026.12.00"))
    implementation("androidx.compose.runtime:runtime")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.11.1")
    implementation("androidx.activity:activity-ktx:1.13.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.11.0")
}
