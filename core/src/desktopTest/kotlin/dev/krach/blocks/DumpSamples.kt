package dev.krach.blocks

import dev.krach.blocks.codegen.KotlinCodeGen
import dev.krach.blocks.model.Catalog
import dev.krach.blocks.model.Category
import dev.krach.blocks.model.Part
import dev.krach.blocks.model.Shape
import dev.krach.blocks.model.Workspace
import dev.krach.blocks.project.Samples
import java.io.File
import kotlin.test.Test

/**
 * Not assertions: these regenerate the readable artefacts that ship with the repository, so the
 * block reference and the sample output can never drift away from the code.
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

    @Test
    fun writeBlockReference() {
        val docs = File("../docs").apply { mkdirs() }
        File(docs, "BLOCKS.md").writeText(buildBlockReference())
    }

    private fun buildBlockReference(): String {
        val workspace = Workspace(name = "reference")
        return buildString {
            appendLine("# Block reference")
            appendLine()
            appendLine(
                "Every block Krach Blocks knows about, generated from the catalog by " +
                    "`DumpSamples.writeBlockReference`.",
            )
            appendLine()
            appendLine("Shapes:")
            appendLine()
            appendLine("| Shape | Means |")
            appendLine("| --- | --- |")
            appendLine("| hat | Starts a script. Nothing can go above it. |")
            appendLine("| stack | An ordinary instruction. Blocks snap above and below. |")
            appendLine("| cap | Ends a sequence - nothing can follow it. |")
            appendLine("| value | A rounded reporter. Drop it into a slot to use what it produces. |")
            appendLine("| condition | A hexagon. Only fits the hexagonal slots of `if`, `while` and friends. |")
            appendLine()

            Category.entries.forEach { category ->
                val specs = Catalog.byCategory[category].orEmpty()
                if (specs.isEmpty()) return@forEach
                appendLine("## ${category.title}")
                appendLine()
                appendLine("| Block | Shape | Notes |")
                appendLine("| --- | --- | --- |")
                specs.forEach { spec ->
                    val label = describe(spec.partsFor(spec.instantiate(), workspace))
                    appendLine("| `$label` | ${shapeName(spec.shape)} | ${spec.help} |")
                }
                appendLine()
            }

            appendLine("## How values behave")
            appendLine()
            appendLine("- Numbers are doubles, and print without a trailing `.0`: `4`, not `4.0`.")
            appendLine("- Lists are 1-based. Item 1 is the first one.")
            appendLine("- Anything converts to anything: text that looks like a number compares as a")
            appendLine("  number, and a number dropped into a text slot prints as text.")
            appendLine("- Reading an item past the end of a list gives empty text rather than an error.")
            appendLine("- `stop program` ends everything; `return` ends the function it is in.")
        }
    }

    private fun shapeName(shape: Shape): String = when (shape) {
        Shape.HAT -> "hat"
        Shape.STACK -> "stack"
        Shape.CAP -> "cap"
        Shape.VALUE -> "value"
        Shape.BOOLEAN -> "condition"
    }

    private fun describe(parts: List<Part>): String = parts.joinToString(" ") { part ->
        when (part) {
            is Part.Label -> part.text
            is Part.Field -> "[${part.default.ifEmpty { part.name }}]"
            is Part.Slot -> "(${part.default.ifEmpty { part.name }})"
            is Part.Body -> "{ ${part.name} }"
        }
    }.replace("|", "\\|")
}
