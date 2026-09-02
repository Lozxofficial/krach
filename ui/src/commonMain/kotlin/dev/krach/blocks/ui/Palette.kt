package dev.krach.blocks.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.krach.blocks.model.BlockSpec
import dev.krach.blocks.model.Category
import kotlin.math.min

/**
 * The block palette.
 *
 * Blocks can be dragged straight onto the canvas, or tapped to drop one in the middle of the view -
 * dragging is nicer with a mouse, tapping is far nicer on a phone.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Palette(
    state: EditorState,
    measurer: TextMeasurer,
    modifier: Modifier = Modifier,
    /** On a narrow screen nine chips would eat the whole sidebar, so they become one menu. */
    compact: Boolean = false,
) {
    var category by remember { mutableStateOf(Category.EVENTS) }
    val deleteHint = state.drag?.overDeleteZone == true

    // Dragging a block back here deletes it, and the zone is whatever rectangle the palette
    // occupies. Folding the palette away has to take the zone with it: onGloballyPositioned does
    // not fire on the way out, so without this the last rectangle stayed armed and a block dragged
    // down the left edge of a phone screen vanished into a palette that was no longer there.
    DisposableEffect(Unit) {
        onDispose { state.deleteZone = null }
    }

    Surface(
        modifier = modifier.onGloballyPositioned { coordinates ->
            val origin = coordinates.positionInRoot()
            state.deleteZone = androidx.compose.ui.geometry.Rect(
                left = origin.x,
                top = origin.y,
                right = origin.x + coordinates.size.width,
                bottom = origin.y + coordinates.size.height,
            )
        },
        color = if (deleteHint) {
            MaterialTheme.colorScheme.errorContainer
        } else {
            MaterialTheme.colorScheme.surface
        },
        tonalElevation = 1.dp,
    ) {
        Column(Modifier.fillMaxSize()) {
            if (compact) {
                CategoryPicker(category) { category = it }
            } else {
                // The chips wrap onto as many lines as they need. A single scrolling row hid the
                // later categories on desktop, where there is no swipe and no scrollbar to find.
                FlowRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Category.entries.forEach { entry ->
                        CategoryChip(
                            category = entry,
                            selected = entry == category,
                            onClick = { category = entry },
                        )
                    }
                }
            }
            HorizontalDivider()

            if (deleteHint) {
                Text(
                    text = "Drop here to delete",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                )
            }

            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (category == Category.VARIABLES || category == Category.LISTS) {
                    item { NamesSection(state, category) }
                }
                items(
                    items = dev.krach.blocks.model.Catalog.byCategory[category].orEmpty(),
                    key = { it.type },
                ) { spec ->
                    PaletteBlock(state, spec, measurer)
                }
                item {
                    Text(
                        text = "Drag a block onto the canvas, or tap it to drop one in. " +
                            "Drag a block back here to delete it.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }
        }
    }
}

/** One full-width button naming the category, opening a menu of the rest. */
@Composable
private fun CategoryPicker(selected: Category, onPick: (Category) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxWidth().padding(6.dp)) {
        Surface(
            color = KrachColors.forCategory(selected),
            contentColor = Color.White,
            shape = RoundedCornerShape(50),
            modifier = Modifier
                .fillMaxWidth()
                .pointerInput(Unit) { detectTapGestures { open = true } },
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(selected.title, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Text("\u25be", fontSize = 13.sp)
            }
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            Category.entries.forEach { entry ->
                DropdownMenuItem(
                    text = { Text(entry.title) },
                    onClick = {
                        onPick(entry)
                        open = false
                    },
                )
            }
        }
    }
}

@Composable
private fun CategoryChip(category: Category, selected: Boolean, onClick: () -> Unit) {
    val colour = KrachColors.forCategory(category)
    Surface(
        color = if (selected) colour else colour.copy(alpha = 0.18f),
        contentColor = if (selected) Color.White else MaterialTheme.colorScheme.onSurface,
        shape = RoundedCornerShape(50),
        modifier = Modifier.pointerInput(category) { detectTapGestures { onClick() } },
    ) {
        Text(
            text = category.title,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        )
    }
}

/** One draggable block in the palette, drawn with exactly the same renderer as the canvas. */
@Composable
private fun PaletteBlock(state: EditorState, spec: BlockSpec, measurer: TextMeasurer) {
    val density = LocalDensity.current
    val preview = remember(spec.type, state.workspace.variables, state.workspace.lists, state.metrics) {
        spec.instantiate()
    }
    val laid = remember(preview, state.metrics, state.workspace) {
        state.layoutStack(listOf(preview)).firstOrNull()
    } ?: return

    var origin by remember { mutableStateOf(Offset.Zero) }
    val fullHeight = laid.rect.height + state.metrics.notchHeight

    BoxWithConstraints(Modifier.fillMaxWidth()) {
        // A wide block in a narrow sidebar is shrunk to fit rather than quietly cut in half.
        val availablePx = with(density) { maxWidth.toPx() }
        val previewScale = min(1f, availablePx / laid.rect.width)
        val width = with(density) { (laid.rect.width * previewScale).toDp() }
        val height = with(density) { (fullHeight * previewScale).toDp() }

        Box(
            modifier = Modifier
                .size(width, height)
                .onGloballyPositioned { origin = it.positionInRoot() }
                .pointerInput(spec.type, previewScale) {
                    detectDragGestures(
                        // The grab point is in unscaled block units, so undo the preview scale.
                        onDragStart = { local ->
                            state.startPaletteDrag(spec, origin + local, local / previewScale)
                        },
                        onDrag = { change, amount ->
                            change.consume()
                            state.dragBy(amount)
                        },
                        onDragEnd = { state.endDrag() },
                        onDragCancel = { state.cancelDrag() },
                    )
                }
                .pointerInput(spec.type) {
                    detectTapGestures { state.addFromPalette(spec) }
                },
        ) {
            Canvas(Modifier.fillMaxSize()) {
                withTransform({ scale(previewScale, previewScale, Offset.Zero) }) {
                    drawBlockTree(laid, BlockPainter(state.metrics, measurer))
                }
            }
        }
    }
}

/** Add and remove the variables and lists the dropdown blocks choose from. */
@Composable
private fun NamesSection(state: EditorState, category: Category) {
    val isVariables = category == Category.VARIABLES
    val names = if (isVariables) state.workspace.variables else state.workspace.lists
    var adding by remember { mutableStateOf(false) }
    var draft by remember { mutableStateOf("") }

    Column(Modifier.fillMaxWidth().padding(bottom = 4.dp)) {
        Text(
            text = if (isVariables) "Your variables" else "Your lists",
            style = MaterialTheme.typography.labelLarge,
        )
        names.forEach { name ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(name, style = MaterialTheme.typography.bodyMedium)
                TextButton(
                    onClick = {
                        if (isVariables) state.removeVariable(name) else state.removeList(name)
                    },
                ) { Text("Remove") }
            }
        }
        TextButton(onClick = { draft = ""; adding = true }) {
            Text(if (isVariables) "+ New variable" else "+ New list")
        }
        HorizontalDivider(Modifier.padding(vertical = 4.dp))
    }

    if (adding) {
        AlertDialog(
            onDismissRequest = { adding = false },
            title = { Text(if (isVariables) "New variable" else "New list") },
            text = {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    singleLine = true,
                    label = { Text("Name") },
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (isVariables) state.addVariable(draft) else state.addList(draft)
                        adding = false
                    },
                ) { Text("Add") }
            },
            dismissButton = { TextButton(onClick = { adding = false }) { Text("Cancel") } },
        )
    }
}

/** The stack of blocks that follows the pointer during a drag, drawn above everything else. */
@Composable
fun DragOverlay(state: EditorState, measurer: TextMeasurer, modifier: Modifier = Modifier) {
    val drag = state.drag ?: return
    val density = LocalDensity.current
    val laid = remember(drag.blocks, state.metrics, state.workspace) { state.layoutStack(drag.blocks) }
    if (laid.isEmpty()) return

    val width = laid.maxOf { it.rect.width }
    val height = laid.sumOf { it.rect.height.toDouble() }.toFloat() + state.metrics.notchHeight
    val scale = state.zoom
    val left = drag.pointer.x - drag.grab.x * scale
    val top = drag.pointer.y - drag.grab.y * scale

    Box(
        modifier = modifier
            .offsetPx(left, top)
            .size(
                with(density) { (width * scale).toDp() },
                with(density) { (height * scale).toDp() },
            ),
    ) {
        Canvas(Modifier.fillMaxSize()) {
            withTransform({ scale(scale, scale, Offset.Zero) }) {
                val painter = BlockPainter(state.metrics, measurer, alpha = 0.9f)
                laid.forEach { drawBlockTree(it, painter) }
            }
        }
    }
}

private fun Modifier.offsetPx(x: Float, y: Float): Modifier =
    offset { IntOffset(x.toInt(), y.toInt()) }
