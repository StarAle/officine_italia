package net.officineitalia.app.domain

/**
 * Tipi di operazione che l'app può inviare al server.
 *
 * Sono gli stessi codici di sistema di `TipoVoceService::DEFAULT` lato web
 * (`tagliando`, `riparazione`, …). L'etichetta è solo per la UI: nel database
 * viaggia il codice, non un id. Se l'app inventasse un codice, il server
 * scarterebbe l'intervento in import; per questo il form accetta solo questa
 * lista e il collegamento controlla i dati prima di partire.
 */
object TipiIntervento {

    val valori: List<Pair<String, String>> = listOf(
        "tagliando" to "Tagliando",
        "riparazione" to "Riparazione",
        "revisione" to "Revisione",
        "gomme" to "Gomme",
        "carrozzeria" to "Carrozzeria",
        "impianto_gpl" to "Impianto GPL",
        "impianto_metano" to "Impianto metano",
        "altro" to "Altro"
    )

    val codici: Set<String> = valori.map { it.first }.toSet()

    fun valido(codice: String?): Boolean = codice != null && codice in codici

    fun etichetta(codice: String?): String? =
        valori.firstOrNull { it.first == codice }?.second
}
