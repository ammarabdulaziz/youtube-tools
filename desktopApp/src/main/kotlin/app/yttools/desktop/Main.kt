package app.yttools.desktop

import androidx.compose.foundation.draganddrop.dragAndDropTarget
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draganddrop.DragAndDropEvent
import androidx.compose.ui.draganddrop.DragAndDropTarget
import androidx.compose.ui.draganddrop.awtTransferable
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import app.yttools.core.AppModel
import app.yttools.core.Tab
import app.yttools.ui.App
import java.awt.Dimension
import java.awt.datatransfer.DataFlavor
import java.io.File
import javax.swing.JOptionPane
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch

@OptIn(ExperimentalComposeUiApi::class)
fun main() {
    val platform = MacPlatform()
    // yt-dlp and ffmpeg are separate processes and would outlive the app without this.
    Runtime.getRuntime().addShutdownHook(Thread { ProcessHandle.current().descendants().forEach { it.destroyForcibly() } })
    val scope = MainScope()
    application {
        val model = remember { AppModel(platform) }
        val state = rememberWindowState(size = DpSize(1120.dp, 780.dp))
        Window(
            onCloseRequest = {
                val busy = model.activeCount > 0
                if (!busy || JOptionPane.showConfirmDialog(platform.window, "Downloads are still running. Quit anyway?\nYou can retry them next time.", "YouTube Tools", JOptionPane.OK_CANCEL_OPTION) == JOptionPane.OK_OPTION) { model.saveNow(); exitApplication() }
            },
            state = state, title = "YouTube Tools",
        ) {
            LaunchedEffect(Unit) {
                platform.window = window
                window.minimumSize = Dimension(420, 560)
                for (k in listOf("apple.awt.fullWindowContent", "apple.awt.transparentTitleBar")) window.rootPane.putClientProperty(k, true)
                window.rootPane.putClientProperty("apple.awt.windowTitleVisible", false)
            }
            val drop = remember {
                object : DragAndDropTarget {
                    override fun onDrop(event: DragAndDropEvent): Boolean {
                        val t = event.awtTransferable
                        if (t.isDataFlavorSupported(DataFlavor.javaFileListFlavor)) {
                            val f = (t.getTransferData(DataFlavor.javaFileListFlavor) as List<*>).filterIsInstance<File>().firstOrNull() ?: return false
                            model.tab = Tab.CONVERT
                            scope.launch { model.useLocal(f) }
                            return true
                        }
                        if (t.isDataFlavorSupported(DataFlavor.stringFlavor)) { model.openText(t.getTransferData(DataFlavor.stringFlavor) as String); return true }
                        return false
                    }
                }
            }
            Box(Modifier.fillMaxSize().dragAndDropTarget({ true }, drop)) { App(model) }
        }
    }
}
