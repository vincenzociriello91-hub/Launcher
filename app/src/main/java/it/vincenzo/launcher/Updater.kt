package it.vincenzo.launcher

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

object Updater {
    class Info(val code: Int, val name: String, val apkUrl: String)

    private const val URL_LATEST = "https://api.github.com/repos/vincenzociriello91-hub/Launcher/releases/latest"

    /** Ultima Release pubblicata (tag "v<versionCode>"), oppure null se non raggiungibile o senza APK. */
    fun latest(): Info? {
        val c = URL(URL_LATEST).openConnection() as HttpURLConnection
        c.connectTimeout = 8000
        c.readTimeout = 8000
        c.setRequestProperty("Accept", "application/vnd.github+json")
        try {
            if (c.responseCode != 200) return null
            val j = JSONObject(c.inputStream.bufferedReader().use { it.readText() })
            val tag = j.getString("tag_name")
            val code = tag.removePrefix("v").toIntOrNull() ?: return null
            val assets = j.getJSONArray("assets")
            for (i in 0 until assets.length()) {
                val a = assets.getJSONObject(i)
                if (a.getString("name").endsWith(".apk")) {
                    return Info(code, j.optString("name", tag), a.getString("browser_download_url"))
                }
            }
            return null
        } finally {
            c.disconnect()
        }
    }
}
