package dev.krach.blocks.android

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import dev.krach.blocks.net.KtorWebAccess
import dev.krach.blocks.project.FileProjectStore
import dev.krach.blocks.ui.KrachApp
import java.io.File

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val store = FileProjectStore(File(filesDir, "projects").also { it.mkdirs() })
        val web = KtorWebAccess()
        setContent {
            // Blocks get a little bigger on a phone, because fingers are not mouse pointers.
            KrachApp(store = store, touchSized = true, webAccess = web)
        }
    }
}
