plugins {
    id("zapitch.multiplatform")
}

kotlin {
    sourceSets {
        // Every test compilation, since each compiles commonTest with its own settings.
        matching { it.name.endsWith("Test") }.configureEach {
            languageSettings.optIn("kotlinx.coroutines.ExperimentalCoroutinesApi")
        }
        commonMain.dependencies {
            api(projects.domain)
            api(libs.lifecycle.viewmodel)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation(libs.coroutines.test)
            implementation(libs.datetime)
        }
    }
}
