package dev.krach.blocks.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import dev.krach.blocks.layout.BlockLayout
import dev.krach.blocks.layout.DropTarget
import dev.krach.blocks.layout.LayoutMetrics
import dev.krach.blocks.layout.slotItem
import dev.krach.blocks.model.FieldKind
import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * The workspace: blocks are drawn straight onto a canvas from the layout engine's geometry, and the
 * same geometry answers "what did I just touch?".
 */
@Composable
fun EditorCanvas(state: EditorState, measurer: TextMeasurer, modifier: Modifier = Modifier) {
    val metrics = state.metrics
    val dark = isSystemInDarkTheme()
    val canvasColor = if (dark) KrachColors.canvasDark else KrachColors.canvasLight
    val gridColor = if (dark) KrachColors.gridDark else KrachColors.gridLight

    Box(
        modifier = modifier
            // Compose does not clip a canvas to its own bounds, so without this a panned workspace
            // draws its blocks straight over the palette and the panels either side of it.
            .clipToBounds()
            .background(canvasColor)
            .onGloballyPositioned { coordinates ->
                state.canvasOrigin = coordinates.positionInRoot()
                state.canvasSize = Size(coordinates.size.width.toFloat(), coordinates.size.height.toFloat())
            }
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { offset -> state.startCanvasDrag(offset) },
                    onDrag = { change, amount ->
                        change.consume()
                        if (state.drag != null) state.dragBy(amount) else state.panBy(amount)
                    },
                    onDragEnd = { state.endDrag() },
                    onDragCancel = { state.cancelDrag() },
                )
            }
            .pointerInput(Unit) {
                detectTapGestures(onTap = { offset -> state.onCanvasTap(offset) })
            },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            drawGrid(gridColor, state.pan, state.zoom, metrics.minBarHeight)
            withTransform({
                translate(state.pan.x, state.pan.y)
                scale(state.zoom, state.zoom, Offset.Zero)
            }) {
                val layout = state.layout()
                val painter = BlockPainter(
                    metrics = metrics,
                    measurer = measurer,
                    highlightedId = state.highlightedBlockId,
                    errorId = state.errorBlockId,
                )
                layout.scripts.forEach { script ->
                    script.blocks.forEach { drawBlockTree(it, painter) }
                }
                state.selectedBlockId?.let { id ->
                    layout.block(id)?.let { drawSelection(it) }
                }
                drawDropIndicator(state, metrics)
            }
        }

        FieldEditorOverlay(state, measurer)
    }
}

private fun DrawScope.drawGrid(color: Color, pan: Offset, zoom: Float, spacing: Float) {
    val step = spacing * zoom
    if (step < 8f) return
    var x = pan.x - floor(pan.x / step) * step - step
    while (x < size.width) {
        drawLine(color, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1f)
        x += step
    }
    var y = pan.y - floor(pan.y / step) * step - step
    while (y < size.height) {
        drawLine(color, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
        y += step
    }
}

private fun DrawScope.drawSelection(block: BlockLayout) {
    drawRoundRect(
        color = KrachColors.consolePrompt,
        topLeft = Offset(block.rect.x - 2f, block.rect.y - 2f),
        size = Size(block.rect.width + 4f, block.rect.height + 4f),
        cornerRadius = CornerRadius(8f, 8f),
        style = Stroke(width = 2f),
    )
}

/** Shows where a dragged stack will land: a bar in a sequence, or an outline round a slot. */
private fun DrawScope.drawDropIndicator(state: EditorState, metrics: LayoutMetrics) {
    val drag = state.drag ?: return
    val target = drag.target ?: return
    when (target) {
        is DropTarget.Sequence -> drawRoundRect(
            color = KrachColors.consolePrompt,
            topLeft = Offset(target.point.x, target.point.y - metrics.notchHeight),
            size = Size(metrics.minBodyWidth * 1.6f, metrics.notchHeight * 2f),
            cornerRadius = CornerRadius(metrics.notchHeight, metrics.notchHeight),
        )

        is DropTarget.Slot -> {
            val item = state.layout().slotItem(target.blockId, target.slotName) ?: return
            drawRoundRect(
                color = KrachColors.consolePrompt,
                topLeft = Offset(item.rect.x - 2f, item.rect.y - 2f),
                size = Size(item.rect.width + 4f, item.rect.height + 4f),
                cornerRadius = CornerRadius(item.rect.height / 2f, item.rect.height / 2f),
                style = Stroke(width = 2.5f),
            )
        }
    }
}

/** The in-place editor for the field that was tapped: a text box, or a menu of choices. */
@Composable
private fun FieldEditorOverlay(state: EditorState, measurer: TextMeasurer) {
    val editor = state.fieldEditor ?: return
    val density = LocalDensity.current
    val isMenu = editor.choices.isNotEmpty()

    Box(
        modifier = Modifier.offset {
            IntOffset(editor.bounds.left.roundToInt(), editor.bounds.top.roundToInt())
        },
    ) {
        if (isMenu) {
            DropdownMenu(expanded = true, onDismissRequest = { state.cancelFieldEditor() }) {
                editor.choices.forEach { choice ->
                    DropdownMenuItem(
                        text = { Text(choice) },
                        onClick = { state.commitFieldEditor(choice) },
                    )
                }
            }
        } else {
            val focusRequester = remember { FocusRequester() }
            LaunchedEffect(editor.blockId, editor.name) { focusRequester.requestFocus() }
            val numeric = editor.kind == FieldKind.NUMBER
            BasicTextField(
                value = editor.value,
                onValueChange = { state.updateFieldEditorValue(it) },
                singleLine = true,
                textStyle = BlockTextStyles.field.copy(
                    fontSize = with(density) { (editor.bounds.height * 0.55f).toSp() },
                ),
                cursorBrush = SolidColor(KrachColors.fieldText),
                keyboardOptions = KeyboardOptions(
                    keyboardType = if (numeric) KeyboardType.Number else KeyboardType.Text,
                    imeAction = ImeAction.Done,
                ),
                keyboardActions = KeyboardActions(onDone = { state.commitFieldEditor() }),
                modifier = Modifier
                    .focusRequester(focusRequester)
                    .widthIn(min = with(density) { editor.bounds.width.toDp() }.coerceAtLeast(56.dp))
                    .heightIn(min = with(density) { editor.bounds.height.toDp() })
                    .background(KrachColors.slotFill, RoundedCornerShape(50))
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }
    }
}
