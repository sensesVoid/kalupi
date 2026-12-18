plugins {
    id("kalupi.feature")
}

android {
    namespace = "id.kalupi.settings"
}

dependencies {
    implementation(projects.core.common)
    implementation(projects.core.model)
    implementation(projects.core.domain)
    implementation(projects.core.data)
    implementation(projects.core.designsystem)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    testImplementation(libs.junit.jupiter)
    testImplementation(libs.junit.platform.launcher)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.robolectric)
    // Test-only: ViewModel tests run against the real in-memory Room database. Production
    // code in a feature never imports core:database (see controller rule 10).
    testImplementation(projects.core.database)
}