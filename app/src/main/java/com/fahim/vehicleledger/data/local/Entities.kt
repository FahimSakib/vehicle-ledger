package com.fahim.vehicleledger.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "vehicles",
    indices = [Index(value = ["sync_id"], unique = true)]
)
data class VehicleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    @ColumnInfo(name = "sync_id") val syncId: String = java.util.UUID.randomUUID().toString(),
    val name: String,
    @ColumnInfo(name = "token_number") val tokenNumber: String,
    val note: String = "",
    @ColumnInfo(name = "opening_cost") val openingCost: Long = 0L,
    @ColumnInfo(name = "opening_income") val openingIncome: Long = 0L,
    @ColumnInfo(name = "start_date_epoch_day") val startDateEpochDay: Long,
    @ColumnInfo(name = "is_archived") val isArchived: Boolean = false,
    @ColumnInfo(name = "created_at_millis") val createdAtMillis: Long = System.currentTimeMillis(),
    @ColumnInfo(name = "updated_at") val updatedAt: Long = createdAtMillis,
    val dirty: Boolean = true,
    @ColumnInfo(name = "is_deleted") val isDeleted: Boolean = false
)

/**
 * Sparse storage: only active rows where cost > 0, due > 0, or income > 0 are visible in UI.
 * Cleared rows (0 / 0 / 0) stay temporarily with is_deleted = 1, dirty = 1 until cloud confirms 200 OK,
 * then SyncEngine deletes them locally so SQLite stays sparse without resurrecting old cloud rows.
 */
@Entity(
    tableName = "daily_entries",
    primaryKeys = ["vehicle_id", "date_epoch_day"],
    foreignKeys = [
        ForeignKey(
            entity = VehicleEntity::class,
            parentColumns = ["id"],
            childColumns = ["vehicle_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["vehicle_id"])]
)
data class DailyEntryEntity(
    @ColumnInfo(name = "vehicle_id") val vehicleId: Long,
    @ColumnInfo(name = "date_epoch_day") val dateEpochDay: Long,
    val cost: Long = 0L,
    val due: Long = 0L,
    val income: Long = 0L,
    @ColumnInfo(name = "cost_updated_at") val costUpdatedAt: Long = 0L,
    @ColumnInfo(name = "due_updated_at") val dueUpdatedAt: Long = 0L,
    @ColumnInfo(name = "income_updated_at") val incomeUpdatedAt: Long = 0L,
    val dirty: Boolean = true,
    @ColumnInfo(name = "is_deleted") val isDeleted: Boolean = false
)

data class VehicleSummaryRow(
    val id: Long,
    val name: String,
    @ColumnInfo(name = "token_number") val tokenNumber: String,
    val note: String,
    @ColumnInfo(name = "opening_cost") val openingCost: Long,
    @ColumnInfo(name = "opening_income") val openingIncome: Long,
    @ColumnInfo(name = "start_date_epoch_day") val startDateEpochDay: Long,
    @ColumnInfo(name = "is_archived") val isArchived: Boolean,
    @ColumnInfo(name = "daily_cost_sum") val dailyCostSum: Long,
    @ColumnInfo(name = "daily_due_sum") val dailyDueSum: Long,
    @ColumnInfo(name = "daily_income_sum") val dailyIncomeSum: Long,
    @ColumnInfo(name = "daily_entry_count") val dailyEntryCount: Int
) {
    val totalCost: Long get() = openingCost + dailyCostSum
    val totalDue: Long get() = dailyDueSum
    val totalIncome: Long get() = openingIncome + dailyIncomeSum
    val net: Long get() = totalIncome - totalCost
    val hasDailyData: Boolean
        get() = dailyEntryCount > 0 || dailyCostSum != 0L || dailyDueSum != 0L || dailyIncomeSum != 0L
}
