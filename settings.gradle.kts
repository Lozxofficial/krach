rootProject.name = "krach"

/**
 * The Android parts of the build are only wired in when an Android SDK is actually available.
 *
 * This keeps `./gradlew :desktopApp:run` (and CI that only builds the desktop app) working on a
 * machine that has never seen the Android SDK, while a developer with Android Studio or
 * `ANDROID_HOME` set gets the full multiplatform build with no extra configuration.
 */
val androidSdkDir: String? = sequenceOf(
    System.getenv("ANDROID_HOME"),
    System.getenv("ANDROID_SDK_ROOT"),
    file("local.properties")
        .takeIf { it.isFile }
        ?.readLines()
        ?.firstOrNull { it.trimStart().startsWith("sdk.dir") }
        ?.substringAfter('=')
        ?.trim()
        ?.replace("\\:", ":")
        ?.replace("\\\\", "\\"),
).filterNotNull().firstOrNull { it.isNotBlank() && File(it).isDirectory }

val androidEnabled = androidSdkDir != null
gradle.extra["krach.androidEnabled"] = androidEnabled

pluginManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositories {
        // Compose Multiplatform pulls androidx artifacts even for the desktop target, so Google's
        // Maven is needed for :ui regardless of whether the Android target is enabled. The content
        // filter keeps every other dependency (and the whole of :core) on Maven Central.
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
    }
}

include(":core")
include(":ui")
include(":desktopApp")
if (androidEnabled) {
    include(":androidApp")
} else {
    gradle.rootProject {
        logger.lifecycle(
            "krach: no Android SDK found (set ANDROID_HOME or sdk.dir in local.properties) - " +
                "building desktop targets only.",
        )
    }
}
