plugins {
    id("kalupi.android.library")
    alias(libs.plugins.ksp)
}

android {
    namespace = "id.kalupi.database"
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

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    implementation(libs.androidx.room.ktx)
    implementation(projects.core.model)
    ksp(libs.androidx.room.compiler)
    // Robolectric's runner is JUnit 4; the vintage engine runs it on the JUnit Platform
    // the convention plugin already configures. Assertions stay Jupiter (controller rule 10).
    testImplementation(libs.robolectric)
    testImplementation(libs.junit.vintage.engine)
}
