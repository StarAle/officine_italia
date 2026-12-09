package net.officineitalia.app

import net.officineitalia.app.data.api.ApiResult
import net.officineitalia.app.data.api.mapOk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * L'helper che trasforma le risposte API deve preservare tutti i casi d'errore:
 * è la garanzia che la UI riceva sempre lo stato giusto (offline, 401, 422).
 */
class ApiResultTest {

    @Test
    fun `mapOk trasforma il valore in caso di successo`() {
        val esito: ApiResult<Int> = ApiResult.Ok(21)
        val mappato = esito.mapOk { it * 2 }
        assertEquals(ApiResult.Ok(42), mappato)
    }

    @Test
    fun `mapOk conserva l errore di validazione con i campi`() {
        val errore = ApiResult.Errore(
            status = 422,
            code = "validation_error",
            message = "Dati non validi",
            fields = mapOf("email" to "Email non valida")
        )
        val mappato = errore.mapOk { 1 }
        assertTrue(mappato is ApiResult.Errore)
        mappato as ApiResult.Errore
        assertEquals(422, mappato.status)
        assertEquals("Email non valida", mappato.fields["email"])
    }

    @Test
    fun `mapOk conserva lo stato offline e la sessione scaduta`() {
        assertEquals(ApiResult.Rete, (ApiResult.Rete as ApiResult<Int>).mapOk { it + 1 })
        assertEquals(
            ApiResult.NonAutenticato,
            (ApiResult.NonAutenticato as ApiResult<Int>).mapOk { it + 1 }
        )
    }
}
