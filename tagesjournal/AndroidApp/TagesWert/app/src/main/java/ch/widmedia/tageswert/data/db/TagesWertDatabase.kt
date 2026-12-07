package ch.widmedia.tageswert.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import ch.widmedia.tageswert.data.model.Einstellung
import ch.widmedia.tageswert.data.model.TagEintrag
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory

@Database(
    entities = [TagEintrag::class, Einstellung::class],
    version = 2,
    exportSchema = false,
)
abstract class TagesWertDatabase : RoomDatabase() {

    abstract fun tagEintragDao(): TagEintragDao

    abstract fun einstellungDao(): EinstellungDao

    companion object {
        private const val DB_NAME = "tageswert_encrypted.db"

        /** v2: settings table (export password). Keeps all existing entries. */
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `einstellungen` (" +
                        "`schluessel` TEXT NOT NULL, `wert` TEXT NOT NULL, PRIMARY KEY(`schluessel`))"
                )
            }
        }

        @Volatile
        private var INSTANCE: TagesWertDatabase? = null

        fun getInstance(context: Context, passphrase: CharArray): TagesWertDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: buildDatabase(context, passphrase).also { INSTANCE = it }
            }
        }

        /** The already opened database, or null if it is locked (not yet opened). */
        fun getOpenInstance(): TagesWertDatabase? = INSTANCE

        fun destroyInstance() {
            INSTANCE?.close()
            INSTANCE = null
        }

        private fun buildDatabase(context: Context, passphrase: CharArray): TagesWertDatabase {
            System.loadLibrary("sqlcipher")
            val factory = SupportOpenHelperFactory(String(passphrase).toByteArray())

            return Room.databaseBuilder(
                context.applicationContext,
                TagesWertDatabase::class.java,
                DB_NAME
            )
                .openHelperFactory(factory)
                .addMigrations(MIGRATION_1_2)
                .fallbackToDestructiveMigration(dropAllTables = true)
                .build()
        }
    }
}
