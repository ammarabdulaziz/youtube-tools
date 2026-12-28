package app.yttools.android

import android.Manifest
import android.app.UiModeManager
import android.content.Intent
import android.content.res.Configuration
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
import androidx.compose.runtime.LaunchedEffect
import app.yttools.core.Theme
import app.yttools.ui.App
import app.yttools.ui.isDark

class MainActivity : ComponentActivity() {
    private val app get() = application as ToolsApp
    private var onPicked: ((Uri?) -> Unit)? = null
    private val picker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { onPicked?.invoke(it); onPicked = null }
    private val notify = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        app.platform.activity = this
        setContent {
            val dark = app.model.isDark()
            val theme = app.model.settings.theme
            // Android remembers this, so the launch screen matches the chosen mode as well.
            LaunchedEffect(theme) {
                if (Build.VERSION.SDK_INT >= 31) getSystemService(UiModeManager::class.java).setApplicationNightMode(when (theme) { Theme.AUTO -> UiModeManager.MODE_NIGHT_AUTO; Theme.LIGHT -> UiModeManager.MODE_NIGHT_NO; Theme.DARK -> UiModeManager.MODE_NIGHT_YES })
            }
            // The theme can change while the app is open, and the status bar icons have to follow.
            LaunchedEffect(dark) { darkBars = dark; clearBars() }
            BackHandler(app.model.canGoBack) { app.model.back() }
            App(app.model, dark)
        }
        if (savedInstanceState == null) receive(intent)
    }

    private var darkBars = false
    private fun clearBars() {
        val bars = if (darkBars) SystemBarStyle.dark(Color.TRANSPARENT) else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        enableEdgeToEdge(bars, bars)
    }

    /** Some phones put their own shade back behind the navigation buttons after a theme change. */
    override fun onConfigurationChanged(newConfig: Configuration) { super.onConfigurationChanged(newConfig); window.decorView.post(::clearBars) }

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
