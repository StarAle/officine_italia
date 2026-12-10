package net.officineitalia.app

import net.officineitalia.app.domain.TipiIntervento
import net.officineitalia.app.domain.TipiScadenza
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** I codici dell'app devono restare allineati ai default del server (D82). */
class TipiTest {

    @Test
    fun iTipiInterventoIncludonoIlMetano() {
        assertEquals(8, TipiIntervento.valori.size)
        assertTrue(TipiIntervento.valido("impianto_metano"))
        assertEquals("Impianto metano", TipiIntervento.etichetta("impianto_metano"))
    }

    @Test
    fun iCodiciInterventoNonHannoDuplicati() {
        val codici = TipiIntervento.valori.map { it.first }
        assertEquals(codici.size, codici.toSet().size)
    }

    @Test
    fun iTipiScadenzaSonoQuelliDelServer() {
        assertEquals(6, TipiScadenza.valori.size)
        assertTrue(TipiScadenza.valido("bollo"))
        assertEquals("Bollo", TipiScadenza.etichetta("bollo"))
        assertFalse(TipiScadenza.valido("impianto_metano"))
    }
}
