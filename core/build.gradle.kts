import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.kotlinSerialization)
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
                implementation(libs.kotlinx.coroutines.core)
                api(libs.kotlinx.serialization.json)
            }
        }
        val commonTest by getting {
            dependencies {
                implementation(kotlin("test"))
                implementation(libs.kotlinx.coroutines.test)
            }
        }

        // Shared by the desktop (JVM) and Android targets: both can use java.io / java.nio.
        val jvmCommonMain by creating { dependsOn(commonMain) }

        val desktopMain by getting { dependsOn(jvmCommonMain) }

        val desktopTest by getting {
            dependencies {
                // Used by GeneratedKotlinTest to compile and run the Kotlin the editor emits.
                implementation(libs.kotlin.compiler.embeddable)
            }
        }

        if (androidEnabled) {
            val androidMain by getting { dependsOn(jvmCommonMain) }
        }
    }
}
