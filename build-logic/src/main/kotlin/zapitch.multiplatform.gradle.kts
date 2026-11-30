import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("org.jetbrains.kotlin.multiplatform")
    id("zapitch.lint")
}

kotlin {
    explicitApi()
    // Android consumes the JVM target. Apple targets can be added here without touching shared code.
    jvm {
        compilerOptions.jvmTarget.set(JvmTarget.JVM_11)
    }
    compilerOptions {
        allWarningsAsErrors.set(true)
    }
}
