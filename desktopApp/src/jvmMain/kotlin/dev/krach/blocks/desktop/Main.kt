package dev.krach.blocks.desktop

import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import dev.krach.blocks.ui.KrachApp

fun main() = application {
    Window(onCloseRequest = ::exitApplication, title = "Krach Blocks") { KrachApp() }
}
