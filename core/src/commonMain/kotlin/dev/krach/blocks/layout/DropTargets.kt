package dev.krach.blocks.layout

import dev.krach.blocks.model.Block
import dev.krach.blocks.model.Catalog
import dev.krach.blocks.model.Shape
import kotlin.math.abs

/** A place a dragged block can be dropped. */
sealed interface DropTarget {
    val point: Pt

    /** A position in a statement sequence: a script's top level, or a C block's mouth. */
    data class Sequence(
        val scriptId: String,
        val ownerBlockId: String?,
        val bodyName: String?,
        val index: Int,
        override val point: Pt,
        /** Nothing may be stacked above a hat block. */
        val blockedByHat: Boolean,
        /** Nothing may be stacked below `break` / `return` / `stop`. */
        val afterCap: Boolean,
        val isAtEnd: Boolean,
    ) : DropTarget

    /** An expression slot, empty or already filled. */
    data class Slot(
        val blockId: String,
        val slotName: String,
        val occupied: Boolean,
        override val point: Pt,
    ) : DropTarget
}

/** Every legal drop position in the workspace, in no particular order. */
fun WorkspaceLayout.dropTargets(): List<DropTarget> {
    val out = ArrayList<DropTarget>()
    scripts.forEach { script ->
        collectSequence(
            blocks = script.blocks,
            containerX = script.rect.x,
            containerY = script.rect.y,
            scriptId = script.id,
            ownerBlockId = null,
            bodyName = null,
            out = out,
        )
    }
    return out
}

private fun collectSequence(
    blocks: List<BlockLayout>,
    containerX: Float,
    containerY: Float,
    scriptId: String,
    ownerBlockId: String?,
    bodyName: String?,
    out: MutableList<DropTarget>,
) {
    fun isCap(index: Int): Boolean =
        blocks.getOrNull(index)?.spec?.shape == Shape.CAP

    if (blocks.isEmpty()) {
        out += DropTarget.Sequence(
            scriptId = scriptId,
            ownerBlockId = ownerBlockId,
            bodyName = bodyName,
            index = 0,
            point = Pt(containerX, containerY),
            blockedByHat = false,
            afterCap = false,
            isAtEnd = true,
        )
        return
    }

    val headIsHat = blocks.first().spec.shape == Shape.HAT
    blocks.forEachIndexed { index, block ->
        out += DropTarget.Sequence(
            scriptId = scriptId,
            ownerBlockId = ownerBlockId,
            bodyName = bodyName,
            index = index,
            point = Pt(block.rect.x, block.rect.y),
            blockedByHat = index == 0 && headIsHat,
            afterCap = index > 0 && isCap(index - 1),
            isAtEnd = false,
        )
    }
    val last = blocks.last()
    out += DropTarget.Sequence(
        scriptId = scriptId,
        ownerBlockId = ownerBlockId,
        bodyName = bodyName,
        index = blocks.size,
        point = Pt(last.rect.x, last.rect.bottom),
        blockedByHat = false,
        afterCap = last.spec.shape == Shape.CAP,
        isAtEnd = true,
    )

    blocks.forEach { block -> collectInsideBlock(block, scriptId, out) }
}

private fun collectInsideBlock(block: BlockLayout, scriptId: String, out: MutableList<DropTarget>) {
    block.bars.forEach { bar ->
        bar.items.forEach { item ->
            if (item is SlotItem) {
                out += DropTarget.Slot(
                    blockId = block.id,
                    slotName = item.part.name,
                    occupied = item.child != null,
                    point = Pt(item.rect.x, item.rect.y),
                )
                item.child?.let { collectInsideBlock(it, scriptId, out) }
            }
        }
    }
    block.bodies.forEach { body ->
        collectSequence(
            blocks = body.blocks,
            containerX = body.rect.x,
            containerY = body.rect.y,
            scriptId = scriptId,
            ownerBlockId = block.id,
            bodyName = body.name,
            out = out,
        )
    }
}

/** Whether a dragged stack may be dropped here. */
fun DropTarget.accepts(dragged: List<Block>): Boolean {
    val head = dragged.firstOrNull() ?: return false
    val headShape = Catalog.specOrNull(head.type)?.shape ?: Shape.STACK
    val tailShape = Catalog.specOrNull(dragged.last().type)?.shape ?: Shape.STACK
    return when (this) {
        is DropTarget.Slot -> headShape.isExpression && dragged.size == 1
        is DropTarget.Sequence -> when {
            headShape == Shape.HAT -> false // hats can only start a script of their own
            headShape.isExpression -> false
            blockedByHat || afterCap -> false
            tailShape == Shape.CAP && !isAtEnd -> false
            else -> true
        }
    }
}

/**
 * The target a dragged stack should snap to, or null to leave it floating on the canvas.
 *
 * Distance is measured from the dragged stack's own connection point - the top-left corner - so the
 * snap feels like the block clicking into place rather than jumping to wherever the finger is.
 */
fun List<DropTarget>.nearestTo(anchor: Pt, radius: Float, dragged: List<Block>): DropTarget? {
    var best: DropTarget? = null
    var bestScore = Float.MAX_VALUE
    for (target in this) {
        if (!target.accepts(dragged)) continue
        val dx = target.point.x - anchor.x
        val dy = target.point.y - anchor.y
        // Vertical alignment matters more than horizontal for stacking, so weight it.
        val score = abs(dx) * 0.6f + abs(dy)
        if (score < bestScore && abs(dx) <= radius * 1.6f && abs(dy) <= radius) {
            bestScore = score
            best = target
        }
    }
    return best
}

/** The slot item a [DropTarget.Slot] refers to, so the editor can outline where a block will land. */
fun WorkspaceLayout.slotItem(blockId: String, slotName: String): SlotItem? =
    block(blockId)
        ?.bars
        ?.asSequence()
        ?.flatMap { it.items.asSequence() }
        ?.filterIsInstance<SlotItem>()
        ?.firstOrNull { it.part.name == slotName }

/** What sits under a point on the canvas. */
sealed interface Hit {
    val block: BlockLayout

    /** The block body itself: start a drag from here. */
    data class Body(override val block: BlockLayout) : Hit

    /** A dropdown or a typed-in field: edit it in place. */
    data class Field(override val block: BlockLayout, val item: FieldItem) : Hit

    /** The literal shown in an empty slot: edit it in place. */
    data class SlotLiteral(override val block: BlockLayout, val item: SlotItem) : Hit
}

fun WorkspaceLayout.hitTest(x: Float, y: Float): Hit? {
    // Later scripts are painted last, so they win.
    for (script in scripts.asReversed()) {
        if (!script.rect.contains(x, y) && !script.blocks.any { it.rect.contains(x, y) }) continue
        for (block in script.blocks.asReversed()) {
            hitBlock(block, x, y)?.let { return it }
        }
    }
    return null
}

private fun hitBlock(block: BlockLayout, x: Float, y: Float): Hit? {
    if (!block.rect.contains(x, y)) return null

    // Children are painted on top of their parent, so they get first refusal.
    for (body in block.bodies) {
        for (child in body.blocks.asReversed()) {
            hitBlock(child, x, y)?.let { return it }
        }
    }
    for (bar in block.bars) {
        for (item in bar.items) {
            when (item) {
                is SlotItem -> {
                    val child = item.child
                    if (child != null) {
                        hitBlock(child, x, y)?.let { return it }
                    } else if (item.rect.contains(x, y) && item.part.editable) {
                        return Hit.SlotLiteral(block, item)
                    }
                }

                is FieldItem -> if (item.rect.contains(x, y)) return Hit.Field(block, item)
                is LabelItem -> Unit
            }
        }
    }
    for (bar in block.bars) {
        if (bar.rect.contains(x, y)) return Hit.Body(block)
    }
    return null
}
