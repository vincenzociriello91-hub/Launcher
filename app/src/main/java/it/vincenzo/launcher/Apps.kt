package it.vincenzo.launcher

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.provider.MediaStore
import android.provider.Settings
import android.provider.Telephony
import android.telecom.TelecomManager

class AppEntry(val label: String, val pkg: String)

object Apps {
    private fun launcherIntent() = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)

    fun launchable(context: Context): List<AppEntry> {
        val pm = context.packageManager
        return pm.queryIntentActivities(launcherIntent(), 0)
            .filter { it.activityInfo.packageName != context.packageName }
            .distinctBy { it.activityInfo.packageName }
            .map { AppEntry(it.loadLabel(pm).toString(), it.activityInfo.packageName) }
            .sortedBy { it.label.lowercase() }
    }

    fun packages(context: Context): Set<String> =
        context.packageManager.queryIntentActivities(launcherIntent(), 0)
            .map { it.activityInfo.packageName }
            .toSet()

    /** App autorizzate scelte dall'utente (pressione lunga su un'app). */
    fun allowed(prefs: SharedPreferences): Set<String> = prefs.getStringSet("allowed", emptySet()) ?: emptySet()

    /** App fisse in Home (tocco lungo → "Fissa in Home"); finché non ne scegli, le app di base. */
    fun pinned(prefs: SharedPreferences, context: Context): Set<String> =
        prefs.getStringSet("pinned", null) ?: base(context)

    /** App sempre consentite: telefono, messaggi, fotocamera, impostazioni, tastiera in uso e il launcher stesso. */
    fun base(context: Context): Set<String> {
        val s = mutableSetOf("com.android.settings", context.packageName)
        context.getSystemService(TelecomManager::class.java)?.defaultDialerPackage?.let { s.add(it) }
        Telephony.Sms.getDefaultSmsPackage(context)?.let { s.add(it) }
        context.packageManager.resolveActivity(Intent(MediaStore.ACTION_IMAGE_CAPTURE), 0)
            ?.activityInfo?.packageName?.let { s.add(it) }
        Settings.Secure.getString(context.contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)
            ?.substringBefore('/')?.let { s.add(it) }
        return s
    }
}
