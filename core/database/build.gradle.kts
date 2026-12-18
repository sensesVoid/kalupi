plugins {
    id("kalupi.android.library")
    alias(libs.plugins.ksp)
}

android {
    namespace = "id.kalupi.database"
    // MigrationTestHelper loads the exported schemas from test assets under Robolectric.
    sourceSets {
        getByName("test").assets.srcDir("$projectDir/schemas")
    }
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
    testImplementation(libs.androidx.room.testing)
}
