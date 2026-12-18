plugins {
    id("kalupi.android.library")
    alias(libs.plugins.ksp)
}

android {
    namespace = "id.kalupi.security"

    sourceSets {
        getByName("test").assets.srcDir("$projectDir/schemas")
    }
}

dependencies {
    implementation(projects.core.common)
    implementation("androidx.security:security-crypto:1.1.0")
    implementation("androidx.annotation:annotation:1.0.0") // for MasterKey
}