plugins {
    alias(libs.plugins.android.application)
}

android {
    namespace = "app.dawnly"
    compileSdk = 37

    defaultConfig {
        applicationId = "app.dawnly"
        minSdk = 31
        targetSdk = 37
        versionCode = 2
        versionName = "0.1.0"
    }

    // The owner's key is named in ~/.gradle/gradle.properties. Without it the release APK is unsigned.
    val keyFile = providers.gradleProperty("dawnly.keyFile").orNull
    if (keyFile != null) {
        signingConfigs.create("release") {
            storeFile = file(keyFile)
            storePassword = providers.gradleProperty("dawnly.keyPassword").get()
            keyAlias = "dawnly"
            keyPassword = providers.gradleProperty("dawnly.keyPassword").get()
        }
        buildTypes.getByName("release").signingConfig = signingConfigs.getByName("release")
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    lint {
        abortOnError = true
        warningsAsErrors = true
        // A release upstream must not break an unchanged build.
        disable += setOf("GradleDependency", "NewerVersionAvailable", "AndroidGradlePluginVersion")
    }
}

kotlin {
    compilerOptions {
        allWarningsAsErrors = true
    }
}

dependencies {
    implementation(project(":core"))
}
