package app.babelbub

import android.app.Application
import android.util.Log
import app.babelbub.core.AppContainer
import app.babelbub.core.PerfLog

/** Creates the [AppContainer] once per process, so every screen and service shares it. */
class BabelbubApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        PerfLog.sink = { Log.i("Babelbub", it) }
        container = AppContainer(this)
    }
}
