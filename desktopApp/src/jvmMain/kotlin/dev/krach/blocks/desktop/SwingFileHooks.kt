package dev.krach.blocks.desktop

import dev.krach.blocks.ui.PlatformHooks
import java.awt.Desktop
import java.io.File
import java.net.URI
import javax.swing.JFileChooser
import javax.swing.filechooser.FileNameExtensionFilter

/** Import and export through the desktop's file chooser. */
class SwingFileHooks : PlatformHooks {

    override val supportsFiles: Boolean = true

    override val canOpenUrls: Boolean
        get() = Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)

    override fun openUrl(url: String) {
        runCatching { Desktop.getDesktop().browse(URI(url)) }
    }

    override fun exportFile(suggestedName: String, contents: String) {
        val chooser = JFileChooser().apply {
            dialogTitle = "Export"
            selectedFile = File(suggestedName)
            applyFilterFor(suggestedName)
        }
        if (chooser.showSaveDialog(null) != JFileChooser.APPROVE_OPTION) return
        val target = chooser.selectedFile ?: return
        runCatching { target.writeText(contents) }
    }

    override fun importFile(onLoaded: (String) -> Unit) {
        val chooser = JFileChooser().apply {
            dialogTitle = "Open a Krach Blocks project"
            fileFilter = FileNameExtensionFilter("Krach Blocks project (*.krach)", "krach")
        }
        if (chooser.showOpenDialog(null) != JFileChooser.APPROVE_OPTION) return
        val source = chooser.selectedFile ?: return
        runCatching { source.readText() }.onSuccess(onLoaded)
    }

    private fun JFileChooser.applyFilterFor(name: String) {
        fileFilter = if (name.endsWith(".kt")) {
            FileNameExtensionFilter("Kotlin source (*.kt)", "kt")
        } else {
            FileNameExtensionFilter("Krach Blocks project (*.krach)", "krach")
        }
    }
}
