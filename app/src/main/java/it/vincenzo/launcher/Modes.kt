package it.vincenzo.launcher

/** Soglia di ripiego (batteria senza dati di corrente) e valore "0" = soglia adattiva. */
const val DEFAULT_THRESHOLD = 30
const val AUTO_THRESHOLD = 0

/** Soglie fisse proposte nel menu. */
val THRESHOLDS = intArrayOf(15, 20, 25, 30, 40, 50)

private const val FLOOR_PERCENT = 15
private const val CEILING_PERCENT = 40
private const val TARGET_HOURS = 2.5
private const val MIN_DRAIN_MA = 250
private const val SEVERE_THERMAL = 3

enum class ModeChoice { AUTO, LOW, NORMAL }

/** Modalità risparmio: automatica a threshold% o meno, oppure forzata dall'utente. Percentuale -1 = sconosciuta. */
fun isLowMode(percent: Int, choice: ModeChoice, threshold: Int = DEFAULT_THRESHOLD): Boolean = when (choice) {
    ModeChoice.LOW -> true
    ModeChoice.NORMAL -> false
    ModeChoice.AUTO -> percent in 0..threshold
}

/**
 * Soglia adattiva: sempre sotto il 15%, mai sopra il 40%; in mezzo scatta quando la carica residua,
 * al consumo medio attuale, basta per meno di 2,5 ore. Una volta scattata resta fino al 40% (isteresi),
 * perché in risparmio il consumo cala e senza isteresi il modo balzerebbe avanti e indietro.
 * chargeUah = carica residua in µAh, avgUa = corrente media in µA (negativa in scarica); dati mancanti = ripiego a 30%.
 */
fun autoLow(percent: Int, chargeUah: Int, avgUa: Int, wasLow: Boolean): Boolean {
    if (percent < 0) return false
    if (percent <= FLOOR_PERCENT) return true
    if (percent > CEILING_PERCENT) return false
    if (wasLow) return true
    if (chargeUah <= 0 || avgUa == Int.MIN_VALUE || avgUa >= 0) return percent <= DEFAULT_THRESHOLD
    val ma = maxOf(-avgUa / 1000, MIN_DRAIN_MA)
    return chargeUah / 1000.0 / ma <= TARGET_HOURS
}

/** Modo finale: scelta dell'utente, poi risparmio di sistema o caldo forte, poi soglia fissa o adattiva. */
fun isLowModeAdaptive(
    percent: Int, choice: ModeChoice, threshold: Int,
    chargeUah: Int, avgUa: Int, wasLow: Boolean, systemSaver: Boolean, thermal: Int,
): Boolean {
    if (choice != ModeChoice.AUTO) return isLowMode(percent, choice, threshold)
    if (systemSaver || thermal >= SEVERE_THERMAL) return true
    return if (threshold == AUTO_THRESHOLD) autoLow(percent, chargeUah, avgUa, wasLow) else isLowMode(percent, choice, threshold)
}
