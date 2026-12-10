package net.officineitalia.app

import net.officineitalia.app.domain.ValidazioneIntervento
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/**
 * Regole del form intervento: richiamo futuro, km del richiamo dopo i km
 * dell'intervento, km compresi tra l'intervento precedente e il successivo.
 */
class ValidazioneInterventoTest {

    private val oggi = LocalDate.of(2026, 12, 10)

    private fun esito(
        dataIntervento: String = "2026-12-10",
        dataRichiamo: String? = null,
        kmRichiamo: Int? = null,
        kmOperazioni: List<Int?> = listOf(100_000),
        altri: List<ValidazioneIntervento.InterventoConKm> = emptyList()
    ) = ValidazioneIntervento.valida(
        dataIntervento = dataIntervento,
        dataRichiamo = dataRichiamo,
        kmRichiamo = kmRichiamo,
        kmOperazioni = kmOperazioni,
        altriInterventi = altri,
        oggi = oggi
    )

    // ------------------------------------------------------------ richiamo

    @Test
    fun richiamoDiOggiNonVaBene() {
        val e = esito(dataRichiamo = "2026-12-10")
        assertFalse(e.valido)
        assertTrue(e.dataRichiamo!!.contains("successiva a oggi"))
    }

    @Test
    fun richiamoDiIeriNonVaBene() {
        val e = esito(dataRichiamo = "2026-12-09")
        assertFalse(e.valido)
    }

    @Test
    fun richiamoDiDomaniVaBene() {
        val e = esito(dataRichiamo = "2026-12-11")
        assertTrue(e.valido)
    }

    @Test
    fun richiamoNonPuoPrecedereUnInterventoFuturo() {
        val e = esito(dataIntervento = "2026-12-20", dataRichiamo = "2026-12-15")
        assertFalse(e.valido)
        assertTrue(e.dataRichiamo!!.contains("precedere"))
    }

    @Test
    fun richiamoAssenteVaBene() {
        assertTrue(esito(dataRichiamo = null).valido)
    }

    @Test
    fun richiamoConDataIllegaleNonVaBene() {
        assertFalse(esito(dataRichiamo = "2026-13-40").valido)
    }

    // --------------------------------------------------------- km richiamo

    @Test
    fun kmRichiamoUgualeAlKmDellInterventoNonVaBene() {
        val e = esito(kmOperazioni = listOf(102_500), kmRichiamo = 102_500)
        assertFalse(e.valido)
        assertTrue(e.kmRichiamo!!.contains("102.500"))
    }

    @Test
    fun kmRichiamoInferioreAlKmDellInterventoNonVaBene() {
        val e = esito(kmOperazioni = listOf(102_500), kmRichiamo = 101_000)
        assertFalse(e.valido)
    }

    @Test
    fun kmRichiamoSuperioreVaBene() {
        val e = esito(kmOperazioni = listOf(102_500), kmRichiamo = 112_500)
        assertTrue(e.valido)
        assertNull(e.kmRichiamo)
    }

    @Test
    fun kmRichiamoSenzaKmInterventoVaBene() {
        val e = esito(kmOperazioni = listOf(null), kmRichiamo = 50_000)
        assertTrue(e.valido)
    }

    @Test
    fun kmRichiamoConfrontatoConIlMassimoDelleOperazioni() {
        // Una sola operazione a 100.000, un'altra a 103.000: il richiamo a
        // 102.000 sarebbe "prima" della seconda, quindi non va bene.
        val e = esito(kmOperazioni = listOf(100_000, 103_000), kmRichiamo = 102_000)
        assertFalse(e.valido)
        assertTrue(e.kmRichiamo!!.contains("103.000"))
    }

    // ------------------------------------------------ km tra due interventi

    @Test
    fun kmInferioreAlPrecedenteNonVaBene() {
        val e = esito(
            dataIntervento = "2026-10-01",
            kmOperazioni = listOf(100_500),
            altri = listOf(ValidazioneIntervento.InterventoConKm("2026-08-01", 101_000))
        )
        assertFalse(e.valido)
        assertTrue(e.km!!.contains("101.000"))
        assertTrue(e.km!!.contains("01/08/2026"))
        assertEquals(setOf(0), e.righeKmNonValide)
    }

    @Test
    fun kmUgualeAlPrecedenteVaBene() {
        val e = esito(
            dataIntervento = "2026-10-01",
            kmOperazioni = listOf(101_000),
            altri = listOf(ValidazioneIntervento.InterventoConKm("2026-08-01", 101_000))
        )
        assertTrue(e.valido)
    }

    @Test
    fun kmSuperioreAlSuccessivoNonVaBene() {
        val e = esito(
            dataIntervento = "2026-10-01",
            kmOperazioni = listOf(103_000),
            altri = listOf(ValidazioneIntervento.InterventoConKm("2026-12-10", 102_500))
        )
        assertFalse(e.valido)
        assertTrue(e.km!!.contains("102.500"))
        assertTrue(e.km!!.contains("10/12/2026"))
    }

    @Test
    fun kmUgualeAlSuccessivoVaBene() {
        val e = esito(
            dataIntervento = "2026-10-01",
            kmOperazioni = listOf(102_500),
            altri = listOf(ValidazioneIntervento.InterventoConKm("2026-12-10", 102_500))
        )
        assertTrue(e.valido)
    }

    @Test
    fun interventiConLaStessaDataNonFannoDaLimite() {
        val e = esito(
            dataIntervento = "2026-10-01",
            kmOperazioni = listOf(100_000),
            altri = listOf(
                ValidazioneIntervento.InterventoConKm("2026-10-01", 250_000),
                ValidazioneIntervento.InterventoConKm("2026-10-01", 50_000)
            )
        )
        assertTrue(e.valido)
    }

    @Test
    fun segnalaLaRigaFuoriLimiteNonTutte() {
        val e = esito(
            dataIntervento = "2026-10-01",
            kmOperazioni = listOf(101_500, 103_000),
            altri = listOf(ValidazioneIntervento.InterventoConKm("2026-12-10", 102_500))
        )
        assertFalse(e.valido)
        assertEquals(setOf(1), e.righeKmNonValide)
    }

    @Test
    fun senzaAltriInterventiNessunLimite() {
        val e = esito(
            dataIntervento = "2026-10-01",
            kmOperazioni = listOf(1)
        )
        assertTrue(e.valido)
    }

    @Test
    fun ilCasoDelCommittenteFunziona() {
        // 01/08/2026 → 101.000 · 10/12/2026 → 102.500: l'intervento mancante
        // del 01/10/2026 deve stare tra i due valori.
        val altri = listOf(
            ValidazioneIntervento.InterventoConKm("2026-08-01", 101_000),
            ValidazioneIntervento.InterventoConKm("2026-12-10", 102_500)
        )
        assertFalse(esito("2026-10-01", kmOperazioni = listOf(100_000), altri = altri).valido)
        assertTrue(esito("2026-10-01", kmOperazioni = listOf(101_000), altri = altri).valido)
        assertTrue(esito("2026-10-01", kmOperazioni = listOf(102_500), altri = altri).valido)
        assertFalse(esito("2026-10-01", kmOperazioni = listOf(103_000), altri = altri).valido)
    }
}
