import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("org.jetbrains.kotlin.multiplatform")
    id("zapitch.lint")
}

kotlin {
    explicitApi()
    // Android consumes the JVM target; the Mac app, the macOS one.
    jvm {
        compilerOptions.jvmTarget.set(JvmTarget.JVM_11)
    }
    macosArm64()
    compilerOptions {
        allWarningsAsErrors.set(true)
    }
}
