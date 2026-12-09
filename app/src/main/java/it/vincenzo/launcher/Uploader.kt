package it.vincenzo.launcher

import java.net.HttpURLConnection
import java.net.URL

/**
 * Invia il rapporto al Worker Cloudflare "launcher-rapporti" (Claude lo legge da lì).
 * La chiave sta nell'APK pubblico: permette solo di consegnare rapporti (max 200 kB), non di leggerli.
 */
object Uploader {
    private const val ENDPOINT = "https://launcher-rapporti.vincenzociriello91.workers.dev/rapporto"
    private const val CHIAVE = "ff944227467b9a6555bc878dbecbae3806bcfa6fcfaf4aaa"

    /** Invio in un thread a parte. wait = true aspetta fino a 3 s (crash, aggiornamento: il processo sta per morire). */
    fun send(json: String, wait: Boolean) {
        val t = Thread {
            try {
                val c = URL(ENDPOINT).openConnection() as HttpURLConnection
                c.requestMethod = "POST"
                c.doOutput = true
                c.connectTimeout = 8000
                c.readTimeout = 8000
                c.setRequestProperty("x-chiave", CHIAVE)
                c.setRequestProperty("content-type", "application/json")
                c.outputStream.use { it.write(json.toByteArray(Charsets.UTF_8)) }
                c.responseCode
                c.disconnect()
            } catch (e: Exception) {
                // shortcut: nessun nuovo tentativo, il file resta in Download/Launcher_report; ritentare se i rapporti non arrivano
            }
        }
        t.start()
        if (wait) t.join(3000)
    }
}
