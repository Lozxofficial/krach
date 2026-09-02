package dev.krach.blocks.screen

/**
 * A screen, as a block program describes it.
 *
 * Deliberately just data: `:core` has no idea Compose exists, which is what lets the whole feature
 * be tested by inspecting trees rather than by driving a user interface.
 */
sealed interface UiNode {

    data class Column(val children: List<UiNode>) : UiNode

    data class Row(val children: List<UiNode>) : UiNode

    data class Text(val text: String, val heading: Boolean = false) : UiNode

    /** [actionId] is the block that draws it, so a press can find the blocks to run. */
    data class Button(val label: String, val actionId: String) : UiNode

    data class Field(val label: String, val value: String, val fieldId: String) : UiNode

    data object Space : UiNode

    /** This node and everything under it, for tests and for walking the tree. */
    fun selfAndDescendants(): List<UiNode> = buildList {
        add(this@UiNode)
        when (val node = this@UiNode) {
            is Column -> node.children.forEach { addAll(it.selfAndDescendants()) }
            is Row -> node.children.forEach { addAll(it.selfAndDescendants()) }
            else -> Unit
        }
    }
}

/** Something the person using the screen did. */
data class UiEvent(val id: String, val value: String = "")

/**
 * Somewhere to put a screen.
 *
 * [show] keeps the screen up until the coroutine is cancelled, in the same shape as serving HTTP:
 * the program does not end, it waits, and every press or keystroke comes back through [handle],
 * which answers with the screen to show next.
 */
interface UiHost {
    suspend fun show(initial: UiNode, handle: suspend (UiEvent) -> UiNode)
}

/** Used where nothing can draw a screen; the block then fails with an explanation. */
object NoUiHost : UiHost {

    const val MESSAGE: String = "This copy of Krach Blocks cannot show a screen"

    override suspend fun show(initial: UiNode, handle: suspend (UiEvent) -> UiNode): Unit =
        throw UnsupportedOperationException(MESSAGE)
}
