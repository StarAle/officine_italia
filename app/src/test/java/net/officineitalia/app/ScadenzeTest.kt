package net.officineitalia.app

import net.officineitalia.app.domain.Scadenze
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
}
