package app.yttools.android

import android.app.Application
import app.yttools.core.AppModel

class ToolsApp : Application() {
    lateinit var platform: AndroidPlatform
    val model by lazy { AppModel(platform) }
    override fun onCreate() { super.onCreate(); platform = AndroidPlatform(this) }
}
