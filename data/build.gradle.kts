import org.jetbrains.kotlin.gradle.plugin.mpp.NativeBuildType

plugins {
    id("zapitch.multiplatform")
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.sqldelight)
}

kotlin {
    // Measurements run as the Mac app does, optimised: scripts/measure-playlist.sh --macos.
    macosArm64 {
        binaries.test(listOf(NativeBuildType.RELEASE))
        testRuns.create("release") { setExecutionSourceFrom(binaries.getTest(NativeBuildType.RELEASE)) }
    }
    sourceSets {
        commonMain.dependencies {
            api(projects.domain)
            api(libs.ktor.client.core)
            api(libs.sqldelight.runtime)
            implementation(libs.serialization.json)
            implementation(libs.serialization.json.io)
            implementation(libs.sqldelight.coroutines)
        }
        // Every test compilation, since each compiles commonTest with its own settings.
        matching { it.name.endsWith("Test") }.configureEach {
            languageSettings.optIn("kotlinx.coroutines.ExperimentalCoroutinesApi")
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation(libs.coroutines.test)
            implementation(libs.ktor.client.mock)
        }
        jvmTest.dependencies {
            implementation(libs.sqldelight.jdbc)
        }
        appleTest.dependencies {
            implementation(libs.sqldelight.native)
        }
    }
}

sqldelight {
    databases {
        create("ZapitchDatabase") {
            packageName.set("app.zapitch.data.db")
            schemaOutputDirectory.set(file("src/commonMain/sqldelight/databases"))
            verifyMigrations.set(true)
        }
    }
}
