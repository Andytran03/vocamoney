package com.vocamoney.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.vocamoney.domain.bank.BankDirection
import com.vocamoney.domain.bank.BankTxStatus

/**
 * One transaction read from a bank notification (schema v5, slice L7, PRD §8). The raw text is
 * never stored: only these parsed fields. The bank amount is never changed after import (BR-03).
 * A pending transaction is not in any total; only ledger entries count.
 */
@Entity(
    tableName = "bank_transactions",
    indices = [
        Index(value = ["fingerprint"], unique = true),
        Index(value = ["status", "received_at_utc"]),
    ],
)
data class BankTransactionEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "source_id") val sourceId: String,
    @ColumnInfo(name = "source_package") val sourcePackage: String,
    @ColumnInfo(name = "source_reference") val sourceReference: String?,
    val direction: BankDirection,
    @ColumnInfo(name = "amount_vnd") val amountVnd: Long?,
    @ColumnInfo(name = "occurred_at_utc") val occurredAtUtc: Long?,
    /** When the notification arrived; shown when the bank gave no time. */
    @ColumnInfo(name = "received_at_utc") val receivedAtUtc: Long,
    val counterparty: String?,
    val status: BankTxStatus,
    val fingerprint: String,
    @ColumnInfo(name = "created_at_utc") val createdAtUtc: Long,
    @ColumnInfo(name = "updated_at_utc") val updatedAtUtc: Long,
)

/** Links one bank transaction to the ledger entries it paid for (BR-05). */
@Entity(
    tableName = "bank_entry_allocations",
    foreignKeys = [
        ForeignKey(entity = BankTransactionEntity::class, parentColumns = ["id"], childColumns = ["bank_transaction_id"], onDelete = ForeignKey.RESTRICT),
        ForeignKey(entity = LedgerEntryEntity::class, parentColumns = ["id"], childColumns = ["ledger_entry_id"], onDelete = ForeignKey.RESTRICT),
    ],
    indices = [
        Index(value = ["bank_transaction_id", "ledger_entry_id"], unique = true),
        Index(value = ["ledger_entry_id"]),
    ],
)
data class BankEntryAllocationEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "bank_transaction_id") val bankTransactionId: String,
    @ColumnInfo(name = "ledger_entry_id") val ledgerEntryId: String,
    @ColumnInfo(name = "allocated_amount_vnd") val allocatedAmountVnd: Long,
)

/** A hash of each delivered notification, kept a short time so a repost is skipped (PRD §8). */
@Entity(tableName = "processed_notifications", indices = [Index(value = ["expires_at_utc"])])
data class ProcessedNotificationEntity(
    @PrimaryKey val key: String,
    @ColumnInfo(name = "expires_at_utc") val expiresAtUtc: Long,
)
