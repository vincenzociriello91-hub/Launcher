package it.vincenzo.launcher

import android.app.Activity
import android.app.AlertDialog
import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.graphics.Typeface
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import android.text.Editable
import android.text.TextWatcher
import android.Manifest
import android.content.ContentUris
import android.content.pm.PackageManager
import android.provider.CalendarContract
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.widget.BaseAdapter
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextClock
import android.widget.TextView
import android.widget.Toast
import java.io.File

class MainActivity : Activity() {
    private lateinit var prefs: SharedPreferences
    private lateinit var root: LinearLayout
    private lateinit var clock: TextClock
    private lateinit var date: TextClock
    private lateinit var status: TextView
    private lateinit var search: EditText
    private lateinit var list: ListView
    private lateinit var hint: TextView
    private lateinit var next: TextView
    private var everything: List<AppEntry> = emptyList()
    private var drawer = false
    private lateinit var swipe: GestureDetector
    private val appsAdapter = AppsAdapter()

    private var all: List<AppEntry> = emptyList()
    private var loadedAt = 0L
    private var low = false
    private var modeKnown = false
    private var percent = -1
    private var chargeUah = -1
    private var avgUa = 0
    private var saver = false
    private var thermal = 0
    private var lastClean = 0L
    private var lastFlush = 0L
    private var cleanInfo = ""
    private var fg = 0xFFFFFFFF.toInt()

    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) = readBattery()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = getSharedPreferences("launcher", MODE_PRIVATE)

        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setOnApplyWindowInsetsListener { v, insets ->
                val b = insets.getInsets(WindowInsets.Type.systemBars())
                v.setPadding(dp(24), b.top + dp(16), dp(24), b.bottom + dp(8))
                insets
            }
        }
        clock = TextClock(this).apply {
            format12Hour = "HH:mm"
            format24Hour = "HH:mm"
            textSize = 88f
            typeface = Typeface.create("sans-serif-thin", Typeface.NORMAL)
            includeFontPadding = false
        }
        date = TextClock(this).apply {
            format12Hour = "EEEE d MMMM"
            format24Hour = "EEEE d MMMM"
            textSize = 13f
            letterSpacing = 0.12f
            isAllCaps = true
        }
        status = TextView(this).apply {
            textSize = 12f
            setPadding(0, dp(6), 0, dp(24))
            setOnLongClickListener { menu(); true }
        }
        search = EditText(this).apply {
            hint = "Cerca app"
            setSingleLine()
            visibility = View.GONE
            textSize = 15f
            background = null
            setPadding(0, dp(8), 0, dp(8))
            addTextChangedListener(object : TextWatcher {
                override fun afterTextChanged(s: Editable?) { refresh(); autoOpen() }
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            })
        }
        list = ListView(this).apply {
            divider = null
            isStackFromBottom = true
            adapter = appsAdapter
            setOnItemClickListener { _, _, p, _ -> open(appsAdapter.items[p]) }
            setOnItemLongClickListener { _, _, p, _ -> appMenu(appsAdapter.items[p]); true }
        }

        clock.setOnLongClickListener { menu(); true }
        date.setOnLongClickListener { menu(); true }
        root.addView(clock)
        root.addView(date)
        next = TextView(this).apply { textSize = 13f; setPadding(0, dp(6), 0, 0); visibility = View.GONE }
        root.addView(next)
        root.addView(status)
        root.addView(search)
        root.addView(list, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        hint = TextView(this).apply {
            text = "scorri in alto · tutte le app"
            textSize = 12f
            letterSpacing = 0.08f
            setPadding(0, dp(12), 0, dp(12))
            setOnClickListener { setDrawer(true) }
        }
        root.addView(hint)
        // Scorrimento verso l'alto = cassetto di tutte le app
        swipe = GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
            override fun onFling(a: MotionEvent?, b: MotionEvent, vx: Float, vy: Float): Boolean {
                if (drawer) return false
                if (Math.abs(vy) > Math.abs(vx) && vy < -1500f) { setDrawer(true); return true }
                if (Math.abs(vx) > Math.abs(vy) && Math.abs(vx) > 1500f) { shortcut(if (vx < 0) "sx" else "dx"); return true }
                return false
            }
        })
        setContentView(root)
        window.navigationBarColor = 0xFF000000.toInt()
        window.statusBarColor = 0xFF000000.toInt()
        window.isNavigationBarContrastEnforced = false
        window.isStatusBarContrastEnforced = false

        loadApps()
        readBattery()
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        swipe.onTouchEvent(ev)
        return super.dispatchTouchEvent(ev)
    }

    private fun setDrawer(on: Boolean) {
        drawer = on
        search.visibility = if (on) View.VISIBLE else View.GONE
        hint.visibility = if (on) View.GONE else View.VISIBLE
        list.isStackFromBottom = !on
        search.setText("")
        list.setSelection(0)
        refresh()
    }

    override fun onStart() {
        super.onStart()
        reg(batteryReceiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED).apply { addAction(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED) }, false)
        if (SystemClock.elapsedRealtime() - loadedAt > 60_000) loadApps()
        readBattery()
        refresh()
        updateNext()
        if (!prefs.getBoolean("cal_chiesto", false) && checkSelfPermission(Manifest.permission.READ_CALENDAR) != PackageManager.PERMISSION_GRANTED) {
            prefs.edit().putBoolean("cal_chiesto", true).apply()
            requestPermissions(arrayOf(Manifest.permission.READ_CALENDAR), 1)
        }
        if (prefs.getInt("diag_versione", 0) != BuildConfig.VERSION_CODE) diagnostics(false)
        if (prefs.getBoolean("aggiornamento_da_confermare", false)) {
            prefs.edit().putBoolean("aggiornamento_da_confermare", false).apply()
            checkUpdate()
        }
    }

    override fun onStop() {
        super.onStop()
        unregisterReceiver(batteryReceiver)
        // Rapporto al massimo ogni 10 minuti: a ogni uscita dal launcher sarebbero troppi file
        if (SystemClock.elapsedRealtime() - lastFlush > 600_000) {
            lastFlush = SystemClock.elapsedRealtime()
            Report.event(
                "stato",
                "batteria" to percent,
                "risparmio" to low,
                "scelta" to choice().name,
                "app_autorizzate" to Apps.allowed(prefs).size,
            )
            Report.flush(this, "chiusura_normale")
        }
    }

    // Tasto Home mentre il launcher è già aperto: torna in cima e, in risparmio, ripulisce
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setDrawer(false)
        if (low) clean("home")
    }

    @Suppress("DEPRECATION")
    override fun onBackPressed() = setDrawer(false)

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun reg(r: BroadcastReceiver, f: IntentFilter, exported: Boolean) {
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(r, f, if (exported) RECEIVER_EXPORTED else RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(r, f)
        }
    }

    private fun toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()

    private fun loadApps() {
        everything = Apps.launchable(this).map { AppEntry(prefs.getString("nome_" + it.pkg, null) ?: it.label, it.pkg) }
        val hidden = prefs.getStringSet("nascoste", emptySet()) ?: emptySet()
        all = everything.filter { it.pkg !in hidden }
        loadedAt = SystemClock.elapsedRealtime()
    }

    private fun choice() = ModeChoice.valueOf(prefs.getString("override", "AUTO") ?: "AUTO")

    private fun threshold() = prefs.getInt("soglia", AUTO_THRESHOLD)

    private fun thresholdLabel() = if (threshold() == AUTO_THRESHOLD) "adattivo" else "${threshold()}%"

    private fun readBattery() {
        val i = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = i?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = i?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        percent = if (level >= 0 && scale > 0) level * 100 / scale else -1
        val bm = getSystemService(BatteryManager::class.java)
        chargeUah = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER)
        avgUa = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_AVERAGE)
        val pw = getSystemService(PowerManager::class.java)
        saver = pw.isPowerSaveMode
        thermal = pw.currentThermalStatus
        applyMode()
    }

    private fun applyMode() {
        val nowLow = isLowModeAdaptive(percent, choice(), threshold(), chargeUah, avgUa, low, saver, thermal)
        if (!modeKnown || nowLow != low) {
            Report.event(
                "modo", "risparmio" to nowLow, "batteria" to percent, "scelta" to choice().name, "soglia" to threshold(),
                "carica_uah" to chargeUah, "corrente_media_ua" to avgUa, "risparmio_sistema" to saver, "stato_termico" to thermal,
            )
            low = nowLow
            prefs.edit().putBoolean("low_ultimo", nowLow).apply()
            modeKnown = true
            recolor()
            refresh()
            if (nowLow) clean("ingresso_risparmio")
        }
        updateStatus()
    }

    private fun recolor() {
        val bg = 0xFF000000.toInt()
        fg = if (low) 0xFFBDBDBD.toInt() else 0xFFFFFFFF.toInt()
        val dim = if (low) 0xFF6E6E6E.toInt() else 0xFF8C8C8C.toInt()
        // In risparmio chiede 60 Hz per la propria finestra (0 = nessuna preferenza); il sistema può ignorarlo
        window.attributes = window.attributes.apply { preferredRefreshRate = if (low) 60f else 0f }
        root.setBackgroundColor(bg)
        clock.setTextColor(fg)
        date.setTextColor(dim)
        status.setTextColor(dim)
        search.setTextColor(fg)
        search.setHintTextColor(dim)
        hint.setTextColor(dim)
        next.setTextColor(fg)
    }

    private fun updateStatus() {
        val bat = if (percent >= 0) "$percent%" else "?"
        val mode = if (low) "risparmio" else "normale"
        val how = when (choice()) {
            ModeChoice.AUTO -> "auto"
            ModeChoice.LOW -> "forzato"
            ModeChoice.NORMAL -> "forzato"
        }
        status.text = "Batteria $bat · $mode ($how)$cleanInfo"
        status.visibility = if (low) View.VISIBLE else View.GONE
    }

    private fun refresh() {
        val q = search.text.toString().trim().lowercase()
        val allowed = Apps.allowed(prefs) + Apps.base(this)
        val pinned = Apps.pinned(prefs, this)
        // Home: solo le fisse. Cassetto: tutte le app (in risparmio solo le autorizzate; la ricerca trova ogni app)
        appsAdapter.items = all.filter {
            when {
                !drawer -> it.pkg in pinned && (!low || it.pkg in allowed)
                q.isNotEmpty() -> it.label.lowercase().contains(q)
                else -> !low || it.pkg in allowed
            }
        }.let { l ->
            if (drawer && q.isNotEmpty()) l.sortedWith(compareByDescending<AppEntry> { prefs.getInt("u_" + it.pkg, 0) }.thenBy { it.label.lowercase() }) else l
        }
        appsAdapter.notifyDataSetChanged()
    }

    private fun open(e: AppEntry) {
        val i = packageManager.getLaunchIntentForPackage(e.pkg) ?: return
        prefs.edit().putInt("u_" + e.pkg, prefs.getInt("u_" + e.pkg, 0) + 1).apply()
        startActivity(i)
        setDrawer(false)
    }

    /** Se la ricerca lascia una sola app, la apre (si spegne dal menu). */
    private fun autoOpen() {
        if (drawer && prefs.getBoolean("auto_apri", true) && search.text.length >= 2 && appsAdapter.items.size == 1) open(appsAdapter.items[0])
    }

    /** Scorrimento di lato: di partenza fotocamera a sinistra e telefono a destra. */
    private fun shortcut(side: String) {
        val pkg = prefs.getString("gesto_$side", null)
            ?: if (side == "sx") packageManager.resolveActivity(Intent(android.provider.MediaStore.ACTION_IMAGE_CAPTURE), 0)?.activityInfo?.packageName
            else getSystemService(android.telecom.TelecomManager::class.java)?.defaultDialerPackage
        packageManager.getLaunchIntentForPackage(pkg ?: return)?.let { startActivity(it) }
    }

    private fun updateNext() {
        if (checkSelfPermission(Manifest.permission.READ_CALENDAR) != PackageManager.PERMISSION_GRANTED) { next.visibility = View.GONE; return }
        val now = System.currentTimeMillis()
        val uri = CalendarContract.Instances.CONTENT_URI.buildUpon()
            .also { ContentUris.appendId(it, now); ContentUris.appendId(it, now + 24 * 3_600_000L) }.build()
        var text = ""
        try {
            contentResolver.query(
                uri, arrayOf(CalendarContract.Instances.TITLE, CalendarContract.Instances.BEGIN, CalendarContract.Instances.ALL_DAY),
                null, null, CalendarContract.Instances.BEGIN + " ASC",
            )?.use { c ->
                while (c.moveToNext()) {
                    if (c.getInt(2) == 1) continue
                    text = android.text.format.DateFormat.format("HH:mm", c.getLong(1)).toString() + "  " + (c.getString(0) ?: "")
                    break
                }
            }
        } catch (e: Exception) {
            Report.event("errore_calendario", "messaggio" to e.toString())
        }
        next.text = text
        next.visibility = if (text.isEmpty()) View.GONE else View.VISIBLE
    }

    override fun onRequestPermissionsResult(code: Int, p: Array<out String>, r: IntArray) = updateNext()

    private fun clean(reason: String) {
        val now = SystemClock.elapsedRealtime()
        if (now - lastClean < 20_000) return
        lastClean = now
        val keep = Apps.allowed(prefs) + Apps.base(this)
        val ctx = applicationContext
        Thread {
            try {
                val r = Cleaner.run(ctx, keep)
                Report.event(
                    "pulizia",
                    "motivo" to reason,
                    "app_chiuse" to r.killed.size,
                    "elenco" to r.killed.joinToString(),
                    "ram_libera_prima_mb" to r.ramBeforeMb,
                    "ram_libera_dopo_mb" to r.ramAfterMb,
                    "cache_launcher_kb" to r.cacheBytes / 1024,
                )
                runOnUiThread {
                    cleanInfo = "\nPulizia: ${r.killed.size} app chiuse, RAM libera ${r.ramAfterMb} MB"
                    updateStatus()
                }
            } catch (e: Exception) {
                Report.event("errore_pulizia", "messaggio" to e.toString())
            }
        }.start()
    }

    private fun menu() {
        val items = arrayOf(
            "Modo automatico (${thresholdLabel()})", "Forza risparmio", "Forza normale",
            "Soglia risparmio", "Rapporto diagnostico", "Novità", "Cerca aggiornamenti",
            "Dimensione testo", "Apri da solo se un solo risultato: " + (if (prefs.getBoolean("auto_apri", true)) "sì" else "no"),
            "App nascoste", "Tempo di schermo (consenti accesso)",
        )
        AlertDialog.Builder(this).setItems(items) { _, w ->
            when (w) {
                0, 1, 2 -> {
                    val c = ModeChoice.values()[w]
                    prefs.edit().putString("override", c.name).apply()
                    Report.event("scelta_modo", "scelta" to c.name)
                    applyMode()
                }
                3 -> thresholdMenu()
                4 -> diagnostics(true)
                5 -> showNews()
                6 -> checkUpdate()
                7 -> textSizeMenu()
                8 -> prefs.edit().putBoolean("auto_apri", !prefs.getBoolean("auto_apri", true)).apply()
                9 -> hiddenMenu()
                10 -> startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
            }
        }.show()
    }

    private fun thresholdMenu() {
        val labels = (listOf("Adattiva (consigliata)") + THRESHOLDS.map { "$it%" }).toTypedArray()
        AlertDialog.Builder(this).setTitle("Risparmio automatico").setItems(labels) { _, w ->
            val value = if (w == 0) AUTO_THRESHOLD else THRESHOLDS[w - 1]
            prefs.edit().putInt("soglia", value).putString("override", ModeChoice.AUTO.name).apply()
            Report.event("scelta_soglia", "soglia" to value)
            applyMode()
        }.show()
    }

    /** Scrive il rapporto diagnostico in Download/Launcher_report. Automatico una volta per versione. */
    private fun diagnostics(manual: Boolean) {
        Thread {
            try {
                Diagnostics.collect(this, percent, low, threshold())
                Report.flush(this, "diagnostica")
                prefs.edit().putInt("diag_versione", BuildConfig.VERSION_CODE).apply()
                if (manual) runOnUiThread { toast("Rapporto salvato in Download/Launcher_report") }
            } catch (e: Throwable) {
                Report.event("errore_diagnostica", "messaggio" to e.toString())
                if (manual) runOnUiThread { toast("Rapporto non riuscito") }
            }
        }.start()
    }

    private fun appMenu(e: AppEntry) {
        val on = e.pkg in Apps.allowed(prefs)
        val fixed = e.pkg in Apps.pinned(prefs, this)
        val items = arrayOf(
            if (fixed) "Togli dalla Home" else "Fissa in Home",
            if (on) "Togli dalle autorizzate" else "Autorizza (resta attiva)",
            "Nascondi",
            "Rinomina",
            "Scorri a sinistra apre questa",
            "Scorri a destra apre questa",
            "Impostazioni app",
        )
        AlertDialog.Builder(this).setTitle(e.label).setItems(items) { _, w ->
            when (w) {
                0 -> {
                    // fissare in Home autorizza anche in risparmio, altrimenti sparirebbe
                    val pin = Apps.pinned(prefs, this).toMutableSet()
                    val al = Apps.allowed(prefs).toMutableSet()
                    if (fixed) pin.remove(e.pkg) else { pin.add(e.pkg); al.add(e.pkg) }
                    prefs.edit().putStringSet("pinned", pin).putStringSet("allowed", al).apply()
                    Report.event("home_fissa", "app" to e.pkg, "fissata" to !fixed)
                    refresh()
                }
                1 -> {
                    val s = Apps.allowed(prefs).toMutableSet()
                    if (on) s.remove(e.pkg) else s.add(e.pkg)
                    prefs.edit().putStringSet("allowed", s).apply()
                    Report.event("autorizzazione", "app" to e.pkg, "autorizzata" to !on)
                    refresh()
                }
                2 -> {
                    val h = (prefs.getStringSet("nascoste", emptySet()) ?: emptySet()) + e.pkg
                    prefs.edit().putStringSet("nascoste", h).apply()
                    Report.event("nascosta", "app" to e.pkg)
                    loadApps(); refresh()
                    toast("Nascosta. Per rivederla: menu → App nascoste")
                }
                3 -> rename(e)
                4, 5 -> {
                    val side = if (w == 4) "sx" else "dx"
                    prefs.edit().putString("gesto_$side", e.pkg).apply()
                    Report.event("gesto", "lato" to side, "app" to e.pkg)
                    toast("Fatto")
                }
                else -> startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${e.pkg}")))
            }
        }.show()
    }

    private fun rename(e: AppEntry) {
        val input = EditText(this).apply { setText(e.label); setSingleLine() }
        AlertDialog.Builder(this).setTitle("Nome per ${e.label}").setView(input)
            .setPositiveButton("OK") { _, _ ->
                val n = input.text.toString().trim()
                prefs.edit().apply { if (n.isEmpty()) remove("nome_" + e.pkg) else putString("nome_" + e.pkg, n) }.apply()
                loadApps(); refresh()
            }
            .setNegativeButton("Annulla", null).show()
    }

    private fun hiddenMenu() {
        val hidden = prefs.getStringSet("nascoste", emptySet()) ?: emptySet()
        val list = everything.filter { it.pkg in hidden }
        if (list.isEmpty()) { toast("Nessuna app nascosta"); return }
        AlertDialog.Builder(this).setTitle("Tocca per mostrare di nuovo")
            .setItems(list.map { it.label }.toTypedArray()) { _, w ->
                prefs.edit().putStringSet("nascoste", hidden - list[w].pkg).apply()
                loadApps(); refresh()
            }.show()
    }

    private fun textSizeMenu() {
        val sizes = floatArrayOf(0.85f, 1f, 1.2f)
        AlertDialog.Builder(this).setTitle("Dimensione testo").setItems(arrayOf("Piccolo", "Normale", "Grande")) { _, w ->
            prefs.edit().putFloat("scala", sizes[w]).apply()
            list.adapter = appsAdapter // ricrea le righe con la nuova dimensione
        }.show()
    }

    private fun showNews() {
        val text = try {
            assets.open("CHANGELOG.md").bufferedReader().use { it.readText() }
        } catch (e: Exception) {
            "Nessuna novità."
        }
        AlertDialog.Builder(this)
            .setTitle("Novità (${BuildConfig.VERSION_NAME})")
            .setMessage(text)
            .setPositiveButton("OK", null)
            .show()
    }

    private fun checkUpdate() {
        toast("Controllo aggiornamenti…")
        Thread {
            val info = try {
                Updater.latest()
            } catch (e: Exception) {
                Report.event("errore_aggiornamento", "messaggio" to e.toString())
                null
            }
            runOnUiThread {
                when {
                    info == null -> toast("Non riesco a controllare gli aggiornamenti")
                    info.code <= BuildConfig.VERSION_CODE -> toast("Sei aggiornato (${BuildConfig.VERSION_NAME})")
                    else -> AlertDialog.Builder(this)
                        .setTitle("Aggiornamento ${info.name}")
                        .setMessage("Scaricare e installare sopra la versione attuale?")
                        .setPositiveButton("Installa") { _, _ -> download(info) }
                        .setNegativeButton("No", null)
                        .show()
                }
            }
        }.start()
    }

    private fun download(info: Updater.Info) {
        if (!packageManager.canRequestPackageInstalls()) {
            toast("Consenti l'installazione da questa app, poi riprova")
            startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:$packageName")))
            return
        }
        File(getExternalFilesDir(null), "Launcher.apk").delete()
        val dm = getSystemService(DownloadManager::class.java)
        val id = dm.enqueue(
            DownloadManager.Request(Uri.parse(info.apkUrl))
                .setTitle("Launcher ${info.name}")
                .setDestinationInExternalFilesDir(this, null, "Launcher.apk"),
        )
        Report.event("aggiornamento_scaricato", "versione" to info.name)
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) {
                if (i.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1) != id) return
                unregisterReceiver(this)
                val uri = dm.getUriForDownloadedFile(id) ?: return
                startActivity(
                    Intent(Intent.ACTION_VIEW)
                        .setDataAndType(uri, "application/vnd.android.package-archive")
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }
        }
        reg(receiver, IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE), true)
    }

    private inner class AppsAdapter : BaseAdapter() {
        var items: List<AppEntry> = emptyList()

        override fun getCount() = items.size
        override fun getItem(position: Int) = items[position]
        override fun getItemId(position: Int) = position.toLong()

        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val tv = (convertView as? TextView) ?: TextView(this@MainActivity).apply {
                textSize = 28f * prefs.getFloat("scala", 1f)
                typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
                setPadding(0, dp(13), 0, dp(13))
                typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
            }
            val e = items[position]
            tv.text = e.label
            tv.setTextColor(fg)
            return tv
        }
    }
}
