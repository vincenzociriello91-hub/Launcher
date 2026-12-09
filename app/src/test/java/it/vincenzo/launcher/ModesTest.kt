package it.vincenzo.launcher

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ModesTest {
    @Test
    fun sogliaFissa() {
        assertTrue(isLowMode(30, ModeChoice.AUTO))
        assertTrue(isLowMode(0, ModeChoice.AUTO))
        assertFalse(isLowMode(31, ModeChoice.AUTO))
        assertFalse(isLowMode(-1, ModeChoice.AUTO))
        assertTrue(isLowMode(20, ModeChoice.AUTO, 20))
        assertFalse(isLowMode(21, ModeChoice.AUTO, 20))
    }

    @Test
    fun forzatureVincono() {
        assertTrue(isLowMode(90, ModeChoice.LOW))
        assertFalse(isLowMode(5, ModeChoice.NORMAL))
        assertTrue(isLowModeAdaptive(90, ModeChoice.LOW, AUTO_THRESHOLD, 0, 0, false, false, 0))
        assertFalse(isLowModeAdaptive(5, ModeChoice.NORMAL, AUTO_THRESHOLD, 0, 0, false, true, 5))
    }

    @Test
    fun adattivaLimitiFissi() {
        assertTrue(autoLow(15, 4_000_000, -100_000, false))
        assertFalse(autoLow(41, 100_000, -900_000, false))
        assertFalse(autoLow(-1, 100_000, -900_000, false))
    }

    @Test
    fun adattivaSegueIlConsumo() {
        // 1.200 mAh a 600 mA = 2 ore: scatta
        assertTrue(autoLow(30, 1_200_000, -600_000, false))
        // 1.200 mAh a 300 mA = 4 ore: non scatta
        assertFalse(autoLow(30, 1_200_000, -300_000, false))
        // consumo minimo considerato 250 mA: 500 mAh / 250 = 2 ore
        assertTrue(autoLow(20, 500_000, -10_000, false))
    }

    @Test
    fun adattivaIsteresiEDatiMancanti() {
        assertTrue(autoLow(35, 1_800_000, -200_000, true))
        assertFalse(autoLow(45, 1_800_000, -200_000, true))
        assertTrue(autoLow(30, -1, -300_000, false))
        assertFalse(autoLow(31, -1, -300_000, false))
        assertTrue(autoLow(30, 1_200_000, Int.MIN_VALUE, false))
    }

    @Test
    fun risparmioDiSistemaECaldo() {
        assertTrue(isLowModeAdaptive(90, ModeChoice.AUTO, AUTO_THRESHOLD, 3_000_000, -100_000, false, true, 0))
        assertTrue(isLowModeAdaptive(90, ModeChoice.AUTO, AUTO_THRESHOLD, 3_000_000, -100_000, false, false, 3))
        assertFalse(isLowModeAdaptive(90, ModeChoice.AUTO, AUTO_THRESHOLD, 3_000_000, -100_000, false, false, 2))
    }
}
