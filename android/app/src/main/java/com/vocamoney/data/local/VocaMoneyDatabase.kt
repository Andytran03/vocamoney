package com.vocamoney.data.local

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import com.vocamoney.data.local.dao.AuditDao
import com.vocamoney.data.local.dao.BankDao
import com.vocamoney.data.local.dao.ChallengeDao
import com.vocamoney.data.local.dao.CategoryDao
import com.vocamoney.data.local.dao.LedgerDao
import com.vocamoney.data.local.dao.SavingDao
import com.vocamoney.data.local.dao.VoiceSessionDao
import com.vocamoney.data.local.entity.AuditEventEntity
import com.vocamoney.data.local.entity.BankEntryAllocationEntity
import com.vocamoney.data.local.entity.BankTransactionEntity
import com.vocamoney.data.local.entity.ProcessedNotificationEntity
import com.vocamoney.data.local.entity.CategoryEntity
import com.vocamoney.data.local.entity.ChallengeDayEntity
import com.vocamoney.data.local.entity.ChallengeEnrollmentEntity
import com.vocamoney.data.local.entity.ChallengePauseEntity
import com.vocamoney.data.local.entity.LedgerEntryEntity
import com.vocamoney.data.local.entity.SavingEntryEntity
import com.vocamoney.data.local.entity.SavingGoalEntity
import com.vocamoney.data.local.entity.VoiceSessionEntity
import com.vocamoney.domain.model.CategorySeed

/**
 * v1 (L0): ledger entries, voice sessions, categories. v2 (L4): audit events.
 * v3 (S1): saving goals and saving entries. v4 (S3): challenge enrolments, days and pauses.
 * v5 (L7): bank transactions, their ledger allocations and processed notification keys.
 * Every version's schema JSON is committed under app/schemas and has a migration test.
 */
@Database(
    entities = [
        LedgerEntryEntity::class, VoiceSessionEntity::class, CategoryEntity::class, AuditEventEntity::class,
        SavingGoalEntity::class, SavingEntryEntity::class,
        ChallengeEnrollmentEntity::class, ChallengeDayEntity::class, ChallengePauseEntity::class,
        BankTransactionEntity::class, BankEntryAllocationEntity::class, ProcessedNotificationEntity::class,
    ],
    version = 5,
    exportSchema = true,
)
abstract class VocaMoneyDatabase : RoomDatabase() {
    abstract fun categoryDao(): CategoryDao
    abstract fun ledgerDao(): LedgerDao
    abstract fun voiceSessionDao(): VoiceSessionDao
    abstract fun auditDao(): AuditDao
    abstract fun savingDao(): SavingDao
    abstract fun challengeDao(): ChallengeDao
    abstract fun bankDao(): BankDao

    companion object {
        const val NAME = "vocamoney.db"

        fun build(context: Context): VocaMoneyDatabase =
            Room.databaseBuilder(context, VocaMoneyDatabase::class.java, NAME)
                .addCallback(SeedCallback)
                .addMigrations(*ALL_MIGRATIONS)
                .build()
    }
}

/**
 * Seeds the system categories inside the database-creation transaction, so the
 * categories exist before any other query can run.
 */
object SeedCallback : RoomDatabase.Callback() {
    override fun onCreate(db: SupportSQLiteDatabase) {
        CategorySeed.all.forEach { category ->
            val values = ContentValues().apply {
                put("id", category.id)
                putNull("parent_id")
                put("group_name_vi", category.parentNameVi)
                put("name_vi", category.nameVi)
                put("type", category.type.name)
                put("is_system", if (category.isSystem) 1 else 0)
                put("sort_order", category.sortOrder)
            }
            db.insert("categories", SQLiteDatabase.CONFLICT_IGNORE, values)
        }
    }
}
