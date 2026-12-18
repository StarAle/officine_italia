package net.officineitalia.app.data.local

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import android.content.Context
import net.officineitalia.app.data.model.Intervento
import net.officineitalia.app.data.model.Operazione
import net.officineitalia.app.data.model.Veicolo
import net.officineitalia.app.domain.Scadenze
import java.time.LocalDate
import java.util.UUID

/**
 * Accesso al libretto locale (D55).
 *
 * Tutte le letture dell'app passano da qui: il telefono è la fonte di verità
 * finché il veicolo resta `locale`. Per i veicoli `collegato` il server
 * riallinea i dati, ma la UI legge sempre dal DB locale (offline-first).
 */
class LibrettoLocale(context: Context) {

    private val db = LocalDb(context.applicationContext)

    // ------------------------------------------------------------ veicoli

    /** Veicolo per id locale. */
    fun veicolo(id: Long): VeicoloLocale? = db.readableDatabase.rawQuery(
        "SELECT * FROM veicoli WHERE id = ?", arrayOf(id.toString())
    ).use { c -> if (c.moveToFirst()) c.toVeicoloLocale() else null }

    fun veicoloPerTarga(targaNorm: String): VeicoloLocale? =
        db.readableDatabase.rawQuery(
            "SELECT * FROM veicoli WHERE targa_norm = ?", arrayOf(targaNorm)
        ).use { c -> if (c.moveToFirst()) c.toVeicoloLocale() else null }

    /** Tutti i veicoli, dal più recente. */
    fun veicoli(): List<VeicoloLocale> = db.readableDatabase.rawQuery(
        "SELECT * FROM veicoli ORDER BY creato_il DESC", null
    ).use { c ->
        buildList { while (c.moveToNext()) add(c.toVeicoloLocale()) }
    }

    /**
     * Inserisce o aggiorna un veicolo locale. Se la targa esiste già,
     * non la duplica: restituisce l'id esistente.
     */
    fun salvaVeicolo(
        targa: String,
        targaNorm: String,
        marca: String?,
        modello: String?,
        anno: Int?,
        vin: String?,
        colore: String?,
        alimentazione: String?,
        kmAttuale: Int?
    ): Long {
        veicoloPerTarga(targaNorm)?.let { return it.id }

        val valori = ContentValues().apply {
            put("targa", targa)
            put("targa_norm", targaNorm)
            put("marca", marca)
            put("modello", modello)
            put("anno", anno)
            put("vin", vin)
            put("colore", colore)
            put("alimentazione", alimentazione)
            put("km_attuale", kmAttuale)
            put("stato", LocalDb.STATO_LOCALE)
            put("creato_il", System.currentTimeMillis())
        }

        return db.writableDatabase.insert("veicoli", null, valori)
    }

    /**
     * Aggiorna i dati del veicolo. Targa e km si toccano solo quando il
     * chiamante lo consente (veicolo locale); per i collegati restano quelli
     * del server.
     */
    fun aggiornaVeicolo(
        veicoloId: Long,
        targa: String,
        targaNorm: String,
        marca: String?,
        modello: String?,
        anno: Int?,
        vin: String?,
        colore: String?,
        alimentazione: String?,
        kmAttuale: Int?,
        aggiornaTarga: Boolean,
        aggiornaKm: Boolean
    ): Boolean {
        val valori = ContentValues().apply {
            if (aggiornaTarga) {
                put("targa", targa)
                put("targa_norm", targaNorm)
            }
            put("marca", marca)
            put("modello", modello)
            put("anno", anno)
            put("vin", vin)
            put("colore", colore)
            put("alimentazione", alimentazione)
            if (aggiornaKm) {
                put("km_attuale", kmAttuale)
            }
        }

        return db.writableDatabase.update(
            "veicoli", valori, "id = ?", arrayOf(veicoloId.toString())
        ) > 0
    }

    /**
     * Completa i dati del veicolo con quelli di un import, senza mai
     * sovrascrivere ciò che l'utente ha già in casa (D58).
     */
    fun completaDatiVeicolo(
        veicoloId: Long,
        marca: String?,
        modello: String?,
        anno: Int?,
        vin: String?,
        colore: String?,
        alimentazione: String?
    ) {
        db.writableDatabase.execSQL(
            """UPDATE veicoli SET
                 marca = COALESCE(marca, ?),
                 modello = COALESCE(modello, ?),
                 anno = COALESCE(anno, ?),
                 vin = COALESCE(vin, ?),
                 colore = COALESCE(colore, ?),
                 alimentazione = COALESCE(alimentazione, ?)
               WHERE id = ?""",
            arrayOf<Any?>(marca, modello, anno, vin, colore, alimentazione, veicoloId)
        )
    }

    fun segnaCollegato(veicoloId: Long, serverId: Int?) {
        val valori = ContentValues().apply {
            put("stato", LocalDb.STATO_COLLEGATO)
            put("server_id", serverId)
        }
        db.writableDatabase.update("veicoli", valori, "id = ?", arrayOf(veicoloId.toString()))
    }

    /** Dopo la cancellazione dell'account i veicoli restano solo sul telefono. */
    fun scollegaTutti() {
        db.writableDatabase.execSQL(
            "UPDATE veicoli SET stato = ?, server_id = NULL WHERE stato = ?",
            arrayOf(LocalDb.STATO_LOCALE, LocalDb.STATO_COLLEGATO)
        )
    }

    fun aggiornaKmAttuale(veicoloId: Long, km: Int?) {
        if (km == null) return
        // Il km locale non diminuisce mai (stessa regola del server, D37).
        db.writableDatabase.execSQL(
            "UPDATE veicoli SET km_attuale = CASE WHEN km_attuale IS NULL OR km_attuale < ? THEN ? ELSE km_attuale END WHERE id = ?",
            arrayOf(km, km, veicoloId)
        )
    }

    fun eliminaVeicolo(veicoloId: Long) {
        db.writableDatabase.delete("veicoli", "id = ?", arrayOf(veicoloId.toString()))
    }

    // --------------------------------------------------------- interventi

    /** Interventi di un veicolo, dal più recente, già con le operazioni. */
    fun interventi(veicoloId: Long): List<InterventoLocale> {
        val lista = db.readableDatabase.rawQuery(
            "SELECT * FROM interventi WHERE veicolo_id = ? ORDER BY data_intervento DESC, id DESC",
            arrayOf(veicoloId.toString())
        ).use { c ->
            buildList { while (c.moveToNext()) add(c.toInterventoLocale()) }
        }

        return lista.map { it.copy(operazioni = operazioni(it.id)) }
    }

    fun intervento(id: Long): InterventoLocale? = db.readableDatabase.rawQuery(
        "SELECT * FROM interventi WHERE id = ?", arrayOf(id.toString())
    ).use { c -> if (c.moveToFirst()) c.toInterventoLocale() else null }

    /**
     * Salva un intervento manuale con le sue operazioni, in transazione.
     * `client_uuid` è generato qui e resta stabile: serve all'idempotenza
     * quando il veicolo sarà collegato (D55/D14).
     */
    fun salvaIntervento(
        veicoloId: Long,
        dataIntervento: String,
        dataRichiamo: String?,
        kmRichiamo: Int?,
        operazioni: List<OperazioneLocale>,
        clientUuid: String = UUID.randomUUID().toString()
    ): Long {
        val database = db.writableDatabase
        database.beginTransaction()
        try {
            val valori = ContentValues().apply {
                put("veicolo_id", veicoloId)
                put("fonte", "cliente")
                put("data_intervento", dataIntervento)
                put("data_richiamo", dataRichiamo)
                put("km_richiamo", kmRichiamo)
                put("client_uuid", clientUuid)
                put("sincronizzato", 0)
                put("creato_il", System.currentTimeMillis())
            }
            val interventoId = database.insert("interventi", null, valori)

            operazioni.forEachIndexed { indice, op ->
                val opValori = ContentValues().apply {
                    put("intervento_id", interventoId)
                    put("tipo", op.tipo)
                    put("descrizione", op.descrizione)
                    put("km", op.km)
                    put("costo", op.costo)
                    put("ordine", (indice + 1) * 10)
                }
                database.insert("operazioni", null, opValori)
            }

            val kmMax = operazioni.mapNotNull { it.km }.maxOrNull()
            if (kmMax != null) {
                database.execSQL(
                    "UPDATE veicoli SET km_attuale = CASE WHEN km_attuale IS NULL OR km_attuale < ? THEN ? ELSE km_attuale END WHERE id = ?",
                    arrayOf(kmMax, kmMax, veicoloId)
                )
            }

            database.setTransactionSuccessful()
            return interventoId
        } finally {
            database.endTransaction()
        }
    }

    /**
     * Aggiorna un intervento dell'utente e sostituisce le operazioni.
     * I record dell'officina non sono modificabili (D29).
     */
    fun aggiornaIntervento(
        interventoId: Long,
        dataIntervento: String,
        dataRichiamo: String?,
        kmRichiamo: Int?,
        operazioni: List<OperazioneLocale>
    ): Boolean {
        val database = db.writableDatabase
        database.beginTransaction()
        try {
            val valori = ContentValues().apply {
                put("data_intervento", dataIntervento)
                put("data_richiamo", dataRichiamo)
                put("km_richiamo", kmRichiamo)
            }
            val aggiornate = database.update(
                "interventi",
                valori,
                "id = ? AND fonte = 'cliente'",
                arrayOf(interventoId.toString())
            )
            if (aggiornate == 0) {
                return false
            }

            database.delete("operazioni", "intervento_id = ?", arrayOf(interventoId.toString()))
            operazioni.forEachIndexed { indice, op ->
                val opValori = ContentValues().apply {
                    put("intervento_id", interventoId)
                    put("tipo", op.tipo)
                    put("descrizione", op.descrizione)
                    put("km", op.km)
                    put("costo", op.costo)
                    put("ordine", (indice + 1) * 10)
                }
                database.insert("operazioni", null, opValori)
            }

            // Il km del veicolo è il massimo di tutti gli interventi e non
            // diminuisce mai, nemmeno dopo una correzione (D44).
            val veicoloId = database.rawQuery(
                "SELECT veicolo_id FROM interventi WHERE id = ?",
                arrayOf(interventoId.toString())
            ).use { c -> if (c.moveToFirst()) c.getLong(0) else null }
            if (veicoloId != null) {
                val kmMax = database.rawQuery(
                    """SELECT MAX(o.km) FROM operazioni o
                       JOIN interventi i ON i.id = o.intervento_id
                       WHERE i.veicolo_id = ?""",
                    arrayOf(veicoloId.toString())
                ).use { c -> if (c.moveToFirst() && !c.isNull(0)) c.getInt(0) else null }
                if (kmMax != null) {
                    database.execSQL(
                        "UPDATE veicoli SET km_attuale = CASE WHEN km_attuale IS NULL OR km_attuale < ? THEN ? ELSE km_attuale END WHERE id = ?",
                        arrayOf(kmMax, kmMax, veicoloId)
                    )
                }
            }

            database.setTransactionSuccessful()
            return true
        } finally {
            database.endTransaction()
        }
    }

    /** Elimina solo un intervento dell'utente; quelli dell'officina restano. */
    fun eliminaIntervento(id: Long): Boolean =
        db.writableDatabase.delete(
            "interventi",
            "id = ? AND fonte = 'cliente'",
            arrayOf(id.toString())
        ) > 0

    // --------------------------------------------------------- scadenze

    /** Scadenze del veicolo, dalla più vicina. Sono promemoria personali. */
    fun scadenze(veicoloId: Long): List<ScadenzaLocale> =
        db.readableDatabase.rawQuery(
            "SELECT * FROM scadenze WHERE veicolo_id = ? ORDER BY data_scadenza, id",
            arrayOf(veicoloId.toString())
        ).use { c -> buildList { while (c.moveToNext()) add(c.toScadenzaLocale()) } }

    fun scadenza(id: Long): ScadenzaLocale? = db.readableDatabase.rawQuery(
        "SELECT * FROM scadenze WHERE id = ?", arrayOf(id.toString())
    ).use { c -> if (c.moveToFirst()) c.toScadenzaLocale() else null }

    /**
     * Una sola scadenza attiva per tipo e veicolo (es. un solo bollo).
     * In modifica si esclude la scadenza corrente.
     */
    fun esisteScadenzaUuid(uuid: String): Boolean =
        db.readableDatabase.rawQuery(
            "SELECT 1 FROM scadenze WHERE uuid = ? LIMIT 1",
            arrayOf(uuid)
        ).use { c -> c.moveToFirst() }

    fun esisteScadenzaPerTipo(veicoloId: Long, tipo: String, escludiId: Long = 0): Boolean {
        val sql = if (escludiId > 0) {
            "SELECT 1 FROM scadenze WHERE veicolo_id = ? AND tipo = ? AND id <> ? LIMIT 1"
        } else {
            "SELECT 1 FROM scadenze WHERE veicolo_id = ? AND tipo = ? LIMIT 1"
        }
        val args = if (escludiId > 0) {
            arrayOf(veicoloId.toString(), tipo, escludiId.toString())
        } else {
            arrayOf(veicoloId.toString(), tipo)
        }

        return db.readableDatabase.rawQuery(sql, args).use { c -> c.moveToFirst() }
    }

    fun salvaScadenza(
        veicoloId: Long,
        tipo: String,
        dataScadenza: String,
        descrizione: String?,
        kmScadenza: Int?,
        ricorrenzaMesi: Int? = null,
        avvisiGiorni: List<Int> = listOf(0),
        uuid: String? = null,
        stato: String = "attiva"
    ): Long {
        val valori = ContentValues().apply {
            put("veicolo_id", veicoloId)
            put("tipo", tipo)
            put("data_scadenza", dataScadenza)
            put("descrizione", descrizione)
            put("km_scadenza", kmScadenza)
            put("stato", "attiva")
            put("ricorrenza_mesi", ricorrenzaMesi)
            put("avvisi_giorni", Scadenze.serializzaAvvisi(avvisiGiorni))
            put("uuid", uuid ?: UUID.randomUUID().toString())
            put("stato", stato)
        }

        return db.writableDatabase.insert("scadenze", null, valori)
    }

    fun aggiornaScadenza(
        id: Long,
        tipo: String,
        dataScadenza: String,
        descrizione: String?,
        kmScadenza: Int?,
        ricorrenzaMesi: Int? = null,
        avvisiGiorni: List<Int> = listOf(0)
    ): Boolean {
        val valori = ContentValues().apply {
            put("tipo", tipo)
            put("data_scadenza", dataScadenza)
            put("descrizione", descrizione)
            put("km_scadenza", kmScadenza)
            put("ricorrenza_mesi", ricorrenzaMesi)
            put("avvisi_giorni", Scadenze.serializzaAvvisi(avvisiGiorni))
        }

        return db.writableDatabase.update(
            "scadenze", valori, "id = ?", arrayOf(id.toString())
        ) > 0
    }

    /**
     * Sposta una scadenza ricorrente alla prima occorrenza futura. La
     * ricorrenza parte dalla vecchia data, non da oggi, per non perdere
     * l'anniversario del bollo/assicurazione.
     */
    fun rinnovaScadenza(id: Long, oggi: LocalDate = LocalDate.now()): String? {
        val scadenza = scadenza(id) ?: return null
        if (!Scadenze.daRinnovare(
                scadenza.dataScadenza,
                scadenza.ricorrenzaMesi,
                scadenza.stato,
                oggi
            )
        ) {
            return null
        }
        val prossima = Scadenze.prossimaData(
            scadenza.dataScadenza,
            scadenza.ricorrenzaMesi ?: return null,
            oggi
        ) ?: return null

        val valori = ContentValues().apply { put("data_scadenza", prossima) }
        val aggiornata = db.writableDatabase.update(
            "scadenze", valori, "id = ?", arrayOf(id.toString())
        ) > 0

        return if (aggiornata) prossima else null
    }

    fun eliminaScadenza(id: Long): Boolean =
        db.writableDatabase.delete("scadenze", "id = ?", arrayOf(id.toString())) > 0

    /** Scadenze attive con i dati del veicolo, per le notifiche locali. */
    fun scadenzeNotificabili(): List<ScadenzaNotifica> =
        db.readableDatabase.rawQuery(
            """SELECT s.*, v.targa, v.marca, v.modello
               FROM scadenze s
               JOIN veicoli v ON v.id = s.veicolo_id
               WHERE s.stato = 'attiva'
               ORDER BY s.data_scadenza, s.id""",
            emptyArray()
        ).use { c -> buildList { while (c.moveToNext()) add(c.toScadenzaNotifica()) } }

    /** Interventi non ancora inviati al server (solo veicoli collegati). */
    fun interventiDaSincronizzare(): List<InterventoLocale> {
        val lista = db.readableDatabase.rawQuery(
            """SELECT i.* FROM interventi i
               JOIN veicoli v ON v.id = i.veicolo_id
               WHERE v.stato = 'collegato' AND i.sincronizzato = 0
               ORDER BY i.id""",
            null
        ).use { c -> buildList { while (c.moveToNext()) add(c.toInterventoLocale()) } }

        return lista.map { it.copy(operazioni = operazioni(it.id)) }
    }

    /** Un intervento già presente (stesso `client_uuid`) non va duplicato. */
    fun esisteClientUuid(clientUuid: String): Boolean =
        db.readableDatabase.rawQuery(
            "SELECT 1 FROM interventi WHERE client_uuid = ? LIMIT 1",
            arrayOf(clientUuid)
        ).use { c -> c.moveToFirst() }

    fun segnaSincronizzato(interventoId: Long, serverId: Int?) {
        val valori = ContentValues().apply {
            put("sincronizzato", 1)
            put("server_id", serverId)
        }
        db.writableDatabase.update("interventi", valori, "id = ?", arrayOf(interventoId.toString()))
    }

    fun operazioni(interventoId: Long): List<OperazioneLocale> =
        db.readableDatabase.rawQuery(
            "SELECT * FROM operazioni WHERE intervento_id = ? ORDER BY ordine, id",
            arrayOf(interventoId.toString())
        ).use { c ->
            buildList {
                while (c.moveToNext()) {
                    add(
                        OperazioneLocale(
                            tipo = c.getString(c.getColumnIndexOrThrow("tipo")),
                            descrizione = c.getString(c.getColumnIndexOrThrow("descrizione")),
                            km = c.getIntOrNull("km"),
                            costo = c.getDoubleOrNull("costo")
                        )
                    )
                }
            }
        }

    /**
     * Allinea un veicolo collegato al libretto del server.
     *
     * Sostituisce i soli interventi già sincronizzati: quelli ancora in coda
     * (`sincronizzato = 0`) restano, così un invio fallito non si perde. Se un
     * intervento del server corrisponde a un record locale in attesa (stesso
     * `client_uuid`), viene assorbito invece di duplicarlo.
     */
    fun sincronizzaVeicolo(
        veicoloId: Long,
        marca: String?,
        modello: String?,
        anno: Int?,
        vin: String?,
        colore: String?,
        alimentazione: String?,
        kmAttuale: Int?,
        interventi: List<InterventoServizio>
    ) {
        val database = db.writableDatabase
        database.beginTransaction()
        try {
            database.execSQL(
                """UPDATE veicoli SET
                     marca = COALESCE(marca, ?),
                     modello = COALESCE(modello, ?),
                     anno = COALESCE(anno, ?),
                     vin = COALESCE(vin, ?),
                     colore = COALESCE(colore, ?),
                     alimentazione = COALESCE(alimentazione, ?)
                   WHERE id = ?""",
                arrayOf<Any?>(marca, modello, anno, vin, colore, alimentazione, veicoloId)
            )

            if (kmAttuale != null) {
                database.execSQL(
                    "UPDATE veicoli SET km_attuale = CASE WHEN km_attuale IS NULL OR km_attuale < ? THEN ? ELSE km_attuale END WHERE id = ?",
                    arrayOf(kmAttuale, kmAttuale, veicoloId)
                )
            }

            database.execSQL(
                "DELETE FROM interventi WHERE veicolo_id = ? AND sincronizzato = 1",
                arrayOf(veicoloId)
            )

            interventi.forEach { intervento ->
                val uuid = intervento.clientUuid?.takeIf { it.isNotBlank() }
                    ?: UUID.randomUUID().toString()

                val inAttesa = database.rawQuery(
                    "SELECT id FROM interventi WHERE client_uuid = ? AND sincronizzato = 0 LIMIT 1",
                    arrayOf(uuid)
                ).use { c -> if (c.moveToFirst()) c.getLong(0) else null }

                val interventoId: Long
                if (inAttesa != null) {
                    database.execSQL(
                        """UPDATE interventi SET
                             server_id = ?, fonte = ?, data_intervento = ?, data_richiamo = ?,
                             km_richiamo = ?, sincronizzato = 1
                           WHERE id = ?""",
                        arrayOf<Any?>(
                            intervento.serverId,
                            intervento.fonte ?: "sconosciuta",
                            intervento.dataIntervento,
                            intervento.dataRichiamo,
                            intervento.kmRichiamo,
                            inAttesa
                        )
                    )
                    database.delete("operazioni", "intervento_id = ?", arrayOf(inAttesa.toString()))
                    interventoId = inAttesa
                } else {
                    val valori = ContentValues().apply {
                        put("veicolo_id", veicoloId)
                        put("server_id", intervento.serverId)
                        put("fonte", intervento.fonte ?: "sconosciuta")
                        put("data_intervento", intervento.dataIntervento)
                        put("data_richiamo", intervento.dataRichiamo)
                        put("km_richiamo", intervento.kmRichiamo)
                        put("client_uuid", uuid)
                        put("sincronizzato", 1)
                        put("creato_il", System.currentTimeMillis())
                    }
                    interventoId = database.insert("interventi", null, valori)
                }

                intervento.operazioni.forEachIndexed { indice, op ->
                    val opValori = ContentValues().apply {
                        put("intervento_id", interventoId)
                        put("tipo", op.tipo)
                        put("descrizione", op.descrizione)
                        put("km", op.km)
                        put("costo", op.costo)
                        put("ordine", (indice + 1) * 10)
                    }
                    database.insert("operazioni", null, opValori)
                }
            }

            database.setTransactionSuccessful()
        } finally {
            database.endTransaction()
        }
    }

    // -------------------------------------------------- preferenze/flags

    /** Chiavi delle preferenze che iniziano con un prefisso e hanno un valore. */
    fun preferenzeConPrefisso(prefisso: String): Set<String> =
        db.readableDatabase.rawQuery(
            "SELECT chiave FROM preferenze WHERE chiave LIKE ? AND valore IS NOT NULL",
            arrayOf("$prefisso%")
        ).use { c ->
            buildSet { while (c.moveToNext()) add(c.getString(0)) }
        }

    fun preferenza(chiave: String): String? = db.readableDatabase.rawQuery(
        "SELECT valore FROM preferenze WHERE chiave = ?", arrayOf(chiave)
    ).use { c -> if (c.moveToFirst()) c.getString(0) else null }

    fun impostaPreferenza(chiave: String, valore: String?) {
        val valori = ContentValues().apply {
            put("chiave", chiave)
            put("valore", valore)
        }
        db.writableDatabase.insertWithOnConflict(
            "preferenze", null, valori, SQLiteDatabase.CONFLICT_REPLACE
        )
    }
}

/** Veicolo come vive nel DB locale. */
data class VeicoloLocale(
    val id: Long,
    val serverId: Int?,
    val targa: String,
    val targaNorm: String,
    val marca: String?,
    val modello: String?,
    val anno: Int?,
    val vin: String?,
    val colore: String?,
    val alimentazione: String?,
    val kmAttuale: Int?,
    val stato: String
) {
    val collegato: Boolean get() = stato == LocalDb.STATO_COLLEGATO

    fun versoModello(): Veicolo = Veicolo(
        id = serverId ?: id.toInt(),
        targa = targa,
        marca = marca,
        modello = modello,
        anno = anno,
        vin = vin,
        colore = colore,
        alimentazione = alimentazione,
        kmAttuale = kmAttuale,
        kmAggiornatoIl = null,
        prossimoRichiamo = null,
        prossimaScadenza = null
    )
}

data class InterventoLocale(
    val id: Long,
    val veicoloId: Long,
    val serverId: Int?,
    /** `cliente` = inserito dall'utente; `officina` = arrivato dalla sync (read-only). */
    val fonte: String = "cliente",
    val dataIntervento: String,
    val dataRichiamo: String?,
    val kmRichiamo: Int?,
    val clientUuid: String,
    val sincronizzato: Boolean,
    val operazioni: List<OperazioneLocale> = emptyList()
) {
    fun versoModello(): Intervento = Intervento(
        id = serverId ?: id.toInt(),
        veicoloId = veicoloId.toInt(),
        fonte = fonte,
        dataIntervento = dataIntervento,
        dataRichiamo = dataRichiamo,
        kmRichiamo = kmRichiamo,
        costo_totale = operazioni.mapNotNull { it.costo }.sum().takeIf { it > 0 }
            ?: operazioni.mapNotNull { it.costo }.firstOrNull(),
        operazioni = operazioni.mapIndexed { i, op ->
            Operazione(id = null, tipo = op.tipo, descrizione = op.descrizione, km = op.km, costo = op.costo, ordine = (i + 1) * 10)
        },
        azienda = null,
        sede = null,
        modificabile = true
    )
}

/** Scadenza personale salvata sul telefono. */
data class ScadenzaLocale(
    val id: Long,
    val veicoloId: Long,
    val serverId: Int?,
    val tipo: String,
    val dataScadenza: String,
    val descrizione: String?,
    val kmScadenza: Int?,
    val stato: String,
    val uuid: String = "",
    val ricorrenzaMesi: Int? = null,
    val avvisiGiorni: List<Int> = emptyList()
)

data class ScadenzaNotifica(
    val scadenza: ScadenzaLocale,
    val targa: String,
    val marca: String?,
    val modello: String?
)

/** Intervento così come arriva dal server (sync del libretto). */
data class InterventoServizio(
    val serverId: Int,
    val fonte: String?,
    val dataIntervento: String,
    val dataRichiamo: String?,
    val kmRichiamo: Int?,
    val clientUuid: String?,
    val operazioni: List<OperazioneLocale>
)

data class OperazioneLocale(
    val tipo: String,
    val descrizione: String,
    val km: Int?,
    val costo: Double?
)

// ------------------------------------------------------------- helper

private fun android.database.Cursor.toVeicoloLocale(): VeicoloLocale = VeicoloLocale(
    id = getLong(getColumnIndexOrThrow("id")),
    serverId = getIntOrNull("server_id"),
    targa = getString(getColumnIndexOrThrow("targa")),
    targaNorm = getString(getColumnIndexOrThrow("targa_norm")),
    marca = getStringOrNull("marca"),
    modello = getStringOrNull("modello"),
    anno = getIntOrNull("anno"),
    vin = getStringOrNull("vin"),
    colore = getStringOrNull("colore"),
    alimentazione = getStringOrNull("alimentazione"),
    kmAttuale = getIntOrNull("km_attuale"),
    stato = getString(getColumnIndexOrThrow("stato"))
)

private fun android.database.Cursor.toInterventoLocale(): InterventoLocale = InterventoLocale(
    id = getLong(getColumnIndexOrThrow("id")),
    veicoloId = getLong(getColumnIndexOrThrow("veicolo_id")),
    serverId = getIntOrNull("server_id"),
    fonte = getString(getColumnIndexOrThrow("fonte")),
    dataIntervento = getString(getColumnIndexOrThrow("data_intervento")),
    dataRichiamo = getStringOrNull("data_richiamo"),
    kmRichiamo = getIntOrNull("km_richiamo"),
    clientUuid = getString(getColumnIndexOrThrow("client_uuid")),
    sincronizzato = getInt(getColumnIndexOrThrow("sincronizzato")) == 1
)

private fun android.database.Cursor.toScadenzaLocale(): ScadenzaLocale = ScadenzaLocale(
    id = getLong(getColumnIndexOrThrow("id")),
    veicoloId = getLong(getColumnIndexOrThrow("veicolo_id")),
    serverId = getIntOrNull("server_id"),
    tipo = getString(getColumnIndexOrThrow("tipo")),
    dataScadenza = getString(getColumnIndexOrThrow("data_scadenza")),
    descrizione = getStringOrNull("descrizione"),
    kmScadenza = getIntOrNull("km_scadenza"),
    stato = getString(getColumnIndexOrThrow("stato")),
    uuid = getString(getColumnIndexOrThrow("uuid")),
    ricorrenzaMesi = getIntOrNull("ricorrenza_mesi"),
    avvisiGiorni = Scadenze.parseAvvisi(getStringOrNull("avvisi_giorni"))
)

private fun android.database.Cursor.toScadenzaNotifica(): ScadenzaNotifica = ScadenzaNotifica(
    scadenza = toScadenzaLocale(),
    targa = getString(getColumnIndexOrThrow("targa")),
    marca = getStringOrNull("marca"),
    modello = getStringOrNull("modello")
)

private fun android.database.Cursor.getStringOrNull(colonna: String): String? {
    val i = getColumnIndexOrThrow(colonna)
    return if (isNull(i)) null else getString(i)
}

private fun android.database.Cursor.getIntOrNull(colonna: String): Int? {
    val i = getColumnIndexOrThrow(colonna)
    return if (isNull(i)) null else getInt(i)
}

private fun android.database.Cursor.getDoubleOrNull(colonna: String): Double? {
    val i = getColumnIndexOrThrow(colonna)
    return if (isNull(i)) null else getDouble(i)
}

/** Esito della verifica di un codice di collegamento (D55). */
data class VerificaCodice(
    val targa: String,
    val nome: String?,
    val cognome: String?
)

/** Esito del collegamento completato. */
data class EsitoCollegamento(
    val veicoloLocaleId: Long,
    val veicoloIdServer: Int?,
    val interventiImportati: Int,
    val interventiScartati: Int,
    /** true se il veicolo non c'era nel telefono ed è stato aggiunto ora. */
    val veicoloCreato: Boolean = false
)
