plugins {
    id("kalupi.android.library")
}

android {
    namespace = "id.kalupi.security"
}

dependencies {
    implementation(projects.core.common)
    implementation("androidx.security:security-crypto:1.1.0")
    implementation("androidx.annotation:annotation:1.0.0")
}