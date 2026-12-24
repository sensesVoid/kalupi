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
        // Robolectric Compose render tests (empty states): junit4 rule on the test classpath,
        // its ComponentActivity manifest merged into the debug variant for createComposeRule.
        project.dependencies.add("testImplementation", libs.findLibrary("androidx-compose-ui-test-junit4").get().get())
        project.dependencies.add("debugImplementation", libs.findLibrary("androidx-compose-ui-test-manifest").get().get())
        // Unit tests run release variants too, whose manifest does not merge the debug-only
        // activity above; the testImplementation copy puts it in both unit-test manifests.
        project.dependencies.add("testImplementation", libs.findLibrary("androidx-compose-ui-test-manifest").get().get())
    }
}
