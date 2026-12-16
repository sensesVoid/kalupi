plugins {
    id("kalupi.android.library")
}

android {
    namespace = "id.kalupi.data"
}

dependencies {
    implementation(libs.kotlinx.coroutines.android)
    implementation(projects.core.database)
    implementation(projects.core.domain)
    implementation(projects.core.model)
}
