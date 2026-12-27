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
            COALESCE(SUM(e.cost), 0) AS daily_cost_sum,
            COALESCE(SUM(e.income), 0) AS daily_income_sum,
            COUNT(CASE WHEN e.cost != 0 OR e.income != 0 THEN 1 END) AS daily_entry_count
        FROM vehicles v
        LEFT JOIN daily_entries e ON e.vehicle_id = v.id
        WHERE v.is_archived = :archived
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
            COALESCE(SUM(e.cost), 0) AS daily_cost_sum,
            COALESCE(SUM(e.income), 0) AS daily_income_sum,
            COUNT(CASE WHEN e.cost != 0 OR e.income != 0 THEN 1 END) AS daily_entry_count
        FROM vehicles v
        LEFT JOIN daily_entries e ON e.vehicle_id = v.id
        WHERE v.id = :vehicleId
        GROUP BY v.id
        """
    )
    fun observeVehicleSummary(vehicleId: Long): Flow<VehicleSummaryRow?>

    @Query("SELECT COUNT(*) FROM vehicles WHERE is_archived = 1")
    fun observeArchivedCount(): Flow<Int>

    @Query("SELECT * FROM daily_entries WHERE vehicle_id = :vehicleId ORDER BY date_epoch_day ASC")
    fun observeEntriesForVehicle(vehicleId: Long): Flow<List<DailyEntryEntity>>

    @Query("SELECT COUNT(*) FROM daily_entries WHERE vehicle_id = :vehicleId AND (cost != 0 OR income != 0)")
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
            opening_income = :openingIncome
        WHERE id = :id
        """
    )
    suspend fun updateVehicleWithOpening(
        id: Long,
        name: String,
        tokenNumber: String,
        note: String,
        openingCost: Long,
        openingIncome: Long
    )

    @Query(
        """
        UPDATE vehicles
        SET name = :name,
            token_number = :tokenNumber,
            note = :note
        WHERE id = :id
        """
    )
    suspend fun updateVehicleMetadataOnly(
        id: Long,
        name: String,
        tokenNumber: String,
        note: String
    )

    @Query("UPDATE vehicles SET is_archived = :archived WHERE id = :id")
    suspend fun setArchived(id: Long, archived: Boolean)

    @Query("DELETE FROM vehicles WHERE id = :id")
    suspend fun deleteVehicleById(id: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertEntry(entry: DailyEntryEntity)

    @Query("DELETE FROM daily_entries WHERE vehicle_id = :vehicleId AND date_epoch_day = :dateEpochDay")
    suspend fun deleteEntry(vehicleId: Long, dateEpochDay: Long)

    @Query("SELECT * FROM vehicles ORDER BY created_at_millis ASC, id ASC")
    suspend fun getAllVehiclesOnce(): List<VehicleEntity>

    @Query("SELECT * FROM daily_entries ORDER BY vehicle_id ASC, date_epoch_day ASC")
    suspend fun getAllEntriesOnce(): List<DailyEntryEntity>

    @Query("DELETE FROM vehicles")
    suspend fun deleteAllVehicles()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEntriesBulk(entries: List<DailyEntryEntity>)
}
