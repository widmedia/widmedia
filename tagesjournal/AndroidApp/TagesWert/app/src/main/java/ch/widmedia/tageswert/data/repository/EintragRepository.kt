package ch.widmedia.tageswert.data.repository

import ch.widmedia.tageswert.data.db.EinstellungDao
import ch.widmedia.tageswert.data.db.TagEintragDao
import ch.widmedia.tageswert.data.model.Einstellung
import ch.widmedia.tageswert.data.model.TagEintrag
import kotlinx.coroutines.flow.Flow

class EintragRepository(
    private val dao: TagEintragDao,
    private val einstellungDao: EinstellungDao,
) {

    fun alleEintraege(): Flow<List<TagEintrag>> = dao.alleEintraege()

    suspend fun eintraegeFuerDatum(datum: String): TagEintrag? =
        dao.eintraegeFuerDatum(datum)

    suspend fun bewertungenFuerZeitraum(vonDatum: String, bisDatum: String) =
        dao.bewertungenFuerZeitraum(vonDatum, bisDatum)

    suspend fun speichern(eintrag: TagEintrag): Long {
        return if (eintrag.id == 0L) {
            dao.einfuegen(eintrag)
        } else {
            dao.aktualisieren(eintrag.copy(geaendertAm = System.currentTimeMillis()))
            eintrag.id
        }
    }

    suspend fun loeschen(eintrag: TagEintrag) = dao.loeschen(eintrag)

    suspend fun alleLoeschen() = dao.alleLoeschen()

    suspend fun alleEintraegeListe(): List<TagEintrag> = dao.alleEintraegeListe()

    // ── Export password (stored in the encrypted DB) ──────────────────────────

    suspend fun exportPasswort(): String? = einstellungDao.lesen(Einstellung.EXPORT_PASSWORT)

    suspend fun exportPasswortSpeichern(passwort: String) =
        einstellungDao.speichern(Einstellung(Einstellung.EXPORT_PASSWORT, passwort))
}
