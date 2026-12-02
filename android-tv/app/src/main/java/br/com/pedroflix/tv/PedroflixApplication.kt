package br.com.pedroflix.tv

import android.app.Application
import androidx.room.Room
import br.com.pedroflix.tv.core.security.CredentialCipher
import br.com.pedroflix.tv.data.local.PedroflixDatabase
import br.com.pedroflix.tv.data.repository.IptvRepository
import br.com.pedroflix.tv.data.settings.SettingsRepository

class PedroflixApplication : Application() {
    lateinit var repository: IptvRepository
        private set
    lateinit var settings: SettingsRepository
        private set

    override fun onCreate() {
        super.onCreate()
        val database = Room.databaseBuilder(this, PedroflixDatabase::class.java, "pedroflix.db")
            .addMigrations(PedroflixDatabase.MIGRATION_1_2)
            .addMigrations(PedroflixDatabase.MIGRATION_2_3)
            .addMigrations(PedroflixDatabase.MIGRATION_3_4)
            .build()
        repository = IptvRepository(this, database.sourceDao(), database.contentDao(), database.historyDao(), database.epgDao(), CredentialCipher())
        settings = SettingsRepository(this)
    }
}
