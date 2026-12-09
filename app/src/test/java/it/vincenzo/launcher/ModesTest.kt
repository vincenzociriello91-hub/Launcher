package it.vincenzo.launcher

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ModesTest {
    @Test
    fun automaticoScattaAlVentiPercento() {
        assertTrue(isLowMode(20, ModeChoice.AUTO))
        assertTrue(isLowMode(0, ModeChoice.AUTO))
        assertFalse(isLowMode(21, ModeChoice.AUTO))
        assertFalse(isLowMode(-1, ModeChoice.AUTO))
    }

    @Test
    fun forzatureVincono() {
        assertTrue(isLowMode(90, ModeChoice.LOW))
        assertFalse(isLowMode(5, ModeChoice.NORMAL))
    }
}
