package it.vincenzo.launcher

import android.app.Application

class LauncherApp : Application() {
    override fun onCreate() {
        super.onCreate()
        SelfUpdate.schedule(this)
        // Chiusura per errore: scrive subito il rapporto con la traccia dell'errore, poi lascia fare al sistema
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            Report.event("crash", "thread" to thread.name)
            Report.flush(this, "crash", error)
            previous?.uncaughtException(thread, error)
        }
    }
}
