package id.kalupi.buildlogic

import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.artifacts.VersionCatalogsExtension

class KalupiAndroidFeaturePlugin : Plugin<Project> {
    override fun apply(project: Project) {
        project.plugins.apply(KalupiAndroidLibraryPlugin::class.java)

        val libs = project.extensions.getByType(VersionCatalogsExtension::class.java).named("libs")
        project.dependencies.add("implementation", libs.findLibrary("androidx-navigation-compose").get().get())
        project.dependencies.add("implementation", libs.findLibrary("androidx-compose-material-icons-core").get().get())
    }
}
