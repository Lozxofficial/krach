package dev.krach.blocks.ui

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.drawText
import dev.krach.blocks.layout.BarLayout
import dev.krach.blocks.layout.BlockLayout
import dev.krach.blocks.layout.FieldItem
import dev.krach.blocks.layout.LabelItem
import dev.krach.blocks.layout.LayoutMetrics
import dev.krach.blocks.layout.Rect
import dev.krach.blocks.layout.SlotItem
import dev.krach.blocks.layout.TextRole
import dev.krach.blocks.model.Shape

/** Everything the painter needs that does not change between blocks. */
class BlockPainter(
    val metrics: LayoutMetrics,
    val measurer: TextMeasurer,
    val highlightedId: String? = null,
    val errorId: String? = null,
    val alpha: Float = 1f,
)

/** Draws a block and everything nested inside it. */
fun DrawScope.drawBlockTree(block: BlockLayout, painter: BlockPainter) {
    val base = KrachColors.forCategory(block.spec.category).copy(alpha = painter.alpha)
    drawBlockBackground(block, base, painter)
    block.bars.forEach { bar -> drawBarItems(bar, base, painter) }

    // Children paint on top of the parent, which is what makes a mouth look like a mouth.
    block.bodies.forEach { body -> body.blocks.forEach { drawBlockTree(it, painter) } }
    block.bars.forEach { bar ->
        bar.items.filterIsInstance<SlotItem>().forEach { slot ->
            slot.child?.let { drawBlockTree(it, painter) }
        }
    }

    when (block.id) {
        painter.errorId -> outline(block, KrachColors.errorOutline, painter)
        painter.highlightedId -> outline(block, KrachColors.highlight, painter)
    }
}

private fun DrawScope.drawBlockBackground(block: BlockLayout, base: Color, painter: BlockPainter) {
    val metrics = painter.metrics
    val outline = KrachColors.shade(base)
    val shape = block.spec.shape

    if (shape.isExpression) {
        val path = if (shape == Shape.BOOLEAN) {
            BlockShapes.hexagonPath(block.rect)
        } else {
            BlockShapes.pillPath(block.rect)
        }
        drawPath(path, base)
        drawPath(path, outline, style = Stroke(width = 1.2f))
        return
    }

    if (block.bodies.isEmpty()) {
        val path = BlockShapes.barPath(
            rect = block.rect,
            metrics = metrics,
            topNotch = shape != Shape.HAT,
            bottomNub = shape != Shape.CAP,
            roundTop = true,
            roundBottom = true,
            hat = shape == Shape.HAT,
        )
        drawPath(path, base)
        drawPath(path, outline, style = Stroke(width = 1.2f))
        return
    }

    // C block: top bar, a spine beside each mouth, a bar between mouths, and a closing bar.
    block.bars.forEachIndexed { index, bar ->
        val isFirst = index == 0
        val isLast = index == block.bars.lastIndex
        val path = BlockShapes.barPath(
            rect = bar.rect,
            metrics = metrics,
            topNotch = isFirst && shape != Shape.HAT,
            bottomNub = if (isLast) shape != Shape.CAP else true,
            roundTop = isFirst,
            roundBottom = isLast,
            hat = isFirst && shape == Shape.HAT,
            nubOffset = if (isLast) 0f else metrics.cIndent,
        )
        drawPath(path, base)
        drawPath(path, outline, style = Stroke(width = 1.2f))
    }
    block.bodies.forEach { body ->
        val spine = Rect(block.rect.x, body.rect.y, metrics.cIndent, body.rect.height)
        drawRect(base, topLeft = Offset(spine.x, spine.y), size = Size(spine.width, spine.height))
        drawLine(
            color = outline,
            start = Offset(spine.x, spine.y),
            end = Offset(spine.x, spine.bottom),
            strokeWidth = 1.2f,
        )
    }
}

private fun DrawScope.drawBarItems(bar: BarLayout, base: Color, painter: BlockPainter) {
    bar.items.forEach { item ->
        when (item) {
            // An explicit size and no wrapping: left to itself drawText constrains text to
            // whatever canvas is left to the right of topLeft, so panning made labels wrap - and
            // once a block sat past the edge, vanish altogether.
            is LabelItem -> drawText(
                textMeasurer = painter.measurer,
                text = item.text,
                topLeft = Offset(item.rect.x, item.rect.y),
                style = BlockTextStyles.label.copy(
                    color = KrachColors.blockText.copy(alpha = painter.alpha),
                ),
                softWrap = false,
                maxLines = 1,
                size = Size(item.rect.width, item.rect.height),
            )

            is FieldItem -> {
                drawFieldBackground(item.rect, painter)
                drawFieldText(item.value, item.rect, painter)
                if (item.isDropdown) {
                    drawPath(
                        BlockShapes.dropdownArrow(
                            centre = Offset(
                                item.rect.right - painter.metrics.dropdownArrow * 0.65f,
                                item.rect.centerY,
                            ),
                            size = painter.metrics.dropdownArrow * 0.6f,
                        ),
                        KrachColors.fieldText.copy(alpha = painter.alpha),
                    )
                }
            }

            is SlotItem -> if (item.child == null) {
                if (item.part.editable) {
                    drawFieldBackground(item.rect, painter)
                    drawFieldText(item.value, item.rect, painter)
                } else {
                    // An empty condition slot: a dark hexagon, so its shape says what fits.
                    val hole = BlockShapes.hexagonPath(item.rect)
                    drawPath(hole, KrachColors.shade(base, 0.62f))
                    drawPath(hole, KrachColors.shade(base, 0.45f), style = Stroke(width = 1.2f))
                }
            }
        }
    }
}

private fun DrawScope.drawFieldBackground(rect: Rect, painter: BlockPainter) {
    drawRoundRect(
        color = KrachColors.slotFill.copy(alpha = painter.alpha),
        topLeft = Offset(rect.x, rect.y),
        size = Size(rect.width, rect.height),
        cornerRadius = CornerRadius(rect.height / 2f, rect.height / 2f),
    )
}

private fun DrawScope.drawFieldText(value: String, rect: Rect, painter: BlockPainter) {
    val textHeight = painter.measurer.measure(
        text = value.ifEmpty { " " },
        style = BlockTextStyles.field,
    ).size.height
    drawText(
        textMeasurer = painter.measurer,
        text = value,
        topLeft = Offset(rect.x + painter.metrics.fieldPadH, rect.centerY - textHeight / 2f),
        style = BlockTextStyles.field.copy(color = KrachColors.fieldText.copy(alpha = painter.alpha)),
        softWrap = false,
        maxLines = 1,
        size = Size(rect.width, rect.height),
    )
}

private fun DrawScope.outline(block: BlockLayout, color: Color, painter: BlockPainter) {
    val shape = block.spec.shape
    if (shape.isExpression) {
        val path = if (shape == Shape.BOOLEAN) {
            BlockShapes.hexagonPath(block.rect)
        } else {
            BlockShapes.pillPath(block.rect)
        }
        drawPath(path, color, style = Stroke(width = 2.5f))
        return
    }
    block.bars.forEach { bar ->
        drawRoundRect(
            color = color,
            topLeft = Offset(bar.rect.x, bar.rect.y),
            size = Size(bar.rect.width, bar.rect.height),
            cornerRadius = CornerRadius(painter.metrics.corner, painter.metrics.corner),
            style = Stroke(width = 2.5f),
        )
    }
}

/** Bridges the layout engine's text measurement to Compose. */
class ComposeTextMeasure(private val measurer: TextMeasurer) : dev.krach.blocks.layout.TextMeasure {
    override fun width(text: String, role: TextRole): Float =
        measurer.measure(text = text, style = styleFor(role)).size.width.toFloat()

    override fun height(role: TextRole): Float =
        measurer.measure(text = "Ag", style = styleFor(role)).size.height.toFloat()

    private fun styleFor(role: TextRole) =
        if (role == TextRole.LABEL) BlockTextStyles.label else BlockTextStyles.field
}
