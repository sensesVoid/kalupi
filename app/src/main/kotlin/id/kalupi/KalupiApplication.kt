package id.kalupi

import android.app.Application

class KalupiApplication : Application() {
    // Lazy: the container needs a context, which is not available during construction.
    val container: AppContainer by lazy { AppContainer(this) }
}
