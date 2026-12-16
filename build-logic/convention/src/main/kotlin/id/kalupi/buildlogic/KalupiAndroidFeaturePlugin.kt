package id.kalupi.buildlogic

import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.artifacts.VersionCatalogsExtension

class KalupiAndroidFeaturePlugin : Plugin<Project> {
    override fun apply(project: Project) {
        project.plugins.apply(KalupiAndroidLibraryPlugin::class.java)

        val libs = project.extensions.getByType(VersionCatalogsExtension::class.java).named("libs")
        val version = libs.findVersion("navigation").get().requiredVersion
        project.dependencies.add("implementation", "androidx.navigation:navigation-compose:$version")
    }
}
