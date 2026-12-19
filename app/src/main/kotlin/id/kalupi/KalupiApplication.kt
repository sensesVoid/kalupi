package id.kalupi

import android.app.Application

class KalupiApplication : Application() {
    val container: AppContainer = AppContainer(applicationContext)
}