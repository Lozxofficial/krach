package dev.krach.blocks.layout

import dev.krach.blocks.model.Block
import dev.krach.blocks.model.BlockSpec
import dev.krach.blocks.model.Catalog
import dev.krach.blocks.model.Part
import dev.krach.blocks.model.Script
import dev.krach.blocks.model.Shape
import dev.krach.blocks.model.Workspace
import kotlin.math.max

data class Pt(val x: Float, val y: Float)

data class Rect(val x: Float, val y: Float, val width: Float, val height: Float) {
    val right: Float get() = x + width
    val bottom: Float get() = y + height
    val centerY: Float get() = y + height / 2f

    fun contains(px: Float, py: Float): Boolean = px >= x && px < right && py >= y && py < bottom

    fun translate(dx: Float, dy: Float): Rect = Rect(x + dx, y + dy, width, height)
}

/** Which text style a piece of a block is drawn in. */
enum class TextRole { LABEL, FIELD }

/**
 * Text measurement, supplied by the UI layer.
 *
 * Layout is computed from the model rather than from what the renderer happens to have measured, so
 * hit-testing, snapping and drawing all agree - and the whole thing can be exercised in tests with a
 * fake that says every character is 7pt wide.
 */
interface TextMeasure {
    fun width(text: String, role: TextRole): Float
    fun height(role: TextRole): Float
}

/** All the numbers that decide how chunky the blocks look. Scaled up for touch on Android. */
data class LayoutMetrics(
    val padH: Float = 10f,
    val padV: Float = 7f,
    val gap: Float = 6f,
    val minBarHeight: Float = 36f,
    val fieldPadH: Float = 8f,
    val fieldMinWidth: Float = 28f,
    val fieldExtraHeight: Float = 8f,
    val dropdownArrow: Float = 12f,
    val cIndent: Float = 16f,
    val minBodyWidth: Float = 64f,
    val emptyBodyHeight: Float = 28f,
    val closingBarHeight: Float = 18f,
    val hatExtra: Float = 14f,
    val notchX: Float = 14f,
    val notchWidth: Float = 24f,
    val notchHeight: Float = 5f,
    val corner: Float = 6f,
    val snapRadius: Float = 44f,
) {
    fun scaled(factor: Float): LayoutMetrics = LayoutMetrics(
        padH = padH * factor,
        padV = padV * factor,
        gap = gap * factor,
        minBarHeight = minBarHeight * factor,
        fieldPadH = fieldPadH * factor,
        fieldMinWidth = fieldMinWidth * factor,
        fieldExtraHeight = fieldExtraHeight * factor,
        dropdownArrow = dropdownArrow * factor,
        cIndent = cIndent * factor,
        minBodyWidth = minBodyWidth * factor,
        emptyBodyHeight = emptyBodyHeight * factor,
        closingBarHeight = closingBarHeight * factor,
        hatExtra = hatExtra * factor,
        notchX = notchX * factor,
        notchWidth = notchWidth * factor,
        notchHeight = notchHeight * factor,
        corner = corner * factor,
        snapRadius = snapRadius * factor,
    )
}

sealed interface BarItem {
    val rect: Rect
}

data class LabelItem(val text: String, override val rect: Rect) : BarItem

data class FieldItem(
    val part: Part.Field,
    val value: String,
    val isDropdown: Boolean,
    override val rect: Rect,
) : BarItem

data class SlotItem(
    val part: Part.Slot,
    val value: String,
    val child: BlockLayout?,
    override val rect: Rect,
) : BarItem

data class BarLayout(val rect: Rect, val items: List<BarItem>)

data class BodyLayout(val name: String, val rect: Rect, val blocks: List<BlockLayout>)

data class BlockLayout(
    val block: Block,
    val spec: BlockSpec,
    val rect: Rect,
    val bars: List<BarLayout>,
    val bodies: List<BodyLayout>,
) {
    val id: String get() = block.id

    /** The block's own painted area, excluding its mouths. */
    fun ownBars(): List<Rect> = bars.map { it.rect }

    fun translate(dx: Float, dy: Float): BlockLayout = copy(
        rect = rect.translate(dx, dy),
        bars = bars.map { bar ->
            bar.copy(
                rect = bar.rect.translate(dx, dy),
                items = bar.items.map { item ->
                    when (item) {
                        is LabelItem -> item.copy(rect = item.rect.translate(dx, dy))
                        is FieldItem -> item.copy(rect = item.rect.translate(dx, dy))
                        is SlotItem -> item.copy(
                            rect = item.rect.translate(dx, dy),
                            child = item.child?.translate(dx, dy),
                        )
                    }
                },
            )
        },
        bodies = bodies.map { body ->
            body.copy(
                rect = body.rect.translate(dx, dy),
                blocks = body.blocks.map { it.translate(dx, dy) },
            )
        },
    )

    fun selfAndDescendants(): List<BlockLayout> = buildList {
        add(this@BlockLayout)
        bars.forEach { bar ->
            bar.items.filterIsInstance<SlotItem>().forEach { slot ->
                slot.child?.let { addAll(it.selfAndDescendants()) }
            }
        }
        bodies.forEach { body -> body.blocks.forEach { addAll(it.selfAndDescendants()) } }
    }
}

data class ScriptLayout(val script: Script, val rect: Rect, val blocks: List<BlockLayout>) {
    val id: String get() = script.id
}

data class WorkspaceLayout(val scripts: List<ScriptLayout>) {
    val bounds: Rect
        get() {
            if (scripts.isEmpty()) return Rect(0f, 0f, 0f, 0f)
            val minX = scripts.minOf { it.rect.x }
            val minY = scripts.minOf { it.rect.y }
            val maxX = scripts.maxOf { it.rect.right }
            val maxY = scripts.maxOf { it.rect.bottom }
            return Rect(minX, minY, maxX - minX, maxY - minY)
        }

    fun block(id: String): BlockLayout? =
        scripts.asSequence()
            .flatMap { it.blocks.asSequence() }
            .flatMap { it.selfAndDescendants().asSequence() }
            .firstOrNull { it.id == id }
}

/**
 * Turns a [Workspace] into geometry.
 *
 * The layout is deterministic: the same model, metrics and text measurements always produce the same
 * rectangles, which is what lets drag-and-drop snapping and drawing use one source of truth.
 */
class BlockLayouter(
    private val workspace: Workspace,
    private val metrics: LayoutMetrics,
    private val measure: TextMeasure,
) {

    fun layoutWorkspace(): WorkspaceLayout = WorkspaceLayout(
        workspace.scripts.map { script ->
            val (blocks, size) = layoutSequence(script.blocks, script.x.toFloat(), script.y.toFloat())
            ScriptLayout(
                script = script,
                rect = Rect(script.x.toFloat(), script.y.toFloat(), size.x, size.y),
                blocks = blocks,
            )
        },
    )

    /** Lays a stack of statements out top to bottom. Returns the blocks and the stack's size. */
    fun layoutSequence(blocks: List<Block>, x: Float, y: Float): Pair<List<BlockLayout>, Pt> {
        var cursor = y
        var width = 0f
        val out = ArrayList<BlockLayout>(blocks.size)
        for (block in blocks) {
            val laid = layoutBlock(block, x, cursor)
            out += laid
            cursor += laid.rect.height
            width = max(width, laid.rect.width)
        }
        return out to Pt(width, cursor - y)
    }

    fun layoutBlock(block: Block, x: Float, y: Float): BlockLayout =
        layoutBlockAtOrigin(block).translate(x, y)

    private fun layoutBlockAtOrigin(block: Block): BlockLayout {
        val spec = Catalog.specOrNull(block.type) ?: unknownSpec(block.type)
        val parts = spec.partsFor(block, workspace)

        val segments = mutableListOf(mutableListOf<Part>())
        val bodyNames = mutableListOf<String>()
        for (part in parts) {
            if (part is Part.Body) {
                bodyNames += part.name
                segments.add(mutableListOf())
            } else {
                segments.last() += part
            }
        }

        val labelHeight = measure.height(TextRole.LABEL)
        val fieldHeight = measure.height(TextRole.FIELD) + metrics.fieldExtraHeight

        // Measure every bar's items before placing anything: a C block's width depends on its widest
        // bar and on its mouth contents at the same time.
        val measured = segments.map { segment -> segment.map { measurePart(block, it, labelHeight, fieldHeight) } }
        val barHeights = measured.mapIndexed { index, items ->
            val content = items.maxOfOrNull { it.height } ?: labelHeight
            val base = max(metrics.minBarHeight, content + 2 * metrics.padV)
            val isClosing = bodyNames.isNotEmpty() && index == segments.lastIndex && items.isEmpty()
            when {
                isClosing -> metrics.closingBarHeight
                index == 0 && spec.shape == Shape.HAT -> base + metrics.hatExtra
                else -> base
            }
        }
        val barWidths = measured.map { items ->
            if (items.isEmpty()) {
                0f
            } else {
                2 * metrics.padH + items.sumOf { it.width.toDouble() }.toFloat() +
                    metrics.gap * (items.size - 1)
            }
        }

        val bodyResults = bodyNames.map { name -> layoutSequence(block.body(name), 0f, 0f) }
        val bodyWidth = bodyResults.maxOfOrNull { max(it.second.x, metrics.minBodyWidth) }
            ?: metrics.minBodyWidth

        val width = max(
            barWidths.maxOrNull() ?: metrics.minBodyWidth,
            if (bodyNames.isEmpty()) 0f else metrics.cIndent + bodyWidth,
        ).coerceAtLeast(metrics.minBodyWidth)

        // Second pass: place bars and mouths down the block.
        val bars = ArrayList<BarLayout>(segments.size)
        val bodies = ArrayList<BodyLayout>(bodyNames.size)
        var cursorY = 0f
        for (index in segments.indices) {
            val barHeight = barHeights[index]
            val extraTop = if (index == 0 && spec.shape == Shape.HAT) metrics.hatExtra else 0f
            val items = placeItems(measured[index], cursorY + extraTop, barHeight - extraTop)
            bars += BarLayout(Rect(0f, cursorY, width, barHeight), items)
            cursorY += barHeight

            if (index < bodyNames.size) {
                val (laidOut, size) = bodyResults[index]
                val bodyHeight = max(metrics.emptyBodyHeight, size.y)
                bodies += BodyLayout(
                    name = bodyNames[index],
                    rect = Rect(metrics.cIndent, cursorY, width - metrics.cIndent, bodyHeight),
                    blocks = laidOut.map { it.translate(metrics.cIndent, cursorY) },
                )
                cursorY += bodyHeight
            }
        }

        return BlockLayout(block, spec, Rect(0f, 0f, width, cursorY), bars, bodies)
    }

    private class Measured(
        val part: Part,
        val width: Float,
        val height: Float,
        val child: BlockLayout?,
        val value: String,
        val isDropdown: Boolean,
    )

    private fun measurePart(block: Block, part: Part, labelHeight: Float, fieldHeight: Float): Measured =
        when (part) {
            is Part.Label -> Measured(
                part = part,
                width = measure.width(part.text, TextRole.LABEL),
                height = labelHeight,
                child = null,
                value = part.text,
                isDropdown = false,
            )

            is Part.Field -> {
                val value = block.field(part.name, part.default)
                val dropdown = part.kind != dev.krach.blocks.model.FieldKind.TEXT &&
                    part.kind != dev.krach.blocks.model.FieldKind.NUMBER
                val text = measure.width(value, TextRole.FIELD)
                val width = max(
                    metrics.fieldMinWidth,
                    text + 2 * metrics.fieldPadH + if (dropdown) metrics.dropdownArrow else 0f,
                )
                Measured(part, width, fieldHeight, null, value, dropdown)
            }

            is Part.Slot -> {
                val child = block.inputs[part.name]
                if (child != null) {
                    val laid = layoutBlockAtOrigin(child)
                    Measured(part, laid.rect.width, laid.rect.height, laid, "", false)
                } else {
                    val value = block.field(part.name, part.default)
                    val width = if (part.editable) {
                        max(metrics.fieldMinWidth, measure.width(value, TextRole.FIELD) + 2 * metrics.fieldPadH)
                    } else {
                        metrics.fieldMinWidth * 1.5f
                    }
                    Measured(part, width, fieldHeight, null, value, false)
                }
            }

            is Part.Body -> error("Body parts are split out before measuring")
        }

    private fun placeItems(items: List<Measured>, barTop: Float, barHeight: Float): List<BarItem> {
        var x = metrics.padH
        return items.map { measured ->
            val y = barTop + (barHeight - measured.height) / 2f
            val rect = Rect(x, y, measured.width, measured.height)
            x += measured.width + metrics.gap
            when (val part = measured.part) {
                is Part.Label -> LabelItem(part.text, rect)
                is Part.Field -> FieldItem(part, measured.value, measured.isDropdown, rect)
                is Part.Slot -> SlotItem(
                    part = part,
                    value = measured.value,
                    child = measured.child?.translate(rect.x, rect.y),
                    rect = rect,
                )
                is Part.Body -> error("unreachable")
            }
        }
    }

    private fun unknownSpec(type: String) = BlockSpec(
        type = type,
        category = dev.krach.blocks.model.Category.CONTROL,
        shape = Shape.STACK,
        parts = listOf(Part.Label("unknown block: $type")),
    )
}
