package net.officineitalia.app.data.local

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/**
 * Database locale dell'app (D55: offline-first).
 *
 * Il telefono è la fonte di verità finché un veicolo non viene collegato a
 * un'officina. Ogni veicolo ha uno stato:
 *
 *   - `locale`     → esiste SOLO qui;
 *   - `collegato`  → esiste anche sul server; gli interventi non sincronizzati
 *                    vengono inviati in background.
 *
 * SQL esplicito, nessun ORM e nessun annotation processor: coerente con lo
 * stile del progetto.
 */
class LocalDb(context: Context) : SQLiteOpenHelper(context, NOME, null, VERSIONE) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE veicoli (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                server_id INTEGER NULL,
                targa TEXT NOT NULL,
                targa_norm TEXT NOT NULL UNIQUE,
                marca TEXT NULL,
                modello TEXT NULL,
                anno INTEGER NULL,
                vin TEXT NULL,
                colore TEXT NULL,
                alimentazione TEXT NULL,
                km_attuale INTEGER NULL,
                stato TEXT NOT NULL DEFAULT 'locale',
                creato_il INTEGER NOT NULL
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE interventi (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                veicolo_id INTEGER NOT NULL,
                server_id INTEGER NULL,
                fonte TEXT NOT NULL DEFAULT 'cliente',
                data_intervento TEXT NOT NULL,
                data_richiamo TEXT NULL,
                km_richiamo INTEGER NULL,
                client_uuid TEXT NOT NULL UNIQUE,
                sincronizzato INTEGER NOT NULL DEFAULT 0,
                creato_il INTEGER NOT NULL,
                FOREIGN KEY (veicolo_id) REFERENCES veicoli(id) ON DELETE CASCADE
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE operazioni (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                intervento_id INTEGER NOT NULL,
                tipo TEXT NOT NULL,
                descrizione TEXT NOT NULL,
                km INTEGER NULL,
                costo REAL NULL,
                ordine INTEGER NOT NULL DEFAULT 0,
                FOREIGN KEY (intervento_id) REFERENCES interventi(id) ON DELETE CASCADE
            )
            """.trimIndent()
        )

        db.execSQL("CREATE INDEX idx_interventi_veicolo ON interventi(veicolo_id, data_intervento)")
        db.execSQL("CREATE INDEX idx_operazioni_intervento ON operazioni(intervento_id, ordine)")

        // Scadenze: solo locali finché il veicolo è locale; il server le ha
        // per i veicoli collegati ma qui restano utili per l'offline.
        db.execSQL(
            """
            CREATE TABLE scadenze (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                veicolo_id INTEGER NOT NULL,
                server_id INTEGER NULL,
                tipo TEXT NOT NULL,
                data_scadenza TEXT NOT NULL,
                descrizione TEXT NULL,
                km_scadenza INTEGER NULL,
                stato TEXT NOT NULL DEFAULT 'attiva',
                ricorrenza_mesi INTEGER NULL,
                avvisi_giorni TEXT NULL,
                uuid TEXT NOT NULL,
                FOREIGN KEY (veicolo_id) REFERENCES veicoli(id) ON DELETE CASCADE
            )
            """.trimIndent()
        )

        db.execSQL("CREATE UNIQUE INDEX idx_scadenze_uuid ON scadenze(uuid)")

        db.execSQL(
            "CREATE TABLE preferenze (chiave TEXT PRIMARY KEY, valore TEXT NULL)"
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Migrazioni incrementali, mai distruttive: i veicoli e gli interventi
        // di un utente senza officina esistono solo qui.
        if (oldVersion < 2) {
            db.execSQL("ALTER TABLE interventi ADD COLUMN fonte TEXT NOT NULL DEFAULT 'cliente'")
            // I record già sincronizzati possono essere dell'officina: finché
            // il prossimo sync non porta la fonte vera, non li rendiamo
            // modificabili (meglio read-only che cancellare dati altrui).
            db.execSQL("UPDATE interventi SET fonte = 'sconosciuta' WHERE sincronizzato = 1")
        }
        if (oldVersion < 3) {
            db.execSQL("ALTER TABLE scadenze ADD COLUMN ricorrenza_mesi INTEGER NULL")
            db.execSQL("ALTER TABLE scadenze ADD COLUMN avvisi_giorni TEXT NULL")
            // Le scadenze già presenti ricevono l'avviso del giorno stesso.
            db.execSQL("UPDATE scadenze SET avvisi_giorni = '0' WHERE avvisi_giorni IS NULL")
        }
        if (oldVersion < 4) {
            db.execSQL("ALTER TABLE scadenze ADD COLUMN uuid TEXT NULL")
            // Backfill: ogni scadenza esistente riceve un UUID stabile per il
            // backup/ripristino. SQLite non ha una funzione UUID nativa.
            val daRileggere = mutableListOf<Long>()
            db.rawQuery("SELECT id FROM scadenze WHERE uuid IS NULL", null).use { c ->
                while (c.moveToNext()) daRileggere.add(c.getLong(0))
            }
            daRileggere.forEach { id ->
                db.execSQL(
                    "UPDATE scadenze SET uuid = ? WHERE id = ?",
                    arrayOf(java.util.UUID.randomUUID().toString(), id.toString())
                )
            }
            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS uq_scadenze_uuid ON scadenze(uuid)")
        }
    }

    override fun onConfigure(db: SQLiteDatabase) {
        db.setForeignKeyConstraintsEnabled(true)
    }

    companion object {
        const val NOME = "officineitalia.db"
        const val VERSIONE = 4

        const val STATO_LOCALE = "locale"
        const val STATO_COLLEGATO = "collegato"
    }
}
