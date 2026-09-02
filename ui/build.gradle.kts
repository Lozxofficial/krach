import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.composeCompiler)
    alias(libs.plugins.composeMultiplatform)
}

val androidEnabled = rootProject.extra["krach.androidEnabled"] as Boolean

// Must be applied before `androidTarget()` below, which requires the Android plugin.
if (androidEnabled) {
    apply(from = "android-library.gradle")
}

kotlin {
    jvm("desktop") {
        compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
    }

    if (androidEnabled) {
        androidTarget {
            compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
        }
    }

    applyDefaultHierarchyTemplate()

    sourceSets {
        val commonMain by getting {
            dependencies {
                api(project(":core"))
                implementation(libs.compose.runtime)
                implementation(libs.compose.foundation)
                implementation(libs.compose.material3)
                implementation(libs.compose.ui)
                implementation(libs.kotlinx.coroutines.core)
            }
        }
        val desktopMain by getting {
            dependencies {
                implementation(compose.desktop.currentOs)
                implementation(libs.kotlinx.coroutines.swing)
            }
        }
        val desktopTest by getting {
            dependencies {
                implementation(kotlin("test"))
                // GeneratedComposeTest compiles the Compose the code generator emits. It lives
                // here rather than in :core because this is the module that actually has Compose.
                implementation(libs.kotlin.compiler.embeddable)
                // @Composable code cannot be compiled without the Compose compiler plugin.
                implementation(libs.kotlin.compose.compiler.embeddable)
            }
        }
        if (androidEnabled) {
            val androidMain by getting {
                dependencies {
                    implementation(libs.androidx.activity.compose)
                }
            }
        }
    }
}
