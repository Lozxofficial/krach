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

        // And a passing run should say how many tests passed. A green build only means nothing
        // failed: a test class that was never discovered looks exactly the same from the outside,
        // which is a bad way to find out that a check you were relying on has not been running.
        val taskPath = path
        addTestListener(object : TestListener {
            override fun beforeSuite(suite: TestDescriptor) = Unit
            override fun beforeTest(test: TestDescriptor) = Unit
            override fun afterTest(test: TestDescriptor, result: TestResult) = Unit
            override fun afterSuite(suite: TestDescriptor, result: TestResult) {
                // The root suite, once per test task, rather than one line per class.
                if (suite.parent != null) return
                logger.lifecycle(
                    "$taskPath: ${result.testCount} tests, ${result.successfulTestCount} passed, " +
                        "${result.failedTestCount} failed, ${result.skippedTestCount} skipped",
                )
            }
        })
    }
}
