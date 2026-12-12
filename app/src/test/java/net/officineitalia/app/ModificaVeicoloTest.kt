package net.officineitalia.app

import net.officineitalia.app.domain.ModificaVeicolo
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ModificaVeicoloTest {

    @Test
    fun suUnVeicoloLocaleSiModificaTutto() {
        assertTrue(ModificaVeicolo.targaModificabile(collegato = false))
        assertTrue(ModificaVeicolo.kmModificabile(collegato = false))
    }

    @Test
    fun suUnVeicoloCollegatoTargaEKmSonoBloccati() {
        assertFalse(ModificaVeicolo.targaModificabile(collegato = true))
        assertFalse(ModificaVeicolo.kmModificabile(collegato = true))
    }

    @Test
    fun senzaInterventiQualsiasiKmVaBene() {
        assertTrue(ModificaVeicolo.kmAccettabile(km = null, kmMaxInterventi = null))
        assertTrue(ModificaVeicolo.kmAccettabile(km = 10_000, kmMaxInterventi = null))
    }

    @Test
    fun ilKmNonPuoScendereSottoGliInterventi() {
        assertFalse(ModificaVeicolo.kmAccettabile(km = 50_000, kmMaxInterventi = 52_300))
        assertFalse(ModificaVeicolo.kmAccettabile(km = null, kmMaxInterventi = 52_300))
        assertTrue(ModificaVeicolo.kmAccettabile(km = 52_300, kmMaxInterventi = 52_300))
        assertTrue(ModificaVeicolo.kmAccettabile(km = 60_000, kmMaxInterventi = 52_300))
    }
}
