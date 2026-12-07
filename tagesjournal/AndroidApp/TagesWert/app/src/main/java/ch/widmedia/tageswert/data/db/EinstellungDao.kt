package ch.widmedia.tageswert.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import ch.widmedia.tageswert.data.model.Einstellung

@Dao
interface EinstellungDao {

    @Query("SELECT wert FROM einstellungen WHERE schluessel = :schluessel LIMIT 1")
    suspend fun lesen(schluessel: String): String?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun speichern(einstellung: Einstellung)
}
