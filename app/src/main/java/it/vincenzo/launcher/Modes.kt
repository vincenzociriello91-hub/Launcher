package it.vincenzo.launcher

const val DEFAULT_THRESHOLD = 30

/** Soglie proposte nel menu. */
val THRESHOLDS = intArrayOf(15, 20, 25, 30, 40, 50)

enum class ModeChoice { AUTO, LOW, NORMAL }

/** Modalità risparmio: automatica a threshold% o meno, oppure forzata dall'utente. Percentuale -1 = sconosciuta. */
fun isLowMode(percent: Int, choice: ModeChoice, threshold: Int = DEFAULT_THRESHOLD): Boolean = when (choice) {
    ModeChoice.LOW -> true
    ModeChoice.NORMAL -> false
    ModeChoice.AUTO -> percent in 0..threshold
}
