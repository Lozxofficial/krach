buildscript {
    val androidEnabled = gradle.extra["krach.androidEnabled"] as Boolean
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
    dependencies {
        // Applied by hand (rather than through the `plugins {}` block) so that the Android Gradle
        // Plugin is not even resolved on machines without an Android SDK.
        if (androidEnabled) {
            classpath("com.android.tools.build:gradle:${property("krach.agpVersion")}")
        }
    }
}

plugins {
    alias(libs.plugins.kotlinMultiplatform) apply false
    alias(libs.plugins.kotlinSerialization) apply false
    alias(libs.plugins.composeCompiler) apply false
    alias(libs.plugins.composeMultiplatform) apply false
}

val androidEnabled = gradle.extra["krach.androidEnabled"] as Boolean
extra["krach.androidEnabled"] = androidEnabled

subprojects {
    // A failing test should say why in the build log. Without this the assertion message - which
    // for the code generator tests carries the compiler output - only reaches the HTML report.
    tasks.withType<Test>().configureEach {
        testLogging {
            events("failed")
            exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
            showStackTraces = false
        }
    }
}
