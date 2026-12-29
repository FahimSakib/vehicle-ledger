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

    fun observePendingSyncCount(): Flow<Int> =
        dao.observePendingSyncCount()

    suspend fun getPendingSyncCountOnce(): Int =
        dao.getPendingSyncCountOnce()

    suspend fun hasLocalVehicles(): Boolean =
        dao.countActiveOrArchivedVehicles() > 0

    suspend fun addVehicle(
        name: String,
        tokenNumber: String,
        note: String,
        openingCost: Long,
        openingIncome: Long,
        startDate: LocalDate = LocalDate.now()
    ): Long {
        val now = System.currentTimeMillis()
        return dao.insertVehicle(
            VehicleEntity(
                syncId = java.util.UUID.randomUUID().toString(),
                name = name.trim(),
                tokenNumber = tokenNumber.trim(),
                note = note.trim(),
                openingCost = openingCost.coerceAtLeast(0L),
                openingIncome = openingIncome.coerceAtLeast(0L),
                startDateEpochDay = startDate.toEpochDay(),
                createdAtMillis = now,
                updatedAt = now,
                dirty = true,
                isDeleted = false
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
        val now = System.currentTimeMillis()
        val hasDailyData = dao.countNonZeroEntries(id) > 0
        if (hasDailyData) {
            dao.updateVehicleMetadataOnly(
                id = id,
                name = name.trim(),
                tokenNumber = tokenNumber.trim(),
                note = note.trim(),
                updatedAt = now
            )
        } else {
            dao.updateVehicleWithOpening(
                id = id,
                name = name.trim(),
                tokenNumber = tokenNumber.trim(),
                note = note.trim(),
                openingCost = openingCost.coerceAtLeast(0L),
                openingIncome = openingIncome.coerceAtLeast(0L),
                updatedAt = now
            )
        }
    }

    suspend fun archiveVehicle(id: Long) =
        dao.setArchived(id, archived = true, updatedAt = System.currentTimeMillis())

    suspend fun restoreVehicle(id: Long) =
        dao.setArchived(id, archived = false, updatedAt = System.currentTimeMillis())

    suspend fun deleteVehiclePermanently(id: Long) =
        dao.softDeleteVehicleById(id, updatedAt = System.currentTimeMillis())

    /**
     * Returns true if a local change was persisted (so caller can schedule sync).
     */
    suspend fun saveDailyEntry(
        vehicleId: Long,
        dateEpochDay: Long,
        cost: Long,
        due: Long,
        income: Long
    ): Boolean {
        val cleanCost = cost.coerceAtLeast(0L)
        val cleanDue = due.coerceAtLeast(0L)
        val cleanIncome = income.coerceAtLeast(0L)
        val existing = dao.getEntryOnce(vehicleId, dateEpochDay)
        val now = System.currentTimeMillis()

        if (cleanCost == 0L && cleanDue == 0L && cleanIncome == 0L) {
            if (existing == null || existing.isDeleted) return false
            val costTs = if (existing.cost != 0L) now else existing.costUpdatedAt
            val dueTs = if (existing.due != 0L) now else existing.dueUpdatedAt
            val incomeTs = if (existing.income != 0L) now else existing.incomeUpdatedAt
            dao.upsertEntry(
                existing.copy(
                    cost = 0L,
                    due = 0L,
                    income = 0L,
                    costUpdatedAt = costTs,
                    dueUpdatedAt = dueTs,
                    incomeUpdatedAt = incomeTs,
                    dirty = true,
                    isDeleted = true
                )
            )
            return true
        }

        if (existing != null && !existing.isDeleted &&
            existing.cost == cleanCost &&
            existing.due == cleanDue &&
            existing.income == cleanIncome
        ) {
            return false
        }

        val costTs = when {
            existing == null -> if (cleanCost > 0L) now else 0L
            existing.cost != cleanCost -> now
            existing.isDeleted && cleanCost > 0L -> now
            else -> existing.costUpdatedAt
        }
        val dueTs = when {
            existing == null -> if (cleanDue > 0L) now else 0L
            existing.due != cleanDue -> now
            existing.isDeleted && cleanDue > 0L -> now
            else -> existing.dueUpdatedAt
        }
        val incomeTs = when {
            existing == null -> if (cleanIncome > 0L) now else 0L
            existing.income != cleanIncome -> now
            existing.isDeleted && cleanIncome > 0L -> now
            else -> existing.incomeUpdatedAt
        }

        dao.upsertEntry(
            DailyEntryEntity(
                vehicleId = vehicleId,
                dateEpochDay = dateEpochDay,
                cost = cleanCost,
                due = cleanDue,
                income = cleanIncome,
                costUpdatedAt = costTs,
                dueUpdatedAt = dueTs,
                incomeUpdatedAt = incomeTs,
                dirty = true,
                isDeleted = false
            )
        )
        return true
    }

    suspend fun clearAllLocalData() {
        dao.deleteAllVehicles()
    }
}
