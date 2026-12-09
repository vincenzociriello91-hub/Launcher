package it.vincenzo.launcher

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ModesTest {
    @Test
    fun automaticoScattaAllaSoglia() {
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
    }
}
