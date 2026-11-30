plugins {
    id("zapitch.multiplatform")
}

kotlin {
    sourceSets {
        jvmTest {
            languageSettings.optIn("kotlinx.coroutines.ExperimentalCoroutinesApi")
        }
        commonMain.dependencies {
            api(projects.domain)
            api(libs.lifecycle.viewmodel)
        }
        jvmTest.dependencies {
            implementation(kotlin("test"))
            implementation(libs.coroutines.test)
            implementation(libs.datetime)
        }
    }
}
