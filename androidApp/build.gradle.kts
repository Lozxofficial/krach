import com.android.build.api.dsl.ApplicationExtension
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.dsl.KotlinAndroidProjectExtension

// Applied imperatively (rather than through `plugins {}`) so the Android Gradle Plugin lands on the
// classpath before the Kotlin Android plugin, which requires it.
plugins {
    alias(libs.plugins.kotlinAndroid) apply false
    alias(libs.plugins.composeCompiler) apply false
    alias(libs.plugins.composeMultiplatform) apply false
}

apply(plugin = "com.android.application")
apply(plugin = "org.jetbrains.kotlin.android")
apply(plugin = "org.jetbrains.kotlin.plugin.compose")
apply(plugin = "org.jetbrains.compose")

extensions.configure<ApplicationExtension>("android") {
    namespace = "dev.krach.blocks.android"
    compileSdk = 36

    defaultConfig {
        applicationId = "dev.krach.blocks"
        minSdk = 24
        targetSdk = 36
        versionCode = 1
        versionName = "1.0.0"
    }

    sourceSets.getByName("main") {
        manifest.srcFile("src/main/AndroidManifest.xml")
        kotlin.srcDirs("src/main/kotlin")
        res.srcDirs("src/main/res")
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

val compose = extensions.getByType<org.jetbrains.compose.ComposeExtension>().dependencies

dependencies {
    add("implementation", project(":ui"))
    add("implementation", libs.androidx.activity.compose)
    add("implementation", libs.androidx.core.ktx)
    add("implementation", libs.androidx.lifecycle.runtime.ktx)
    add("implementation", compose.material3)
    add("implementation", compose.ui)
}
