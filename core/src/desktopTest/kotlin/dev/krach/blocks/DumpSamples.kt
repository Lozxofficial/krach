package dev.krach.blocks

import dev.krach.blocks.codegen.KotlinCodeGen
import dev.krach.blocks.project.Samples
import java.io.File
import kotlin.test.Test

/**
 * Writes the Kotlin generated from every sample into `core/build/generated-samples/`, so the output
 * can be read by a human rather than only asserted on.
 */
class DumpSamples {
    @Test
    fun writeGeneratedSamples() {
        val target = File("build/generated-samples").apply { mkdirs() }
        Samples.all().forEach { sample ->
            File(target, sample.name.replace(' ', '_').replace(",", "") + ".kt")
                .writeText(KotlinCodeGen.generate(sample))
        }
    }
}
