plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.multiplatform) apply false
}

val ktlint: Configuration = configurations.create("ktlint")

dependencies {
    ktlint(libs.ktlint) {
        attributes { attribute(Bundling.BUNDLING_ATTRIBUTE, objects.named(Bundling.EXTERNAL)) }
    }
}

val kotlinSources = listOf("**/src/**/*.kt", "**.kts", "!**/build/**")

fun ktlintTask(
    name: String,
    vararg options: String,
) = tasks.register<JavaExec>(name) {
    classpath = ktlint
    mainClass = "com.pinterest.ktlint.Main"
    jvmArgs("--add-opens=java.base/java.lang=ALL-UNNAMED")
    args(options.toList() + kotlinSources)
}

ktlintTask("ktlintCheck")
ktlintTask("ktlintFormat", "--format")

// The shared module must build for iOS one day, so it may not reach for Java or Android.
val checkSharedIsPure =
    tasks.register("checkSharedIsPure") {
        val sources = fileTree("core/src/commonMain")
        inputs.files(sources)
        doLast {
            val offending =
                sources.files.filter { file ->
                    file.readLines().any { it.startsWith("import java") || it.startsWith("import android") }
                }
            check(offending.isEmpty()) { "Platform imports in the shared module: $offending" }
        }
    }

tasks.register("verify") {
    group = "verification"
    description = "Everything that must pass before a change is done."
    dependsOn("ktlintCheck", checkSharedIsPure, ":core:jvmTest", ":app:lintDebug", ":app:assembleDebug")
}
