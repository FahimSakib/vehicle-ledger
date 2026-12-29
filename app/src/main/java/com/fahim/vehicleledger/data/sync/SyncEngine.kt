package com.fahim.vehicleledger.data.sync

import android.app.job.JobInfo
import android.app.job.JobScheduler
import android.content.ComponentName
import android.content.Context
import androidx.room.withTransaction
import com.fahim.vehicleledger.BuildConfig
import com.fahim.vehicleledger.data.PreferencesRepository
import com.fahim.vehicleledger.data.SyncSessionPrefs
import com.fahim.vehicleledger.data.local.DailyEntryEntity
import com.fahim.vehicleledger.data.local.LedgerDatabase
import com.fahim.vehicleledger.data.local.VehicleEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.Instant
import java.time.OffsetDateTime

sealed interface SyncResult {
    data object Skipped : SyncResult
    data object MergeRequired : SyncResult
    data class Synced(val syncedAtMillis: Long) : SyncResult
    data class Offline(val pendingCount: Int) : SyncResult
    data class SessionExpired(val pendingCount: Int) : SyncResult
    data class Error(val message: String, val pendingCount: Int) : SyncResult
}

sealed interface CloudCheckResult {
    data object HasData : CloudCheckResult
    data object Empty : CloudCheckResult
    data object Offline : CloudCheckResult
    data object SessionExpired : CloudCheckResult
    data class Error(val message: String) : CloudCheckResult
}

/**
 * Offline-first delta sync engine talking directly to Neon Data API (PostgREST).
 * Zero external libraries: plain HttpURLConnection + org.json + built-in JobScheduler.
 *
 * Conflict rules:
 * - Vehicles: newer updated_at wins.
 * - Daily entries: newer cost_updated_at wins Cost; newer due_updated_at wins Due; newer income_updated_at wins Income.
 * - Sparse deletions: cleared (0/0/0) rows stay as is_deleted=1, dirty=1 until Neon confirms 2xx,
 *   then purged locally so SQLite stays sparse without resurrecting old cloud rows.
 */
class SyncEngine(
    private val context: Context,
    private val database: LedgerDatabase,
    private val prefsRepo: PreferencesRepository,
    private val authClient: NeonAuthClient,
    private val dataApiUrl: String = BuildConfig.NEON_DATA_API_URL.trimEnd('/')
) {
    private val dao get() = database.ledgerDao()
    private val syncMutex = Mutex()

    private data class ApiResponse(val code: Int, val body: String)

    private sealed interface JwtState {
        data class Ready(val jwt: String, val userId: String) : JwtState
        data object SessionExpired : JwtState
        data object Offline : JwtState
    }

    suspend fun checkCloudHasVehicles(): CloudCheckResult = withContext(Dispatchers.IO) {
        val prefs = prefsRepo.getSyncPrefsOnce()
        if (!prefs.isSignedIn) return@withContext CloudCheckResult.SessionExpired
        when (val jwtState = ensureValidJwt(prefs)) {
            is JwtState.SessionExpired -> {
                prefsRepo.markSessionExpired()
                cancelBackgroundPush(context)
                CloudCheckResult.SessionExpired
            }
            is JwtState.Offline -> CloudCheckResult.Offline
            is JwtState.Ready -> {
                try {
                    val res = apiRequest(
                        method = "GET",
                        urlString = "$dataApiUrl/vehicles?select=sync_id&is_deleted=eq.false&limit=1",
                        jwt = jwtState.jwt,
                        body = null,
                        prefer = null
                    )
                    when {
                        res.code == 401 -> {
                            prefsRepo.markSessionExpired()
                            CloudCheckResult.SessionExpired
                        }
                        res.code in 200..299 -> {
                            val arr = JSONArray(res.body)
                            if (arr.length() > 0) CloudCheckResult.HasData else CloudCheckResult.Empty
                        }
                        else -> CloudCheckResult.Error(extractApiError(res.body, res.code))
                    }
                } catch (_: IOException) {
                    CloudCheckResult.Offline
                } catch (e: Exception) {
                    CloudCheckResult.Error(e.localizedMessage ?: "Cloud check failed")
                }
            }
        }
    }

    suspend fun resolveInitialMerge(mergeBoth: Boolean): SyncResult = withContext(Dispatchers.IO) {
        syncMutex.withLock {
            if (mergeBoth) {
                database.withTransaction {
                    dao.markAllVehiclesDirty()
                    dao.markAllEntriesDirty()
                }
            } else {
                database.withTransaction {
                    dao.deleteAllVehicles()
                }
                prefsRepo.clearCursorOnly()
            }
            prefsRepo.setPendingMergeCheck(false)
        }
        syncNow()
    }

    suspend fun syncNow(): SyncResult = withContext(Dispatchers.IO) {
        syncMutex.withLock {
            runSyncLocked()
        }
    }

    private suspend fun runSyncLocked(): SyncResult {
        val prefs = prefsRepo.getSyncPrefsOnce()
        if (!prefs.isSignedIn) return SyncResult.Skipped
        val initialPending = dao.getPendingSyncCountOnce()
        if (prefs.sessionExpired) return SyncResult.SessionExpired(initialPending)
        if (prefs.pendingMergeCheck) return SyncResult.MergeRequired

        var jwtState = ensureValidJwt(prefs)
        if (jwtState is JwtState.SessionExpired) {
            prefsRepo.markSessionExpired()
            cancelBackgroundPush(context)
            return SyncResult.SessionExpired(initialPending)
        }
        if (jwtState is JwtState.Offline) {
            if (initialPending > 0) scheduleBackgroundPush(context)
            return SyncResult.Offline(initialPending)
        }

        var jwt = (jwtState as JwtState.Ready).jwt
        var userId = jwtState.userId

        try {
            // 1. Push dirty vehicles first (parent rows must exist in Postgres before daily_entries FK)
            val dirtyVehicles = dao.getDirtyVehicles()
            for (chunk in dirtyVehicles.chunked(VEHICLE_BATCH_SIZE)) {
                val payload = JSONArray()
                for (v in chunk) {
                    payload.put(
                        JSONObject().apply {
                            put("user_id", userId)
                            put("sync_id", v.syncId)
                            put("name", v.name)
                            put("token_number", v.tokenNumber)
                            put("note", v.note)
                            put("opening_cost", v.openingCost)
                            put("opening_income", v.openingIncome)
                            put("start_date_epoch_day", v.startDateEpochDay)
                            put("is_archived", v.isArchived)
                            put("created_at_millis", v.createdAtMillis)
                            put("updated_at", v.updatedAt)
                            put("is_deleted", v.isDeleted)
                        }
                    )
                }
                val res = apiRequestWithSingleRefresh(
                    method = "POST",
                    urlString = "$dataApiUrl/vehicles?on_conflict=user_id,sync_id",
                    jwt = jwt,
                    body = payload.toString(),
                    prefer = "resolution=merge-duplicates,return=minimal",
                    onRefreshed = { r ->
                        jwt = r.jwt
                        r.userId?.let { userId = it }
                    }
                )
                if (res == null) {
                    prefsRepo.markSessionExpired()
                    cancelBackgroundPush(context)
                    return SyncResult.SessionExpired(dao.getPendingSyncCountOnce())
                }
                if (res.code !in 200..299) {
                    val remaining = dao.getPendingSyncCountOnce()
                    if (remaining > 0) scheduleBackgroundPush(context)
                    return SyncResult.Error(extractApiError(res.body, res.code), remaining)
                }
                database.withTransaction {
                    for (v in chunk) {
                        dao.markVehicleClean(v.syncId, v.updatedAt)
                    }
                }
            }

            // 2. Push dirty daily_entries (skip children of soft-deleted vehicles)
            val dirtyEntries = dao.getDirtyEntries()
            if (dirtyEntries.isNotEmpty()) {
                val vehicleCache = HashMap<Long, VehicleEntity?>()
                val toPush = ArrayList<Pair<String, DailyEntryEntity>>(dirtyEntries.size)
                val orphanClean = ArrayList<DailyEntryEntity>()
                for (e in dirtyEntries) {
                    val parent = vehicleCache.getOrPut(e.vehicleId) { dao.getVehicleById(e.vehicleId) }
                    if (parent == null || parent.isDeleted) {
                        orphanClean.add(e)
                    } else {
                        toPush.add(parent.syncId to e)
                    }
                }
                if (orphanClean.isNotEmpty()) {
                    database.withTransaction {
                        for (e in orphanClean) {
                            dao.markEntryClean(e.vehicleId, e.dateEpochDay, e.costUpdatedAt, e.dueUpdatedAt, e.incomeUpdatedAt)
                        }
                    }
                }
                for (chunk in toPush.chunked(ENTRY_BATCH_SIZE)) {
                    val payload = JSONArray()
                    for ((vehicleSyncId, e) in chunk) {
                        payload.put(
                            JSONObject().apply {
                                put("user_id", userId)
                                put("vehicle_sync_id", vehicleSyncId)
                                put("date_epoch_day", e.dateEpochDay)
                                put("cost", e.cost)
                                put("due", e.due)
                                put("income", e.income)
                                put("cost_updated_at", e.costUpdatedAt)
                                put("due_updated_at", e.dueUpdatedAt)
                                put("income_updated_at", e.incomeUpdatedAt)
                                put("is_deleted", e.isDeleted)
                            }
                        )
                    }
                    val res = apiRequestWithSingleRefresh(
                        method = "POST",
                        urlString = "$dataApiUrl/daily_entries?on_conflict=user_id,vehicle_sync_id,date_epoch_day",
                        jwt = jwt,
                        body = payload.toString(),
                        prefer = "resolution=merge-duplicates,return=minimal",
                        onRefreshed = { r ->
                            jwt = r.jwt
                            r.userId?.let { userId = it }
                        }
                    )
                    if (res == null) {
                        prefsRepo.markSessionExpired()
                        cancelBackgroundPush(context)
                        return SyncResult.SessionExpired(dao.getPendingSyncCountOnce())
                    }
                    if (res.code !in 200..299) {
                        val remaining = dao.getPendingSyncCountOnce()
                        if (remaining > 0) scheduleBackgroundPush(context)
                        return SyncResult.Error(extractApiError(res.body, res.code), remaining)
                    }
                    database.withTransaction {
                        for ((_, e) in chunk) {
                            dao.markEntryClean(e.vehicleId, e.dateEpochDay, e.costUpdatedAt, e.dueUpdatedAt, e.incomeUpdatedAt)
                        }
                    }
                }
            }

            // 3. Remove synced 0/0/0 entry rows and soft-deleted vehicles locally so SQLite stays sparse
            dao.purgeSyncedEmptyEntries()
            dao.purgeSyncedDeletedVehicles()

            // 4. Pull remote delta changes using Neon-stamped server_updated_at cursor
            val cursor = prefsRepo.getSyncPrefsOnce().lastSyncedAtIso
            var maxCursorIso: String? = cursor
            var maxCursorInstant: Instant? = cursor?.let(::parseServerInstant)

            val remoteVehicles = fetchAllPages("vehicles", cursor, jwt) { r ->
                jwt = r.jwt
                r.userId?.let { userId = it }
            } ?: run {
                prefsRepo.markSessionExpired()
                cancelBackgroundPush(context)
                return SyncResult.SessionExpired(dao.getPendingSyncCountOnce())
            }

            val remoteEntries = fetchAllPages("daily_entries", cursor, jwt) { r ->
                jwt = r.jwt
                r.userId?.let { userId = it }
            } ?: run {
                prefsRepo.markSessionExpired()
                cancelBackgroundPush(context)
                return SyncResult.SessionExpired(dao.getPendingSyncCountOnce())
            }

            // 5. Merge pulled rows inside one atomic Room transaction
            database.withTransaction {
                for (obj in remoteVehicles) {
                    val ts = obj.optString("server_updated_at").takeIf { it.isNotBlank() }
                    val inst = ts?.let(::parseServerInstant)
                    if (inst != null && (maxCursorInstant == null || inst.isAfter(maxCursorInstant))) {
                        maxCursorInstant = inst
                        maxCursorIso = ts
                    }
                    applyRemoteVehicle(obj)
                }

                for (obj in remoteEntries) {
                    val ts = obj.optString("server_updated_at").takeIf { it.isNotBlank() }
                    val inst = ts?.let(::parseServerInstant)
                    if (inst != null && (maxCursorInstant == null || inst.isAfter(maxCursorInstant))) {
                        maxCursorInstant = inst
                        maxCursorIso = ts
                    }
                    applyRemoteEntry(obj)
                }
            }

            dao.purgeSyncedEmptyEntries()
            dao.purgeSyncedDeletedVehicles()

            val now = System.currentTimeMillis()
            prefsRepo.setLastSynced(maxCursorIso, now)

            val remaining = dao.getPendingSyncCountOnce()
            return if (remaining > 0) {
                scheduleBackgroundPush(context)
                SyncResult.Offline(remaining)
            } else {
                cancelBackgroundPush(context)
                SyncResult.Synced(now)
            }
        } catch (_: IOException) {
            val remaining = dao.getPendingSyncCountOnce()
            if (remaining > 0) scheduleBackgroundPush(context)
            return SyncResult.Offline(remaining)
        } catch (e: Exception) {
            val remaining = dao.getPendingSyncCountOnce()
            if (remaining > 0) scheduleBackgroundPush(context)
            return SyncResult.Error(e.localizedMessage ?: "Sync failed", remaining)
        }
    }

    private suspend fun applyRemoteVehicle(obj: JSONObject) {
        val syncId = obj.optString("sync_id").takeIf { it.isNotBlank() } ?: return
        val remoteUpdatedAt = obj.optLong("updated_at", 0L)
        val remoteDeleted = obj.optBoolean("is_deleted", false)
        val existing = dao.getVehicleBySyncId(syncId)

        if (existing == null) {
            if (remoteDeleted) return
            dao.insertVehicle(
                VehicleEntity(
                    syncId = syncId,
                    name = obj.optString("name", ""),
                    tokenNumber = obj.optString("token_number", ""),
                    note = obj.optString("note", ""),
                    openingCost = obj.optLong("opening_cost", 0L).coerceAtLeast(0L),
                    openingIncome = obj.optLong("opening_income", 0L).coerceAtLeast(0L),
                    startDateEpochDay = obj.optLong("start_date_epoch_day", 0L),
                    isArchived = obj.optBoolean("is_archived", false),
                    createdAtMillis = obj.optLong("created_at_millis", remoteUpdatedAt),
                    updatedAt = remoteUpdatedAt,
                    dirty = false,
                    isDeleted = false
                )
            )
            return
        }

        // Preserve newer unsynced local edits; otherwise accept remote state cleanly
        if (existing.dirty && existing.updatedAt > remoteUpdatedAt) return

        dao.updateVehicleFromRemote(
            syncId = syncId,
            name = obj.optString("name", existing.name),
            tokenNumber = obj.optString("token_number", existing.tokenNumber),
            note = obj.optString("note", existing.note),
            openingCost = obj.optLong("opening_cost", existing.openingCost).coerceAtLeast(0L),
            openingIncome = obj.optLong("opening_income", existing.openingIncome).coerceAtLeast(0L),
            startDateEpochDay = obj.optLong("start_date_epoch_day", existing.startDateEpochDay),
            isArchived = obj.optBoolean("is_archived", existing.isArchived),
            createdAtMillis = obj.optLong("created_at_millis", existing.createdAtMillis),
            updatedAt = remoteUpdatedAt,
            isDeleted = remoteDeleted
        )
    }

    private suspend fun applyRemoteEntry(obj: JSONObject) {
        val vehicleSyncId = obj.optString("vehicle_sync_id").takeIf { it.isNotBlank() } ?: return
        val parent = dao.getVehicleBySyncId(vehicleSyncId) ?: return
        if (parent.isDeleted) return

        val dateEpochDay = obj.optLong("date_epoch_day")
        val remoteCost = obj.optLong("cost", 0L).coerceAtLeast(0L)
        val remoteDue = obj.optLong("due", 0L).coerceAtLeast(0L)
        val remoteIncome = obj.optLong("income", 0L).coerceAtLeast(0L)
        val remoteCostTs = obj.optLong("cost_updated_at", 0L)
        val remoteDueTs = obj.optLong("due_updated_at", 0L)
        val remoteIncomeTs = obj.optLong("income_updated_at", 0L)
        val remoteDeleted = obj.optBoolean("is_deleted", false)

        val existing = dao.getEntryOnce(parent.id, dateEpochDay)
        if (existing == null) {
            if (remoteDeleted || (remoteCost == 0L && remoteDue == 0L && remoteIncome == 0L)) return
            dao.upsertEntry(
                DailyEntryEntity(
                    vehicleId = parent.id,
                    dateEpochDay = dateEpochDay,
                    cost = remoteCost,
                    due = remoteDue,
                    income = remoteIncome,
                    costUpdatedAt = remoteCostTs,
                    dueUpdatedAt = remoteDueTs,
                    incomeUpdatedAt = remoteIncomeTs,
                    dirty = false,
                    isDeleted = false
                )
            )
            return
        }

        // Field-level last-write-wins: Cost, Due, and Income merge independently
        val takeRemoteCost = remoteCostTs > existing.costUpdatedAt ||
            (!existing.dirty && remoteCostTs == existing.costUpdatedAt)
        val takeRemoteDue = remoteDueTs > existing.dueUpdatedAt ||
            (!existing.dirty && remoteDueTs == existing.dueUpdatedAt)
        val takeRemoteIncome = remoteIncomeTs > existing.incomeUpdatedAt ||
            (!existing.dirty && remoteIncomeTs == existing.incomeUpdatedAt)

        val mergedCost = if (takeRemoteCost) remoteCost else existing.cost
        val mergedCostTs = if (takeRemoteCost) remoteCostTs else existing.costUpdatedAt
        val mergedDue = if (takeRemoteDue) remoteDue else existing.due
        val mergedDueTs = if (takeRemoteDue) remoteDueTs else existing.dueUpdatedAt
        val mergedIncome = if (takeRemoteIncome) remoteIncome else existing.income
        val mergedIncomeTs = if (takeRemoteIncome) remoteIncomeTs else existing.incomeUpdatedAt
        val localWonCost = existing.dirty && !takeRemoteCost
        val localWonDue = existing.dirty && !takeRemoteDue
        val localWonIncome = existing.dirty && !takeRemoteIncome
        val mergedDirty = localWonCost || localWonDue || localWonIncome

        if (mergedCost == 0L && mergedDue == 0L && mergedIncome == 0L) {
            if (!mergedDirty) {
                dao.deleteEntry(parent.id, dateEpochDay)
            } else {
                dao.upsertEntry(
                    DailyEntryEntity(
                        vehicleId = parent.id,
                        dateEpochDay = dateEpochDay,
                        cost = 0L,
                        due = 0L,
                        income = 0L,
                        costUpdatedAt = mergedCostTs,
                        dueUpdatedAt = mergedDueTs,
                        incomeUpdatedAt = mergedIncomeTs,
                        dirty = true,
                        isDeleted = true
                    )
                )
            }
        } else {
            dao.upsertEntry(
                DailyEntryEntity(
                    vehicleId = parent.id,
                    dateEpochDay = dateEpochDay,
                    cost = mergedCost,
                    due = mergedDue,
                    income = mergedIncome,
                    costUpdatedAt = mergedCostTs,
                    dueUpdatedAt = mergedDueTs,
                    incomeUpdatedAt = mergedIncomeTs,
                    dirty = mergedDirty,
                    isDeleted = false
                )
            )
        }
    }

    /**
     * Fetches paginated rows ordered by server_updated_at ASC. Returns null only on unrecoverable 401.
     */
    private suspend fun fetchAllPages(
        table: String,
        cursorIso: String?,
        initialJwt: String,
        onRefreshed: (RefreshResult.Ok) -> Unit
    ): List<JSONObject>? {
        val all = ArrayList<JSONObject>()
        var jwt = initialJwt
        var offset = 0
        val encodedCursor = cursorIso?.let { URLEncoder.encode(it, "UTF-8") }

        while (true) {
            val filter = if (encodedCursor != null) "&server_updated_at=gt.$encodedCursor" else ""
            val url = "$dataApiUrl/$table?select=*$filter&order=server_updated_at.asc&limit=$PULL_PAGE_SIZE&offset=$offset"
            val res = apiRequestWithSingleRefresh(
                method = "GET",
                urlString = url,
                jwt = jwt,
                body = null,
                prefer = null,
                onRefreshed = { r ->
                    jwt = r.jwt
                    onRefreshed(r)
                }
            ) ?: return null

            if (res.code !in 200..299) {
                throw IllegalStateException(extractApiError(res.body, res.code))
            }

            val arr = JSONArray(res.body)
            for (i in 0 until arr.length()) {
                all.add(arr.getJSONObject(i))
            }
            if (arr.length() < PULL_PAGE_SIZE) break
            offset += PULL_PAGE_SIZE
        }
        return all
    }

    private suspend fun apiRequestWithSingleRefresh(
        method: String,
        urlString: String,
        jwt: String,
        body: String?,
        prefer: String?,
        onRefreshed: (RefreshResult.Ok) -> Unit
    ): ApiResponse? {
        val first = apiRequest(method, urlString, jwt, body, prefer)
        if (first.code != 401) return first

        val cookie = prefsRepo.getSyncPrefsOnce().sessionCookie ?: return null
        val refresh = authClient.refreshSessionAndJwt(cookie)
        return when (refresh) {
            is RefreshResult.Ok -> {
                prefsRepo.updateJwtAndCookie(refresh.sessionCookie, refresh.jwt, refresh.jwtExpiresAtMillis)
                onRefreshed(refresh)
                val second = apiRequest(method, urlString, refresh.jwt, body, prefer)
                if (second.code == 401) null else second
            }
            is RefreshResult.SessionExpired -> null
            is RefreshResult.Offline -> throw IOException("Offline while refreshing session")
        }
    }

    private suspend fun ensureValidJwt(prefs: SyncSessionPrefs): JwtState {
        val now = System.currentTimeMillis()
        val cachedJwt = prefs.jwt
        val cachedUserId = prefs.userId ?: cachedJwt?.let { NeonAuthClient.extractJwtSub(it) }
        if (!cachedJwt.isNullOrBlank() && !cachedUserId.isNullOrBlank() && prefs.jwtExpiresAtMillis > now + 60_000L) {
            return JwtState.Ready(cachedJwt, cachedUserId)
        }
        val cookie = prefs.sessionCookie ?: return JwtState.SessionExpired
        return when (val refresh = authClient.refreshSessionAndJwt(cookie)) {
            is RefreshResult.Ok -> {
                prefsRepo.updateJwtAndCookie(refresh.sessionCookie, refresh.jwt, refresh.jwtExpiresAtMillis)
                val uid = refresh.userId ?: NeonAuthClient.extractJwtSub(refresh.jwt)
                    ?: return JwtState.Offline
                JwtState.Ready(refresh.jwt, uid)
            }
            is RefreshResult.SessionExpired -> JwtState.SessionExpired
            is RefreshResult.Offline -> JwtState.Offline
        }
    }

    private fun apiRequest(
        method: String,
        urlString: String,
        jwt: String,
        body: String?,
        prefer: String?
    ): ApiResponse {
        val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = TIMEOUT_MS
            readTimeout = TIMEOUT_MS
            setRequestProperty("Authorization", "Bearer $jwt")
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "VehicleLedger/${BuildConfig.VERSION_NAME}")
            if (prefer != null) {
                setRequestProperty("Prefer", prefer)
            }
            if (body != null) {
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
            }
        }
        return try {
            if (body != null) {
                conn.outputStream.use { out ->
                    out.write(body.toByteArray(Charsets.UTF_8))
                    out.flush()
                }
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            ApiResponse(code, text)
        } finally {
            conn.disconnect()
        }
    }

    private fun extractApiError(body: String, code: Int): String {
        val obj = runCatching { JSONObject(body) }.getOrNull()
        val msg = obj?.optString("message")?.takeIf { it.isNotBlank() }
        val apiCode = obj?.optString("code")?.takeIf { it.isNotBlank() }
        return when {
            msg != null && apiCode != null -> "$apiCode: $msg"
            msg != null -> msg
            else -> "HTTP $code"
        }
    }

    private fun parseServerInstant(iso: String): Instant? = runCatching {
        OffsetDateTime.parse(iso).toInstant()
    }.getOrNull()

    companion object {
        private const val TIMEOUT_MS = 15_000
        private const val VEHICLE_BATCH_SIZE = 50
        private const val ENTRY_BATCH_SIZE = 100
        private const val PULL_PAGE_SIZE = 500
        const val JOB_ID = 4401

        fun scheduleBackgroundPush(context: Context) {
            runCatching {
                val scheduler = context.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler ?: return
                val component = ComponentName(context, SyncJobService::class.java)
                val info = JobInfo.Builder(JOB_ID, component)
                    .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                    .setPersisted(true)
                    .setBackoffCriteria(30_000L, JobInfo.BACKOFF_POLICY_EXPONENTIAL)
                    .build()
                scheduler.schedule(info)
            }
        }

        fun cancelBackgroundPush(context: Context) {
            runCatching {
                val scheduler = context.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler ?: return
                scheduler.cancel(JOB_ID)
            }
        }
    }
}
