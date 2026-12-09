package net.officineitalia.app

import net.officineitalia.app.data.local.InterventoLocale
import net.officineitalia.app.data.local.OperazioneLocale
import net.officineitalia.app.data.local.VeicoloLocale
import net.officineitalia.app.domain.RichiamoEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/**
 * Calcolo dei richiami (D16): data, chilometri, stato ignorato.
 * È la logica che decide se una notifica va mostrata, quindi va fissata.
 */
class RichiamoEngineTest {

    private val oggi: LocalDate = LocalDate.of(2026, 12, 9)

    private fun veicolo(
        id: Long = 1,
        targa: String = "AB123CD",
        km: Int? = 50_000
    ) = VeicoloLocale(
        id = id,
        serverId = null,
        targa = targa,
        targaNorm = targa,
        marca = "Fiat",
        modello = "Panda",
        anno = 2019,
        vin = null,
        colore = null,
        alimentazione = "benzina",
        kmAttuale = km,
        stato = "locale"
    )

    private fun intervento(
        id: Long = 1,
        veicoloId: Long = 1,
        dataRichiamo: String? = null,
        kmRichiamo: Int? = null,
        uuid: String = "11111111-1111-4111-8111-111111111111",
        descrizione: String = "Tagliando"
    ) = InterventoLocale(
        id = id,
        veicoloId = veicoloId,
        serverId = null,
        dataIntervento = "2026-01-01",
        dataRichiamo = dataRichiamo,
        kmRichiamo = kmRichiamo,
        clientUuid = uuid,
        sincronizzato = false,
        operazioni = listOf(OperazioneLocale("tagliando", descrizione, 50_000, 60.0))
    )

    private fun calcola(
        veicoli: List<VeicoloLocale> = listOf(veicolo()),
        interventi: Map<Long, List<InterventoLocale>> = mapOf(1L to listOf(intervento())),
        ignorati: Set<String> = emptySet()
    ) = RichiamoEngine.calcola(veicoli, interventi, ignorati, oggi)

    @Test
    fun `un intervento senza richiamo non genera nulla`() {
        assertTrue(calcola().isEmpty())
    }

    @Test
    fun `la data di oggi rende il richiamo dovuto`() {
        val esito = calcola(interventi = mapOf(1L to listOf(intervento(dataRichiamo = "2026-12-09"))))

        assertEquals(1, esito.size)
        assertTrue(esito[0].dovuto)
    }

    @Test
    fun `una data futura resta in programma`() {
        val esito = calcola(interventi = mapOf(1L to listOf(intervento(dataRichiamo = "2027-01-10"))))

        assertEquals(1, esito.size)
        assertFalse(esito[0].dovuto)
    }

    @Test
    fun `i chilometri raggiunti rendono il richiamo dovuto`() {
        val esito = calcola(
            veicoli = listOf(veicolo(km = 65_000)),
            interventi = mapOf(1L to listOf(intervento(kmRichiamo = 65_000)))
        )

        assertTrue(esito[0].dovuto)
    }

    @Test
    fun `sotto i chilometri il richiamo resta in programma`() {
        val esito = calcola(
            veicoli = listOf(veicolo(km = 64_999)),
            interventi = mapOf(1L to listOf(intervento(kmRichiamo = 65_000)))
        )

        assertFalse(esito[0].dovuto)
    }

    @Test
    fun `senza km attuale il richiamo per km non e dovuto`() {
        val esito = calcola(
            veicoli = listOf(veicolo(km = null)),
            interventi = mapOf(1L to listOf(intervento(kmRichiamo = 65_000)))
        )

        assertFalse(esito[0].dovuto)
    }

    @Test
    fun `data e km insieme producono un solo richiamo`() {
        val esito = calcola(
            veicoli = listOf(veicolo(km = 70_000)),
            interventi = mapOf(1L to listOf(intervento(dataRichiamo = "2027-01-01", kmRichiamo = 65_000)))
        )

        assertEquals(1, esito.size)
        assertTrue(esito[0].dovuto)
    }

    @Test
    fun `lo stato ignorato viene riportato`() {
        val uuid = "22222222-2222-4222-8222-222222222222"
        val esito = calcola(
            interventi = mapOf(1L to listOf(intervento(uuid = uuid, dataRichiamo = "2026-01-01"))),
            ignorati = setOf(uuid)
        )

        assertTrue(esito[0].ignorato)
        assertEquals(uuid, esito[0].chiave)
    }

    @Test
    fun `i richiami dovuti vengono prima di quelli futuri`() {
        val futuro = intervento(id = 1, uuid = "aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa", dataRichiamo = "2027-06-01")
        val dovuto = intervento(id = 2, uuid = "bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb", dataRichiamo = "2026-01-01")

        val esito = calcola(
            interventi = mapOf(1L to listOf(futuro, dovuto))
        )

        assertTrue(esito[0].dovuto)
        assertFalse(esito[1].dovuto)
    }

    @Test
    fun `la descrizione arriva dalla prima operazione`() {
        val esito = calcola(
            interventi = mapOf(1L to listOf(intervento(dataRichiamo = "2026-01-01", descrizione = "Cambio olio")))
        )

        assertEquals("Cambio olio", esito[0].descrizione)
    }

    @Test
    fun `senza operazioni il richiamo ha un titolo generico`() {
        val senzaOperazioni = intervento(dataRichiamo = "2026-01-01").copy(operazioni = emptyList())
        val esito = calcola(interventi = mapOf(1L to listOf(senzaOperazioni)))

        assertEquals("Richiamo", esito[0].descrizione)
    }
}
