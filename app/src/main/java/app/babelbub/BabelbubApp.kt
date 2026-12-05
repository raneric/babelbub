package app.babelbub

import android.app.Application
import app.babelbub.core.AppContainer

/** Creates the [AppContainer] once per process, so every screen and service shares it. */
class BabelbubApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
