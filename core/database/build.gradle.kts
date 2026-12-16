plugins {
    id("kalupi.android.library")
    alias(libs.plugins.ksp)
}

android {
    namespace = "id.kalupi.database"
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    implementation(libs.androidx.room.ktx)
    implementation(projects.core.model)
    ksp(libs.androidx.room.compiler)
}
