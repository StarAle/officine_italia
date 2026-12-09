package net.officineitalia.app.util

/**
 * Formattazione della targa, allineata a `Domain\TargaNormalizer::formatta()`
 * del backend: "AB123CD" → "AB 123 CD". Le targhe non standard (moto, prova)
 * restano come sono.
 */
fun formattaTarga(targa: String?): String {
    val pulita = targa?.uppercase()?.replace(Regex("[^A-Z0-9]"), "") ?: return ""
    return if (pulita.length == 7 && Regex("^[A-Z]{2}\\d{3}[A-Z]{2}$").matches(pulita)) {
        "${pulita.substring(0, 2)} ${pulita.substring(2, 5)} ${pulita.substring(5, 7)}"
    } else {
        pulita
    }
}
