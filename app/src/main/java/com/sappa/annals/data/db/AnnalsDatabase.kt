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
        VaultGroupEntity::class, VaultSectionEntity::class, VaultFieldEntity::class,
    ],
    version = 3,
    exportSchema = true,
)
abstract class AnnalsDatabase : RoomDatabase() {
    abstract fun entries(): EntryDao
    abstract fun tags(): TagDao
    abstract fun categories(): CategoryDao
    abstract fun attachments(): AttachmentDao
    abstract fun reminders(): ReminderDao
    abstract fun search(): SearchDao
    abstract fun vault(): VaultDao

    companion object {
        const val NAME = "annals.db"

        /** v3 adds the Vault (groups → sub-groups → fields). */
        val MIGRATION_2_3 = object : androidx.room.migration.Migration(2, 3) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `vault_groups` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `icon` TEXT NOT NULL, `color` INTEGER NOT NULL, `note` TEXT NOT NULL, `isFavorite` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, `modifiedAt` INTEGER NOT NULL, `accessedAt` INTEGER, PRIMARY KEY(`id`))")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_vault_groups_name` ON `vault_groups` (`name`)")
                db.execSQL("CREATE TABLE IF NOT EXISTS `vault_sections` (`id` TEXT NOT NULL, `groupId` TEXT NOT NULL, `name` TEXT NOT NULL, `icon` TEXT NOT NULL, `sortOrder` INTEGER NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`groupId`) REFERENCES `vault_groups`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_vault_sections_groupId` ON `vault_sections` (`groupId`)")
                db.execSQL("CREATE TABLE IF NOT EXISTS `vault_fields` (`id` TEXT NOT NULL, `sectionId` TEXT NOT NULL, `groupId` TEXT NOT NULL, `label` TEXT NOT NULL, `valueEnc` TEXT NOT NULL, `kind` TEXT NOT NULL, `sortOrder` INTEGER NOT NULL, `modifiedAt` INTEGER NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`sectionId`) REFERENCES `vault_sections`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_vault_fields_sectionId` ON `vault_fields` (`sectionId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_vault_fields_groupId` ON `vault_fields` (`groupId`)")
            }
        }

        /** v2 adds an optional map pin to entries. */
        val MIGRATION_1_2 = object : androidx.room.migration.Migration(1, 2) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE entries ADD COLUMN latitude REAL")
                db.execSQL("ALTER TABLE entries ADD COLUMN longitude REAL")
            }
        }

        val MIGRATIONS: Array<androidx.room.migration.Migration> get() = arrayOf(MIGRATION_1_2, MIGRATION_2_3)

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
                .addMigrations(*MIGRATIONS)
                .build()
        }
    }
}
