pluginManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
    }
}

rootProject.name = "HomeInventory"

// core: pure Kotlin, no Android or iOS plugin — builds and tests anywhere.
// shared: Compose Multiplatform UI + platform glue (Android-KMP library + iOS framework).
// androidApp: the Android entry point, in its own module because AGP 9 no longer
//             allows com.android.application on a Kotlin Multiplatform module.
include(":core")
include(":shared")
include(":androidApp")
// Phase 0 recognition spike — throwaway, delete after the Phase 0 decision.
include(":spike")
