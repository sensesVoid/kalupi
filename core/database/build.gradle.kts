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
    // api, not implementation: KalupiDatabase extends RoomDatabase, so Room is part of
    // this module's public surface and every consumer needs it on its compile classpath.
    api(libs.androidx.room.ktx)
    implementation(projects.core.model)
    ksp(libs.androidx.room.compiler)
}
