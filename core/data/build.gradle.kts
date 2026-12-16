plugins {
    id("kalupi.android.library")
}

android {
    namespace = "id.kalupi.data"
    testOptions {
        unitTests.all {
            // Robolectric on JDK 17 needs these opens (robolectric.org getting-started).
            it.jvmArgs(
                "--add-opens=java.base/java.lang=ALL-UNNAMED",
                "--add-opens=java.base/java.util=ALL-UNNAMED",
                "--add-opens=java.base/java.io=ALL-UNNAMED",
                "--add-opens=java.base/java.net=ALL-UNNAMED",
                "--add-opens=java.base/java.security=ALL-UNNAMED",
                "--add-opens=java.base/jdk.internal.access=ALL-UNNAMED",
                "--add-opens=java.desktop/java.awt.font=ALL-UNNAMED",
                "--add-opens=jdk.compiler/com.sun.tools.javac.api=ALL-UNNAMED",
            )
        }
    }
}

dependencies {
    implementation(libs.kotlinx.coroutines.android)
    implementation(projects.core.database)
    implementation(projects.core.domain)
    implementation(projects.core.model)
    // Repository tests run the real Room database on the JVM (ruling R3, as in :core:database).
    testImplementation(libs.androidx.room.ktx)
    testImplementation(libs.robolectric)
    testImplementation(libs.junit.vintage.engine)
}
