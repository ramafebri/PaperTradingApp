package org.trading.project.di

import android.util.Log
import org.trading.project.session.DiagnosticLogger

object AndroidDiagnosticLogger : DiagnosticLogger {
    override fun error(message: String, error: Throwable) {
        Log.e("PaperTrading", message, error)
    }
}

fun installUncaughtExceptionLogging() {
    val previous = Thread.getDefaultUncaughtExceptionHandler()
    Thread.setDefaultUncaughtExceptionHandler { thread, error ->
        AndroidDiagnosticLogger.error("Uncaught exception on ${thread.name}", error)
        previous?.uncaughtException(thread, error)
    }
}
