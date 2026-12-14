@file:Suppress("DEPRECATION")

package ch.widmedia.tageswert.security

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.core.content.edit
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import java.io.File
import java.security.KeyStore
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

object SecurityManager {

    private const val PREFS_NAME         = "tageswert_prefs"
    // TODO: remove in the next release together with androidx.security:security-crypto
    private const val LEGACY_PREFS_NAME  = "tageswert_secure_prefs" // EncryptedSharedPreferences
    private const val LEGACY_MASTER_KEY_ALIAS = "_androidx_security_master_key_"
    private const val PREF_DB_PASSPHRASE = "db_passphrase" // legacy, unprotected; migrated on first unlock
    private const val PREF_DB_PASSPHRASE_WRAPPED = "db_passphrase_wrapped"
    private const val ANDROID_KEYSTORE   = "AndroidKeyStore"
    private const val DB_WRAP_KEY_ALIAS  = "tageswert_db_wrap_key"
    private const val PREF_EXPORT_PASS   = "export_password" // legacy, unprotected; moved to the encrypted DB
    private const val PREF_LAST_EXPORT   = "last_export_time"
    private const val PREF_FIRST_START   = "first_start_time"
    private const val PREF_INTRO_SHOWN   = "intro_shown"
    private const val PREF_LAST_OPEN_TIME = "last_open_time"
    private const val PREF_STREAK_COUNT   = "streak_count"
    private const val PREF_LONGEST_STREAK_COUNT = "longest_streak_count"
    private const val PREF_LONGEST_ENTRY_STREAK_COUNT = "longest_entry_streak_count"

    private const val AES_GCM           = "AES/GCM/NoPadding"
    private const val GCM_IV_LEN        = 12
    private const val GCM_TAG_BITS      = 128
    private const val PBKDF2_ALGO       = "PBKDF2WithHmacSHA256"
    private const val PBKDF2_ITERATIONS = 100_000
    private const val KEY_LEN_BITS      = 256

    // Fixed salt embedded in the app
    private val EXPORT_SALT = byteArrayOf(
        0x47, 0x54, 0x61, 0x67, 0x53, 0x61, 0x6C, 0x74,
        0x32, 0x30, 0x32, 0x35, 0x57, 0x49, 0x44, 0x4D,
    )

    // ── DB passphrase (bound to user authentication) ──────────────────────────
    //
    // The DB passphrase is stored only in encrypted form. It is wrapped with an
    // AndroidKeyStore key that can be used only right after the user has
    // authenticated with a strong biometric or the device PIN/pattern/password
    // (timeout 0 = every single use needs a fresh authentication).
    //
    // Flow:
    //   1. createDbUnlockCipher()  -> Cipher, passed to BiometricPrompt as CryptoObject
    //   2. user authenticates      -> Keystore unlocks the cipher
    //   3. unlockDbPassphrase()    -> decrypts (or on first run: creates) the passphrase

    /**
     * Returns a cipher that must be authenticated via BiometricPrompt before it can be used.
     * Decrypt mode if a wrapped passphrase exists, otherwise encrypt mode (first run / migration).
     *
     * @throws android.security.keystore.KeyPermanentlyInvalidatedException if the screen lock
     *         was removed since the key was created. The DB can then no longer be opened.
     */
    fun createDbUnlockCipher(context: Context): Cipher {
        val wrapped = getPrefs(context).getString(PREF_DB_PASSPHRASE_WRAPPED, null)
        val cipher = Cipher.getInstance(AES_GCM)
        if (wrapped != null) {
            val iv = Base64.decode(wrapped, Base64.NO_WRAP).copyOfRange(0, GCM_IV_LEN)
            cipher.init(Cipher.DECRYPT_MODE, getDbWrapKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
        } else {
            // Start fresh: a previously generated key without stored data is useless
            deleteDbWrapKey()
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateDbWrapKey())
        }
        return cipher
    }

    /**
     * Must be called with the cipher returned by a successful BiometricPrompt authentication.
     */
    fun unlockDbPassphrase(context: Context, authenticatedCipher: Cipher): CharArray {
        val prefs = getPrefs(context)
        val wrapped = prefs.getString(PREF_DB_PASSPHRASE_WRAPPED, null)

        if (wrapped != null) {
            val bytes = Base64.decode(wrapped, Base64.NO_WRAP)
            val plain = authenticatedCipher.doFinal(bytes.copyOfRange(GCM_IV_LEN, bytes.size))
            return String(plain, Charsets.UTF_8).toCharArray().also { plain.fill(0) }
        }

        // First run or migration from the old, unprotected passphrase storage
        val passphrase = getLegacyPrefsIfExists(context)
            ?.getString(PREF_DB_PASSPHRASE, null)?.toCharArray()
            ?: generatePassphrase()
        val cipherText = authenticatedCipher.doFinal(String(passphrase).toByteArray(Charsets.UTF_8))
        val stored = authenticatedCipher.iv + cipherText
        prefs.edit(commit = true) {
            putString(PREF_DB_PASSPHRASE_WRAPPED, Base64.encodeToString(stored, Base64.NO_WRAP))
        }
        removeLegacySecret(context, PREF_DB_PASSPHRASE)
        return passphrase
    }

    private fun getDbWrapKey(): SecretKey =
        (KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            .getKey(DB_WRAP_KEY_ALIAS, null) as? SecretKey)
            ?: throw IllegalStateException("DB key missing")

    private fun getOrCreateDbWrapKey(): SecretKey {
        val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        (ks.getKey(DB_WRAP_KEY_ALIAS, null) as? SecretKey)?.let { return it }

        val spec = KeyGenParameterSpec.Builder(
            DB_WRAP_KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(KEY_LEN_BITS)
            .setUserAuthenticationRequired(true)
            .setUserAuthenticationParameters(
                0,
                KeyProperties.AUTH_BIOMETRIC_STRONG or KeyProperties.AUTH_DEVICE_CREDENTIAL,
            )
            // Adding a new fingerprint must not make the journal unreadable
            .setInvalidatedByBiometricEnrollment(false)
            .build()

        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
            .apply { init(spec) }
            .generateKey()
    }

    private fun deleteDbWrapKey() {
        val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        if (ks.containsAlias(DB_WRAP_KEY_ALIAS)) ks.deleteEntry(DB_WRAP_KEY_ALIAS)
    }

    // ── Export password ───────────────────────────────────────────────────────

    // The export password now lives in the encrypted database (EintragRepository).
    // These two only exist to move an old, unprotected value over once.

    fun getLegacyExportPassword(context: Context): String? =
        getLegacyPrefsIfExists(context)?.getString(PREF_EXPORT_PASS, null)

    fun removeLegacyExportPassword(context: Context) {
        removeLegacySecret(context, PREF_EXPORT_PASS)
    }

    fun saveLastExportTime(context: Context, time: Long) {
        getPrefs(context).edit { putLong(PREF_LAST_EXPORT, time) }
    }

    fun getLastExportTime(context: Context): Long =
        getPrefs(context).getLong(PREF_LAST_EXPORT, 0L)

    fun getOrCreateFirstStartTime(context: Context): Long {
        val prefs = getPrefs(context)
        val existing = prefs.getLong(PREF_FIRST_START, 0L)
        return if (existing == 0L) {
            val now = System.currentTimeMillis()
            prefs.edit { putLong(PREF_FIRST_START, now) }
            now
        } else {
            existing
        }
    }

    fun isIntroShown(context: Context): Boolean =
        getPrefs(context).getBoolean(PREF_INTRO_SHOWN, false)

    fun setIntroShown(context: Context, shown: Boolean) {
        getPrefs(context).edit { putBoolean(PREF_INTRO_SHOWN, shown) }
    }

    fun updateAndGetStreak(context: Context): Pair<Int, Int> {
        val prefs = getPrefs(context)
        val now = System.currentTimeMillis()
        val lastOpen = prefs.getLong(PREF_LAST_OPEN_TIME, 0L)
        var streak = prefs.getInt(PREF_STREAK_COUNT, 0)
        var longestStreak = prefs.getInt(PREF_LONGEST_STREAK_COUNT, 0)

        if (lastOpen == 0L) {
            streak = 1
        } else {
            val lastInstant = Instant.ofEpochMilli(lastOpen)
            val nowInstant = Instant.ofEpochMilli(now)
            val lastDate = lastInstant.atZone(ZoneId.systemDefault()).toLocalDate()
            val today = nowInstant.atZone(ZoneId.systemDefault()).toLocalDate()

            val diffDays = java.time.temporal.ChronoUnit.DAYS.between(lastDate, today)

            if (today.isEqual(lastDate)) {
                // Same day unlock, streak count remains unchanged
            } else if (diffDays == 1L || Duration.between(lastInstant, nowInstant).toHours() < 48) {
                // Increase streak if it's the next day or within 48h
                streak++
            } else {
                // Reset streak to 1 if more than 48h or gap > 1 day
                streak = 1
            }
        }

        if (streak > longestStreak) {
            longestStreak = streak
        }

        prefs.edit {
            putLong(PREF_LAST_OPEN_TIME, now)
            putInt(PREF_STREAK_COUNT, streak)
            putInt(PREF_LONGEST_STREAK_COUNT, longestStreak)
        }
        return streak to longestStreak
    }

    fun getLongestEntryStreak(context: Context): Int =
        getPrefs(context).getInt(PREF_LONGEST_ENTRY_STREAK_COUNT, 0)

    fun saveLongestEntryStreak(context: Context, streak: Int) {
        getPrefs(context).edit { putInt(PREF_LONGEST_ENTRY_STREAK_COUNT, streak) }
    }

    // ── Export encryption (AES-256-GCM via PBKDF2) ───────────────────────────

    fun encryptExportData(data: ByteArray, password: String): ByteArray {
        val key  = deriveKey(password)
        val iv   = generateIv()
        val spec = GCMParameterSpec(GCM_TAG_BITS, iv)
        val cipher = Cipher.getInstance(AES_GCM).also {
            it.init(Cipher.ENCRYPT_MODE, key, spec)
        }
        val cipherText = cipher.doFinal(data)
        return iv + cipherText
    }

    fun decryptExportData(encryptedData: ByteArray, password: String): ByteArray {
        require(encryptedData.size > GCM_IV_LEN) { "Ungültige Exportdatei" }
        val iv         = encryptedData.copyOfRange(0, GCM_IV_LEN)
        val cipherText = encryptedData.copyOfRange(GCM_IV_LEN, encryptedData.size)
        val key        = deriveKey(password)
        val spec       = GCMParameterSpec(GCM_TAG_BITS, iv)
        val cipher     = Cipher.getInstance(AES_GCM).also {
            it.init(Cipher.DECRYPT_MODE, key, spec)
        }
        return cipher.doFinal(cipherText)
    }

    // ── Private helpers ───────────────────────────────────────────────────────

    private fun deriveKey(password: String): SecretKeySpec {
        val spec = PBEKeySpec(
            password.toCharArray(),
            EXPORT_SALT,
            PBKDF2_ITERATIONS,
            KEY_LEN_BITS,
        )
        val raw = SecretKeyFactory.getInstance(PBKDF2_ALGO)
            .generateSecret(spec).encoded
        return SecretKeySpec(raw, "AES")
    }

    private fun generateIv(): ByteArray =
        ByteArray(GCM_IV_LEN).also { java.security.SecureRandom().nextBytes(it) }

    private fun generatePassphrase(): CharArray {
        val kg = KeyGenerator.getInstance("AES").also { it.init(256) }
        return Base64.encodeToString(kg.generateKey().encoded, Base64.NO_WRAP).toCharArray()
    }

    // ── Preferences ───────────────────────────────────────────────────────────
    //
    // Plain SharedPreferences: nothing in here is secret. The DB passphrase is
    // stored only wrapped with the auth-bound Keystore key (see above), and
    // allowBackup="false" keeps the file on the device.

    @Volatile private var legacyMigrated = false

    private fun getPrefs(context: Context): SharedPreferences {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (!legacyMigrated) {
            synchronized(this) {
                if (!legacyMigrated) {
                    migrateLegacyPrefs(context, prefs)
                    legacyMigrated = true
                }
            }
        }
        return prefs
    }

    // ── Migration from EncryptedSharedPreferences ─────────────────────────────
    // TODO: remove in the next release together with androidx.security:security-crypto

    private val LEGACY_SECRETS = setOf(PREF_DB_PASSPHRASE, PREF_EXPORT_PASS)

    /**
     * Copies all non-secret values from the old encrypted file into the plain file.
     * The two legacy plaintext secrets stay in the encrypted file until the existing
     * migration code has consumed them; the old file is deleted once it is empty.
     */
    private fun migrateLegacyPrefs(context: Context, target: SharedPreferences) {
        val legacy = getLegacyPrefsIfExists(context) ?: return
        val toMove = legacy.all.filterKeys { it !in LEGACY_SECRETS }
        if (toMove.isNotEmpty()) {
            target.edit(commit = true) {
                toMove.forEach { (key, value) ->
                    if (target.contains(key)) return@forEach
                    when (value) {
                        is String  -> putString(key, value)
                        is Long    -> putLong(key, value)
                        is Int     -> putInt(key, value)
                        is Boolean -> putBoolean(key, value)
                        is Float   -> putFloat(key, value)
                    }
                }
            }
            legacy.edit(commit = true) { toMove.keys.forEach { remove(it) } }
        }
        deleteLegacyPrefsIfEmpty(context, legacy)
    }

    private fun removeLegacySecret(context: Context, key: String) {
        val legacy = getLegacyPrefsIfExists(context) ?: return
        legacy.edit(commit = true) { remove(key) }
        deleteLegacyPrefsIfEmpty(context, legacy)
    }

    private fun deleteLegacyPrefsIfEmpty(context: Context, legacy: SharedPreferences) {
        // getAll() of EncryptedSharedPreferences hides its own keyset entries
        if (legacy.all.isNotEmpty()) return
        context.deleteSharedPreferences(LEGACY_PREFS_NAME)
        val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        if (ks.containsAlias(LEGACY_MASTER_KEY_ALIAS)) ks.deleteEntry(LEGACY_MASTER_KEY_ALIAS)
    }

    /** Opens the old encrypted file only if it exists, so it is never re-created. */
    private fun getLegacyPrefsIfExists(context: Context): SharedPreferences? {
        val file = File(context.dataDir, "shared_prefs/$LEGACY_PREFS_NAME.xml")
        if (!file.exists()) return null
        return EncryptedSharedPreferences.create(
            context,
            LEGACY_PREFS_NAME,
            MasterKey.Builder(context)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .setUserAuthenticationRequired(false)
                .build(),
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        )
    }
}
