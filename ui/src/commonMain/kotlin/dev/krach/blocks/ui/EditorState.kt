package dev.krach.blocks.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import dev.krach.blocks.codegen.KotlinCodeGen
import dev.krach.blocks.editor.DragResolver
import dev.krach.blocks.layout.BlockLayout
import dev.krach.blocks.layout.BlockLayouter
import dev.krach.blocks.layout.DropTarget
import dev.krach.blocks.layout.Hit
import dev.krach.blocks.layout.LayoutMetrics
import dev.krach.blocks.layout.Pt
import dev.krach.blocks.layout.TextMeasure
import dev.krach.blocks.layout.WorkspaceLayout
import dev.krach.blocks.layout.hitTest
import dev.krach.blocks.model.Block
import dev.krach.blocks.model.BlockSpec
import dev.krach.blocks.model.Catalog
import dev.krach.blocks.model.Edits
import dev.krach.blocks.model.FieldKind
import dev.krach.blocks.model.Part
import dev.krach.blocks.model.SlotType
import dev.krach.blocks.model.Workspace
import dev.krach.blocks.net.NoWebAccess
import dev.krach.blocks.net.ObservingWebAccess
import dev.krach.blocks.net.WebAccess
import dev.krach.blocks.net.WebEvent
import dev.krach.blocks.project.ProjectSerialization
import dev.krach.blocks.project.ProjectStore
import dev.krach.blocks.project.Samples
import dev.krach.blocks.runtime.Interpreter
import dev.krach.blocks.runtime.RunOptions
import dev.krach.blocks.runtime.RunResult
import dev.krach.blocks.runtime.RuntimeIo
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

enum class ConsoleKind { OUTPUT, INFO, ERROR, PROMPT, ANSWER }

data class ConsoleLine(val text: String, val kind: ConsoleKind)

/** Where a drag came from, so a cancelled or deleted drag does the right thing. */
sealed interface DragSource {
    data object Palette : DragSource

    data class Canvas(val previous: Workspace) : DragSource
}

data class DragState(
    val blocks: List<Block>,
    /** Pointer position in root coordinates. */
    val pointer: Offset,
    /** Where inside the dragged stack the pointer grabbed, in unscaled workspace units. */
    val grab: Offset,
    val source: DragSource,
    val target: DropTarget? = null,
    val overDeleteZone: Boolean = false,
)

/** A field being typed into or picked from, drawn as an overlay on top of the canvas. */
data class FieldEditor(
    val blockId: String,
    val name: String,
    val value: String,
    val kind: FieldKind,
    val choices: List<String>,
    /** The field's rectangle in canvas-local coordinates. */
    val bounds: androidx.compose.ui.geometry.Rect,
    val isSlotLiteral: Boolean,
)

/**
 * All the mutable state of the editor.
 *
 * It is deliberately a plain class rather than a pile of `remember`s: the pointer handlers need to
 * read the freshest values at event time, not the values captured when the gesture detector started.
 */
class EditorState(
    initial: Workspace,
    val store: ProjectStore,
    private val scope: CoroutineScope,
    private val web: WebAccess = NoWebAccess,
) {
    var workspace by mutableStateOf(initial)
        private set

    var zoom by mutableStateOf(1f)
        private set

    var pan by mutableStateOf(Offset.Zero)
        private set

    var drag by mutableStateOf<DragState?>(null)
        private set

    var fieldEditor by mutableStateOf<FieldEditor?>(null)
        private set

    var selectedBlockId by mutableStateOf<String?>(null)
        private set

    var highlightedBlockId by mutableStateOf<String?>(null)
        private set

    var errorBlockId by mutableStateOf<String?>(null)
        private set

    var running by mutableStateOf(false)
        private set

    var stepDelayMs by mutableStateOf(0L)

    var showHighlights by mutableStateOf(true)

    var statusMessage by mutableStateOf<String?>(null)

    val console = mutableStateListOf<ConsoleLine>()

    /** Every request the program has made or answered, newest last. */
    val webLog = mutableStateListOf<WebEvent>()

    /** Set while a block program is serving, so the Web tab can offer the address. */
    var listeningUrl by mutableStateOf<String?>(null)
        private set

    var pendingPrompt by mutableStateOf<String?>(null)
        private set

    /** Layout inputs, supplied by the canvas once it knows the screen density. */
    var metrics by mutableStateOf(LayoutMetrics())
        private set

    private var textMeasure: TextMeasure? = null

    var canvasOrigin: Offset = Offset.Zero
    var canvasSize: Size = Size.Zero
    var deleteZone: androidx.compose.ui.geometry.Rect? = null

    private val undoStack = ArrayDeque<Workspace>()
    private val redoStack = ArrayDeque<Workspace>()

    /** Wraps whatever networking the platform gave us, so the Web tab sees the traffic. */
    private val observedWeb = ObservingWebAccess(web) { event -> recordWebEvent(event) }

    /** Where a running program's screen lives. Compose draws straight from it. */
    val screens = ComposeUiHost()

    private var runJob: Job? = null
    private var pendingAnswer: CompletableDeferred<String>? = null
    private val partialLine = StringBuilder()

    private var cachedWorkspace: Workspace? = null
    private var cachedMetrics: LayoutMetrics? = null
    private var cachedLayout: WorkspaceLayout? = null

    val canUndo: Boolean get() = undoStack.isNotEmpty()
    val canRedo: Boolean get() = redoStack.isNotEmpty()

    val generatedKotlin: String get() = KotlinCodeGen.generate(workspace)

    // ------------------------------------------------------------------- layout

    fun configureLayout(metrics: LayoutMetrics, measure: TextMeasure) {
        if (this.metrics != metrics || textMeasure !== measure) {
            this.metrics = metrics
            textMeasure = measure
            cachedLayout = null
        }
    }

    fun layout(): WorkspaceLayout {
        val measure = textMeasure ?: return WorkspaceLayout(emptyList())
        val cached = cachedLayout
        // Edits always produce a new instance, so identity is enough and costs nothing.
        if (cached != null && cachedWorkspace === workspace && cachedMetrics == metrics) return cached
        val fresh = BlockLayouter(workspace, metrics, measure).layoutWorkspace()
        cachedWorkspace = workspace
        cachedMetrics = metrics
        cachedLayout = fresh
        return fresh
    }

    /** Lays out a detached stack, used for the palette and for the block under the pointer. */
    fun layoutStack(blocks: List<Block>): List<BlockLayout> {
        val measure = textMeasure ?: return emptyList()
        return BlockLayouter(workspace, metrics, measure).layoutSequence(blocks, 0f, 0f).first
    }

    fun toWorkspace(canvasLocal: Offset): Pt =
        Pt((canvasLocal.x - pan.x) / zoom, (canvasLocal.y - pan.y) / zoom)

    fun toCanvas(point: Pt): Offset = Offset(point.x * zoom + pan.x, point.y * zoom + pan.y)

    // -------------------------------------------------------------------- edits

    fun apply(next: Workspace, recordUndo: Boolean = true) {
        if (recordUndo) pushUndo()
        workspace = next
    }

    private fun pushUndo() {
        undoStack.addLast(workspace)
        if (undoStack.size > 60) undoStack.removeFirst()
        redoStack.clear()
    }

    fun undo() {
        val previous = undoStack.removeLastOrNull() ?: return
        redoStack.addLast(workspace)
        workspace = previous
        cancelFieldEditor()
    }

    fun redo() {
        val next = redoStack.removeLastOrNull() ?: return
        undoStack.addLast(workspace)
        workspace = next
        cancelFieldEditor()
    }

    /** Named `zoomTo` rather than `setZoom`: the latter clashes with the `zoom` property's setter. */
    fun zoomTo(value: Float) {
        zoom = value.coerceIn(MIN_ZOOM, MAX_ZOOM)
    }

    fun panBy(delta: Offset) {
        pan += delta
    }

    fun resetView() {
        zoom = 1f
        pan = Offset.Zero
    }

    fun replaceWorkspace(next: Workspace) {
        pushUndo()
        workspace = next
        errorBlockId = null
        selectedBlockId = null
        resetView()
    }

    // ---------------------------------------------------------------- dragging

    /** Starts a drag on whatever is under the pointer. Returns false when nothing was grabbed. */
    fun startCanvasDrag(canvasLocal: Offset): Boolean {
        dismissFieldEditor()
        val point = toWorkspace(canvasLocal)
        val hit = layout().hitTest(point.x, point.y) ?: return false
        val blockLayout = hit.block
        val previous = workspace
        val lift = DragResolver.lift(workspace, hit.block.id)
        if (lift.isEmpty) return false
        workspace = lift.workspace
        selectedBlockId = lift.blocks.first().id
        drag = DragState(
            blocks = lift.blocks,
            pointer = canvasLocal + canvasOrigin,
            grab = Offset(point.x - blockLayout.rect.x, point.y - blockLayout.rect.y),
            source = DragSource.Canvas(previous),
        )
        return true
    }

    fun startPaletteDrag(spec: BlockSpec, pointerRoot: Offset, grab: Offset) {
        dismissFieldEditor()
        drag = DragState(
            blocks = listOf(spec.instantiate()),
            pointer = pointerRoot,
            grab = grab,
            source = DragSource.Palette,
        )
        updateDragTarget()
    }

    fun dragBy(delta: Offset) {
        val current = drag ?: return
        drag = current.copy(pointer = current.pointer + delta)
        updateDragTarget()
    }

    private fun updateDragTarget() {
        val current = drag ?: return
        val overDelete = deleteZone?.contains(current.pointer) == true
        val anchor = draggedTopLeftInWorkspace(current)
        val target = if (overDelete) {
            null
        } else {
            DragResolver.targetFor(layout(), current.blocks, anchor, metrics.snapRadius)
        }
        drag = current.copy(target = target, overDeleteZone = overDelete)
    }

    private fun draggedTopLeftInWorkspace(state: DragState): Pt {
        val canvasLocal = state.pointer - canvasOrigin
        val point = toWorkspace(canvasLocal)
        return Pt(point.x - state.grab.x, point.y - state.grab.y)
    }

    fun endDrag() {
        val current = drag ?: return
        drag = null
        if (current.overDeleteZone) {
            // Dropping on the palette throws the blocks away; the pre-drag state is one undo away.
            if (current.source is DragSource.Palette) return
            pushUndoFor(current)
            statusMessage = "Deleted ${current.blocks.size} block(s)"
            return
        }
        pushUndoFor(current)
        val drop = DragResolver.drop(
            workspace = workspace,
            dragged = current.blocks,
            target = current.target,
            anchor = draggedTopLeftInWorkspace(current),
        )
        workspace = drop.workspace
        selectedBlockId = drop.selectedId
    }

    private fun pushUndoFor(state: DragState) {
        when (val source = state.source) {
            is DragSource.Canvas -> {
                undoStack.addLast(source.previous)
                if (undoStack.size > 60) undoStack.removeFirst()
                redoStack.clear()
            }

            DragSource.Palette -> pushUndo()
        }
    }

    fun cancelDrag() {
        val current = drag ?: return
        drag = null
        when (val source = current.source) {
            is DragSource.Canvas -> workspace = source.previous
            DragSource.Palette -> Unit
        }
    }

    /** Adds a palette block without dragging: handy on a phone, and the keyboard-free path. */
    fun addFromPalette(spec: BlockSpec) {
        val block = spec.instantiate()
        val centre = toWorkspace(Offset(canvasSize.width / 2f, canvasSize.height / 3f))
        pushUndo()
        workspace = Edits.addScript(workspace, centre.x.toDouble() - 60, centre.y.toDouble(), listOf(block))
        selectedBlockId = block.id
        statusMessage = "Added \"${spec.type}\" - drag it where you want it"
    }

    // ------------------------------------------------------------------ fields

    fun onCanvasTap(canvasLocal: Offset) {
        val point = toWorkspace(canvasLocal)
        val hit = layout().hitTest(point.x, point.y)
        if (hit == null) {
            dismissFieldEditor()
            selectedBlockId = null
            return
        }
        selectedBlockId = hit.block.id
        when (hit) {
            is Hit.Field -> openFieldEditor(
                blockId = hit.block.id,
                name = hit.item.part.name,
                value = hit.item.value,
                kind = hit.item.part.kind,
                choices = choicesFor(hit.item.part),
                rect = hit.item.rect,
                isSlotLiteral = false,
            )

            is Hit.SlotLiteral -> openFieldEditor(
                blockId = hit.block.id,
                name = hit.item.part.name,
                value = hit.item.value,
                kind = if (hit.item.part.type == SlotType.NUMBER) FieldKind.NUMBER else FieldKind.TEXT,
                choices = emptyList(),
                rect = hit.item.rect,
                isSlotLiteral = true,
            )

            is Hit.Body -> dismissFieldEditor()
        }
    }

    private fun choicesFor(part: Part.Field): List<String> = when (part.kind) {
        FieldKind.VARIABLE -> workspace.variables
        FieldKind.LIST_NAME -> workspace.lists
        FieldKind.FUNCTION_NAME -> workspace.functionNames()
        FieldKind.CHOICE -> part.choices
        else -> emptyList()
    }

    private fun openFieldEditor(
        blockId: String,
        name: String,
        value: String,
        kind: FieldKind,
        choices: List<String>,
        rect: dev.krach.blocks.layout.Rect,
        isSlotLiteral: Boolean,
    ) {
        val topLeft = toCanvas(Pt(rect.x, rect.y))
        fieldEditor = FieldEditor(
            blockId = blockId,
            name = name,
            value = value,
            kind = kind,
            choices = choices,
            bounds = androidx.compose.ui.geometry.Rect(
                left = topLeft.x,
                top = topLeft.y,
                right = topLeft.x + rect.width * zoom,
                bottom = topLeft.y + rect.height * zoom,
            ),
            isSlotLiteral = isSlotLiteral,
        )
    }

    fun updateFieldEditorValue(value: String) {
        fieldEditor = fieldEditor?.copy(value = value)
    }

    fun commitFieldEditor(value: String? = null) {
        val editor = fieldEditor ?: return
        val text = value ?: editor.value
        fieldEditor = null
        pushUndo()
        workspace = Edits.setField(workspace, editor.blockId, editor.name, text)
        if (editor.kind == FieldKind.VARIABLE) workspace = Edits.addVariable(workspace, text)
        if (editor.kind == FieldKind.LIST_NAME) workspace = Edits.addList(workspace, text)
    }

    fun cancelFieldEditor() {
        fieldEditor = null
    }

    /** Closing a text editor keeps what was typed; closing a menu without choosing changes nothing. */
    fun dismissFieldEditor() {
        val editor = fieldEditor ?: return
        if (editor.choices.isEmpty()) commitFieldEditor() else cancelFieldEditor()
    }

    fun deleteSelected() {
        val id = selectedBlockId ?: return
        pushUndo()
        workspace = Edits.deleteStack(workspace, id)
        selectedBlockId = null
    }

    fun duplicateSelected() {
        val id = selectedBlockId ?: return
        val block = workspace.findBlock(id) ?: return
        val spec = Catalog.specOrNull(block.type) ?: return
        val copy = if (spec.shape.isStatement) {
            Edits.extract(workspace, id).second.map { it.freshIds() }
        } else {
            listOf(block.freshIds())
        }
        val position = layout().block(id)?.rect
        pushUndo()
        workspace = Edits.addScript(
            workspace,
            (position?.x?.toDouble() ?: 40.0) + 28,
            (position?.y?.toDouble() ?: 40.0) + 28,
            copy,
        )
        selectedBlockId = copy.firstOrNull()?.id
    }

    // -------------------------------------------------------------- variables

    fun addVariable(name: String) {
        pushUndo()
        workspace = Edits.addVariable(workspace, name)
    }

    fun addList(name: String) {
        pushUndo()
        workspace = Edits.addList(workspace, name)
    }

    fun removeVariable(name: String) {
        pushUndo()
        workspace = Edits.removeVariable(workspace, name)
    }

    fun removeList(name: String) {
        pushUndo()
        workspace = Edits.removeList(workspace, name)
    }

    fun rename(name: String) {
        workspace = workspace.copy(name = name)
    }

    // ------------------------------------------------------------------- runs

    fun run() {
        if (running) return
        errorBlockId = null
        console.clear()
        webLog.clear()
        listeningUrl = null
        partialLine.clear()
        running = true
        val io = EditorIo()
        runJob = scope.launch {
            val result = Interpreter(
                workspace = workspace,
                io = io,
                options = RunOptions(stepDelayMs = stepDelayMs, reportHighlights = showHighlights),
                web = observedWeb,
                screens = screens,
            ).run()
            io.flush()
            running = false
            highlightedBlockId = null
            pendingPrompt = null
            listeningUrl = null
            when (result) {
                RunResult.Completed -> console += ConsoleLine("Finished.", ConsoleKind.INFO)
                RunResult.Stopped -> console += ConsoleLine("Stopped.", ConsoleKind.INFO)
                is RunResult.Failed -> {
                    errorBlockId = result.blockId
                    console += ConsoleLine(result.message, ConsoleKind.ERROR)
                }
            }
        }
    }

    fun stop() {
        runJob?.cancel()
        runJob = null
        pendingAnswer?.cancel()
        pendingAnswer = null
        pendingPrompt = null
        running = false
        highlightedBlockId = null
        listeningUrl = null
        console += ConsoleLine("Stopped.", ConsoleKind.INFO)
    }

    fun submitAnswer(text: String) {
        val waiting = pendingAnswer ?: return
        console += ConsoleLine(text, ConsoleKind.ANSWER)
        pendingPrompt = null
        pendingAnswer = null
        waiting.complete(text)
    }

    fun clearConsole() {
        console.clear()
        partialLine.clear()
    }

    fun clearWebLog() {
        webLog.clear()
    }

    private fun recordWebEvent(event: WebEvent) {
        webLog += event
        while (webLog.size > MAX_WEB_EVENTS) webLog.removeAt(0)
        if (event.kind == WebEvent.Kind.SERVER) {
            listeningUrl = if (event.detail == "listening") event.target else null
        }
    }

    private inner class EditorIo : RuntimeIo {
        override fun write(text: String) {
            val pieces = text.split("\n")
            partialLine.append(pieces.first())
            for (index in 1 until pieces.size) {
                console += ConsoleLine(partialLine.toString(), ConsoleKind.OUTPUT)
                partialLine.clear()
                partialLine.append(pieces[index])
            }
            // A runaway program should not eat all the memory in printed output.
            while (console.size > MAX_CONSOLE_LINES) console.removeAt(0)
        }

        override fun clear() {
            console.clear()
            partialLine.clear()
        }

        override fun highlight(blockId: String?) {
            highlightedBlockId = blockId
        }

        override suspend fun ask(prompt: String): String {
            flush()
            console += ConsoleLine(prompt, ConsoleKind.PROMPT)
            val deferred = CompletableDeferred<String>()
            pendingAnswer = deferred
            pendingPrompt = prompt
            return deferred.await()
        }

        fun flush() {
            if (partialLine.isNotEmpty()) {
                console += ConsoleLine(partialLine.toString(), ConsoleKind.OUTPUT)
                partialLine.clear()
            }
        }
    }

    // ------------------------------------------------------------- persistence

    fun saveAs(name: String) {
        val trimmed = name.trim().ifEmpty { "Untitled" }
        workspace = workspace.copy(name = trimmed)
        runCatching { store.save(trimmed, ProjectSerialization.encode(workspace)) }
            .onSuccess { statusMessage = "Saved \"$trimmed\"" }
            .onFailure { statusMessage = "Could not save: ${it.message}" }
    }

    fun open(name: String) {
        runCatching {
            val text = store.load(name) ?: error("\"$name\" is not there any more")
            replaceWorkspace(ProjectSerialization.decode(text))
        }
            .onSuccess { statusMessage = "Opened \"$name\"" }
            .onFailure { statusMessage = "Could not open: ${it.message}" }
    }

    fun deleteProject(name: String) {
        runCatching { store.delete(name) }
            .onSuccess { statusMessage = "Deleted \"$name\"" }
            .onFailure { statusMessage = "Could not delete: ${it.message}" }
    }

    fun savedProjects(): List<String> = runCatching { store.list() }.getOrDefault(emptyList())

    fun newProject() {
        replaceWorkspace(Workspace(name = "Untitled"))
        console.clear()
    }

    fun loadSample(sample: Workspace) {
        replaceWorkspace(sample)
        console.clear()
        statusMessage = "Loaded \"${sample.name}\""
    }

    companion object {
        const val MIN_ZOOM = 0.4f
        const val MAX_ZOOM = 2.5f

        private const val MAX_CONSOLE_LINES = 2000
        private const val MAX_WEB_EVENTS = 500

        fun samples(): List<Workspace> = Samples.all()
    }
}
