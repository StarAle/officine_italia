package net.officineitalia.app

import net.officineitalia.app.domain.TargaNormalizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * La targa è la chiave del veicolo sia sul telefono sia sul server (D55).
 * Se normalizzazione e formattazione divergono, la stessa auto creerebbe due
 * record e il collegamento con l'officina fallirebbe. Questi test fissano
 * l'allineamento con `Domain\TargaNormalizer` del backend.
 */
class TargaNormalizerTest {

    @Test
    fun `normalizza rimuovendo spazi e separatori`() {
        assertEquals("AB123CD", TargaNormalizer.normalizza("ab 123 cd"))
        assertEquals("AB123CD", TargaNormalizer.normalizza("AB-123-CD"))
        assertEquals("AB123CD", TargaNormalizer.normalizza(" Ab123Cd "))
        assertEquals("AB123CD", TargaNormalizer.normalizza("AB.123/CD"))
    }

    @Test
    fun `normalizza input nullo o vuoto`() {
        assertEquals("", TargaNormalizer.normalizza(null))
        assertEquals("", TargaNormalizer.normalizza(""))
        assertEquals("", TargaNormalizer.normalizza(" - . "))
    }

    @Test
    fun `valida solo lunghezze plausibili`() {
        assertTrue(TargaNormalizer.isValida("AB123CD"))
        assertTrue(TargaNormalizer.isValida("AB12345"))
        assertFalse(TargaNormalizer.isValida("A"))
        assertFalse(TargaNormalizer.isValida("ABCDEFGHIJK"))
        assertFalse(TargaNormalizer.isValida(""))
    }

    @Test
    fun `formatta le targhe standard e lascia le altre`() {
        assertEquals("AB 123 CD", TargaNormalizer.formatta("AB123CD"))
        assertEquals("AB 123 CD", TargaNormalizer.formatta("ab-123-cd"))
        // Targhe moto e prova: nessuno spazio inventato.
        assertEquals("AB12345", TargaNormalizer.formatta("AB12345"))
        assertEquals("X12345", TargaNormalizer.formatta("X12345"))
    }
}
