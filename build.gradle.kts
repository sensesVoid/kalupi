plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.compose.compiler) apply false
    alias(libs.plugins.detekt) apply false
    alias(libs.plugins.ksp) apply false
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
                // Words catch the type or a conversion. Literals catch a Double/Float that never
                // names its type: 1.0, 1e5 and 1f are floating point in Kotlin with no other spelling.
                val banned = listOf(
                    Regex("""(?<![A-Za-z0-9_])(Double|Float|toDouble|toFloat)(?![A-Za-z0-9_])"""),
                    Regex("""(?<![A-Za-z0-9])\d[\d_]*\.\d"""),
                    Regex("""(?<![A-Za-z0-9])\d[\d_]*[eE][+-]?\d+"""),
                    Regex("""(?<![A-Za-z0-9])\d[\d_]*[fF](?![A-Za-z0-9_])"""),
                )
                // Production sources only: the invariant protects the shipped money model, and a
                // test that proves "1,240.50" parses must be able to write that string.
                val offenders = project.fileTree(projectDir.resolve("src/main")) { include("**/*.kt") }
                    .flatMap { file ->
                        val code = file.readText()
                            .replace(Regex("""/\*[\s\S]*?\*/""")) { it.value.replace(Regex("[^\n]"), " ") }
                        code.lineSequence().withIndex().flatMap { (index, line) ->
                            val text = line.substringBefore("//")
                            banned.mapNotNull { rule ->
                                rule.find(text)?.let { "${file.path}:${index + 1}: ${it.value}" }
                            }
                        }.toList()
                    }
                // shortcut: a string literal containing "//" hides the rest of its line from this scan;
                // so does a legit string that looks like a number. Both are visible in review.
                check(offenders.isEmpty()) {
                    "Double/Float forbidden in money modules:\n${offenders.joinToString("\n")}"
                }
            }
        }
        tasks.matching { it.name == "detekt" }.configureEach { dependsOn(verifyNoFloatingPointTypes) }
    }
}
