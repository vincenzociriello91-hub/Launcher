package it.vincenzo.launcher

import android.app.ActivityManager
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.hardware.Sensor
import android.hardware.display.DisplayManager
import android.hardware.SensorManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.PowerManager
import android.os.StatFs
import android.os.SystemClock
import android.provider.Settings
import android.view.Display
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

/**
 * Rapporto diagnostico: ciò che Termux non riesce a leggere (schermo, impostazioni, app, sensori, fotocamere, batteria).
 * Ogni voce è protetta: se il sistema nega un dato, il rapporto scrive l'errore e prosegue.
 */
object Diagnostics {
    private fun safe(block: () -> Any?): Any? = try {
        block() ?: JSONObject.NULL
    } catch (e: Throwable) {
        "errore: ${e.javaClass.simpleName}"
    }

    private fun obj(vararg p: Pair<String, () -> Any?>): JSONObject {
        val o = JSONObject()
        p.forEach { o.put(it.first, safe(it.second)) }
        return o
    }

    fun collect(a: Context, percent: Int, low: Boolean, threshold: Int) {
        val cr = a.contentResolver
        fun g(k: String) = Settings.Global.getString(cr, k)
        fun s(k: String) = Settings.System.getString(cr, k)
        val pm = a.getSystemService(PowerManager::class.java)
        val bm = a.getSystemService(BatteryManager::class.java)
        val sticky = a.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))

        val disp = a.getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY)
        val schermo = obj(
            "pixel" to { "${a.resources.displayMetrics.widthPixels}x${a.resources.displayMetrics.heightPixels}" },
            "dpi" to { a.resources.displayMetrics.densityDpi },
            "scala_font" to { a.resources.configuration.fontScale },
            "frequenza_hz" to { disp?.refreshRate },
            "modi" to {
                JSONArray(disp?.supportedModes?.map { "${it.physicalWidth}x${it.physicalHeight}@${it.refreshRate}" })
            },
            "luminosita" to { s("screen_brightness") },
            "luminosita_auto" to { s("screen_brightness_mode") },
            "spegnimento_ms" to { s("screen_off_timeout") },
            "tema_scuro" to { (a.resources.configuration.uiMode and 0x30) == 0x20 },
        )

        val impostazioni = obj(
            "risparmio_energetico" to { g("low_power") },
            "risparmio_scatta_a" to { g("low_power_trigger_level") },
            "risparmio_attivo_ora" to { pm.isPowerSaveMode },
            "batteria_adattiva" to { g("adaptive_battery_management_enabled") },
            "app_standby" to { g("app_standby_enabled") },
            "animazioni_finestre" to { g("window_animation_scale") },
            "animazioni_transizioni" to { g("transition_animation_scale") },
            "animazioni_durata" to { g("animator_duration_scale") },
            "wifi" to { g("wifi_on") },
            "bluetooth" to { g("bluetooth_on") },
            "dati_mobili" to { g("mobile_data") },
            "aereo" to { g("airplane_mode_on") },
            "posizione" to { Settings.Secure.getString(cr, "location_mode") },
            "lingua" to { Locale.getDefault().toString() },
        )

        val batteria = obj(
            "percentuale" to { percent },
            "soglia_risparmio" to { threshold },
            "modo_risparmio_launcher" to { low },
            "salute_percento" to { bm.getIntProperty(10).takeIf { it != Int.MIN_VALUE } },
            "cicli" to { sticky?.getIntExtra("android.os.extra.CYCLE_COUNT", -1)?.takeIf { it >= 0 } },
            "temperatura_c" to { (sticky?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0) / 10.0 },
            "tensione_mv" to { sticky?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0) },
            "stato_salute" to { sticky?.getIntExtra(BatteryManager.EXTRA_HEALTH, 0) },
            "in_carica" to { sticky?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) },
            "carica_uah" to { bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER) },
            "corrente_ua" to { bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW) },
            "corrente_media_ua" to { bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_AVERAGE) },
            "ottimizzazione_batteria_ignorata" to { pm.isIgnoringBatteryOptimizations(a.packageName) },
            "stato_termico" to { pm.currentThermalStatus },
            "margine_termico" to { pm.getThermalHeadroom(10).toDouble().takeIf { !it.isNaN() } },
            "fascia_standby_launcher" to { a.getSystemService(UsageStatsManager::class.java).appStandbyBucket },
            "schermo_acceso" to { pm.isInteractive },
            "doze" to { pm.isDeviceIdleMode },
        )

        val memoria = obj(
            "ram" to {
                val mi = ActivityManager.MemoryInfo()
                a.getSystemService(ActivityManager::class.java).getMemoryInfo(mi)
                JSONObject().put("totale_mb", mi.totalMem shr 20).put("libera_mb", mi.availMem shr 20)
                    .put("soglia_mb", mi.threshold shr 20).put("poca_memoria", mi.lowMemory)
            },
            "heap_app_mb" to { a.getSystemService(ActivityManager::class.java).memoryClass },
            "dati" to {
                val st = StatFs(Environment.getDataDirectory().path)
                JSONObject().put("totale_gb", st.totalBytes shr 30).put("libero_gb", st.availableBytes shr 30)
            },
            "acceso_da_min" to { SystemClock.elapsedRealtime() / 60000 },
        )

        val base = Apps.base(a)
        val app = obj(
            "avviabili" to { Apps.launchable(a).size },
            "di_base" to { JSONArray(base.sorted()) },
            "installate_dall_utente" to {
                val pk = a.packageManager
                JSONArray(
                    Apps.launchable(a).filter {
                        (pk.getApplicationInfo(it.pkg, 0).flags and ApplicationInfo.FLAG_SYSTEM) == 0
                    }.map { "${it.label} (${it.pkg})" },
                )
            },
        )

        val sensori = safe {
            JSONArray(
                a.getSystemService(SensorManager::class.java).getSensorList(Sensor.TYPE_ALL)
                    .map { "${it.stringType} | ${it.name} | ${it.vendor} | ${it.power} mA${if (it.isWakeUpSensor) " | wakeup" else ""}" },
            )
        }

        val fotocamere = safe {
            val cm = a.getSystemService(CameraManager::class.java)
            JSONArray(
                cm.cameraIdList.map { id ->
                    val c = cm.getCameraCharacteristics(id)
                    val lato = when (c.get(CameraCharacteristics.LENS_FACING)) {
                        CameraCharacteristics.LENS_FACING_FRONT -> "frontale"
                        CameraCharacteristics.LENS_FACING_BACK -> "posteriore"
                        else -> "esterna"
                    }
                    val px = c.get(CameraCharacteristics.SENSOR_INFO_PIXEL_ARRAY_SIZE)
                    val fl = c.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)?.joinToString(",")
                    "id $id | $lato | ${px?.width}x${px?.height} | focali $fl"
                },
            )
        }

        // Serve l'accesso ai dati di utilizzo (menu → Tempo di schermo); senza, l'elenco resta vuoto
        val uso = safe {
            val us = a.getSystemService(android.app.usage.UsageStatsManager::class.java)
            val now = System.currentTimeMillis()
            val tot = HashMap<String, Long>()
            us.queryUsageStats(android.app.usage.UsageStatsManager.INTERVAL_DAILY, now - 7 * 86_400_000L, now)
                .forEach { tot[it.packageName] = (tot[it.packageName] ?: 0L) + it.totalTimeInForeground }
            if (tot.isEmpty()) "non concesso" else JSONArray(
                tot.entries.sortedByDescending { it.value }.take(15).map { "${it.key} | ${it.value / 60_000} min" },
            )
        }

        Report.event(
            "diagnostica",
            "build" to Build.DISPLAY,
            "android_sdk" to Build.VERSION.SDK_INT,
            "patch" to Build.VERSION.SECURITY_PATCH,
            "schermo" to schermo,
            "impostazioni" to impostazioni,
            "batteria" to batteria,
            "memoria" to memoria,
            "app" to app,
            "sensori" to sensori,
            "fotocamere" to fotocamere,
            "uso_7_giorni" to uso,
        )
    }
}
