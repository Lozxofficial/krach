package dev.krach.blocks.model

import kotlinx.serialization.Serializable
import kotlin.random.Random

/**
 * A single block in a program.
 *
 * Blocks are immutable; every edit produces a new tree. That keeps undo/redo, autosave and Compose
 * recomposition honest, and makes the whole editor testable without a UI.
 *
 * @param type the [BlockSpec] this block is an instance of.
 * @param fields literal values typed straight into the block (numbers, text, dropdown choices).
 * @param inputs expression blocks plugged into a slot. A slot with no entry here renders its
 *   [fields] literal instead.
 * @param bodies the statement sequences held by a C-shaped block's mouths.
 */
@Serializable
data class Block(
    val id: String,
    val type: String,
    val fields: Map<String, String> = emptyMap(),
    val inputs: Map<String, Block> = emptyMap(),
    val bodies: Map<String, List<Block>> = emptyMap(),
) {
    fun field(name: String, fallback: String = ""): String = fields[name] ?: fallback

    fun withField(name: String, value: String): Block = copy(fields = fields + (name to value))

    fun withInput(name: String, child: Block?): Block =
        if (child == null) copy(inputs = inputs - name) else copy(inputs = inputs + (name to child))

    fun withBody(name: String, blocks: List<Block>): Block = copy(bodies = bodies + (name to blocks))

    fun body(name: String): List<Block> = bodies[name] ?: emptyList()

    /** This block and every block nested inside it, in no particular order. */
    fun selfAndDescendants(): List<Block> = buildList {
        add(this@Block)
        inputs.values.forEach { addAll(it.selfAndDescendants()) }
        bodies.values.forEach { body -> body.forEach { addAll(it.selfAndDescendants()) } }
    }

    /** A deep copy with fresh ids, for duplicating a block or pulling one out of the palette. */
    fun freshIds(): Block = copy(
        id = newBlockId(),
        inputs = inputs.mapValues { (_, v) -> v.freshIds() },
        bodies = bodies.mapValues { (_, v) -> v.map { it.freshIds() } },
    )
}

/** A free-floating stack of blocks, positioned on the workspace canvas. */
@Serializable
data class Script(
    val id: String,
    val x: Double,
    val y: Double,
    val blocks: List<Block>,
)

/** A whole program: the scripts on the canvas plus the variables and lists they can talk about. */
@Serializable
data class Workspace(
    val name: String = "Untitled",
    val scripts: List<Script> = emptyList(),
    val variables: List<String> = listOf("count"),
    val lists: List<String> = listOf("items"),
) {
    fun script(id: String): Script? = scripts.firstOrNull { it.id == id }

    fun findBlock(id: String): Block? =
        scripts.asSequence()
            .flatMap { it.blocks.asSequence() }
            .flatMap { it.selfAndDescendants().asSequence() }
            .firstOrNull { it.id == id }

    /** Names of every function defined on the canvas, in canvas order. */
    fun functionNames(): List<String> = scripts.mapNotNull { script ->
        script.blocks.firstOrNull()
            ?.takeIf { it.type == BlockTypes.FUN_DEF }
            ?.field(Fields.NAME)
            ?.takeIf { it.isNotBlank() }
    }

    /** Parameter names declared by [functionName], parsed from its comma-separated params field. */
    fun functionParams(functionName: String): List<String> {
        val def = scripts.firstNotNullOfOrNull { script ->
            script.blocks.firstOrNull()
                ?.takeIf { it.type == BlockTypes.FUN_DEF && it.field(Fields.NAME) == functionName }
        } ?: return emptyList()
        return parseParams(def.field(Fields.PARAMS))
    }

    companion object {
        fun parseParams(raw: String): List<String> =
            raw.split(',').map { it.trim() }.filter { it.isNotEmpty() }
    }
}

private var idCounter = 0

/** Ids only have to be unique within a workspace; they are never shown to the user. */
fun newBlockId(prefix: String = "b"): String {
    idCounter += 1
    return "$prefix${idCounter.toString(36)}_${Random.nextInt(0, 1 shl 24).toString(36)}"
}
