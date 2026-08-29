import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.composeCompiler)
    alias(libs.plugins.composeMultiplatform)
}

kotlin {
    jvm {
        compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
    }
    sourceSets {
        val jvmMain by getting {
            dependencies {
                implementation(project(":ui"))
                implementation(compose.desktop.currentOs)
                implementation(libs.kotlinx.coroutines.swing)
            }
        }
    }
}

compose.desktop {
    application {
        mainClass = "dev.krach.blocks.desktop.MainKt"

        nativeDistributions {
            targetFormats(TargetFormat.Dmg, TargetFormat.Msi, TargetFormat.Deb)
            packageName = "KrachBlocks"
            packageVersion = "1.0.0"
            description = "Krach Blocks - block coding that compiles to Kotlin"
            copyright = "Krach Blocks contributors"
            vendor = "Krach"

            // Needed at runtime by the JSON/serialization and file-dialog paths of a jlink'd image.
            modules("java.instrument", "jdk.unsupported", "java.prefs", "java.naming")

            linux {
                packageName = "krach-blocks"
                debMaintainer = "krach@example.com"
                menuGroup = "Development"
                appCategory = "Development"
                iconFile.set(rootProject.file("packaging/icons/icon.png"))
            }
            windows {
                menuGroup = "Krach Blocks"
                perUserInstall = true
                dirChooser = true
                shortcut = true
                // Stable identity so upgrades replace the previous install instead of stacking.
                upgradeUuid = "6f0a2f1e-7a4c-4a0c-9b6a-8a3f1c5d2e11"
                iconFile.set(rootProject.file("packaging/icons/icon.ico"))
            }
            macOS {
                bundleID = "dev.krach.blocks"
                dockName = "Krach Blocks"
                iconFile.set(rootProject.file("packaging/icons/icon.icns"))
            }
        }

        buildTypes.release.proguard {
            // Compose + reflection-free serialization survive fine without shrinking; keeping it off
            // avoids a class of "works in dev, broken in the installer" bugs.
            isEnabled.set(false)
        }
    }
}
