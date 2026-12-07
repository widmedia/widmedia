package ch.widmedia.tageswert.data.model

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/** Key/value settings stored inside the encrypted database (e.g. the export password). */
@Entity(tableName = "einstellungen")
data class Einstellung(
    @PrimaryKey
    @ColumnInfo(name = "schluessel")
    val schluessel: String,
    @ColumnInfo(name = "wert")
    val wert: String,
) {
    companion object {
        const val EXPORT_PASSWORT = "export_passwort"
    }
}
