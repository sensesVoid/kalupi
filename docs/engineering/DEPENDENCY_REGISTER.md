# Dependency register — Kalupi Plan 1

Resolved in Task 1 (project skeleton). Versions are pinned in
`gradle/libs.versions.toml`; this file records why each one was chosen and
what it constrains. Controller decisions (preflight rulings R1/R2) override
"latest stable": this machine has JDK 17 only and Gradle 8.11.1 cached, so
the newest *locally satisfiable* stack is pinned instead of upgrading.

| Component | Version | Compatibility constraint |
|---|---|---|
| JDK | 17.0.20 (Temurin) | AGP 8.x requires JDK 17 to run Gradle. |
| Gradle wrapper | 8.11.1 | Minimum for AGP 8.9.1; already in the local wrapper cache. |
| Android Gradle Plugin | 8.9.1 | Needs Gradle 8.11.1+, JDK 17; supports compileSdk 35. |
| Kotlin | 2.0.21 | Compose Compiler plugin ships with Kotlin from 2.0; AGP 8.9.1 is tested against 2.0.21. |
| compileSdk / targetSdk | 35 | Highest platform installed locally (34/35/36 present); AGP 8.9.1 ceiling for this stack. |
| build-tools | 35.0.0 | Must match compileSdk; installed locally. |
| minSdk | 26 | Android 8.0 floor (spec §18 ruling in controller decisions). |
| Compose BOM | 2025.11.01 (kept; no fallback needed) | Ruling R1 fallback was 2024.10.01 if Kotlin 2.0.21 rejected it. A temporary probe composable (`Text` from Material3) in `core:designsystem` compiled with `compileDebugKotlin` under Kotlin 2.0.21 against BOM 2025.11.01, so it is kept. Resolved by the BOM: material3 1.4.0, compose ui/runtime/foundation/animation 1.9.5 (verified in `:app:dependencies`). The probe file was deleted after the check. |
| androidx.core:core-ktx | 1.15.0 | Kotlin-2.0-era AndroidX release; compiled against SDK 35. |
| androidx.activity:activity-compose | 1.9.3 | Older than BOM 2025.11.01 but metadata-compatible with Kotlin 2.0.21; cached locally. |
| androidx.navigation:navigation-compose | 2.8.4 | Kotlin 2.0-era Navigation release; only the `kalupi.feature` plugin consumes it in this plan. |
| androidx.room:room-ktx | 2.6.1 | Last Room line built against Kotlin metadata the 2.0.21 compiler reads. Runtime pinned now; the compiler (KSP, must be `2.0.21-1.0.28` to match Kotlin 2.0.21) is added with the entities in Task 9 — no KSP in Task 1. |
| kotlinx-coroutines-android | 1.9.0 | Pairs with Kotlin 2.0.21; cached locally. |
| JUnit Jupiter | 5.10.2 (+ platform-launcher 1.10.2) | JUnit 5 platform used by every module's unit tests via the convention plugins. |
| Detekt | 1.23.7 | Last 1.x line; its embedded Kotlin parser matches Kotlin 2.0.21. Detekt 1.23.7 has no built-in rule that bans a *type* (`ForbiddenClass` does not exist in 1.23.x): `detekt.yml` therefore registers `ForbiddenImport` for `kotlin.Double`/`kotlin.Float` (and `java.lang` equivalents), and a small source scan bound to the `detekt` task in `core:model`/`core:domain` catches built-in type references that need no import. |
| Hilt | — (none) | Deferred to Plan 2 (ruling R2): no plugin, dependency, or KSP in Plan 1. |
| Robolectric | — (none in Task 1) | Task 9 (ruling R3) runs DAO tests on the JVM; it pins a Robolectric release supporting SDK 35 when it adds its tests. |

SDK location is taken from `ANDROID_HOME` (`C:\Users\geral\Android\Sdk`);
`local.properties` stays git-ignored and machine-local.
