package com.sappa.annals.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory

@Database(
    entities = [
        EntryEntity::class, CategoryEntity::class, TagEntity::class, EntryTagRef::class,
        BlobEntity::class, AttachmentEntity::class, ReminderEntity::class, EntryFts::class,
    ],
    version = 2,
    exportSchema = true,
)
abstract class AnnalsDatabase : RoomDatabase() {
    abstract fun entries(): EntryDao
    abstract fun tags(): TagDao
    abstract fun categories(): CategoryDao
    abstract fun attachments(): AttachmentDao
    abstract fun reminders(): ReminderDao
    abstract fun search(): SearchDao

    companion object {
        const val NAME = "annals.db"

        /** v2 adds an optional map pin to entries. */
        val MIGRATION_1_2 = object : androidx.room.migration.Migration(1, 2) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE entries ADD COLUMN latitude REAL")
                db.execSQL("ALTER TABLE entries ADD COLUMN longitude REAL")
            }
        }

        /**
         * Opens the SQLCipher-encrypted database. [passphrase] is a random 256-bit key that is itself
         * encrypted by a hardware-backed Android Keystore key (see core.security.DeviceKeys), so the
         * database file is unreadable if copied off the device.
         */
        fun open(context: Context, passphrase: ByteArray): AnnalsDatabase {
            System.loadLibrary("sqlcipher")
            return Room.databaseBuilder(context, AnnalsDatabase::class.java, NAME)
                .openHelperFactory(SupportOpenHelperFactory(passphrase))
                .setJournalMode(RoomDatabase.JournalMode.WRITE_AHEAD_LOGGING)
                // Explicit, non-destructive migrations only.
                .addMigrations(MIGRATION_1_2)
                .build()
        }
    }
}
