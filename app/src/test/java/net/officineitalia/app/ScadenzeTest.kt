package net.officineitalia.app

import net.officineitalia.app.domain.Scadenze
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class ScadenzeTest {

    private val oggi = LocalDate.of(2026, 12, 10)

    @Test
    fun unaScadenzaPassataNonSiModifica() {
        assertFalse(Scadenze.modificabile("2026-12-09", "attiva", oggi))
    }

    @Test
    fun unaScadenzaDiOggiSiModifica() {
        assertTrue(Scadenze.modificabile("2026-12-10", "attiva", oggi))
    }

    @Test
    fun unaScadenzaFuturaSiModifica() {
        assertTrue(Scadenze.modificabile("2026-12-11", "attiva", oggi))
    }

    @Test
    fun unaScadenzaCompletataNonSiModifica() {
        assertFalse(Scadenze.modificabile("2026-12-20", "completata", oggi))
    }

    @Test
    fun unaDataNonValidaNonSiModifica() {
        assertFalse(Scadenze.modificabile("2026-13-40", "attiva", oggi))
    }

    @Test
    fun ilRinnovoMantieneLAnniversario() {
        assertEquals("2027-12-10", Scadenze.prossimaData("2026-12-10", 12, oggi))
    }

    @Test
    fun ilRinnovoSaltaIPeriodiGiaPassati() {
        assertEquals("2027-01-15", Scadenze.prossimaData("2024-01-15", 12, oggi))
    }

    @Test
    fun senzaRicorrenzaNonSiRinnova() {
        assertEquals(null, Scadenze.prossimaData("2026-12-10", 0, oggi))
        assertFalse(Scadenze.daRinnovare("2026-12-10", null, "attiva", oggi))
    }

    @Test
    fun ilRinnovoSpettaSoloAUnaScadenzaArrivata() {
        assertTrue(Scadenze.daRinnovare("2026-12-10", 12, "attiva", oggi))
        assertFalse(Scadenze.daRinnovare("2026-12-11", 12, "attiva", oggi))
        assertFalse(Scadenze.daRinnovare("2026-12-10", 12, "completata", oggi))
    }

    @Test
    fun gliAvvisiSiLeggonoESiScrivonoInModoStabile() {
        assertEquals(listOf(30, 7, 0), Scadenze.parseAvvisi("30,7,0,7"))
        assertEquals("30,7,0", Scadenze.serializzaAvvisi(listOf(0, 7, 30, 7)))
    }

    @Test
    fun unAvvisoScattaAllaDataPrevista() {
        assertTrue(Scadenze.avvisoDovuto("2026-12-10", 30, LocalDate.of(2026, 11, 10)))
        assertFalse(Scadenze.avvisoDovuto("2026-12-10", 30, LocalDate.of(2026, 11, 9)))
        assertTrue(Scadenze.avvisoDovuto("2026-12-10", 0, oggi))
    }
}
