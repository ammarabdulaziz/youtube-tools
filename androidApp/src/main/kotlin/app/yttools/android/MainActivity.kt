package app.yttools.android

import android.Manifest
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import app.yttools.ui.App

class MainActivity : ComponentActivity() {
    private val app get() = application as ToolsApp
    private var onPicked: ((Uri?) -> Unit)? = null
    private val picker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { onPicked?.invoke(it); onPicked = null }
    private val notify = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT), SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT))
        app.platform.activity = this
        setContent {
            BackHandler(app.model.canGoBack) { app.model.back() }
            App(app.model)
        }
        if (savedInstanceState == null) receive(intent)
    }

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); receive(intent) }
    override fun onDestroy() { if (app.platform.activity === this) app.platform.activity = null; super.onDestroy() }

    /** Share > YouTube Tools from the YouTube app lands here. */
    private fun receive(i: Intent?) {
        if (i?.action == Intent.ACTION_SEND) i.getStringExtra(Intent.EXTRA_TEXT)?.let { app.model.openText(it) }
    }

    fun pick(types: Array<String>, done: (Uri?) -> Unit) { onPicked = done; picker.launch(types) }

    fun askNotifications() {
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) notify.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
}
