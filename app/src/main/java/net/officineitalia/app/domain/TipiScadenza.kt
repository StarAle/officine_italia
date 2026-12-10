package net.officineitalia.app.domain

/**
 * Tipi di scadenza di sistema, allineati a `TipoVoceService::DEFAULT`
 * (ambito `scadenza`) del backend.
 *
 * Le scadenze inserite dall'app sono promemoria personali salvati sul telefono;
 * il tipo è comunque uno dei codici di sistema, così se in futuro verranno
 * sincronizzate il server le accetterà senza conversioni.
 */
object TipiScadenza {

    val valori: List<Pair<String, String>> = listOf(
        "revisione" to "Revisione",
        "assicurazione" to "Assicurazione",
        "bollo" to "Bollo",
        "tagliando" to "Tagliando",
        "gomme" to "Gomme",
        "altro" to "Altro"
    )

    val codici: Set<String> = valori.map { it.first }.toSet()

    fun valido(codice: String?): Boolean = codice != null && codice in codici

    fun etichetta(codice: String?): String? =
        valori.firstOrNull { it.first == codice }?.second
}
