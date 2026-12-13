plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.compiler)
    id("zapitch.lint")
}

val releaseKey = providers.environmentVariable("ZAPITCH_KEYSTORE").orNull
val releaseKeyPassword = providers.environmentVariable("ZAPITCH_KEYSTORE_PASSWORD").orNull

// Where updates come from, and the certificate releases are signed with. Only a copy signed with it looks for updates,
// so builds of one's own aren't offered releases they can't install. Someone publishing their own builds sets both.
val updateReleases =
    providers.gradleProperty("zapitch.updates").getOrElse("https://api.github.com/repos/asndiallo/zapitch")
val updateCertificate =
    providers
        .gradleProperty("zapitch.updates.certificate")
        .getOrElse("cdc8335030d0fdf96fe62fd264d6322dc2e4eb482ca8a9676950c5c76337477c")

android {
    namespace = "app.zapitch.tv"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        applicationId = "app.zapitch.tv"
        minSdk = 26
        targetSdk = 36
        // Goes up with every build that's installed on a TV. The name only changes with a release.
        versionCode = 53
        versionName = "0.11.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
        resValues = true
    }
    signingConfigs {
        if (releaseKey != null && releaseKeyPassword != null) {
            create("release") {
                storeFile = file(releaseKey)
                storeType = "PKCS12"
                storePassword = releaseKeyPassword
                keyAlias = "zapitch"
                keyPassword = releaseKeyPassword
            }
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // Anyone can build for their own TV. Only the maintainer has the key that signs releases.
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
            resValue("string", "update_releases", updateReleases)
            resValue("string", "update_certificate", updateCertificate)
        }
        // Tests and trial builds never ask GitHub, and never offer to replace themselves.
        debug {
            resValue("string", "update_releases", "")
            resValue("string", "update_certificate", "")
        }
    }
    lint {
        warningsAsErrors = true
        // Version checks depend on the day they run, so Dependabot handles updates instead.
        disable += setOf("GradleDependency", "NewerVersionAvailable", "AndroidGradlePluginVersion", "OldTargetApi")
    }
}

// TV boxes are ARM, so release APKs leave out the FFmpeg decoder's Intel copies, 2.6 MB of an 8.8 MB APK. Intel
// devices still run Zapitch, without that fallback. Debug builds keep them, for tests on Intel emulators.
androidComponents {
    onVariants(selector().withBuildType("release")) { variant ->
        variant.packaging.jniLibs.excludes
            .addAll("lib/x86/libffmpegJNI.so", "lib/x86_64/libffmpegJNI.so")
    }
}

kotlin {
    compilerOptions {
        allWarningsAsErrors.set(true)
    }
}

dependencies {
    implementation(projects.core)
    implementation(projects.pairing)
    implementation(projects.presentation)
    implementation(platform(libs.compose.bom))
    implementation(libs.activity.compose)
    implementation(libs.coil.compose)
    implementation(libs.coil.network)
    implementation(libs.compose.foundation)
    implementation(libs.compose.ui)
    implementation(libs.coroutines.android)
    implementation(libs.ktor.client.okhttp)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.lifecycle.viewmodel.compose)
    implementation(libs.lifecycle.viewmodel.navigation3)
    implementation(libs.media3.exoplayer)
    // Built by scripts/build-ffmpeg-decoder.sh, since Google doesn't publish it. Named after the Media3 version it
    // must match, so changing Media3 without rebuilding it fails here.
    implementation(files("libs/media3-decoder-ffmpeg-${libs.versions.media3.get()}.aar"))
    implementation(libs.media3.dash)
    implementation(libs.media3.hls)
    implementation(libs.media3.ui)
    // What the TV's own controls, the assistant and media keys outside the player screens act on.
    implementation(libs.media3.session)
    implementation(libs.navigation3.runtime)
    implementation(libs.navigation3.ui)
    implementation(libs.sqldelight.android)
    implementation(libs.tv.material)
    implementation(libs.zxing.core)

    androidTestImplementation(platform(libs.compose.bom))
    androidTestImplementation(libs.androidx.test.ext)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.compose.ui.test.junit4)
    androidTestImplementation(libs.coroutines.test)
    debugImplementation(libs.compose.ui.test.manifest)
}
