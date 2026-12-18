package net.officineitalia.app

import net.officineitalia.app.data.backup.LibrettoJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Formato JSON del libretto (D58): serializzazione e validazione in import.
 *
 * L'import è la parte pericolosa: un file qualsiasi non deve mai diventare
 * uno storico. Qui si fissano i rifiuti e gli scarti.
 */
class LibrettoJsonTest {

    private fun veicolo(
        targa: String = "AB123CD",
        interventi: List<LibrettoJson.InterventoDaEsportare> = listOf(intervento()),
        scadenze: List<LibrettoJson.ScadenzaDaEsportare> = emptyList()
    ) = LibrettoJson.VeicoloDaEsportare(
        targa = targa,
        marca = "Fiat",
        modello = "Panda",
        anno = 2019,
        vin = "ZFA31200000000001",
        colore = "Rosso",
        alimentazione = "benzina",
        kmAttuale = 51000,
        interventi = interventi,
        scadenze = scadenze
    )

    private fun scadenza(
        uuid: String = "22222222-2222-4222-8222-222222222222",
        tipo: String = "bollo",
        data: String = "2027-01-31"
    ) = LibrettoJson.ScadenzaDaEsportare(
        uuid = uuid,
        tipo = tipo,
        dataScadenza = data,
        descrizione = "Bollo auto",
        kmScadenza = null,
        stato = "attiva",
        ricorrenzaMesi = 12,
        avvisiGiorni = listOf(30, 0)
    )

    private fun intervento(
        uuid: String = "11111111-1111-4111-8111-111111111111",
        data: String = "2026-12-06",
        dataRichiamo: String? = null,
        operazioni: List<LibrettoJson.OperazioneDaEsportare> = listOf(
            LibrettoJson.OperazioneDaEsportare("tagliando", "Cambio olio", 51000, 60.0)
        )
    ) = LibrettoJson.InterventoDaEsportare(uuid, data, dataRichiamo, null, operazioni)

    private fun esporta(veicoli: List<LibrettoJson.VeicoloDaEsportare> = listOf(veicolo())) =
        LibrettoJson.serializza(veicoli, "2026-12-08T02:30:00Z", "1.0.0")

    // ------------------------------------------------------------ export

    @Test
    fun `l'esportazione contiene la firma del formato e la versione`() {
        val json = esporta()

        assertTrue(json.contains("\"formato\": \"${LibrettoJson.FORMATO}\""))
        assertTrue(json.contains("\"versione\": ${LibrettoJson.VERSIONE}"))
        assertTrue(json.contains("\"targa\": \"AB123CD\""))
        assertTrue(json.contains("\"client_uuid\": \"11111111-1111-4111-8111-111111111111\""))
        assertTrue(json.contains("\"descrizione\": \"Cambio olio\""))
    }

    @Test
    fun `esportazione e importazione fanno il giro completo`() {
        val analisi = LibrettoJson.analizza(esporta())

        assertTrue(analisi is LibrettoJson.Analisi.Valido)
        val documento = (analisi as LibrettoJson.Analisi.Valido).documento
        assertEquals(1, documento.veicoli.size)
        assertEquals("AB123CD", documento.veicoli[0].targa)
        assertEquals("Fiat", documento.veicoli[0].marca)
        assertEquals(51000, documento.veicoli[0].kmAttuale)
        assertEquals(1, documento.veicoli[0].interventi.size)
        assertEquals("Cambio olio", documento.veicoli[0].interventi[0].operazioni[0].descrizione)
        assertEquals(60.0, documento.veicoli[0].interventi[0].operazioni[0].costo)
        assertEquals(0, documento.interventiScartati)
        assertEquals(0, documento.scadenzeScartate)
    }

    @Test
    fun `le scadenze fanno il giro completo con uuid e ricorrenza`() {
        val json = esporta(listOf(veicolo(scadenze = listOf(scadenza()))))

        assertTrue(json.contains("\"scadenze\""))
        assertTrue(json.contains("22222222-2222-4222-8222-222222222222"))
        val documento = (LibrettoJson.analizza(json) as LibrettoJson.Analisi.Valido).documento
        val scadenza = documento.veicoli[0].scadenze.single()
        assertEquals("bollo", scadenza.tipo)
        assertEquals("2027-01-31", scadenza.dataScadenza)
        assertEquals(12, scadenza.ricorrenzaMesi)
        assertEquals(listOf(30, 0), scadenza.avvisiGiorni)
        assertEquals(0, documento.scadenzeScartate)
    }

    @Test
    fun `una scadenza con uuid non valido viene scartata`() {
        val json = esporta(
            listOf(
                veicolo(
                    scadenze = listOf(
                        scadenza(uuid = "non-un-uuid"),
                        scadenza(uuid = "33333333-3333-4333-8333-333333333333", tipo = "assicurazione")
                    )
                )
            )
        )

        val documento = (LibrettoJson.analizza(json) as LibrettoJson.Analisi.Valido).documento
        assertEquals(1, documento.veicoli[0].scadenze.size)
        assertEquals("assicurazione", documento.veicoli[0].scadenze[0].tipo)
        assertEquals(1, documento.scadenzeScartate)
    }

    @Test
    fun `la targa viene normalizzata negli spazi`() {
        val analisi = LibrettoJson.analizza(esporta(listOf(veicolo(targa = "ab 123 cd"))))

        val documento = (analisi as LibrettoJson.Analisi.Valido).documento
        assertEquals("AB123CD", documento.veicoli[0].targa)
    }

    // ------------------------------------------------- import: rifiuti

    @Test
    fun `un testo vuoto viene rifiutato`() {
        assertTrue(LibrettoJson.analizza("") is LibrettoJson.Analisi.NonValido)
        assertTrue(LibrettoJson.analizza("   ") is LibrettoJson.Analisi.NonValido)
    }

    @Test
    fun `un JSON non valido viene rifiutato`() {
        assertTrue(LibrettoJson.analizza("{ non json") is LibrettoJson.Analisi.NonValido)
        assertTrue(LibrettoJson.analizza("[1,2,3]") is LibrettoJson.Analisi.NonValido)
    }

    @Test
    fun `un JSON senza la firma del formato viene rifiutato`() {
        assertTrue(
            LibrettoJson.analizza("""{"ciao":"mondo"}""") is LibrettoJson.Analisi.NonValido
        )
        assertTrue(
            LibrettoJson.analizza(
                """{"formato":"altro.formato","versione":2,"veicoli":[]}"""
            ) is LibrettoJson.Analisi.NonValido
        )
    }

    @Test
    fun `una versione futura del formato viene rifiutata`() {
        val json = """{"formato":"${LibrettoJson.FORMATO}","versione":99,"veicoli":[]}"""
        val analisi = LibrettoJson.analizza(json)

        assertTrue(analisi is LibrettoJson.Analisi.NonValido)
        assertTrue((analisi as LibrettoJson.Analisi.NonValido).motivo.contains("più recente"))
    }

    @Test
    fun `un backup della versione 1 viene rifiutato`() {
        val json = """{"formato":"${LibrettoJson.FORMATO}","versione":1,"veicoli":[]}"""
        val analisi = LibrettoJson.analizza(json)

        assertTrue(analisi is LibrettoJson.Analisi.NonValido)
        assertTrue((analisi as LibrettoJson.Analisi.NonValido).motivo.contains("versione precedente"))
    }

    @Test
    fun `un file senza veicoli leggibili viene rifiutato`() {
        val json = """{"formato":"${LibrettoJson.FORMATO}","versione":2,"veicoli":[]}"""
        assertTrue(LibrettoJson.analizza(json) is LibrettoJson.Analisi.NonValido)

        val targaRotta = """
            {"formato":"${LibrettoJson.FORMATO}","versione":2,
             "veicoli":[{"targa":"X","interventi":[]}]}
        """.trimIndent()
        assertTrue(LibrettoJson.analizza(targaRotta) is LibrettoJson.Analisi.NonValido)
    }

    // ------------------------------------------- import: scarti tollerati

    @Test
    fun `gli interventi senza operazioni vengono scartati e contati`() {
        val json = """
            {"formato":"${LibrettoJson.FORMATO}","versione":2,"veicoli":[
              {"targa":"AB123CD","interventi":[
                {"data_intervento":"2026-12-06","operazioni":[]},
                {"data_intervento":"2026-12-07","operazioni":[
                  {"tipo":"tagliando","descrizione":"Olio"}
                ]}
              ]}
            ]}
        """.trimIndent()

        val documento = (LibrettoJson.analizza(json) as LibrettoJson.Analisi.Valido).documento
        assertEquals(1, documento.veicoli[0].interventi.size)
        assertEquals("Olio", documento.veicoli[0].interventi[0].operazioni[0].descrizione)
        assertEquals(1, documento.interventiScartati)
    }

    @Test
    fun `un intervento con data impossibile viene scartato`() {
        val json = """
            {"formato":"${LibrettoJson.FORMATO}","versione":2,"veicoli":[
              {"targa":"AB123CD","interventi":[
                {"data_intervento":"2026-02-31","operazioni":[
                  {"tipo":"tagliando","descrizione":"Olio"}
                ]}
              ]}
            ]}
        """.trimIndent()

        val documento = (LibrettoJson.analizza(json) as LibrettoJson.Analisi.Valido).documento
        assertEquals(0, documento.veicoli[0].interventi.size)
        assertEquals(1, documento.interventiScartati)
    }

    @Test
    fun `un richiamo non valido fa scartare l'intervento`() {
        val json = """
            {"formato":"${LibrettoJson.FORMATO}","versione":2,"veicoli":[
              {"targa":"AB123CD","interventi":[
                {"data_intervento":"2026-12-06","data_richiamo":"domani","operazioni":[
                  {"tipo":"tagliando","descrizione":"Olio"}
                ]}
              ]}
            ]}
        """.trimIndent()

        val documento = (LibrettoJson.analizza(json) as LibrettoJson.Analisi.Valido).documento
        assertEquals(1, documento.interventiScartati)
    }

    @Test
    fun `una descrizione vuota fa scartare l'operazione`() {
        val json = """
            {"formato":"${LibrettoJson.FORMATO}","versione":2,"veicoli":[
              {"targa":"AB123CD","interventi":[
                {"data_intervento":"2026-12-06","operazioni":[
                  {"tipo":"tagliando","descrizione":"   "}
                ]}
              ]}
            ]}
        """.trimIndent()

        val documento = (LibrettoJson.analizza(json) as LibrettoJson.Analisi.Valido).documento
        assertEquals(1, documento.interventiScartati)
    }

    @Test
    fun `i valori fuori scala vengono normalizzati`() {
        val json = """
            {"formato":"${LibrettoJson.FORMATO}","versione":2,"veicoli":[
              {"targa":"AB123CD","anno":9999,"km_attuale":-5,"interventi":[
                {"data_intervento":"2026-12-06","km_richiamo":-1,"operazioni":[
                  {"tipo":"","descrizione":"Olio","km":-3,"costo":-2}
                ]}
              ]}
            ]}
        """.trimIndent()

        val veicolo = (LibrettoJson.analizza(json) as LibrettoJson.Analisi.Valido).documento.veicoli[0]
        assertEquals(null, veicolo.anno)
        assertEquals(null, veicolo.kmAttuale)
        assertEquals(null, veicolo.interventi[0].kmRichiamo)
        assertEquals("altro", veicolo.interventi[0].operazioni[0].tipo)
        assertEquals(null, veicolo.interventi[0].operazioni[0].km)
        assertEquals(null, veicolo.interventi[0].operazioni[0].costo)
    }

    @Test
    fun `i campi facoltativi assenti restano null`() {
        val json = """
            {"formato":"${LibrettoJson.FORMATO}","versione":2,"veicoli":[
              {"targa":"AB123CD","interventi":[
                {"data_intervento":"2026-12-06","client_uuid":"","operazioni":[
                  {"descrizione":"Olio"}
                ]}
              ]}
            ]}
        """.trimIndent()

        val veicolo = (LibrettoJson.analizza(json) as LibrettoJson.Analisi.Valido).documento.veicoli[0]
        assertEquals(null, veicolo.marca)
        assertEquals(null, veicolo.modello)
        assertEquals("", veicolo.interventi[0].clientUuid)
    }

    @Test
    fun `le date valide sono solo quelle ISO reali`() {
        assertTrue(LibrettoJson.dataValida("2026-12-08"))
        assertTrue("2024 è bisestile", LibrettoJson.dataValida("2024-02-29"))

        assertFalse(LibrettoJson.dataValida("2023-02-29"))
        assertFalse(LibrettoJson.dataValida("08/12/2026"))
        assertFalse(LibrettoJson.dataValida("2026-12-08T00:00:00Z"))
        assertFalse(LibrettoJson.dataValida(""))
    }

    @Test
    fun `un file enorme viene rifiutato senza leggerlo tutto`() {
        val grande = "x".repeat(LibrettoJson.MAX_BYTE + 10)
        assertTrue(LibrettoJson.analizza(grande) is LibrettoJson.Analisi.NonValido)
    }

    @Test
    fun `oltre il numero massimo di veicoli il file viene rifiutato`() {
        val voci = (1..LibrettoJson.MAX_VEICOLI + 1).joinToString(",") {
            """{"targa":"AB123${'A'}","interventi":[]}"""
        }
        val json = """{"formato":"${LibrettoJson.FORMATO}","versione":2,"veicoli":[$voci]}"""

        val analisi = LibrettoJson.analizza(json)
        assertTrue(analisi is LibrettoJson.Analisi.NonValido)
        assertTrue((analisi as LibrettoJson.Analisi.NonValido).motivo.contains("troppi veicoli"))
    }
}
