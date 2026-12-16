plugins {
    id("kalupi.android.library")
}

android {
    namespace = "id.kalupi.database"
}

dependencies {
    implementation(libs.androidx.room.ktx)
    implementation(projects.core.model)
}
