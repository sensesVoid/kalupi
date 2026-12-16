package id.kalupi.buildlogic

import com.android.build.api.dsl.LibraryExtension
import org.gradle.api.JavaVersion
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.artifacts.VersionCatalogsExtension
import org.gradle.kotlin.dsl.configure
import org.gradle.api.tasks.testing.Test
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.dsl.KotlinAndroidProjectExtension

class KalupiAndroidLibraryPlugin : Plugin<Project> {
    override fun apply(project: Project) {
        project.pluginManager.apply("com.android.library")
        project.pluginManager.apply("org.jetbrains.kotlin.android")
        project.pluginManager.apply("org.jetbrains.kotlin.plugin.compose")

        project.extensions.configure<KotlinAndroidProjectExtension> {
            compilerOptions {
                jvmTarget.set(JvmTarget.JVM_17)
            }
        }

        project.extensions.configure<LibraryExtension> {
            compileSdk = 35
            buildToolsVersion = "35.0.0"
            defaultConfig {
                minSdk = 26
            }
            compileOptions {
                sourceCompatibility = JavaVersion.VERSION_17
                targetCompatibility = JavaVersion.VERSION_17
            }
            buildFeatures {
                compose = true
            }
            testOptions {
                unitTests {
                    // Robolectric DAO tests (Task 9, ruling R3) run on the JVM and need resources.
                    isIncludeAndroidResources = true
                }
            }
        }

        val libs = project.extensions.getByType(VersionCatalogsExtension::class.java).named("libs")
        fun notation(alias: String, versionKey: String? = null): String {
            val module = libs.findLibrary(alias).get().get().module
            if (versionKey == null) return "${module.group}:${module.name}"
            val version = libs.findVersion(versionKey).get().requiredVersion
            return "${module.group}:${module.name}:$version"
        }

        project.dependencies.add("implementation", notation("androidx-core-ktx", "coreKtx"))
        project.dependencies.add(
            "implementation",
            project.dependencies.platform(notation("androidx-compose-bom", "composeBom")),
        )
        project.dependencies.add("implementation", notation("androidx-compose-material3"))
        project.dependencies.add("implementation", notation("androidx-compose-ui"))
        project.dependencies.add("testImplementation", notation("junit-jupiter", "junit"))
        project.dependencies.add("testRuntimeOnly", notation("junit-platform-launcher", "junitPlatform"))

        project.tasks.withType(Test::class.java).configureEach {
            useJUnitPlatform()
            jvmArgs(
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

        project.dependencies.add(
            "testImplementation",
            notation("robolectric", "robolectric"),
        )
        project.dependencies.add(
            "testImplementation",
            notation("junit-vintage-engine", "junit"),
        )
    }
}