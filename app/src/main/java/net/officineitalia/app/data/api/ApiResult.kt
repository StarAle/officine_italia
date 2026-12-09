package net.officineitalia.app.data.api

import net.officineitalia.app.data.model.ApiErrorBody
import net.officineitalia.app.data.model.ApiErrorEnvelope
import retrofit2.Response
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

/**
 * Esito di una chiamata di rete: successo con dato, errore di dominio,
 * problema di rete o sessione scaduta.
 */
sealed class ApiResult<out T> {
    data class Ok<T>(val value: T) : ApiResult<T>()

    /** Errore "parlato" dall'API (422, 409, 403…) con i campi per form. */
    data class Errore(
        val status: Int,
        val code: String?,
        val message: String,
        val fields: Map<String, String> = emptyMap()
    ) : ApiResult<Nothing>()

    /** Nessuna connessione / timeout: la UI mostra lo stato offline. */
    data object Rete : ApiResult<Nothing>()

    /** 401: token assente, scaduto o revocato → si torna al login. */
    data object NonAutenticato : ApiResult<Nothing>()
}

/** Esegue la chiamata e normalizza ogni esito in [ApiResult]. */
suspend fun <T> chiamataApi(blocco: suspend () -> Response<T>): ApiResult<T> {
    return try {
        val risposta = blocco()
        if (risposta.isSuccessful) {
            val corpo = risposta.body()
            if (corpo == null) {
                if (risposta.code() == 204) {
                    // DELETE/azioni senza contenuto: il successo è valido anche
                    // se non c'è un body da deserializzare.
                    @Suppress("UNCHECKED_CAST")
                    ApiResult.Ok(Unit as T)
                } else {
                    ApiResult.Errore(risposta.code(), null, "Risposta vuota dal server.")
                }
            } else {
                ApiResult.Ok(corpo)
            }
        } else if (risposta.code() == 401) {
            ApiResult.NonAutenticato
        } else {
            val errore = parseErrore(risposta.errorBody()?.string())
            ApiResult.Errore(
                status = risposta.code(),
                code = errore?.code,
                message = errore?.message ?: messaggioPer(risposta.code()),
                fields = errore?.fields ?: emptyMap()
            )
        }
    } catch (e: UnknownHostException) {
        ApiResult.Rete
    } catch (e: SocketTimeoutException) {
        ApiResult.Rete
    } catch (e: IOException) {
        ApiResult.Rete
    }
}

/**
 * Trasforma il valore di un esito positivo preservando gli altri casi.
 * Evita di scrivere `when` ripetuti (e i problemi di inferenza sui generici).
 */
inline fun <T, R> ApiResult<T>.mapOk(trasforma: (T) -> R): ApiResult<R> = when (this) {
    is ApiResult.Ok -> ApiResult.Ok(trasforma(value))
    is ApiResult.Errore -> this
    ApiResult.Rete -> ApiResult.Rete
    ApiResult.NonAutenticato -> ApiResult.NonAutenticato
}

private fun parseErrore(body: String?): ApiErrorBody? {
    if (body.isNullOrBlank()) return null
    return runCatching {
        com.google.gson.Gson().fromJson(body, ApiErrorEnvelope::class.java)?.error
    }.getOrNull()
}

private fun messaggioPer(status: Int): String = when (status) {
    403 -> "Non puoi eseguire questa operazione."
    404 -> "Elemento non trovato."
    429 -> "Troppe richieste. Riprova tra qualche minuto."
    in 500..599 -> "Il server non risponde. Riprova più tardi."
    else -> "Qualcosa non ha funzionato. Riprova."
}
