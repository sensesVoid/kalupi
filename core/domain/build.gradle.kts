plugins {
    id("kalupi.kotlin.library")
    alias(libs.plugins.detekt)
}

detekt {
    config.setFrom(files("$rootDir/detekt.yml"))
    buildUponDefaultConfig = true
}

dependencies {
    implementation(projects.core.model)
    implementation(projects.core.common)
}
