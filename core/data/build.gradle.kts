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
    implementation(projects.core.security)
    // Repository tests run the real Room database on the JVM (ruling R3, as in :core:database).
    testImplementation(libs.androidx.room.ktx)
}
