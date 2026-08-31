package dev.krach.blocks.model

/** Palette groupings. The colour travels with the category so every block reads at a glance. */
enum class Category(val title: String, val colorArgb: Long) {
    EVENTS("Events", 0xFFFFBF00),
    CONTROL("Control", 0xFFFFAB19),
    OUTPUT("Output", 0xFF9966FF),
    LOGIC("Logic", 0xFF4CBFE6),
    MATH("Math", 0xFF59C059),
    TEXT("Text", 0xFFFF6680),
    VARIABLES("Variables", 0xFFFF8C1A),
    LISTS("Lists", 0xFFE0561A),
    FUNCTIONS("Functions", 0xFFCF63CF),
    WEB("Web", 0xFF16A3A3),
    SERVER("Server", 0xFF6C7AE0),
    SCREEN("Screen", 0xFF7C4DFF),
}

/** How a block is drawn, and therefore where it is allowed to be dropped. */
enum class Shape {
    /** Starts a script; no notch on top. */
    HAT,

    /** An ordinary statement: notch above, nub below. */
    STACK,

    /** A statement that ends a sequence (`break`, `return`): notch above, nothing below. */
    CAP,

    /** A rounded reporter that produces a value. */
    VALUE,

    /** A hexagonal reporter that produces a condition. */
    BOOLEAN,
    ;

    val isStatement: Boolean get() = this == HAT || this == STACK || this == CAP
    val isExpression: Boolean get() = this == VALUE || this == BOOLEAN
}

/** The kind of value a slot wants. Used for slot shape and for code generation, never enforced. */
enum class SlotType { ANY, NUMBER, TEXT, BOOLEAN, LIST }

enum class FieldKind {
    TEXT,
    NUMBER,

    /** Dropdown over [Workspace.variables], with an inline "New variable..." entry. */
    VARIABLE,

    /** Dropdown over [Workspace.lists]. */
    LIST_NAME,

    /** Dropdown over [Workspace.functionNames]. */
    FUNCTION_NAME,

    /** Dropdown over a fixed set of choices carried by the part itself. */
    CHOICE,
}

/** One visual element in a block's label line. */
sealed interface Part {
    data class Label(val text: String) : Part

    /** A hole another block can be dropped into, with an editable literal as its default. */
    data class Slot(
        val name: String,
        val type: SlotType = SlotType.ANY,
        val default: String = "",
        /** False for slots that only accept a block (a condition, say), so no literal is offered. */
        val editable: Boolean = true,
    ) : Part

    data class Field(
        val name: String,
        val kind: FieldKind,
        val default: String = "",
        val choices: List<String> = emptyList(),
    ) : Part

    /** A mouth holding a sequence of statements. */
    data class Body(val name: String) : Part
}

/**
 * The definition of a block type: how it looks, what it holds, and what it means.
 *
 * [dynamicParts] exists for blocks whose shape depends on the program - a `call` block grows one
 * slot per parameter of the function it targets.
 */
data class BlockSpec(
    val type: String,
    val category: Category,
    val shape: Shape,
    val parts: List<Part>,
    val help: String = "",
    val dynamicParts: ((Block, Workspace) -> List<Part>)? = null,
) {
    fun partsFor(block: Block, workspace: Workspace): List<Part> =
        dynamicParts?.invoke(block, workspace) ?: parts

    /** A fresh instance of this block, with every field seeded from its default. */
    fun instantiate(): Block {
        val defaults = parts.filterIsInstance<Part.Field>().associate { it.name to it.default }
        val slotDefaults = parts.filterIsInstance<Part.Slot>()
            .filter { it.default.isNotEmpty() }
            .associate { it.name to it.default }
        val bodies = parts.filterIsInstance<Part.Body>().associate { it.name to emptyList<Block>() }
        return Block(
            id = newBlockId(),
            type = type,
            fields = defaults + slotDefaults,
            bodies = bodies,
        )
    }
}

/** Field names, shared by the catalog, the interpreter and the code generator. */
object Fields {
    const val NAME = "name"
    const val PARAMS = "params"
    const val VAR = "var"
    const val LIST = "list"
    const val OP = "op"
    const val FUNC = "func"
    const val VALUE = "value"
    const val CHOICE = "choice"
    const val METHOD = "method"
}

/** Slot names. */
object Slots {
    const val A = "a"
    const val B = "b"
    const val VALUE = "value"
    const val COND = "cond"
    const val TIMES = "times"
    const val FROM = "from"
    const val TO = "to"
    const val INDEX = "index"
    const val ITEM = "item"
    const val TEXT = "text"
    const val SEP = "sep"
    const val SECONDS = "seconds"
    const val MESSAGE = "message"
    const val PROMPT = "prompt"
    const val URL = "url"
    const val PORT = "port"
    const val PATH = "path"
    const val NAME = "name"
    const val STATUS = "status"
    const val BODY = "body"
    const val LABEL = "label"
}

/** Body (mouth) names. */
object Bodies {
    const val DO = "do"
    const val THEN = "then"
    const val ELSE = "else"
    const val ROUTES = "routes"
}
