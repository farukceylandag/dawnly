import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
}

kotlin {
    // Shared logic only: everything lives in commonMain so that an iOS target can be added later.
    jvm {
        compilerOptions {
            jvmTarget = JvmTarget.JVM_17
        }
    }

    compilerOptions {
        allWarningsAsErrors = true
    }

    sourceSets {
        commonTest.dependencies {
            implementation(kotlin("test"))
        }
    }
}
