package id.kalupi.buildlogic

import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.artifacts.VersionCatalogsExtension
import org.gradle.kotlin.dsl.configure
import org.gradle.api.tasks.testing.Test
import org.jetbrains.kotlin.gradle.dsl.KotlinJvmProjectExtension

class KalupiKotlinLibraryPlugin : Plugin<Project> {
    override fun apply(project: Project) {
        project.pluginManager.apply("org.jetbrains.kotlin.jvm")

        project.extensions.configure<KotlinJvmProjectExtension> {
            jvmToolchain(17)
        }

        val libs = project.extensions.getByType(VersionCatalogsExtension::class.java).named("libs")
        fun notation(alias: String, versionKey: String): String {
            val module = libs.findLibrary(alias).get().get().module
            val version = libs.findVersion(versionKey).get().requiredVersion
            return "${module.group}:${module.name}:$version"
        }

        project.dependencies.add("testImplementation", notation("junit-jupiter", "junit"))
        project.dependencies.add("testRuntimeOnly", notation("junit-platform-launcher", "junitPlatform"))

        project.tasks.withType(Test::class.java).configureEach {
            useJUnitPlatform()
        }
    }
}
