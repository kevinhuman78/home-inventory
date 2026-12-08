// Phase 0 recognition spike (ROADMAP §7). Throwaway by design: a single Android
// activity that photographs an item, runs ML Kit on-device and one cloud call,
// and logs both against the category the owner says is true. It is not part of
// the product and should be deleted once Phase 0's written decision exists.
plugins {
    alias(libs.plugins.androidApplication)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
}

android {
    namespace = "homeinv.spike"
    compileSdk = libs.versions.androidCompileSdk.get().toInt()
    compileSdkMinor = libs.versions.androidCompileSdkMinor.get().toInt()

    defaultConfig {
        // Separate id so it installs alongside the real app.
        applicationId = "app.homeinv.spike"
        minSdk = libs.versions.androidMinSdk.get().toInt()
        targetSdk = libs.versions.androidTargetSdk.get().toInt()
        versionCode = 2
        versionName = "0.0.2-phase0"
    }

    // A fixed debug key committed with the spike, so each new test build
    // installs over the last one and keeps the phone's log and photos. CI
    // runners otherwise make a fresh debug key every run, which forces an
    // uninstall. Test-only key for a throwaway app; never used for a release.
    signingConfigs {
        getByName("debug") {
            storeFile = file("phase0-debug.keystore")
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
    // The real catalogue and LabelMatcher, so the spike measures the synonym
    // table the product will ship, not a stand-in.
    implementation(project(":core"))
    implementation(libs.androidx.activity.compose)
    implementation(libs.kotlinx.serialization.json)
    implementation(compose.runtime)
    implementation(compose.foundation)
    implementation(compose.material3)
    implementation(compose.ui)
    implementation(libs.mlkit.image.labeling)
    implementation(libs.mlkit.text.recognition)
}

val copyCatalogueToAssets by tasks.registering(Copy::class) {
    from(rootProject.file("spec/category-templates.v1.json"))
    into(layout.projectDirectory.dir("src/main/assets"))
}

tasks.matching { it.name == "preBuild" }.configureEach {
    dependsOn(copyCatalogueToAssets)
}
