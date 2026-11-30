plugins {
    id("zapitch.multiplatform")
    alias(libs.plugins.kotlin.serialization)
}

kotlin {
    sourceSets {
        jvmMain.dependencies {
            api(projects.presentation)
            implementation(libs.ktor.server.cio)
            implementation(libs.serialization.json)
        }
        jvmTest.dependencies {
            implementation(kotlin("test"))
            implementation(libs.coroutines.test)
        }
    }
}
