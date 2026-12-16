plugins {
    `kotlin-dsl`
}

val agpVersion = libs.versions.agp.get()
val kotlinVersion = libs.versions.kotlin.get()

dependencies {
    implementation("com.android.tools.build:gradle:$agpVersion")
    implementation("org.jetbrains.kotlin:kotlin-gradle-plugin:$kotlinVersion")
    implementation("org.jetbrains.kotlin:compose-compiler-gradle-plugin:$kotlinVersion")
}

gradlePlugin {
    plugins {
        register("kalupiKotlinLibrary") {
            id = "kalupi.kotlin.library"
            implementationClass = "id.kalupi.buildlogic.KalupiKotlinLibraryPlugin"
        }
        register("kalupiAndroidLibrary") {
            id = "kalupi.android.library"
            implementationClass = "id.kalupi.buildlogic.KalupiAndroidLibraryPlugin"
        }
        register("kalupiFeature") {
            id = "kalupi.feature"
            implementationClass = "id.kalupi.buildlogic.KalupiAndroidFeaturePlugin"
        }
    }
}
