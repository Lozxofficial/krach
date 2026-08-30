import com.android.build.api.dsl.ApplicationExtension
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.dsl.KotlinAndroidProjectExtension

// Every plugin here is applied imperatively rather than through a `plugins {}` block. They are all
// on the classpath already - the Android Gradle Plugin from the root buildscript and the rest from
// the root `plugins {}` block - and re-requesting one with a version fails when Gradle cannot tell
// which version put it there. Applying by id also fixes the order: the Kotlin Android plugin
// insists the Android plugin is applied first.
apply(plugin = "com.android.application")
apply(plugin = "org.jetbrains.kotlin.android")
apply(plugin = "org.jetbrains.kotlin.plugin.compose")
apply(plugin = "org.jetbrains.compose")

// Single source of truth: see krach.version in gradle.properties.
val appVersion: String = providers.gradleProperty("krach.version").getOrElse("1.0.0")

/** 1.4.2 becomes 10402, so each release sorts above the last, which is all Android asks for. */
fun versionCodeOf(version: String): Int {
    val parts = version.split('.', '-').mapNotNull { it.toIntOrNull() }
    return parts.getOrElse(0) { 1 } * 10_000 + parts.getOrElse(1) { 0 } * 100 + parts.getOrElse(2) { 0 }
}

extensions.configure<ApplicationExtension>("android") {
    namespace = "dev.krach.blocks.android"
    compileSdk = 36

    defaultConfig {
        applicationId = "dev.krach.blocks"
        minSdk = 24
        targetSdk = 36
        versionCode = versionCodeOf(appVersion)
        versionName = appVersion
    }

    buildTypes {
        getByName("release") {
            isMinifyEnabled = false
            // Debug-signed so `assembleRelease` produces an installable APK out of the box.
            // Swap in a real keystore before publishing anywhere.
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    packaging {
        resources.excludes += setOf("/META-INF/{AL2.0,LGPL2.1}", "/META-INF/DEPENDENCIES")
    }
}

extensions.configure<KotlinAndroidProjectExtension>("kotlin") {
    compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
}

dependencies {
    add("implementation", project(":ui"))
    add("implementation", libs.androidx.activity.compose)
    add("implementation", libs.androidx.core.ktx)
    add("implementation", libs.androidx.lifecycle.runtime.ktx)
    add("implementation", libs.compose.material3)
    add("implementation", libs.compose.ui)
}
