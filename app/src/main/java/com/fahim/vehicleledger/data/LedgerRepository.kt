package com.fahim.vehicleledger.data

import com.fahim.vehicleledger.data.local.DailyEntryEntity
import com.fahim.vehicleledger.data.local.LedgerDao
import com.fahim.vehicleledger.data.local.VehicleEntity
import com.fahim.vehicleledger.data.local.VehicleSummaryRow
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

class LedgerRepository(private val dao: LedgerDao) {

    fun observeActiveVehicles(): Flow<List<VehicleSummaryRow>> =
        dao.observeVehicleSummaries(archived = false)

    fun observeArchivedVehicles(): Flow<List<VehicleSummaryRow>> =
        dao.observeVehicleSummaries(archived = true)

    fun observeArchivedCount(): Flow<Int> =
        dao.observeArchivedCount()

    fun observeVehicleSummary(vehicleId: Long): Flow<VehicleSummaryRow?> =
        dao.observeVehicleSummary(vehicleId)

    fun observeEntries(vehicleId: Long): Flow<List<DailyEntryEntity>> =
        dao.observeEntriesForVehicle(vehicleId)

    suspend fun addVehicle(
        name: String,
        tokenNumber: String,
        note: String,
        openingCost: Long,
        openingIncome: Long,
        startDate: LocalDate = LocalDate.now()
    ): Long {
        return dao.insertVehicle(
            VehicleEntity(
                name = name.trim(),
                tokenNumber = tokenNumber.trim(),
                note = note.trim(),
                openingCost = openingCost.coerceAtLeast(0L),
                openingIncome = openingIncome.coerceAtLeast(0L),
                startDateEpochDay = startDate.toEpochDay()
            )
        )
    }

    /**
     * Enforces opening balance lock at the repository/DB layer as well as UI:
     * if any date-wise non-zero entry exists, opening amounts cannot be modified.
     */
    suspend fun updateVehicle(
        id: Long,
        name: String,
        tokenNumber: String,
        note: String,
        openingCost: Long,
        openingIncome: Long
    ) {
        val hasDailyData = dao.countNonZeroEntries(id) > 0
        if (hasDailyData) {
            dao.updateVehicleMetadataOnly(
                id = id,
                name = name.trim(),
                tokenNumber = tokenNumber.trim(),
                note = note.trim()
            )
        } else {
            dao.updateVehicleWithOpening(
                id = id,
                name = name.trim(),
                tokenNumber = tokenNumber.trim(),
                note = note.trim(),
                openingCost = openingCost.coerceAtLeast(0L),
                openingIncome = openingIncome.coerceAtLeast(0L)
            )
        }
    }

    suspend fun archiveVehicle(id: Long) = dao.setArchived(id, archived = true)

    suspend fun restoreVehicle(id: Long) = dao.setArchived(id, archived = false)

    suspend fun deleteVehiclePermanently(id: Long) = dao.deleteVehicleById(id)

    suspend fun saveDailyEntry(vehicleId: Long, dateEpochDay: Long, cost: Long, income: Long) {
        val cleanCost = cost.coerceAtLeast(0L)
        val cleanIncome = income.coerceAtLeast(0L)
        if (cleanCost == 0L && cleanIncome == 0L) {
            dao.deleteEntry(vehicleId, dateEpochDay)
        } else {
            dao.upsertEntry(
                DailyEntryEntity(
                    vehicleId = vehicleId,
                    dateEpochDay = dateEpochDay,
                    cost = cleanCost,
                    income = cleanIncome
                )
            )
        }
    }
}
