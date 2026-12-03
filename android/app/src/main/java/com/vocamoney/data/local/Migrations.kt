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

/** v2 → v3 (slice S1): saving goals and their append-only entries. No existing table changes. */
val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `saving_goals` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `target_vnd` INTEGER NOT NULL, " +
                "`deadline_local` TEXT, `priority` TEXT NOT NULL, `icon_key` TEXT NOT NULL, `lifecycle` TEXT NOT NULL, " +
                "`created_at_utc` INTEGER NOT NULL, `updated_at_utc` INTEGER NOT NULL, PRIMARY KEY(`id`))",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `saving_entries` (`id` TEXT NOT NULL, `goal_id` TEXT NOT NULL, `kind` TEXT NOT NULL, " +
                "`amount_vnd` INTEGER NOT NULL, `effective_local` TEXT NOT NULL, `zone_id` TEXT NOT NULL, `note` TEXT, " +
                "`source` TEXT NOT NULL, `voice_session_id` TEXT, `operation_key` TEXT NOT NULL, `reversal_of` TEXT, " +
                "`created_at_utc` INTEGER NOT NULL, PRIMARY KEY(`id`), " +
                "FOREIGN KEY(`goal_id`) REFERENCES `saving_goals`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT , " +
                "FOREIGN KEY(`voice_session_id`) REFERENCES `voice_sessions`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL , " +
                "FOREIGN KEY(`reversal_of`) REFERENCES `saving_entries`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT )",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_saving_entries_goal_id_effective_local` ON `saving_entries` (`goal_id`, `effective_local`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_saving_entries_voice_session_id` ON `saving_entries` (`voice_session_id`)")
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_saving_entries_operation_key` ON `saving_entries` (`operation_key`)")
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_saving_entries_reversal_of` ON `saving_entries` (`reversal_of`)")
    }
}

/** v3 → v4 (slice S3): challenges. No existing table changes. */
val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `challenge_enrollments` (`id` TEXT NOT NULL, `template_code` TEXT NOT NULL, " +
                "`template_version` INTEGER NOT NULL, `rule_snapshot` TEXT NOT NULL, `start_local` TEXT NOT NULL, " +
                "`end_local` TEXT NOT NULL, `zone_id` TEXT NOT NULL, `goal_id` TEXT, `lifecycle` TEXT NOT NULL, " +
                "`created_at_utc` INTEGER NOT NULL, `updated_at_utc` INTEGER NOT NULL, PRIMARY KEY(`id`), " +
                "FOREIGN KEY(`goal_id`) REFERENCES `saving_goals`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT )",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_challenge_enrollments_goal_id` ON `challenge_enrollments` (`goal_id`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_challenge_enrollments_template_code` ON `challenge_enrollments` (`template_code`)")
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `challenge_days` (`enrollment_id` TEXT NOT NULL, `local_date` TEXT NOT NULL, " +
                "`state` TEXT NOT NULL, `measured_vnd` INTEGER, `attested_at_utc` INTEGER, `evaluated_at_utc` INTEGER NOT NULL, " +
                "PRIMARY KEY(`enrollment_id`, `local_date`), " +
                "FOREIGN KEY(`enrollment_id`) REFERENCES `challenge_enrollments`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `challenge_pauses` (`id` TEXT NOT NULL, `enrollment_id` TEXT NOT NULL, " +
                "`start_local` TEXT NOT NULL, `end_local` TEXT, PRIMARY KEY(`id`), " +
                "FOREIGN KEY(`enrollment_id`) REFERENCES `challenge_enrollments`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_challenge_pauses_enrollment_id` ON `challenge_pauses` (`enrollment_id`)")
    }
}

/** v5 (L7): bank transactions, allocations, processed notification keys. */
val MIGRATION_4_5 = object : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `bank_transactions` (`id` TEXT NOT NULL, `source_id` TEXT NOT NULL, " +
                "`source_package` TEXT NOT NULL, `source_reference` TEXT, `direction` TEXT NOT NULL, `amount_vnd` INTEGER, " +
                "`occurred_at_utc` INTEGER, `received_at_utc` INTEGER NOT NULL, `counterparty` TEXT, `status` TEXT NOT NULL, " +
                "`fingerprint` TEXT NOT NULL, `created_at_utc` INTEGER NOT NULL, `updated_at_utc` INTEGER NOT NULL, PRIMARY KEY(`id`))",
        )
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_bank_transactions_fingerprint` ON `bank_transactions` (`fingerprint`)")
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_bank_transactions_status_received_at_utc` ON `bank_transactions` (`status`, `received_at_utc`)",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `bank_entry_allocations` (`id` TEXT NOT NULL, `bank_transaction_id` TEXT NOT NULL, " +
                "`ledger_entry_id` TEXT NOT NULL, `allocated_amount_vnd` INTEGER NOT NULL, PRIMARY KEY(`id`), " +
                "FOREIGN KEY(`bank_transaction_id`) REFERENCES `bank_transactions`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT , " +
                "FOREIGN KEY(`ledger_entry_id`) REFERENCES `ledger_entries`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT )",
        )
        db.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_bank_entry_allocations_bank_transaction_id_ledger_entry_id` " +
                "ON `bank_entry_allocations` (`bank_transaction_id`, `ledger_entry_id`)",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_bank_entry_allocations_ledger_entry_id` ON `bank_entry_allocations` (`ledger_entry_id`)")
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `processed_notifications` (`key` TEXT NOT NULL, `expires_at_utc` INTEGER NOT NULL, PRIMARY KEY(`key`))",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_processed_notifications_expires_at_utc` ON `processed_notifications` (`expires_at_utc`)")
    }
}

val ALL_MIGRATIONS = arrayOf(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
