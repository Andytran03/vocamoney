package com.vocamoney.data.local

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/** v1 → v2 (slice L4): adds the audit log. Existing entries keep their data; they have no CREATE event. */
val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `audit_events` (`id` TEXT NOT NULL, `entity_type` TEXT NOT NULL, " +
                "`entity_id` TEXT NOT NULL, `action` TEXT NOT NULL, `summary` TEXT NOT NULL, `before_json` TEXT, " +
                "`after_json` TEXT, `created_at_utc` INTEGER NOT NULL, PRIMARY KEY(`id`))",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_audit_events_entity_id` ON `audit_events` (`entity_id`)")
    }
}

val ALL_MIGRATIONS = arrayOf(MIGRATION_1_2)
