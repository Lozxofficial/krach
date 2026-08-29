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
