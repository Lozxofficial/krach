package dev.krach.blocks

import dev.krach.blocks.codegen.KotlinCodeGen
import dev.krach.blocks.model.Workspace
import dev.krach.blocks.project.Samples
import dev.krach.blocks.runtime.Interpreter
import dev.krach.blocks.runtime.RecordingIo
import dev.krach.blocks.runtime.RunResult
import kotlinx.coroutines.test.runTest
import org.jetbrains.kotlin.cli.common.ExitCode
import org.jetbrains.kotlin.cli.jvm.K2JVMCompiler
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.PrintStream
import java.util.concurrent.TimeUnit
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The code generator's real test: take each sample program, generate Kotlin from it, compile that
 * Kotlin with the actual Kotlin compiler, run it, and check the output matches what the in-app
 * interpreter produced.
 *
 * Anything less would only prove the generator emits text that looks plausible.
 */
class GeneratedKotlinTest {

    @Test
    fun everySampleGeneratesKotlinThatCompiles() {
        // Samples that draw a screen are compiled by :ui instead - Compose is deliberately absent
        // from :core, so there is nothing here to compile their output against.
        Samples.all().filterNot(::drawsAScreen).forEach { sample ->
            val source = KotlinCodeGen.generate(sample)
            val (exitCode, log) = compile(source, sample.name)
            assertEquals(
                ExitCode.OK,
                exitCode,
                "Generated Kotlin for \"${sample.name}\" did not compile:\n$log\n\n$source",
            )
        }
    }

    @Test
    fun generatedProgramsBehaveLikeTheInterpreter() = runTest {
        // Samples driven by randomness or by questions are excluded: they cannot match run for run.
        val deterministic = listOf(
            Samples.helloBlocks(),
            Samples.fizzBuzz(),
            Samples.shoppingList(),
            Samples.functions(),
        )
        deterministic.forEach { sample ->
            val io = RecordingIo()
            val result = Interpreter(sample, io, random = Random(1)).run()
            assertTrue(result is RunResult.Completed, "${sample.name}: $result")

            val actual = compileAndRun(sample)
            assertEquals(io.output.trimEnd('\n'), actual.trimEnd('\n'), "mismatch for \"${sample.name}\"")
        }
    }

    private fun drawsAScreen(sample: Workspace): Boolean =
        sample.scripts
            .flatMap { it.blocks }
            .flatMap { it.selfAndDescendants() }
            .any { it.type.startsWith("ui_") }

    // ------------------------------------------------------------------- plumbing

    private fun compile(source: String, name: String): Pair<ExitCode, String> {
        val workDir = createTempDir("krach-codegen")
        val sourceFile = File(workDir, "Program.kt").apply { writeText(source) }
        val classesDir = File(workDir, "classes").apply { mkdirs() }
        val log = ByteArrayOutputStream()
        val exitCode = PrintStream(log, true).use { stream ->
            K2JVMCompiler().exec(
                stream,
                "-d", classesDir.absolutePath,
                "-classpath", compileClasspath(),
                "-jvm-target", "17", // what the project itself targets
                "-nowarn",
                "-Xsuppress-version-warnings",
                sourceFile.absolutePath,
            )
        }
        lastClassesDir = classesDir
        lastWorkDir = workDir
        if (exitCode != ExitCode.OK) {
            // Keep the failing source around so the assertion message can point at it.
            println("Generated source for \"$name\" is at ${sourceFile.absolutePath}")
        }
        return exitCode to log.toString()
    }

    private fun compileAndRun(sample: Workspace): String {
        val source = KotlinCodeGen.generate(sample)
        val (exitCode, log) = compile(source, sample.name)
        assertEquals(ExitCode.OK, exitCode, "compile failed for \"${sample.name}\":\n$log\n\n$source")

        val javaBinary = File(File(System.getProperty("java.home"), "bin"), "java").absolutePath
        val builder = ProcessBuilder(
            javaBinary,
            "-cp",
            listOf(lastClassesDir!!.absolutePath, compileClasspath()).joinToString(File.pathSeparator),
            "ProgramKt",
        )
        // Some environments make the JVM print a banner on stderr; keep it out of the program output.
        builder.environment().remove("JAVA_TOOL_OPTIONS")
        val process = builder.start()
        process.outputStream.close()
        val errors = StringBuilder()
        val errorReader = Thread { process.errorStream.bufferedReader().forEachLine { errors.appendLine(it) } }
        errorReader.start()
        val output = process.inputStream.bufferedReader().readText()
        // A generated program should finish in well under a second; never wait on it forever.
        if (!process.waitFor(60, TimeUnit.SECONDS)) {
            process.destroyForcibly()
            throw AssertionError("generated program for \"${sample.name}\" did not finish")
        }
        val status = process.exitValue()
        errorReader.join(5_000)
        assertEquals(0, status, "generated program for \"${sample.name}\" exited with $status:\n$errors")
        lastWorkDir?.deleteRecursively()
        return output
    }

    private var lastClassesDir: File? = null
    private var lastWorkDir: File? = null

    private fun createTempDir(prefix: String): File =
        File.createTempFile(prefix, "").let { file ->
            file.delete()
            file.mkdirs()
            file
        }

    /**
     * The libraries generated programs are allowed to use: the standard library, plus Ktor and its
     * companions for the web blocks. The Kotlin compiler's own jar is deliberately left out, so a
     * generated file cannot accidentally lean on something only the test has.
     */
    private fun compileClasspath(): String =
        System.getProperty("java.class.path")
            .split(File.pathSeparator)
            .filter { entry ->
                val name = entry.substringAfterLast(File.separatorChar)
                ALLOWED_LIBRARIES.any { name.startsWith(it) }
            }
            .joinToString(File.pathSeparator)

    private companion object {
        val ALLOWED_LIBRARIES = listOf(
            "kotlin-stdlib",
            "kotlinx-coroutines",
            "kotlinx-serialization",
            "kotlinx-io",
            "ktor-",
            "annotations-",
            "slf4j",
        )
    }
}
