package it.vincenzo.launcher

import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageInstaller
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Controllo giornaliero: rapporto di stato + aggiornamento automatico.
 * L'installazione parte solo a schermo spento (il processo del launcher viene riavviato dal sistema).
 */
object SelfUpdate {
    private const val JOB_ID = 1
    private const val PERIODO = 24 * 3600_000L
    private const val FINESTRA = 2 * 3600_000L

    fun schedule(c: Context) {
        val js = c.getSystemService(JobScheduler::class.java)
        if (js.getPendingJob(JOB_ID) != null) return
        js.schedule(
            JobInfo.Builder(JOB_ID, ComponentName(c, DailyJob::class.java))
                .setPeriodic(PERIODO, FINESTRA)
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setPersisted(true)
                .setBackoffCriteria(15 * 60_000L, JobInfo.BACKOFF_POLICY_LINEAR)
                .build(),
        )
    }

    /** Ritorna true se va ritentato (aggiornamento pronto ma schermo acceso). */
    fun daily(c: Context): Boolean {
        val prefs = c.getSharedPreferences("launcher", Context.MODE_PRIVATE)
        val info = Updater.latest()
        val sticky = c.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = sticky?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = sticky?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val percent = if (level >= 0 && scale > 0) level * 100 / scale else -1
        Diagnostics.collect(c, percent, prefs.getBoolean("low_ultimo", false), prefs.getInt("soglia", AUTO_THRESHOLD))
        Report.event("controllo_giornaliero", "installata" to BuildConfig.VERSION_CODE, "ultima" to info?.code)

        var retry = false
        if (info != null && info.code > BuildConfig.VERSION_CODE) {
            if (!c.packageManager.canRequestPackageInstalls()) {
                Report.event("aggiornamento_bloccato", "motivo" to "installazione da questa app non consentita")
            } else if (c.getSystemService(PowerManager::class.java).isInteractive) {
                Report.event("aggiornamento_rimandato", "motivo" to "schermo acceso")
                retry = true
            } else {
                val apk = download(c, info)
                Report.event("aggiornamento_avvio", "da" to BuildConfig.VERSION_CODE, "a" to info.code, "kb" to apk.length() / 1024)
                Report.flush(c, "aggiornamento", wait = true)
                install(c, apk)
                return false
            }
        }
        Report.flush(c, "giornaliero")
        return retry
    }

    private fun download(c: Context, info: Updater.Info): File {
        val f = File(c.cacheDir, "update.apk")
        val conn = URL(info.apkUrl).openConnection() as HttpURLConnection
        conn.connectTimeout = 15_000
        conn.readTimeout = 60_000
        try {
            conn.inputStream.use { i -> f.outputStream().use { o -> i.copyTo(o) } }
        } finally {
            conn.disconnect()
        }
        check(f.length() > 100_000) { "APK scaricato troppo piccolo: ${f.length()} byte" }
        return f
    }

    private fun install(c: Context, apk: File) {
        val pi = c.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
        params.setAppPackageName(c.packageName)
        if (Build.VERSION.SDK_INT >= 31) params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        val id = pi.createSession(params)
        pi.openSession(id).use { s ->
            s.openWrite("base.apk", 0, apk.length()).use { o ->
                apk.inputStream().use { it.copyTo(o) }
                s.fsync(o)
            }
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
            val esito = PendingIntent.getBroadcast(c, id, Intent(c, InstallResultReceiver::class.java), flags)
            s.commit(esito.intentSender)
        }
    }
}

class DailyJob : JobService() {
    override fun onStartJob(p: JobParameters): Boolean {
        Thread {
            var retry = false
            try {
                retry = SelfUpdate.daily(applicationContext)
            } catch (e: Throwable) {
                Report.event("errore_giornaliero", "messaggio" to e.toString())
                Report.flush(applicationContext, "errore_giornaliero")
            }
            jobFinished(p, retry)
        }.start()
        return true
    }

    override fun onStopJob(p: JobParameters) = true
}

/** Esito dell'installazione. Se il sistema chiede comunque conferma, il launcher la propone al prossimo avvio. */
class InstallResultReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        val stato = i.getIntExtra(PackageInstaller.EXTRA_STATUS, -999)
        if (stato == PackageInstaller.STATUS_SUCCESS) return
        Report.event("installazione", "stato" to stato, "messaggio" to i.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE))
        if (stato == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            c.getSharedPreferences("launcher", Context.MODE_PRIVATE).edit().putBoolean("aggiornamento_da_confermare", true).apply()
        }
        try {
            c.packageManager.packageInstaller.abandonSession(i.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, -1))
        } catch (e: Exception) {
            Report.event("errore_sessione", "messaggio" to e.toString())
        }
        Report.flush(c, "installazione", wait = true)
    }
}

/** Parte nella nuova versione appena installata. */
class UpdatedReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        File(c.cacheDir, "update.apk").delete()
        SelfUpdate.schedule(c)
        Report.event("aggiornato", "versione" to BuildConfig.VERSION_NAME, "codice" to BuildConfig.VERSION_CODE)
        Report.flush(c, "aggiornato", wait = true)
        try {
            c.startActivity(Intent(c, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: Exception) {
            Report.event("errore_riavvio", "messaggio" to e.toString())
        }
    }
}
