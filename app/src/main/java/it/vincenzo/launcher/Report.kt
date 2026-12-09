package it.vincenzo.launcher

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Rapporto di sessione: tutti gli eventi dall'ultima scrittura, scritto come JSON in Download/Launcher_report.
 * Nessun token nell'app (l'APK è pubblico): i file si sincronizzano da lì.
 */
object Report {
    private var events = JSONArray()
    private val started = System.currentTimeMillis()

    private fun now(t: Long = System.currentTimeMillis()): String =
        SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.ITALY).format(Date(t))

    @Synchronized
    fun event(type: String, vararg data: Pair<String, Any?>) {
        val o = JSONObject().put("ora", now()).put("tipo", type)
        data.forEach { o.put(it.first, it.second ?: JSONObject.NULL) }
        events.put(o)
    }

    @Synchronized
    fun flush(context: Context, reason: String, error: Throwable? = null, wait: Boolean = false) {
        if (events.length() == 0 && error == null) return
        val root = JSONObject()
            .put("app", "Launcher")
            .put("versione", BuildConfig.VERSION_NAME)
            .put("motivo", reason)
            .put("sessione_iniziata", now(started))
            .put("scritto", now())
            .put("telefono", "${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE}")
            .put("eventi", events)
        if (error != null) root.put("errore", android.util.Log.getStackTraceString(error))
        val text = root.toString(2)
        try {
            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.ITALY).format(Date())
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, "Launcher_${stamp}_$reason.json")
                put(MediaStore.Downloads.MIME_TYPE, "application/json")
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/Launcher_report")
            }
            val uri = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return
            context.contentResolver.openOutputStream(uri)?.use { it.write(text.toByteArray()) }
            events = JSONArray()
        } catch (e: Exception) {
            // il rapporto non deve mai far cadere il launcher; gli eventi restano in memoria per il prossimo tentativo
        }
        Uploader.send(text, wait || error != null)
    }
}
