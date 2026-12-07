plugins {
    id("zapitch.multiplatform")
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.skie)
}

kotlin {
    macosArm64 {
        // What the Mac app links: the shared code, with the models and view models its screens use.
        binaries.framework {
            baseName = "ZapitchCore"
            binaryOption("bundleId", "app.zapitch.core")
            export(projects.domain)
            export(projects.presentation)
        }
        // The native SQLite driver calls the system's SQLite, which the SQLDelight plugin links only where it's
        // applied.
        binaries.all { linkerOpts("-lsqlite3") }
    }
    sourceSets {
        commonMain.dependencies {
            api(projects.domain)
            api(projects.presentation)
            api(projects.data)
            implementation(libs.serialization.json)
        }
        appleMain.dependencies {
            implementation(libs.ktor.client.darwin)
            implementation(libs.sqldelight.native)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation(libs.coroutines.test)
            implementation(libs.ktor.client.mock)
        }
        jvmTest.dependencies {
            implementation(libs.sqldelight.jdbc)
        }
    }
}

skie {
    features {
        // Lets a SwiftUI view follow a StateFlow, in place of a hand-written observer per screen.
        enableSwiftUIObservingPreview = true
    }
}
