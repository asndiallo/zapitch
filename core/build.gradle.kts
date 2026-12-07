plugins {
    id("zapitch.multiplatform")
    alias(libs.plugins.kotlin.serialization)
}

kotlin {
    // The native SQLite driver calls the system's SQLite, which the SQLDelight plugin links only where it's applied.
    macosArm64 {
        binaries.all { linkerOpts("-lsqlite3") }
    }
    sourceSets {
        commonMain.dependencies {
            api(projects.data)
            api(projects.presentation)
            implementation(libs.serialization.json)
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
