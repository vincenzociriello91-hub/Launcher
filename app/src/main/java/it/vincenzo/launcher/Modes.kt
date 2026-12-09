package it.vincenzo.launcher

const val LOW_THRESHOLD = 20

enum class ModeChoice { AUTO, LOW, NORMAL }

/** Modalità risparmio: automatica a LOW_THRESHOLD% o meno, oppure forzata dall'utente. Percentuale -1 = sconosciuta. */
fun isLowMode(percent: Int, choice: ModeChoice): Boolean = when (choice) {
    ModeChoice.LOW -> true
    ModeChoice.NORMAL -> false
    ModeChoice.AUTO -> percent in 0..LOW_THRESHOLD
}
