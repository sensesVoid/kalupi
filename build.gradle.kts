plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.compose.compiler) apply false
    alias(libs.plugins.detekt) apply false
}

// Money is Long centavos: detekt 1.23.7 has no rule banning a type, and ForbiddenImport
// cannot see Kotlin's built-in Double/Float (they need no import), so this scan — bound
// to detekt below — is what actually fails the build in the two money modules.
subprojects {
    if (path == ":core:model" || path == ":core:domain") {
        val verifyNoFloatingPointTypes = tasks.register("verifyNoFloatingPointTypes") {
            group = "verification"
            description = "Fails if Double/Float appears in this money module."
            doLast {
                val pattern = Regex("""(?<![A-Za-z0-9_])(Double|Float|toDouble|toFloat)(?![A-Za-z0-9_])""")
                val offenders = project.fileTree(projectDir.resolve("src")) { include("**/*.kt") }
                    .flatMap { file ->
                        val text = file.readText()
                            .replace(Regex("""/\*[\s\S]*?\*/"""), "")
                            .replace(Regex("""//[^\n]*"""), "")
                        pattern.findAll(text).map { "${file.path}: ${it.value}" }.toList()
                    }
                // shortcut: string literals mentioning Double/Float also fail; revisit only if a legit string needs one.
                check(offenders.isEmpty()) {
                    "Double/Float forbidden in money modules:\n${offenders.joinToString("\n")}"
                }
            }
        }
        tasks.matching { it.name == "detekt" }.configureEach { dependsOn(verifyNoFloatingPointTypes) }
    }
}
