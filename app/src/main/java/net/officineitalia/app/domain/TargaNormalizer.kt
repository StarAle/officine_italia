package net.officineitalia.app.domain

/**
 * Normalizzazione della targa, allineata a `Domain\TargaNormalizer` del server.
 *
 * La targa è la chiave del veicolo: sul telefono come sul server deve essere
 * normalizzata allo stesso modo, altrimenti la stessa auto creerebbe due record.
 */
object TargaNormalizer {

    fun normalizza(input: String?): String {
        if (input == null) return ""
        return input.uppercase()
            .replace(Regex("[^A-Z0-9]"), "")
    }

    fun isValida(input: String?): Boolean {
        val norm = normalizza(input)
        return norm.length in 4..10
    }

    /** "AB123CD" → "AB 123 CD"; le targhe non standard restano invariate. */
    fun formatta(input: String?): String {
        val norm = normalizza(input)
        return if (norm.length == 7 && Regex("""^[A-Z]{2}\d{3}[A-Z]{2}$""").matches(norm)) {
            "${norm.substring(0, 2)} ${norm.substring(2, 5)} ${norm.substring(5, 7)}"
        } else {
            norm
        }
    }
}
