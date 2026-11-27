package org.trading.project

import android.app.Application
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin
import org.trading.project.di.appModule
import org.trading.project.di.installUncaughtExceptionLogging

class PaperTradingApplication : Application() {
    private val mutableForeground = MutableStateFlow(false)
    val foreground: StateFlow<Boolean> = mutableForeground.asStateFlow()

    override fun onCreate() {
        super.onCreate()
        installUncaughtExceptionLogging()
        startKoin {
            androidContext(this@PaperTradingApplication)
            modules(appModule(this@PaperTradingApplication))
        }
        // Background streaming is started from MainActivity.onStart: on Android 12+
        // foreground services may only be started while the app is user-visible.
    }

    fun setForeground(foreground: Boolean) {
        mutableForeground.value = foreground
    }
}
