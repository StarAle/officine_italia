package net.officineitalia.app

import android.app.Application
import net.officineitalia.app.data.LibrettoRepository

/**
 * Application: unico punto in cui nasce il repository.
 * Nessuna dipendenza Google Play Services (D12).
 */
class OfficineApp : Application() {

    lateinit var repository: LibrettoRepository
        private set

    override fun onCreate() {
        super.onCreate()
        repository = LibrettoRepository(this)
    }
}
