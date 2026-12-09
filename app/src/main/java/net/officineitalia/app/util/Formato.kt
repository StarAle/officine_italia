package net.officineitalia.app.util

import java.text.NumberFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.util.Locale

private val ITALIA = Locale.forLanguageTag("it-IT")
private val FORMATO_DATA = DateTimeFormatter.ofPattern("dd/MM/yyyy", ITALIA)
private val FORMATO_MESE = DateTimeFormatter.ofPattern("MMM", ITALIA)
private val FORMATO_GIORNO_BREVE = DateTimeFormatter.ofPattern("dd MMM", ITALIA)

/** "2026-12-06" → "06/12/2026"; stringa vuota o invalida → null. */
fun formattaData(iso: String?): String? {
    val data = parseData(iso) ?: return null
    return data.format(FORMATO_DATA)
}

fun parseData(iso: String?): LocalDate? {
    if (iso.isNullOrBlank()) return null
    return try {
        LocalDate.parse(iso.take(10))
    } catch (e: DateTimeParseException) {
        null
    }
}

/** "2026-12-06" → "06 DIC" per i badge della timeline. */
fun giornoBreve(iso: String?): String? {
    val data = parseData(iso) ?: return null
    return data.format(FORMATO_GIORNO_BREVE).uppercase(ITALIA)
}

/** "2026-12-06" → "DIC 2026". */
fun meseAnno(iso: String?): String? {
    val data = parseData(iso) ?: return null
    return "${data.format(FORMATO_MESE).uppercase(ITALIA)} ${data.year}"
}

/** "2026-12-06" → "dicembre 2026" per i testi estesi. */
fun meseEsteso(iso: String?): String? {
    val data = parseData(iso) ?: return null
    return data.format(DateTimeFormatter.ofPattern("MMMM yyyy", ITALIA))
}

/** Chilometri con separatore italiano: 51000 → "51.000". */
fun formattaKm(km: Int?): String? {
    if (km == null) return null
    return NumberFormat.getIntegerInstance(ITALIA).format(km)
}

/** Importo in euro: 125.0 → "€ 125,00". */
fun formattaEuro(valore: Double?): String? {
    if (valore == null) return null
    val formatter = NumberFormat.getCurrencyInstance(ITALIA)
    return formatter.format(valore)
}

/** Giorni da oggi (negativo = passato). null se la data non è valida. */
fun giorniDaOggi(iso: String?): Long? {
    val data = parseData(iso) ?: return null
    return java.time.temporal.ChronoUnit.DAYS.between(LocalDate.now(), data)
}

/** "2026-12-06" → "oggi", "domani", "tra 3 giorni", "12 giorni fa". */
fun descrizioneRelativa(iso: String?): String? {
    val giorni = giorniDaOggi(iso) ?: return null
    return when {
        giorni == 0L -> "oggi"
        giorni == 1L -> "domani"
        giorni == -1L -> "ieri"
        giorni > 1 -> "tra $giorni giorni"
        else -> "${-giorni} giorni fa"
    }
}

/** Formatta l'input chilometrico dell'utente ("51.000" o "51000"). */
fun parseKm(testo: String?): Int? {
    if (testo.isNullOrBlank()) return null
    val pulito = testo.replace(".", "").replace(" ", "").replace(",", "").trim()
    return pulito.toIntOrNull()?.takeIf { it >= 0 }
}

/** "125,50" / "125.50" → 125.5 */
fun parseCosto(testo: String?): Double? {
    if (testo.isNullOrBlank()) return null
    val normalizzato = testo.trim().replace("€", "").replace(" ", "").replace(",", ".")
    return normalizzato.toDoubleOrNull()?.takeIf { it >= 0 }
}

/** Data ISO di oggi, per i default dei form. */
fun oggiIso(): String = LocalDate.now().toString()
