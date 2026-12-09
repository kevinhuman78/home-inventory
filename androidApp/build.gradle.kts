plugins {
    // AGP 9 has built-in Kotlin support: do NOT apply kotlin-android here, and do
    // NOT apply the Kotlin Multiplatform plugin — AGP 9 forbids that combination.
    alias(libs.plugins.androidApplication)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
}

android {
    namespace = "homeinv.android"
    compileSdk = libs.versions.androidCompileSdk.get().toInt()
    // Compose 1.13.0's AAR metadata requires API 37.1+, so 37 alone is not enough.
    compileSdkMinor = libs.versions.androidCompileSdkMinor.get().toInt()

    defaultConfig {
        applicationId = "app.homeinv"
        minSdk = libs.versions.androidMinSdk.get().toInt()
        targetSdk = libs.versions.androidTargetSdk.get().toInt()
        versionCode = 6
        versionName = "0.4.1"
    }

    // A fixed, committed debug key so every test build installs over the last
    // one and the phone keeps its inventory. CI runners otherwise make a fresh
    // debug key per run, which forces an uninstall (and wipes the database).
    // Test builds only; a release key is never committed.
    signingConfigs {
        getByName("debug") {
            storeFile = file("debug-test.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    buildFeatures { compose = true }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation(project(":shared"))
    implementation(libs.androidx.activity.compose)
    implementation(libs.sqldelight.android.driver)
    implementation(libs.camera.camera2)
    implementation(libs.camera.lifecycle)
    implementation(libs.camera.view)
    implementation(libs.androidx.exifinterface)
    // The camera screen is Compose written in this module.
    implementation(compose.runtime)
    implementation(compose.foundation)
    implementation(compose.material3)
    implementation(compose.ui)
}

/**
 * The catalogue has exactly one source of truth: spec/category-templates.v1.json.
 * It is copied into the Android assets at build time; the iOS project bundles the
 * same file, so the two platforms cannot drift.
 */
val copyCatalogueToAssets by tasks.registering(Copy::class) {
    from(rootProject.file("spec/category-templates.v1.json"))
    into(layout.projectDirectory.dir("src/main/assets"))
}

tasks.matching { it.name == "preBuild" }.configureEach {
    dependsOn(copyCatalogueToAssets)
}
