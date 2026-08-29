package dev.krach.blocks

import dev.krach.blocks.codegen.KotlinCodeGen
import dev.krach.blocks.model.BlockTypes
import dev.krach.blocks.model.Fields
import dev.krach.blocks.model.Slots
import dev.krach.blocks.model.Workspace
import dev.krach.blocks.project.InMemoryProjectStore
import dev.krach.blocks.project.ProjectSerialization
import dev.krach.blocks.project.Samples
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ProjectTest {

    @Test
    fun everySampleSurvivesASaveAndLoad() {
        Samples.all().forEach { sample ->
            val restored = ProjectSerialization.decode(ProjectSerialization.encode(sample))
            assertEquals(sample, restored, "\"${sample.name}\" changed on the way through JSON")
        }
    }

    @Test
    fun rubbishIsRejectedWithAReadableMessage() {
        val error = assertFailsWith<IllegalArgumentException> {
            ProjectSerialization.decode("not json at all")
        }
        assertTrue(error.message!!.contains("Krach Blocks project"), error.message!!)
    }

    @Test
    fun projectsFromANewerFormatAreRefused() {
        val json = """{"format":99,"workspace":{"name":"future"}}"""
        val error = assertFailsWith<IllegalArgumentException> { ProjectSerialization.decode(json) }
        assertTrue(error.message!!.contains("newer version"), error.message!!)
    }

    @Test
    fun theStoreListsSavesAndDeletes() {
        val store = InMemoryProjectStore()
        store.save("Hello", ProjectSerialization.encode(Samples.helloBlocks()))
        store.save("FizzBuzz", ProjectSerialization.encode(Samples.fizzBuzz()))

        assertEquals(listOf("FizzBuzz", "Hello"), store.list())
        assertEquals("FizzBuzz", ProjectSerialization.decode(store.load("FizzBuzz")!!).name)

        store.delete("Hello")
        assertEquals(listOf("FizzBuzz"), store.list())
        assertNull(store.load("Hello"))
    }
}

class KotlinCodeGenTest {

    @Test
    fun countersAreTypedAsNumbers() {
        val source = KotlinCodeGen.generate(Samples.fizzBuzz())
        assertTrue(source.contains("var count: Double = 0.0"), source)
    }

    @Test
    fun aWholeNumberLoopBecomesAKotlinRange() {
        val source = KotlinCodeGen.generate(Samples.fizzBuzz())
        assertTrue(Regex("""for \(i\d+ in 1\.\.20\)""").containsMatchIn(source), source)
    }

    @Test
    fun functionsBecomeRealFunctions() {
        val source = KotlinCodeGen.generate(Samples.functions())
        assertTrue(source.contains("fun greet("), source)
        assertTrue(source.contains("fun square("), source)
        assertTrue(source.contains("greet(\"world\")"), source)
    }

    @Test
    fun onlyTheHelpersThatAreNeededAreEmitted() {
        val simple = Workspace(
            name = "simple",
            variables = emptyList(),
            lists = emptyList(),
            scripts = listOf(
                dev.krach.blocks.model.Script(
                    "s", 0.0, 0.0,
                    listOf(
                        dev.krach.blocks.model.Block("b1", BlockTypes.ON_START),
                        dev.krach.blocks.model.Block("b2", BlockTypes.PRINTLN)
                            .withInput(
                                Slots.MESSAGE,
                                dev.krach.blocks.model.Block("b3", BlockTypes.TEXT)
                                    .withField(Fields.VALUE, "hi"),
                            ),
                    ),
                ),
            ),
        )
        val source = KotlinCodeGen.generate(simple)
        assertTrue(source.contains("println(\"hi\")"), source)
        assertTrue(!source.contains("private fun num("), "num() is not needed here:\n$source")
        assertTrue(!source.contains("private fun str("), "str() is not needed here:\n$source")
    }

    @Test
    fun awkwardNamesBecomeValidIdentifiers() {
        val workspace = Workspace(
            name = "names",
            variables = listOf("my score!", "2nd try", "fun"),
            lists = listOf("the list"),
        )
        val source = KotlinCodeGen.generate(workspace)
        assertTrue(source.contains("var myScore:"), source)
        assertTrue(source.contains("var _2ndTry:"), source)
        assertTrue(source.contains("var funValue:"), source)
        assertTrue(source.contains("val theList:"), source)
    }

    @Test
    fun textLiteralsAreEscaped() {
        val workspace = Workspace(
            name = "quotes",
            variables = emptyList(),
            lists = emptyList(),
            scripts = listOf(
                dev.krach.blocks.model.Script(
                    "s", 0.0, 0.0,
                    listOf(
                        dev.krach.blocks.model.Block("b1", BlockTypes.PRINTLN)
                            .withInput(
                                Slots.MESSAGE,
                                dev.krach.blocks.model.Block("b2", BlockTypes.TEXT)
                                    .withField(Fields.VALUE, """say "hi" ${'$'}now\end"""),
                            ),
                    ),
                ),
            ),
        )
        val source = KotlinCodeGen.generate(workspace)
        assertTrue(source.contains("""println("say \"hi\" \${'$'}now\\end")"""), source)
    }

    @Test
    fun anEmptyWorkspaceStillGeneratesAMain() {
        val source = KotlinCodeGen.generate(Workspace(name = "empty", variables = emptyList(), lists = emptyList()))
        assertTrue(source.contains("fun main() {"), source)
    }
}
