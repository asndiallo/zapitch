plugins {
    id("zapitch.multiplatform")
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.sqldelight)
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            api(projects.domain)
            api(libs.ktor.client.core)
            api(libs.sqldelight.runtime)
            implementation(libs.serialization.json)
            implementation(libs.serialization.json.io)
            implementation(libs.sqldelight.coroutines)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
        }
        jvmTest.dependencies {
            implementation(kotlin("test"))
            implementation(libs.coroutines.test)
            implementation(libs.ktor.client.mock)
            implementation(libs.sqldelight.jdbc)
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
