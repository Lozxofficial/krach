package dev.krach.blocks.ui

import dev.krach.blocks.codegen.KotlinCodeGen
import dev.krach.blocks.project.Samples
import org.jetbrains.kotlin.cli.common.ExitCode
import org.jetbrains.kotlin.cli.jvm.K2JVMCompiler
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.PrintStream
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * The screen blocks generate Compose, and this proves it compiles.
 *
 * `:core` has no Compose on any classpath - that is the whole point of keeping the interpreter
 * free of it - so the equivalent test there skips the samples that draw a screen and this one
 * picks them up, using the Compose that :ui already depends on.
 */
class GeneratedComposeTest {

    @Test
    fun everyScreenSampleGeneratesComposeThatCompiles() {
        val samples = Samples.all().filter { sample ->
            sample.scripts
                .flatMap { it.blocks }
                .flatMap { it.selfAndDescendants() }
                .any { it.type.startsWith("ui_") }
        }
        assertEquals(true, samples.isNotEmpty(), "no screen samples to check")

        samples.forEach { sample ->
            val source = KotlinCodeGen.generate(sample)
            val workDir = createTempDirectory()
            try {
                val sourceFile = File(workDir, "Screen.kt").apply { writeText(source) }
                val classes = File(workDir, "classes").apply { mkdirs() }
                val log = ByteArrayOutputStream()
                val exitCode = PrintStream(log, true).use { stream ->
                    K2JVMCompiler().exec(
                        stream,
                        "-d", classes.absolutePath,
                        "-classpath", composeClasspath(),
                        // Without this every composable call is rejected: the plugin is what
                        // teaches the compiler what @Composable means.
                        "-Xplugin=${composeCompilerPlugin()}",
                        // kotlinc defaults to JVM target 1.8, and Compose is built for 11 and up.
                        "-jvm-target", "17",
                        "-nowarn",
                        "-Xsuppress-version-warnings",
                        sourceFile.absolutePath,
                    )
                }
                assertEquals(
                    ExitCode.OK,
                    exitCode,
                    "Generated Compose for \"${sample.name}\" did not compile:\n$log\n\n$source",
                )
            } finally {
                workDir.deleteRecursively()
            }
        }
    }

    private fun composeCompilerPlugin(): String =
        System.getProperty("java.class.path")
            .split(File.pathSeparator)
            .first { entry ->
                entry.substringAfterLast(File.separatorChar).startsWith("kotlin-compose-compiler-plugin")
            }

    /** Everything this test runs with, minus the compiler itself. */
    private fun composeClasspath(): String =
        System.getProperty("java.class.path")
            .split(File.pathSeparator)
            .filterNot { it.substringAfterLast(File.separatorChar).startsWith("kotlin-compiler") }
            .joinToString(File.pathSeparator)

    private fun createTempDirectory(): File =
        File.createTempFile("krach-compose", "").let { file ->
            file.delete()
            file.mkdirs()
            file
        }
}
