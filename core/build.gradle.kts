import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.kotlinSerialization)
    alias(libs.plugins.sqldelight)
}

kotlin {
    // JVM target exists so the core logic can be run and tested without Android
    // Studio, and so catalogCheck works on CI.
    jvm {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
        }
    }

    // iosX64 (Intel simulator) is absent because Compose Multiplatform 1.13.0, which
    // `shared` depends on, publishes no iosX64 artifacts. See shared/build.gradle.kts.
    listOf(
        iosArm64(),
        iosSimulatorArm64(),
    ).forEach { target ->
        target.binaries.framework {
            baseName = "Core"
            isStatic = true
        }
    }

    sourceSets {
        commonMain.dependencies {
            // Runtime only: parsing is hand-mapped from JsonElement so a newer
            // catalogue with unknown keys cannot crash an older app.
            implementation(libs.kotlinx.serialization.json)
            // api: the repository takes an SqlDriver, which platform code supplies.
            api(libs.sqldelight.runtime)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
        }
        jvmTest.dependencies {
            implementation(libs.sqldelight.sqlite.driver)
        }
    }
}

// Print each test so CI logs show what ran, not just "BUILD SUCCESSFUL".
tasks.withType<Test>().configureEach {
    testLogging {
        events("passed", "skipped", "failed")
    }
}

/** The on-device database (ROADMAP §5). Schema lives in src/commonMain/sqldelight. */
sqldelight {
    databases {
        create("BeforeTheLossDatabase") {
            packageName.set("homeinv.core.db")
        }
    }
}

/**
 * Runs the shared validator and runtime smoke check against a catalogue file:
 *
 *     ./gradlew :core:catalogCheck
 *     ./gradlew :core:catalogCheck -Pcatalog=path/to/catalogue.json
 */
tasks.register<JavaExec>("catalogCheck") {
    group = "verification"
    description = "Parses, validates and exercises the bundled category catalogue."
    val jvmMain = kotlin.jvm().compilations.getByName("main")
    classpath = jvmMain.output.allOutputs + jvmMain.runtimeDependencyFiles
    mainClass.set("homeinv.core.tools.CatalogCheckKt")
    // JavaExec defaults to the module directory, so a relative default would
    // resolve against core/ instead of the repo root.
    workingDir = rootProject.projectDir
    args(
        project.findProperty("catalog")?.toString()
            ?: rootProject.file("spec/category-templates.v1.json").absolutePath,
    )
}
