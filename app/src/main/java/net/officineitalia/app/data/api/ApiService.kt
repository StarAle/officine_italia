package net.officineitalia.app.data.api

import net.officineitalia.app.data.model.Azienda
import net.officineitalia.app.data.model.Customer
import net.officineitalia.app.data.model.DataResponse
import net.officineitalia.app.data.model.EsitoCreazione
import net.officineitalia.app.data.model.EsitoOperazione
import net.officineitalia.app.data.model.Intervento
import net.officineitalia.app.data.model.Libretto
import net.officineitalia.app.data.model.ListaResponse
import net.officineitalia.app.data.model.LoginRequest
import net.officineitalia.app.data.model.LoginResponse
import net.officineitalia.app.data.model.MeResponse
import net.officineitalia.app.data.model.CollegamentoResponse
import net.officineitalia.app.data.model.InterventoLocaleBody
import net.officineitalia.app.data.model.OperazioneLocaleBody
import net.officineitalia.app.data.model.RichiestaCollegamento
import net.officineitalia.app.data.model.VeicoloLocaleBody
import net.officineitalia.app.data.model.NuovoInterventoRequest
import net.officineitalia.app.data.model.RegisterRequest
import net.officineitalia.app.data.model.RichiamiResponse
import net.officineitalia.app.data.model.Veicolo
import net.officineitalia.app.data.model.VerificaCollegamento
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

/**
 * Contratto REST di /api/v1 (M4).
 *
 * Restituisce `Response<T>` per leggere lo status code e il corpo d'errore:
 * il repository traduce tutto in [ApiResult].
 */
interface ApiService {

    // ------------------------------------------------------------- auth
    @POST("auth/register")
    suspend fun registra(@Body body: RegisterRequest): Response<LoginResponse>

    @POST("auth/login")
    suspend fun login(@Body body: LoginRequest): Response<LoginResponse>

    @POST("auth/logout")
    suspend fun logout(): Response<Unit>

    @POST("auth/password/forgot")
    suspend fun passwordDimenticata(@Body body: Map<String, String>): Response<Unit>

    // ---------------------------------------------------------- profilo
    @GET("me")
    suspend fun me(): Response<MeResponse>

    @DELETE("me")
    suspend fun eliminaAccount(@Body body: Map<String, String>): Response<Unit>

    // ------------------------------------------- collegamento officina (D55)
    @POST("collegamento/verifica")
    suspend fun verificaCollegamento(@Body body: Map<String, String>): Response<VerificaCollegamento>

    @POST("collegamento")
    suspend fun collega(@Body body: RichiestaCollegamento): Response<CollegamentoResponse>

    // ---------------------------------------------------------- veicoli
    @GET("veicoli")
    suspend fun veicoli(): Response<ListaResponse<Veicolo>>

    @GET("veicoli/{id}/libretto")
    suspend fun libretto(@Path("id") veicoloId: Int): Response<Libretto>

    @GET("veicoli/{id}/interventi")
    suspend fun interventi(@Path("id") veicoloId: Int): Response<DataResponse<List<Intervento>>>

    @POST("veicoli/{id}/interventi")
    suspend fun creaIntervento(
        @Path("id") veicoloId: Int,
        @Body body: NuovoInterventoRequest
    ): Response<EsitoCreazione>

    @PATCH("interventi/{id}")
    suspend fun modificaIntervento(
        @Path("id") interventoId: Int,
        @Body body: NuovoInterventoRequest
    ): Response<EsitoOperazione>

    @DELETE("interventi/{id}")
    suspend fun eliminaIntervento(@Path("id") interventoId: Int): Response<Unit>

    // --------------------------------------------------------- richiami
    @GET("richiami")
    suspend fun richiami(@Query("stato") stato: String? = null): Response<RichiamiResponse>

    // ---------------------------------------------------------- aziende
    @GET("aziende")
    suspend fun aziende(): Response<ListaResponse<Azienda>>
}
