package ch.widmedia.tageswert.utils

import android.content.Context
import android.net.Uri
import ch.widmedia.tageswert.data.model.TagEintrag
import ch.widmedia.tageswert.security.SecurityManager
import org.json.JSONArray
import org.json.JSONObject

object ExportImportUtil {

    private const val EXPORT_MAGIC = "TAGESWERT_EXPORT_V1"
    private const val EXPORT_VERSION = 1

    // JSON keys. These must stay stable: they define the export file format.
    private const val KEY_MAGIC = "magic"
    private const val KEY_VERSION = "version"
    private const val KEY_EXPORTED_AT = "exportedAt"
    private const val KEY_EINTRAEGE = "eintraege"
    private const val KEY_ID = "id"
    private const val KEY_DATUM = "datum"
    private const val KEY_BEWERTUNG = "bewertung"
    private const val KEY_NOTIZEN = "notizen"
    private const val KEY_ERSTELLT_AM = "erstelltAm"
    private const val KEY_GEAENDERT_AM = "geaendertAm"

    fun getEncryptedExportData(
        eintraege: List<TagEintrag>,
        password: String,
    ): ByteArray {
        val jsonBytes = toJson(eintraege).toByteArray(Charsets.UTF_8)

        // Encrypt with a key derived from the password (PBKDF2, AES-256-GCM)
        return SecurityManager.encryptExportData(jsonBytes, password)
    }

    fun importieren(
        context: Context,
        uri: Uri,
        password: String
    ): List<TagEintrag> {
        val encryptedData = context.contentResolver.openInputStream(uri)?.use {
            it.readBytes()
        } ?: throw IllegalArgumentException("Datei konnte nicht gelesen werden")

        val decrypted = SecurityManager.decryptExportData(encryptedData, password)
        return fromJson(String(decrypted, Charsets.UTF_8))
    }

    private fun toJson(eintraege: List<TagEintrag>): String {
        val array = JSONArray()
        eintraege.forEach { e ->
            array.put(
                JSONObject()
                    .put(KEY_ID, e.id)
                    .put(KEY_DATUM, e.datum)
                    .put(KEY_BEWERTUNG, e.bewertung)
                    .put(KEY_NOTIZEN, e.notizen)
                    .put(KEY_ERSTELLT_AM, e.erstelltAm)
                    .put(KEY_GEAENDERT_AM, e.geaendertAm)
            )
        }
        return JSONObject()
            .put(KEY_MAGIC, EXPORT_MAGIC)
            .put(KEY_VERSION, EXPORT_VERSION)
            .put(KEY_EXPORTED_AT, System.currentTimeMillis())
            .put(KEY_EINTRAEGE, array)
            .toString()
    }

    private fun fromJson(json: String): List<TagEintrag> {
        val root = try {
            JSONObject(json)
        } catch (_: org.json.JSONException) {
            throw IllegalArgumentException("Ungültiges Dateiformat")
        }
        if (root.optString(KEY_MAGIC) != EXPORT_MAGIC) {
            throw IllegalArgumentException("Ungültiges Dateiformat")
        }

        val array = root.getJSONArray(KEY_EINTRAEGE)
        return List(array.length()) { i ->
            val o = array.getJSONObject(i)
            val now = System.currentTimeMillis()
            TagEintrag(
                id = o.optLong(KEY_ID, 0),
                datum = o.getString(KEY_DATUM),
                bewertung = o.getInt(KEY_BEWERTUNG),
                notizen = o.optString(KEY_NOTIZEN, ""),
                erstelltAm = o.optLong(KEY_ERSTELLT_AM, now),
                geaendertAm = o.optLong(KEY_GEAENDERT_AM, now),
            )
        }
    }
}
