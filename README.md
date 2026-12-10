# BeforeTheLoss

Android and iOS from one codebase: BeforeTheLoss is a home inventory app that photographs what is in a room, recognises it, and produces an evidence package for an insurance claim.

The plan is in `ROADMAP.md` (§4–§8 and Appendix B; revised after Phase 0). This repository is **Phase 2, mostly built (Android)**: the shared core and the on-device database are tested; rooms, items, camera capture, the review cards and search work on the owner's phone; gallery import is built but not yet tried on a phone. Android launches first; iOS is deferred until Android shows viability, and the code is kept ready for it (`ROADMAP.md` §6). Nothing has been built for iOS.

## Structure

```
core/        Pure Kotlin Multiplatform — no Compose, no Android, no iOS.
             Domain model, catalogue parsing/resolution/validation, label
             matching, value estimation, totals, and the on-device database
             (SQLDelight schema in src/commonMain/sqldelight, InventoryRepository).
             Builds and tests anywhere.
shared/      Compose Multiplatform UI for both platforms + platform glue.
             Android-KMP library target + iOS framework.
androidApp/  Android entry point (MainActivity, manifest, assets). Thin.
iosApp/      SwiftUI host, XcodeGen spec, bundled catalogue. Thin.
spec/        The category-template catalogue and its two validators.
docs/        Decisions, e.g. docs/phase0-decision.md.
.github/     CI: core tests, catalogue gates, Android debug APK.
```

### Why four modules and not one

AGP 9 no longer allows `com.android.application` to be applied to a module that also applies the Kotlin Multiplatform plugin, and `com.android.library` was replaced for KMP modules by `com.android.kotlin.multiplatform.library`. So the Android entry point has its own module, and `shared` uses:

```kotlin
kotlin {
    android {
        namespace = "homeinv.shared"
        compileSdk { version = release(37) { minorApiLevel = 2 } }
        minSdk = 24
    }
}
```

Combining the two plugins in one module fails the build immediately — that was the first thing this project hit.

Two more constraints came out of the first real Android build:

- **`compileSdk` must be 37.2.** Compose 1.13.0's AAR metadata requires callers to compile against API 37.1 or later, so `compileSdk = 36` fails at `checkAarMetadata`. In `androidApp` that is `compileSdk = 37` plus `compileSdkMinor = 2`; the KMP `android { }` block has no `compileSdkMinor` property, so `shared` uses the newer `compileSdk { version = release(37) { minorApiLevel = 2 } }` form shown above. Building API 37.x needs AGP 9.4.0+, which the pinned 9.4.1 satisfies.
- **There is no `iosX64` target.** Compose Multiplatform 1.13.0 publishes no Intel-simulator artifacts, so declaring `iosX64()` makes every Compose-using source set fail dependency resolution. The iOS targets are `iosArm64` and `iosSimulatorArm64` only.

### One catalogue, two platforms

`spec/category-templates.v1.json` is the only copy.

- Android: a `Copy` task puts it in `androidApp/src/main/assets/` on every build (`preBuild` depends on it), and `MainActivity` installs it before composing.
- iOS: `iosApp/project.yml` bundles `../spec/category-templates.v1.json`, and `iOSApp.swift` installs it before the Compose view is created.

Both hand the same bytes to `CategoryCatalog.parse` in `core`, so a synonym fix cannot behave differently per platform. The generated Android copy is gitignored.

## Prerequisites

| Tool | Version | Why |
|---|---|---|
| JDK | 17+ | Gradle, Kotlin |
| Gradle | 9.8.1 | Pinned by the wrapper; no local install needed |
| Android SDK | platform **37.2**, build-tools 37.0.0, platform-tools | **Required to build `:androidApp`** — `compileSdk` is 37.2 because Compose 1.13.0 demands 37.1+ |
| Android Studio | current | Run the Android app |
| macOS + Xcode | 27.x | **Required to build anything iOS** |
| XcodeGen | current | Generates `iosApp.xcodeproj`; no `.pbxproj` is committed |

### Version pinning

`gradle/libs.versions.toml` and `gradle/wrapper/gradle-wrapper.properties` are pinned to a mutually supported set; the four move together.

| Component | Version | Constraint |
|---|---|---|
| Kotlin | 2.5.0 | supports Gradle 8.14–9.8.1, AGP 8.8.2–9.4.1, Xcode 27.0 |
| Android Gradle Plugin | 9.4.1 | requires Gradle 9.6.0+ |
| Gradle | 9.8.1 | inside both ranges above |
| compileSdk | 37.2 | newest stable platform; Compose 1.13.0 requires 37.1+, so AGP 9.4.0+ is mandatory |
| Compose Multiplatform | 1.13.0 | Android 5.0+ / iOS 14+ |

Do not bump one alone: <https://kotlinlang.org/docs/multiplatform/multiplatform-compatibility-guide.html>

## Commands

The Gradle wrapper is committed (`gradlew`, `gradlew.bat`, `gradle/wrapper/`) and downloads Gradle 9.8.1 on first use. Commit `gradle/wrapper/gradle-wrapper.jar` too — CI depends on it. To regenerate the wrapper from 9.8.1 itself:

```bash
./gradlew wrapper --gradle-version 9.8.1
```

Then:

```bash
# Shared core — needs only a JDK
./gradlew :core:jvmTest          # 32 tests, incl. the database against real SQLite, the photo store, photo quality and search
./gradlew :core:catalogCheck     # parses + validates the real catalogue, exits non-zero on errors
python3 spec/validate_catalog.py spec/category-templates.v1.json

# Android — needs the Android SDK (ANDROID_HOME or sdk.dir in local.properties)
export ANDROID_HOME=$HOME/android-sdk
./gradlew :androidApp:assembleDebug   # → androidApp/build/outputs/apk/debug/androidApp-debug.apk

# iOS — needs macOS, Xcode and XcodeGen
cd iosApp && xcodegen generate && open iosApp.xcodeproj
```

If you have no Android SDK, core-only work still runs, but the Android modules must not be configured:

```bash
./gradlew :core:jvmTest :core:catalogCheck --configure-on-demand
```

## CI

`.github/workflows/ci.yml` runs on every push and pull request, as four jobs:

| Job | Runs | Needs |
|---|---|---|
| Validate Gradle wrapper | `gradle/actions/wrapper-validation` — rejects a tampered `gradle-wrapper.jar` | — |
| Catalogue gate (Python) | `python3 spec/validate_catalog.py spec/category-templates.v1.json` | Python only |
| Core tests + catalogCheck | `./gradlew :core:jvmTest :core:catalogCheck --configure-on-demand` | JDK only; uploads test reports on failure |
| Android debug APK | `./gradlew :androidApp:assembleDebug`; uploads the APK as an artifact (14 days) | The runner's Android SDK; AGP fetches platform 37.2 |

The Python gate runs without `--strict`, because the catalogue's 3 synonym warnings are deliberate. iOS is not in CI: it needs a macOS runner, which should be added once the iOS side has built once by hand.

## What was actually verified

Run here with JDK 21 and Gradle 9.8.1, using an Android SDK installed from the command-line tools into `$HOME/tc/android-sdk` (~790 MB, no sudo). No macOS, so nothing iOS:

| Check | Result |
|---|---|
| `:core:compileKotlinJvm` | passes |
| `:core:jvmTest` | **11 tests, 0 failures** at that time (now 32 on CI) |
| `:core:catalogCheck` | passes, exit 0 — 31 templates, 0 validation errors, 3 expected synonym warnings |
| `spec/validate_catalog.py` | passes, exit 0 |
| `:shared:tasks` (configuration) | configures cleanly |
| Dependency resolution — `:shared` `androidCompileClasspath` | passes — `org.jetbrains.compose.{runtime,foundation,ui}:1.13.0`, `org.jetbrains.compose.material3:material3:1.9.0` (material3 is versioned separately by the plugin), `androidx.compose.*:1.13.0` |
| Dependency resolution — `:androidApp` `debugCompileClasspath` / `debugRuntimeClasspath` | passes — `androidx.activity:activity-compose:1.12.0` |
| `:androidApp:assembleDebug` | **passes** — 12 MB debug APK, compiled against API 37.2 with build-tools 37.0.0, catalogue present at `assets/category-templates.v1.json` |
| CI workflow | **passes** — first GitHub Actions run green on all four jobs, 8 Dec 2026 |
| Running the app | **launched** on an Android emulator (API 37.0) from Android Studio on Windows, 8 Dec 2026: rooms list, capture stub and confirm all respond |
| iOS framework / `iosApp` | not attempted — needs macOS and Xcode |

Known non-fatal warnings: `compose.runtime`/`foundation`/`material3`/`ui` accessors in `shared/build.gradle.kts` are deprecated in Compose Multiplatform 1.13 ("Specify dependency directly"). They still resolve to the published `org.jetbrains.compose.*:1.13.0` artifacts — verified by the classpath resolution above — but they will disappear in a future release. Migrate to explicit coordinates on the next Compose bump.

## Checking the catalogue

```bash
python3 spec/validate_catalog.py spec/category-templates.v1.json   # commit gate, no JVM needed
./gradlew :core:catalogCheck                                        # same rules, on-device code path
```

The Python script is the commit-time gate; `CatalogValidator` in `core` is the same contract enforced on device, because the catalogue can also arrive over the air and a bad one must be rejected rather than half-applied (§B.8).

## Phase status

| Phase | State |
|---|---|
| 0 — Recognition spike | **Done, 8 Dec 2026.** 50 items + 5 serial plates on the owner's phone; decision in `docs/phase0-decision.md`. The throwaway `spike/` app was then removed (it is in git history before this commit) |
| 1 — Foundation | **Done** (exit criteria now on Android; iOS is its own later phase): database and repository (25 tests); rooms and items stored, survived a force-stop on the owner's phone; CameraX capture and photo storage (v0.3.0) passed on the owner's phone. iOS never built |
| 2 — Walk-the-room loop | **2a passed on the owner's phone (v0.4.0)**: capture session with room switching and a dark/blurry retake prompt, review card stack, needs-review queue, item-first add, all items with search. 2b: gallery import built (v0.4.1, untried on a phone); then the 15-item / 4-minute exit test |
| 3 — Recognition | Interfaces and tier-merge rules only |
| 4 — Evidence and export | Not started |
| 5–6 | Not started |

Next concrete steps: try v0.4.1's gallery import on a phone, then the Phase 2 exit test, then Phase 3. iOS (AVFoundation camera and photo store, first build on a Mac) waits for the iOS phase.
