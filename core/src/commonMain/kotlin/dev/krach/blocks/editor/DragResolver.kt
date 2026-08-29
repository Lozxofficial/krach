package dev.krach.blocks.editor

import dev.krach.blocks.layout.DropTarget
import dev.krach.blocks.layout.Pt
import dev.krach.blocks.layout.WorkspaceLayout
import dev.krach.blocks.layout.nearestTo
import dev.krach.blocks.layout.dropTargets
import dev.krach.blocks.model.Block
import dev.krach.blocks.model.Edits
import dev.krach.blocks.model.Workspace

/**
 * What a drag does to a workspace.
 *
 * This is the fiddliest part of a block editor - lift a stack out, work out where it wants to land,
 * put it back - so it lives here, away from Compose, where it can be tested properly. The UI only
 * has to supply a pointer position.
 */
object DragResolver {

    /** The blocks a drag is carrying, plus the workspace with them lifted out. */
    data class Lift(val workspace: Workspace, val blocks: List<Block>) {
        val isEmpty: Boolean get() = blocks.isEmpty()
    }

    /** The result of letting go. */
    data class Drop(val workspace: Workspace, val selectedId: String?)

    /** Lifts a block (and, for statements, whatever is stacked below it) out of the workspace. */
    fun lift(workspace: Workspace, blockId: String): Lift {
        val (without, blocks) = Edits.extract(workspace, blockId)
        return Lift(without, blocks)
    }

    /** The target a stack held at [anchor] would snap to, or null to leave it where it is. */
    fun targetFor(
        layout: WorkspaceLayout,
        dragged: List<Block>,
        anchor: Pt,
        snapRadius: Float,
    ): DropTarget? = layout.dropTargets().nearestTo(anchor, snapRadius, dragged)

    /**
     * Puts [dragged] back into the workspace.
     *
     * @param anchor where the stack's top-left ended up, used when nothing was snapped to.
     * @param target the connection to snap to, or null to drop the stack loose on the canvas.
     */
    fun drop(
        workspace: Workspace,
        dragged: List<Block>,
        target: DropTarget?,
        anchor: Pt,
    ): Drop {
        if (dragged.isEmpty()) return Drop(workspace, null)
        val updated = when (target) {
            is DropTarget.Sequence -> if (target.ownerBlockId == null) {
                Edits.insertIntoScript(workspace, target.scriptId, target.index, dragged)
            } else {
                Edits.insertIntoBody(
                    workspace = workspace,
                    ownerBlockId = target.ownerBlockId,
                    bodyName = target.bodyName ?: error("a mouth target must name its mouth"),
                    index = target.index,
                    blocks = dragged,
                )
            }

            is DropTarget.Slot -> {
                val child = dragged.first()
                val displaced = workspace.findBlock(target.blockId)?.inputs?.get(target.slotName)
                val filled = Edits.setSlot(workspace, target.blockId, target.slotName, child)
                if (displaced == null) {
                    filled
                } else {
                    // Whatever was in the slot is not thrown away: it lands beside the block.
                    Edits.addScript(
                        workspace = filled,
                        x = anchor.x.toDouble() + DISPLACED_OFFSET_X,
                        y = anchor.y.toDouble() + DISPLACED_OFFSET_Y,
                        blocks = listOf(displaced),
                    )
                }
            }

            null -> Edits.addScript(workspace, anchor.x.toDouble(), anchor.y.toDouble(), dragged)
        }
        return Drop(updated, dragged.first().id)
    }

    private const val DISPLACED_OFFSET_X = 24.0
    private const val DISPLACED_OFFSET_Y = 44.0
}
