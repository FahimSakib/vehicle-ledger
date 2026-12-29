package com.fahim.vehicleledger.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [VehicleEntity::class, DailyEntryEntity::class],
    version = 3,
    exportSchema = true
)
abstract class LedgerDatabase : RoomDatabase() {
    abstract fun ledgerDao(): LedgerDao

    companion object {
        @Volatile
        private var INSTANCE: LedgerDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE vehicles ADD COLUMN sync_id TEXT NOT NULL DEFAULT ''")
                db.execSQL(
                    """
                    UPDATE vehicles
                    SET sync_id = lower(
                        hex(randomblob(4)) || '-' ||
                        hex(randomblob(2)) || '-4' ||
                        substr(hex(randomblob(2)), 2) || '-a' ||
                        substr(hex(randomblob(2)), 2) || '-' ||
                        hex(randomblob(6))
                    )
                    WHERE sync_id = ''
                    """.trimIndent()
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_vehicles_sync_id ON vehicles (sync_id)")
                db.execSQL("ALTER TABLE vehicles ADD COLUMN updated_at INTEGER NOT NULL DEFAULT 0")
                db.execSQL("UPDATE vehicles SET updated_at = created_at_millis WHERE updated_at = 0")
                db.execSQL("ALTER TABLE vehicles ADD COLUMN dirty INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE vehicles ADD COLUMN is_deleted INTEGER NOT NULL DEFAULT 0")

                db.execSQL("ALTER TABLE daily_entries ADD COLUMN cost_updated_at INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE daily_entries ADD COLUMN income_updated_at INTEGER NOT NULL DEFAULT 0")
                db.execSQL(
                    """
                    UPDATE daily_entries
                    SET cost_updated_at = CAST(strftime('%s', 'now') AS INTEGER) * 1000,
                        income_updated_at = CAST(strftime('%s', 'now') AS INTEGER) * 1000
                    """.trimIndent()
                )
                db.execSQL("ALTER TABLE daily_entries ADD COLUMN dirty INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE daily_entries ADD COLUMN is_deleted INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE daily_entries ADD COLUMN due INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE daily_entries ADD COLUMN due_updated_at INTEGER NOT NULL DEFAULT 0")
            }
        }

        fun getInstance(context: Context): LedgerDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    LedgerDatabase::class.java,
                    "vehicle_ledger.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
