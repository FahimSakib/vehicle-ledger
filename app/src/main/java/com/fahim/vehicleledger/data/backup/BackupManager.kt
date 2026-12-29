package com.fahim.vehicleledger.data.backup

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.room.withTransaction
import com.fahim.vehicleledger.data.local.DailyEntryEntity
import com.fahim.vehicleledger.data.local.LedgerDatabase
import com.fahim.vehicleledger.data.local.VehicleEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.Instant
import java.time.LocalDate

data class ParsedBackupEntry(
    val dateEpochDay: Long,
    val cost: Long,
    val due: Long = 0L,
    val income: Long
)

data class ParsedBackupVehicle(
    val name: String,
    val tokenNumber: String,
    val note: String,
    val openingCost: Long,
    val openingIncome: Long,
    val startDateEpochDay: Long,
    val isArchived: Boolean,
    val createdAtMillis: Long,
    val entries: List<ParsedBackupEntry>
)

data class ParsedBackup(
    val schemaVersion: Int,
    val exportedAt: String,
    val languageCode: String?,
    val vehicles: List<ParsedBackupVehicle>
) {
    val totalEntries: Int get() = vehicles.sumOf { it.entries.size }
}

/**
 * Zero-dependency JSON backup/restore helper using Android's built-in org.json + FileProvider.
 * All imports execute inside a single Room transaction so a failure can never leave partial data.
 */
class BackupManager(
    private val context: Context,
    private val database: LedgerDatabase
) {
    private val dao get() = database.ledgerDao()

    private val backupsDir: File
        get() = File(context.cacheDir, "backups").apply { mkdirs() }

    fun suggestedFileName(): String = "vehicle-ledger-backup-${LocalDate.now()}.json"

    suspend fun buildBackupJson(languageCode: String): String = withContext(Dispatchers.IO) {
        val vehicles = dao.getAllVehiclesOnce()
        val entriesByVehicle = dao.getAllEntriesOnce().groupBy { it.vehicleId }

        val vehiclesArray = JSONArray()
        for (v in vehicles) {
            val entriesArray = JSONArray()
            val list = entriesByVehicle[v.id].orEmpty()
            for (e in list) {
                if (e.cost == 0L && e.due == 0L && e.income == 0L) continue
                entriesArray.put(
                    JSONObject().apply {
                        put("dateEpochDay", e.dateEpochDay)
                        put("cost", e.cost)
                        put("due", e.due)
                        put("income", e.income)
                    }
                )
            }
            vehiclesArray.put(
                JSONObject().apply {
                    put("name", v.name)
                    put("tokenNumber", v.tokenNumber)
                    put("note", v.note)
                    put("openingCost", v.openingCost)
                    put("openingIncome", v.openingIncome)
                    put("startDateEpochDay", v.startDateEpochDay)
                    put("isArchived", v.isArchived)
                    put("createdAtMillis", v.createdAtMillis)
                    put("entries", entriesArray)
                }
            )
        }

        JSONObject().apply {
            put("app", APP_TAG)
            put("schemaVersion", BACKUP_SCHEMA_VERSION)
            put("exportedAt", Instant.now().toString())
            put("language", languageCode)
            put("vehicles", vehiclesArray)
        }.toString(2)
    }

    suspend fun writeBackupToUri(uri: Uri, languageCode: String): Int = withContext(Dispatchers.IO) {
        val json = buildBackupJson(languageCode)
        context.contentResolver.openOutputStream(uri)?.use { stream ->
            stream.write(json.toByteArray(Charsets.UTF_8))
            stream.flush()
        } ?: throw IllegalStateException("Cannot open selected file for writing.")
        json.toByteArray(Charsets.UTF_8).size
    }

    suspend fun shareBackup(languageCode: String) {
        val file = withContext(Dispatchers.IO) {
            // Keep cache tidy by removing older shared backups
            backupsDir.listFiles()?.forEach { it.delete() }
            val json = buildBackupJson(languageCode)
            val target = File(backupsDir, suggestedFileName())
            target.writeText(json, Charsets.UTF_8)
            target
        }

        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/json"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, file.name)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, "Share backup").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }

    suspend fun parseBackupFromUri(uri: Uri): ParsedBackup = withContext(Dispatchers.IO) {
        val raw = context.contentResolver.openInputStream(uri)?.use { stream ->
            stream.bufferedReader(Charsets.UTF_8).readText()
        } ?: throw IllegalStateException("Cannot read selected file.")

        val root = JSONObject(raw)
        val appTag = root.optString("app", "")
        if (appTag != APP_TAG) {
            throw IllegalArgumentException("Not a Vehicle Ledger backup file.")
        }

        val schemaVersion = root.optInt("schemaVersion", 1)
        val exportedAt = root.optString("exportedAt", "")
        val languageCode = root.optString("language", "").takeIf { it == "en" || it == "bn" }

        val vehiclesJson = root.optJSONArray("vehicles")
            ?: throw IllegalArgumentException("Backup file is missing vehicle data.")

        val parsedVehicles = ArrayList<ParsedBackupVehicle>(vehiclesJson.length())
        for (i in 0 until vehiclesJson.length()) {
            val vObj = vehiclesJson.getJSONObject(i)
            val name = vObj.optString("name", "").trim()
            val token = vObj.optString("tokenNumber", "").trim()
            if (name.isEmpty() || token.isEmpty()) continue

            val entriesJson = vObj.optJSONArray("entries") ?: JSONArray()
            val parsedEntries = ArrayList<ParsedBackupEntry>(entriesJson.length())
            for (j in 0 until entriesJson.length()) {
                val eObj = entriesJson.getJSONObject(j)
                val cost = eObj.optLong("cost", 0L).coerceAtLeast(0L)
                val due = eObj.optLong("due", 0L).coerceAtLeast(0L)
                val income = eObj.optLong("income", 0L).coerceAtLeast(0L)
                if (cost == 0L && due == 0L && income == 0L) continue
                parsedEntries.add(
                    ParsedBackupEntry(
                        dateEpochDay = eObj.getLong("dateEpochDay"),
                        cost = cost,
                        due = due,
                        income = income
                    )
                )
            }

            parsedVehicles.add(
                ParsedBackupVehicle(
                    name = name,
                    tokenNumber = token,
                    note = vObj.optString("note", "").trim(),
                    openingCost = vObj.optLong("openingCost", 0L).coerceAtLeast(0L),
                    openingIncome = vObj.optLong("openingIncome", 0L).coerceAtLeast(0L),
                    startDateEpochDay = vObj.optLong("startDateEpochDay", LocalDate.now().toEpochDay()),
                    isArchived = vObj.optBoolean("isArchived", false),
                    createdAtMillis = vObj.optLong("createdAtMillis", System.currentTimeMillis()),
                    entries = parsedEntries
                )
            )
        }

        ParsedBackup(
            schemaVersion = schemaVersion,
            exportedAt = exportedAt,
            languageCode = languageCode,
            vehicles = parsedVehicles
        )
    }

    /**
     * Imports backup atomically inside a single SQLite transaction.
     * - replaceAll = true: wipes current vehicles first, then restores exact backup.
     * - replaceAll = false: keeps existing vehicles intact and adds backup vehicles alongside them.
     */
    suspend fun restoreBackup(backup: ParsedBackup, replaceAll: Boolean) = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        database.withTransaction {
            if (replaceAll) {
                dao.softDeleteAllVehicles(now)
            }
            for (v in backup.vehicles) {
                val newVehicleId = dao.insertVehicle(
                    VehicleEntity(
                        syncId = java.util.UUID.randomUUID().toString(),
                        name = v.name,
                        tokenNumber = v.tokenNumber,
                        note = v.note,
                        openingCost = v.openingCost,
                        openingIncome = v.openingIncome,
                        startDateEpochDay = v.startDateEpochDay,
                        isArchived = v.isArchived,
                        createdAtMillis = v.createdAtMillis,
                        updatedAt = now,
                        dirty = true,
                        isDeleted = false
                    )
                )
                if (v.entries.isNotEmpty()) {
                    dao.insertEntriesBulk(
                        v.entries.map { e ->
                            DailyEntryEntity(
                                vehicleId = newVehicleId,
                                dateEpochDay = e.dateEpochDay,
                                cost = e.cost,
                                due = e.due,
                                income = e.income,
                                costUpdatedAt = if (e.cost > 0L) now else 0L,
                                dueUpdatedAt = if (e.due > 0L) now else 0L,
                                incomeUpdatedAt = if (e.income > 0L) now else 0L,
                                dirty = true,
                                isDeleted = false
                            )
                        }
                    )
                }
            }
        }
    }

    companion object {
        private const val APP_TAG = "vehicle-ledger"
        private const val BACKUP_SCHEMA_VERSION = 2
    }
}
