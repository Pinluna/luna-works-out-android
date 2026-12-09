package dev.luna.worksout

import android.app.Application
import android.content.Context
import org.osmdroid.config.Configuration
import java.io.File

class LunaApp : Application() {
    override fun onCreate() {
        super.onCreate()
        // osmdroid keeps tiles and its config in app-private storage, so the map
        // does not need external storage access and uninstalling clears it.
        val config = Configuration.getInstance()
        config.load(this, getSharedPreferences("osmdroid", Context.MODE_PRIVATE))
        config.userAgentValue = packageName
        config.osmdroidBasePath = File(cacheDir, "osmdroid")
        config.osmdroidTileCache = File(cacheDir, "osmdroid/tiles")
    }
}
