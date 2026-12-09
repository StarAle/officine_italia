package net.officineitalia.app

import net.officineitalia.app.util.descrizioneRelativa
import net.officineitalia.app.util.formattaData
import net.officineitalia.app.util.formattaKm
import net.officineitalia.app.util.formattaTarga
import net.officineitalia.app.util.giorniDaOggi
import net.officineitalia.app.util.formattaEuro
import net.officineitalia.app.util.meseAnno
import net.officineitalia.app.util.parseCosto
import net.officineitalia.app.util.parseKm
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

/**
 * Formattazione dei dati nella UI: date, km, importi, targhe.
 * Sono le conversioni che l'utente vede, quindi vanno fissate nei test.
 */
class FormatoTest {

    @Test
    fun `la data ISO diventa italiana`() {
        assertEquals("06/12/2026", formattaData("2026-12-06"))
        assertEquals("01/01/2027", formattaData("2027-01-01"))
    }

    @Test
    fun `una data non valida restituisce null`() {
        assertNull(formattaData(null))
        assertNull(formattaData(""))
        assertNull(formattaData("non-una-data"))
        assertNull(formattaData("2026-13-45"))
    }

    @Test
    fun `i km usano il separatore italiano`() {
        assertEquals("51.000", formattaKm(51000))
        assertEquals("0", formattaKm(0))
        assertNull(formattaKm(null))
    }

    @Test
    fun `l importo ha due decimali con la virgola`() {
        val valore = formattaEuro(125.0)
        assertEquals("125,00 €", valore?.replace(" ", " "))
    }

    @Test
    fun `il mese e l anno sono abbreviati`() {
        assertEquals("DIC 2026", meseAnno("2026-12-06"))
    }

    @Test
    fun `la descrizione relativa e coerente con oggi`() {
        val oggi = LocalDate.now()
        assertEquals("oggi", descrizioneRelativa(oggi.toString()))
        assertEquals("domani", descrizioneRelativa(oggi.plusDays(1).toString()))
        assertEquals("ieri", descrizioneRelativa(oggi.minusDays(1).toString()))
        assertEquals("tra 3 giorni", descrizioneRelativa(oggi.plusDays(3).toString()))
        assertEquals("2 giorni fa", descrizioneRelativa(oggi.minusDays(2).toString()))
    }

    @Test
    fun `i giorni da oggi sono negativi nel passato`() {
        val oggi = LocalDate.now()
        assertEquals(0L, giorniDaOggi(oggi.toString()))
        assertEquals(-2L, giorniDaOggi(oggi.minusDays(2).toString()))
        assertEquals(5L, giorniDaOggi(oggi.plusDays(5).toString()))
    }

    @Test
    fun `la targa viene formattata come in Italia`() {
        assertEquals("AB 123 CD", formattaTarga("AB123CD"))
        assertEquals("AB 123 CD", formattaTarga("ab 123 cd"))
        assertEquals("AB 123 CD", formattaTarga("AB-123-CD"))
        // Targhe non standard restano invariate
        assertEquals("AB12345", formattaTarga("AB12345"))
    }

    @Test
    fun `il parsing dei km accetta il separatore delle migliaia`() {
        assertEquals(51000, parseKm("51.000"))
        assertEquals(51000, parseKm("51000"))
        assertNull(parseKm(""))
        assertNull(parseKm("abc"))
    }

    @Test
    fun `il parsing del costo accetta virgola e punto`() {
        assertEquals(85.5, parseCosto("85,50")!!, 0.001)
        assertEquals(85.5, parseCosto("85.50")!!, 0.001)
        assertEquals(100.0, parseCosto("€ 100")!!, 0.001)
        assertNull(parseCosto(""))
    }
}
