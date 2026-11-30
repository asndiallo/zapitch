plugins {
    id("org.jlleitschuh.gradle.ktlint")
}

ktlint {
    version.set("1.8.0")
    filter {
        exclude { it.file.path.contains("/build/") }
    }
}
