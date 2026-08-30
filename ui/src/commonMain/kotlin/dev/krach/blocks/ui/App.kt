package dev.krach.blocks.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.AlertDialog
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.krach.blocks.layout.LayoutMetrics
import dev.krach.blocks.model.Workspace
import dev.krach.blocks.net.NoWebAccess
import dev.krach.blocks.net.WebAccess
import dev.krach.blocks.project.ProjectSerialization
import dev.krach.blocks.project.ProjectStore
import dev.krach.blocks.project.Samples
import kotlinx.coroutines.delay

/** Things only a particular platform can do, such as opening a real file dialog. */
interface PlatformHooks {
    val supportsFiles: Boolean

    /** Asks the user where to put [contents], with [suggestedName] pre-filled. */
    fun exportFile(suggestedName: String, contents: String)

    /** Asks the user for a file and hands back its text. */
    fun importFile(onLoaded: (String) -> Unit)

    /** Opens a web address, for platforms that have somewhere to open it. */
    fun openUrl(url: String): Unit = Unit

    /** False where [openUrl] would do nothing, so the editor can leave the button out. */
    val canOpenUrls: Boolean get() = false
}

@Composable
fun KrachApp(
    store: ProjectStore,
    hooks: PlatformHooks? = null,
    initialWorkspace: Workspace = Samples.default(),
    touchSized: Boolean = false,
    /** What the web blocks talk through. Without one they fail with a friendly message. */
    webAccess: WebAccess = NoWebAccess,
) {
    var darkMode by remember { mutableStateOf<Boolean?>(null) }
    val systemDark = isSystemInDarkTheme()
    val dark = darkMode ?: systemDark

    KrachTheme(darkTheme = dark) {
        val scope = rememberCoroutineScope()
        val state = remember { EditorState(initialWorkspace, store, scope, webAccess) }
        val measurer = rememberTextMeasurer()
        val textMeasure = remember(measurer) { ComposeTextMeasure(measurer) }
        val density = androidx.compose.ui.platform.LocalDensity.current
        // Blocks are laid out in pixels; on a phone everything is scaled up for fingers.
        val metrics = remember(density.density, touchSized) {
            LayoutMetrics().scaled(density.density * if (touchSized) 1.15f else 1f)
        }
        remember(metrics, textMeasure) { state.configureLayout(metrics, textMeasure) }

        LaunchedEffect(state.statusMessage) {
            if (state.statusMessage != null) {
                delay(2600)
                state.statusMessage = null
            }
        }

        // Only offered when the platform can actually open a browser.
        val openUrl: ((String) -> Unit)? = hooks
            ?.takeIf { it.canOpenUrls }
            ?.let { platform -> { url: String -> platform.openUrl(url) } }

        BoxWithConstraints(Modifier.fillMaxSize()) {
            val wide = maxWidth >= 1000.dp
            // A phone cannot spare five rows of toolbar, so most of it moves into the menu.
            val compact = maxWidth < 700.dp
            val paletteWidth = if (compact) 168.dp else 210.dp
            // On a phone the palette eats most of the canvas, so it can be folded away.
            var showPalette by remember { mutableStateOf(true) }

            Surface(color = MaterialTheme.colorScheme.background) {
                Box(Modifier.fillMaxSize()) {
                    Column(Modifier.fillMaxSize()) {
                        TopBar(
                            state = state,
                            hooks = hooks,
                            dark = dark,
                            compact = compact,
                            paletteShown = showPalette,
                            onTogglePalette = { showPalette = !showPalette },
                            onToggleTheme = { darkMode = !dark },
                        )
                        HorizontalDivider()

                        Row(Modifier.weight(1f).fillMaxWidth()) {
                            if (showPalette) {
                                Palette(
                                    state = state,
                                    measurer = measurer,
                                    modifier = Modifier.width(paletteWidth).fillMaxHeight(),
                                    compact = compact,
                                )
                            }
                            EditorCanvas(
                                state = state,
                                measurer = measurer,
                                modifier = Modifier.weight(1f).fillMaxHeight(),
                            )
                            if (wide) {
                                OutputPanel(
                                    state = state,
                                    modifier = Modifier.width(380.dp).fillMaxHeight(),
                                    onOpenUrl = openUrl,
                                )
                            }
                        }

                        if (!wide) {
                            HorizontalDivider()
                            OutputPanel(state, Modifier.fillMaxWidth().height(230.dp), openUrl)
                        }

                        state.statusMessage?.let { message ->
                            Surface(color = MaterialTheme.colorScheme.secondaryContainer) {
                                Text(
                                    text = message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                                )
                            }
                        }
                    }

                    DragOverlay(state, measurer)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TopBar(
    state: EditorState,
    hooks: PlatformHooks?,
    dark: Boolean,
    compact: Boolean,
    paletteShown: Boolean,
    onTogglePalette: () -> Unit,
    onToggleTheme: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    var samplesOpen by remember { mutableStateOf(false) }
    var speedOpen by remember { mutableStateOf(false) }
    var openDialog by remember { mutableStateOf(false) }
    var saveDialog by remember { mutableStateOf(false) }
    var renameDialog by remember { mutableStateOf(false) }

    Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 2.dp) {
        // Wraps onto a second line rather than scrolling: on desktop a scrolling toolbar can put
        // Menu - and with it Save, Open and the examples - somewhere the user cannot reach.
        FlowRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (state.running) {
                Button(onClick = { state.stop() }) { Text("Stop") }
            } else {
                Button(onClick = { state.run() }) { Text("Run") }
            }

            OutlinedButton(onClick = { state.undo() }, enabled = state.canUndo) { Text("Undo") }
            OutlinedButton(onClick = { state.redo() }, enabled = state.canRedo) { Text("Redo") }

            Box {
                if (!compact) {
                    OutlinedButton(onClick = { speedOpen = true }) { Text(speedLabel(state.stepDelayMs)) }
                }
                DropdownMenu(expanded = speedOpen, onDismissRequest = { speedOpen = false }) {
                    listOf(0L to "Full speed", 60L to "Watch it run", 250L to "Slow motion")
                        .forEach { (delayMs, label) ->
                            DropdownMenuItem(
                                text = { Text(label) },
                                onClick = {
                                    state.stepDelayMs = delayMs
                                    speedOpen = false
                                },
                            )
                        }
                }
            }

            if (!compact) {
                OutlinedButton(onClick = { state.zoomTo(state.zoom - 0.15f) }) { Text("−") }
                Text(
                    text = "${(state.zoom * 100).toInt()}%",
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.height(40.dp).wrapContentHeight(Alignment.CenterVertically),
                )
                OutlinedButton(onClick = { state.zoomTo(state.zoom + 0.15f) }) { Text("+") }
                OutlinedButton(onClick = { state.resetView() }) { Text("Recentre") }
            }

            OutlinedButton(onClick = onTogglePalette) {
                Text(if (compact) "Blocks" else if (paletteShown) "Hide blocks" else "Show blocks")
            }

            if (!compact && state.selectedBlockId != null) {
                OutlinedButton(onClick = { state.duplicateSelected() }) { Text("Duplicate") }
                OutlinedButton(onClick = { state.deleteSelected() }) { Text("Delete") }
            }

            // A button rather than a text field: an outlined field in a toolbar row draws its
            // border straight through the floating label, and this reads better anyway.
            OutlinedButton(onClick = { renameDialog = true }) {
                Text(
                    text = state.workspace.name.ifBlank { "Untitled" },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 170.dp),
                )
            }

            Box {
                OutlinedButton(onClick = { menuOpen = true }) { Text("Menu") }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    if (compact) {
                        DropdownMenuItem(
                            text = { Text("Zoom in") },
                            onClick = { menuOpen = false; state.zoomTo(state.zoom + 0.15f) },
                        )
                        DropdownMenuItem(
                            text = { Text("Zoom out") },
                            onClick = { menuOpen = false; state.zoomTo(state.zoom - 0.15f) },
                        )
                        DropdownMenuItem(
                            text = { Text("Recentre (${(state.zoom * 100).toInt()}%)") },
                            onClick = { menuOpen = false; state.resetView() },
                        )
                        DropdownMenuItem(
                            text = { Text("Speed: ${speedLabel(state.stepDelayMs)}") },
                            onClick = { menuOpen = false; speedOpen = true },
                        )
                        if (state.selectedBlockId != null) {
                            HorizontalDivider()
                            DropdownMenuItem(
                                text = { Text("Duplicate block") },
                                onClick = { menuOpen = false; state.duplicateSelected() },
                            )
                            DropdownMenuItem(
                                text = { Text("Delete block") },
                                onClick = { menuOpen = false; state.deleteSelected() },
                            )
                        }
                        HorizontalDivider()
                    }
                    DropdownMenuItem(
                        text = { Text("New project") },
                        onClick = { menuOpen = false; state.newProject() },
                    )
                    DropdownMenuItem(
                        text = { Text("Examples...") },
                        onClick = { menuOpen = false; samplesOpen = true },
                    )
                    HorizontalDivider()
                    DropdownMenuItem(
                        text = { Text("Save") },
                        onClick = { menuOpen = false; state.saveAs(state.workspace.name) },
                    )
                    DropdownMenuItem(
                        text = { Text("Open...") },
                        onClick = { menuOpen = false; openDialog = true },
                    )
                    DropdownMenuItem(
                        text = { Text("Save as...") },
                        onClick = { menuOpen = false; saveDialog = true },
                    )
                    if (hooks != null && hooks.supportsFiles) {
                        HorizontalDivider()
                        FileMenuItems(state, hooks) { menuOpen = false }
                    }
                    HorizontalDivider()
                    DropdownMenuItem(
                        text = { Text(if (state.showHighlights) "Hide run highlight" else "Show run highlight") },
                        onClick = { menuOpen = false; state.showHighlights = !state.showHighlights },
                    )
                    DropdownMenuItem(
                        text = { Text(if (dark) "Light theme" else "Dark theme") },
                        onClick = { menuOpen = false; onToggleTheme() },
                    )
                }

                DropdownMenu(expanded = samplesOpen, onDismissRequest = { samplesOpen = false }) {
                    EditorState.samples().forEach { sample ->
                        DropdownMenuItem(
                            text = { Text(sample.name) },
                            onClick = { samplesOpen = false; state.loadSample(sample) },
                        )
                    }
                }
            }
        }
    }

    if (openDialog) {
        OpenProjectDialog(state) { openDialog = false }
    }
    if (saveDialog) {
        SaveProjectDialog(state) { saveDialog = false }
    }
    if (renameDialog) {
        RenameProjectDialog(state) { renameDialog = false }
    }
}

/** Import and export straight to files, on the platforms that have a file chooser. */
@Composable
private fun FileMenuItems(state: EditorState, hooks: PlatformHooks, onChosen: () -> Unit) {
    DropdownMenuItem(
        text = { Text("Export project file...") },
        onClick = {
            onChosen()
            hooks.exportFile("${state.workspace.name}.krach", ProjectSerialization.encode(state.workspace))
        },
    )
    DropdownMenuItem(
        text = { Text("Import project file...") },
        onClick = {
            onChosen()
            hooks.importFile { text ->
                runCatching { state.replaceWorkspace(ProjectSerialization.decode(text)) }
                    .onFailure { state.statusMessage = it.message }
            }
        },
    )
    DropdownMenuItem(
        text = { Text("Export Kotlin...") },
        onClick = {
            onChosen()
            hooks.exportFile("${state.workspace.name}.kt", state.generatedKotlin)
        },
    )
}

@Composable
private fun RenameProjectDialog(state: EditorState, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf(state.workspace.name) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Project name") },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                singleLine = true,
                label = { Text("Name") },
            )
        },
        confirmButton = {
            TextButton(onClick = { state.rename(name); onDismiss() }) { Text("Rename") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

private fun speedLabel(delayMs: Long): String = when {
    delayMs <= 0L -> "Full speed"
    delayMs < 150L -> "Watch it run"
    else -> "Slow motion"
}

@Composable
private fun OpenProjectDialog(state: EditorState, onDismiss: () -> Unit) {
    val projects = remember { state.savedProjects() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Open a project") },
        text = {
            Column {
                if (projects.isEmpty()) {
                    Text("Nothing saved yet. Projects are kept in ${state.store.label}.")
                }
                projects.forEach { name ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        TextButton(onClick = { state.open(name); onDismiss() }) { Text(name) }
                        TextButton(onClick = { state.deleteProject(name); onDismiss() }) { Text("Delete") }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}

@Composable
private fun SaveProjectDialog(state: EditorState, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf(state.workspace.name) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Save project as") },
        text = {
            Column {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    singleLine = true,
                    label = { Text("Name") },
                )
                Text(
                    text = "Saved in ${state.store.label}",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { state.saveAs(name); onDismiss() }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
