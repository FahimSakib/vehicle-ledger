package com.fahim.vehicleledger.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface LedgerDao {

    @Query(
        """
        SELECT
            v.id,
            v.name,
            v.token_number,
            v.note,
            v.opening_cost,
            v.opening_income,
            v.start_date_epoch_day,
            v.is_archived,
            COALESCE(SUM(CASE WHEN e.is_deleted = 0 THEN e.cost ELSE 0 END), 0) AS daily_cost_sum,
            COALESCE(SUM(CASE WHEN e.is_deleted = 0 THEN e.due ELSE 0 END), 0) AS daily_due_sum,
            COALESCE(SUM(CASE WHEN e.is_deleted = 0 THEN e.income ELSE 0 END), 0) AS daily_income_sum,
            COUNT(CASE WHEN e.is_deleted = 0 AND (e.cost != 0 OR e.due != 0 OR e.income != 0) THEN 1 END) AS daily_entry_count
        FROM vehicles v
        LEFT JOIN daily_entries e ON e.vehicle_id = v.id
        WHERE v.is_archived = :archived AND v.is_deleted = 0
        GROUP BY v.id
        ORDER BY v.created_at_millis DESC, v.id DESC
        """
    )
    fun observeVehicleSummaries(archived: Boolean): Flow<List<VehicleSummaryRow>>

    @Query(
        """
        SELECT
            v.id,
            v.name,
            v.token_number,
            v.note,
            v.opening_cost,
            v.opening_income,
            v.start_date_epoch_day,
            v.is_archived,
            COALESCE(SUM(CASE WHEN e.is_deleted = 0 THEN e.cost ELSE 0 END), 0) AS daily_cost_sum,
            COALESCE(SUM(CASE WHEN e.is_deleted = 0 THEN e.due ELSE 0 END), 0) AS daily_due_sum,
            COALESCE(SUM(CASE WHEN e.is_deleted = 0 THEN e.income ELSE 0 END), 0) AS daily_income_sum,
            COUNT(CASE WHEN e.is_deleted = 0 AND (e.cost != 0 OR e.due != 0 OR e.income != 0) THEN 1 END) AS daily_entry_count
        FROM vehicles v
        LEFT JOIN daily_entries e ON e.vehicle_id = v.id
        WHERE v.id = :vehicleId AND v.is_deleted = 0
        GROUP BY v.id
        """
    )
    fun observeVehicleSummary(vehicleId: Long): Flow<VehicleSummaryRow?>

    @Query("SELECT COUNT(*) FROM vehicles WHERE is_archived = 1 AND is_deleted = 0")
    fun observeArchivedCount(): Flow<Int>

    @Query("SELECT * FROM daily_entries WHERE vehicle_id = :vehicleId AND is_deleted = 0 ORDER BY date_epoch_day ASC")
    fun observeEntriesForVehicle(vehicleId: Long): Flow<List<DailyEntryEntity>>

    @Query("SELECT * FROM daily_entries WHERE vehicle_id = :vehicleId AND date_epoch_day = :dateEpochDay LIMIT 1")
    suspend fun getEntryOnce(vehicleId: Long, dateEpochDay: Long): DailyEntryEntity?

    @Query("SELECT COUNT(*) FROM daily_entries WHERE vehicle_id = :vehicleId AND is_deleted = 0 AND (cost != 0 OR due != 0 OR income != 0)")
    suspend fun countNonZeroEntries(vehicleId: Long): Int

    @Insert
    suspend fun insertVehicle(vehicle: VehicleEntity): Long

    @Query(
        """
        UPDATE vehicles
        SET name = :name,
            token_number = :tokenNumber,
            note = :note,
            opening_cost = :openingCost,
            opening_income = :openingIncome,
            updated_at = :updatedAt,
            dirty = 1
        WHERE id = :id
        """
    )
    suspend fun updateVehicleWithOpening(
        id: Long,
        name: String,
        tokenNumber: String,
        note: String,
        openingCost: Long,
        openingIncome: Long,
        updatedAt: Long
    )

    @Query(
        """
        UPDATE vehicles
        SET name = :name,
            token_number = :tokenNumber,
            note = :note,
            updated_at = :updatedAt,
            dirty = 1
        WHERE id = :id
        """
    )
    suspend fun updateVehicleMetadataOnly(
        id: Long,
        name: String,
        tokenNumber: String,
        note: String,
        updatedAt: Long
    )

    @Query("UPDATE vehicles SET is_archived = :archived, updated_at = :updatedAt, dirty = 1 WHERE id = :id")
    suspend fun setArchived(id: Long, archived: Boolean, updatedAt: Long)

    @Query("UPDATE vehicles SET is_deleted = 1, updated_at = :updatedAt, dirty = 1 WHERE id = :id")
    suspend fun softDeleteVehicleById(id: Long, updatedAt: Long)

    @Query("DELETE FROM vehicles WHERE id = :id")
    suspend fun deleteVehicleById(id: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertEntry(entry: DailyEntryEntity)

    @Query("DELETE FROM daily_entries WHERE vehicle_id = :vehicleId AND date_epoch_day = :dateEpochDay")
    suspend fun deleteEntry(vehicleId: Long, dateEpochDay: Long)

    @Query("SELECT * FROM vehicles WHERE is_deleted = 0 ORDER BY created_at_millis ASC, id ASC")
    suspend fun getAllVehiclesOnce(): List<VehicleEntity>

    @Query("SELECT * FROM daily_entries WHERE is_deleted = 0 ORDER BY vehicle_id ASC, date_epoch_day ASC")
    suspend fun getAllEntriesOnce(): List<DailyEntryEntity>

    @Query("DELETE FROM vehicles")
    suspend fun deleteAllVehicles()

    @Query("UPDATE vehicles SET is_deleted = 1, updated_at = :updatedAt, dirty = 1 WHERE is_deleted = 0")
    suspend fun softDeleteAllVehicles(updatedAt: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEntriesBulk(entries: List<DailyEntryEntity>)

    // Sync helpers
    @Query("SELECT * FROM vehicles WHERE dirty = 1")
    suspend fun getDirtyVehicles(): List<VehicleEntity>

    @Query("SELECT * FROM daily_entries WHERE dirty = 1")
    suspend fun getDirtyEntries(): List<DailyEntryEntity>

    @Query("SELECT * FROM vehicles WHERE id = :id LIMIT 1")
    suspend fun getVehicleById(id: Long): VehicleEntity?

    @Query("SELECT * FROM vehicles WHERE sync_id = :syncId LIMIT 1")
    suspend fun getVehicleBySyncId(syncId: String): VehicleEntity?

    @Query("UPDATE vehicles SET dirty = 0 WHERE sync_id = :syncId AND updated_at = :pushedUpdatedAt")
    suspend fun markVehicleClean(syncId: String, pushedUpdatedAt: Long)

    @Query(
        """
        UPDATE daily_entries
        SET dirty = 0
        WHERE vehicle_id = :vehicleId
          AND date_epoch_day = :dateEpochDay
          AND cost_updated_at = :pushedCostTs
          AND due_updated_at = :pushedDueTs
          AND income_updated_at = :pushedIncomeTs
        """
    )
    suspend fun markEntryClean(
        vehicleId: Long,
        dateEpochDay: Long,
        pushedCostTs: Long,
        pushedDueTs: Long,
        pushedIncomeTs: Long
    )

    @Query("DELETE FROM daily_entries WHERE dirty = 0 AND is_deleted = 1 AND cost = 0 AND due = 0 AND income = 0")
    suspend fun purgeSyncedEmptyEntries()

    @Query("DELETE FROM vehicles WHERE dirty = 0 AND is_deleted = 1")
    suspend fun purgeSyncedDeletedVehicles()

    @Query("SELECT (SELECT COUNT(*) FROM vehicles WHERE dirty = 1) + (SELECT COUNT(*) FROM daily_entries WHERE dirty = 1)")
    fun observePendingSyncCount(): Flow<Int>

    @Query("SELECT (SELECT COUNT(*) FROM vehicles WHERE dirty = 1) + (SELECT COUNT(*) FROM daily_entries WHERE dirty = 1)")
    suspend fun getPendingSyncCountOnce(): Int

    @Query("SELECT COUNT(*) FROM vehicles WHERE is_deleted = 0")
    suspend fun countActiveOrArchivedVehicles(): Int

    @Query("UPDATE vehicles SET dirty = 1 WHERE is_deleted = 0")
    suspend fun markAllVehiclesDirty()

    @Query("UPDATE daily_entries SET dirty = 1 WHERE is_deleted = 0")
    suspend fun markAllEntriesDirty()

    @Query(
        """
        UPDATE vehicles
        SET name = :name,
            token_number = :tokenNumber,
            note = :note,
            opening_cost = :openingCost,
            opening_income = :openingIncome,
            start_date_epoch_day = :startDateEpochDay,
            is_archived = :isArchived,
            created_at_millis = :createdAtMillis,
            updated_at = :updatedAt,
            is_deleted = :isDeleted,
            dirty = 0
        WHERE sync_id = :syncId
        """
    )
    suspend fun updateVehicleFromRemote(
        syncId: String,
        name: String,
        tokenNumber: String,
        note: String,
        openingCost: Long,
        openingIncome: Long,
        startDateEpochDay: Long,
        isArchived: Boolean,
        createdAtMillis: Long,
        updatedAt: Long,
        isDeleted: Boolean
    )
}
