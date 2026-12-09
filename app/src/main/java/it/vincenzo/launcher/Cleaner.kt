package it.vincenzo.launcher

import android.app.ActivityManager
import android.content.Context

object Cleaner {
    class Result(val killed: List<String>, val ramBeforeMb: Long, val ramAfterMb: Long, val cacheBytes: Long)

    /**
     * Chiude i processi in background delle app non consentite e svuota la cache del launcher.
     * shortcut: senza root/Shizuku la cache delle altre app non è raggiungibile e Android può riavviare i processi chiusi.
     */
    fun run(context: Context, keep: Set<String>): Result {
        val am = context.getSystemService(ActivityManager::class.java)
        fun freeMb(): Long {
            val mi = ActivityManager.MemoryInfo()
            am.getMemoryInfo(mi)
            return mi.availMem / 1_048_576
        }

        val before = freeMb()
        val killed = (Apps.packages(context) - keep - context.packageName).toList()
        killed.forEach { am.killBackgroundProcesses(it) }

        val cache = context.cacheDir.walkBottomUp().filter { it.isFile }.sumOf { it.length() }
        context.cacheDir.listFiles()?.forEach { it.deleteRecursively() }

        Thread.sleep(700)
        return Result(killed, before, freeMb(), cache)
    }
}
