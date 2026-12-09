package it.vincenzo.launcher

import android.app.Application

class LauncherApp : Application() {
    override fun onCreate() {
        super.onCreate()
        // Chiusura per errore: scrive subito il rapporto con la traccia dell'errore, poi lascia fare al sistema
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            try {
                Report.event("crash", "thread" to thread.name)
                Report.flush(this, "crash", error)
            } catch (_: Throwable) {
                // il gestore non deve mai nascondere l'errore originale al sistema
            }
            previous?.uncaughtException(thread, error)
        }
        // Dopo il gestore degli errori, così un problema qui finisce nel rapporto invece di impedire l'avvio
        try {
            SelfUpdate.schedule(this)
        } catch (e: Throwable) {
            Report.event("errore_pianificazione", "messaggio" to e.toString())
        }
    }
}
