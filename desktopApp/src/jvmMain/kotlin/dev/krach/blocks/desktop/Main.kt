package dev.krach.blocks.desktop

import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import dev.krach.blocks.net.KtorWebAccess
import dev.krach.blocks.project.FileProjectStore
import dev.krach.blocks.ui.KrachApp
import java.io.File

fun main() = application {
    val store = FileProjectStore(desktopProjectDirectory())
    val web = KtorWebAccess()
    val windowState = rememberWindowState(size = DpSize(1360.dp, 900.dp))

    Window(
        onCloseRequest = ::exitApplication,
        title = "Krach Blocks",
        state = windowState,
    ) {
        KrachApp(store = store, hooks = SwingFileHooks(), webAccess = web)
    }
}

/**
 * Where projects live on each desktop, following the platform's own convention so they survive an
 * app update and turn up where a user would look for them.
 */
internal fun desktopProjectDirectory(): File {
    val home = File(System.getProperty("user.home") ?: ".")
    val os = (System.getProperty("os.name") ?: "").lowercase()
    val base = when {
        os.contains("win") -> System.getenv("APPDATA")?.let(::File) ?: File(home, "AppData/Roaming")
        os.contains("mac") -> File(home, "Library/Application Support")
        else -> System.getenv("XDG_DATA_HOME")?.let(::File) ?: File(home, ".local/share")
    }
    return File(base, "krach-blocks").also { it.mkdirs() }
}
