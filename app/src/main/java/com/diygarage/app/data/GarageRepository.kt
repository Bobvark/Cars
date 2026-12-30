package com.diygarage.app.data

import com.diygarage.app.data.backup.BackupManager
import com.diygarage.app.data.local.DatabaseSeeder
import com.diygarage.app.data.local.DtcDictionary
import com.diygarage.app.data.local.DtcEntry
import com.diygarage.app.data.local.dao.DiagnosticSnapshotDao
import com.diygarage.app.data.local.dao.MaintenanceTaskDao
import com.diygarage.app.data.local.dao.PartsInventoryDao
import com.diygarage.app.data.local.dao.ServiceLogDao
import com.diygarage.app.data.local.dao.VehicleDao
import com.diygarage.app.data.local.dao.VehicleSpecDao
import com.diygarage.app.data.local.entity.DiagnosticSnapshotEntity
import com.diygarage.app.data.local.entity.MaintenanceTaskEntity
import com.diygarage.app.data.local.entity.PartsInventoryEntity
import com.diygarage.app.data.local.entity.ServiceLogEntity
import com.diygarage.app.data.local.entity.VehicleEntity
import com.diygarage.app.data.local.entity.VehicleSpecEntity
import com.diygarage.app.data.remote.ChatTurn
import com.diygarage.app.data.remote.DoorJambScanResult
import com.diygarage.app.data.remote.FetchedVehicleSpecs
import com.diygarage.app.data.remote.LicensePlateScanResult
import com.diygarage.app.data.remote.GeminiApiClient
import com.diygarage.app.data.remote.GeminiDiagnosisResult
import com.diygarage.app.data.remote.NextcloudCalDavClient
import com.diygarage.app.data.remote.NhtsaVinClient
import com.diygarage.app.data.remote.ServerSyncClient
import com.diygarage.app.data.remote.VinDecodeResult
import com.diygarage.app.domain.MaintenanceCalculator
import com.diygarage.app.notifications.NotificationHelper
import kotlinx.coroutines.flow.Flow
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class GarageRepository @Inject constructor(
    private val vehicleDao: VehicleDao,
    private val specDao: VehicleSpecDao,
    private val taskDao: MaintenanceTaskDao,
    private val serviceLogDao: ServiceLogDao,
    private val diagnosticDao: DiagnosticSnapshotDao,
    private val inventoryDao: PartsInventoryDao,
    private val seeder: DatabaseSeeder,
    private val nhtsaVinClient: NhtsaVinClient,
    private val geminiApiClient: GeminiApiClient,
    private val nextcloudCalDavClient: NextcloudCalDavClient,
    private val dtcDictionary: DtcDictionary,
    private val backupManager: BackupManager,
    private val serverSyncClient: ServerSyncClient,
    private val notificationHelper: NotificationHelper
) {
    suspend fun ensureSeeded() = seeder.seedIfEmpty()

    fun observeActiveVehicles(): Flow<List<VehicleEntity>> = vehicleDao.observeActiveVehicles()
    fun observeAllVehicles(): Flow<List<VehicleEntity>> = vehicleDao.observeAllVehicles()
    fun observeVehicle(id: Long): Flow<VehicleEntity?> = vehicleDao.observeVehicle(id)
    fun observeSpec(vehicleId: Long): Flow<VehicleSpecEntity?> = specDao.observeSpec(vehicleId)
    fun observeTasks(vehicleId: Long): Flow<List<MaintenanceTaskEntity>> = taskDao.observeTasksForVehicle(vehicleId)
    fun observeAllTasks(): Flow<List<MaintenanceTaskEntity>> = taskDao.observeAllTasks()
    fun observeServiceLogs(vehicleId: Long): Flow<List<ServiceLogEntity>> = serviceLogDao.observeLogsForVehicle(vehicleId)
    fun observeAllServiceLogs(): Flow<List<ServiceLogEntity>> = serviceLogDao.observeAllLogs()
    fun observeDiagnostics(vehicleId: Long): Flow<List<DiagnosticSnapshotEntity>> = diagnosticDao.observeSnapshotsForVehicle(vehicleId)
    fun observeInventory(): Flow<List<PartsInventoryEntity>> = inventoryDao.observeInventory()

    suspend fun getVehicleById(id: Long): VehicleEntity? = vehicleDao.getVehicleById(id)
    suspend fun getVehicleByMac(mac: String): VehicleEntity? = vehicleDao.getVehicleByMac(mac)
    suspend fun getVehicleByVin(vin: String): VehicleEntity? = vehicleDao.getVehicleByVin(vin)
    suspend fun getSpecOnce(vehicleId: Long): VehicleSpecEntity? = specDao.getSpecOnce(vehicleId)

    suspend fun createVehicleWithDefaults(
        vehicle: VehicleEntity,
        initialSpecs: VehicleSpecEntity? = null
    ): Long {
        val id = vehicleDao.insertVehicle(vehicle)
        if (initialSpecs != null) {
            specDao.upsertSpec(initialSpecs.copy(vehicleId = id, lastFetchedAt = System.currentTimeMillis()))
        } else {
            specDao.upsertSpec(VehicleSpecEntity(vehicleId = id, lastFetchedAt = System.currentTimeMillis()))
        }
        val filterPart = initialSpecs?.oilFilterPart?.takeIf { it.isNotBlank() } ?: ""
        taskDao.insertTasks(seeder.defaultTasksForVehicle(id, vehicle.currentOdometer, filterPart))
        return id
    }

    suspend fun updateVehicle(vehicle: VehicleEntity) {
        vehicleDao.updateVehicle(vehicle.copy(updatedAt = System.currentTimeMillis()))
    }

    suspend fun updateOdometer(vehicleId: Long, odometer: Int) {
        vehicleDao.updateOdometer(vehicleId, odometer)
    }

    suspend fun setArchived(vehicleId: Long, archived: Boolean) {
        vehicleDao.setArchived(vehicleId, archived)
    }

    suspend fun deleteVehicle(vehicle: VehicleEntity) {
        vehicleDao.deleteVehicle(vehicle)
    }

    suspend fun saveSpecs(spec: VehicleSpecEntity) {
        specDao.upsertSpec(spec.copy(lastFetchedAt = System.currentTimeMillis()))
    }

    suspend fun insertOrUpdateTask(task: MaintenanceTaskEntity): Long = taskDao.insertTask(task)
    suspend fun deleteTask(task: MaintenanceTaskEntity) = taskDao.deleteTask(task)

    suspend fun completeMaintenanceTask(
        task: MaintenanceTaskEntity,
        odometer: Int,
        partsCost: Double,
        notes: String,
        photoUri: String?,
        markNextcloudComplete: Boolean = false
    ) {
        val now = System.currentTimeMillis()
        taskDao.updateTask(
            task.copy(
                lastCompletedDate = now,
                lastCompletedOdometer = odometer,
                snoozedUntilEpochMillis = null
            )
        )
        serviceLogDao.insertLog(
            ServiceLogEntity(
                vehicleId = task.vehicleId,
                taskId = task.id,
                taskTitle = task.title,
                completedDate = now,
                odometer = odometer,
                partsCost = partsCost,
                notes = notes,
                photoUri = photoUri
            )
        )
        val vehicle = vehicleDao.getVehicleById(task.vehicleId)
        if (vehicle != null && odometer > vehicle.currentOdometer) {
            vehicleDao.updateOdometer(vehicle.id, odometer)
        }
        task.consumablePartNumber?.takeIf { it.isNotBlank() }?.let { partNum ->
            inventoryDao.decrementQuantity(partNum, task.consumableQuantityUsed)
            val updated = inventoryDao.getPartByNumber(partNum)
            if (updated != null && updated.quantity <= updated.lowStockThreshold) {
                notificationHelper.showLowInventoryAlert(updated.partNumber, updated.name, updated.quantity)
            }
        }
        if (markNextcloudComplete && vehicle != null) {
            val spec = specDao.getSpecOnce(vehicle.id)
            nextcloudCalDavClient.upsertTaskTodo(
                task = task,
                vehicle = vehicle,
                spec = spec,
                dueDateMillis = now,
                completed = true
            )
        }
    }

    suspend fun saveDiagnosticSnapshot(snapshot: DiagnosticSnapshotEntity): Long {
        return diagnosticDao.insertSnapshot(snapshot)
    }

    suspend fun updateDiagnosticSnapshot(snapshot: DiagnosticSnapshotEntity) {
        diagnosticDao.updateSnapshot(snapshot)
    }

    suspend fun upsertInventoryPart(part: PartsInventoryEntity) {
        inventoryDao.upsertPart(part)
        if (part.quantity <= part.lowStockThreshold) {
            notificationHelper.showLowInventoryAlert(part.partNumber, part.name, part.quantity)
        }
    }

    suspend fun deleteInventoryPart(part: PartsInventoryEntity) {
        inventoryDao.deletePart(part)
    }

    fun lookupDtc(code: String): DtcEntry = dtcDictionary.lookup(code)

    suspend fun decodeVin(vin: String): Result<VinDecodeResult> = nhtsaVinClient.decodeVin(vin)

    suspend fun fetchSpecsFromGemini(
        year: Int,
        make: String,
        model: String,
        engine: String
    ): Result<FetchedVehicleSpecs> = geminiApiClient.fetchVehicleSpecs(year, make, model, engine)

    suspend fun scanDoorJambPhoto(
        imageBytes: ByteArray,
        mimeType: String = "image/jpeg"
    ): Result<DoorJambScanResult> = geminiApiClient.parseDoorJambPhoto(imageBytes, mimeType)

    suspend fun scanLicensePlatePhoto(
        imageBytes: ByteArray,
        mimeType: String = "image/jpeg"
    ): Result<LicensePlateScanResult> = geminiApiClient.parseLicensePlatePhoto(imageBytes, mimeType)

    suspend fun diagnoseWithGemini(
        vehicle: VehicleEntity,
        codes: List<String>,
        snapshot: DiagnosticSnapshotEntity?,
        userNote: String
    ): Result<GeminiDiagnosisResult> {
        val pairs = codes.map { c ->
            val entry = dtcDictionary.lookup(c)
            c to "${entry.title} — ${entry.description}"
        }
        return geminiApiClient.diagnoseDtc(vehicle, pairs, snapshot, userNote)
    }

    suspend fun followUpGeminiChat(
        vehicle: VehicleEntity,
        contextSummary: String,
        history: List<ChatTurn>,
        question: String
    ): Result<String> = geminiApiClient.followUpChat(vehicle, contextSummary, history, question)

    suspend fun testNextcloudConnection(url: String, user: String, pass: String): Result<String> =
        nextcloudCalDavClient.testConnection(url, user, pass)

    suspend fun syncTaskToNextcloud(task: MaintenanceTaskEntity, vehicle: VehicleEntity): Result<String> {
        val spec = specDao.getSpecOnce(vehicle.id)
        val status = MaintenanceCalculator.computeDueStatus(task, vehicle.currentOdometer)
        val dueMillis = status.dueDateMillis ?: (System.currentTimeMillis() + TimeUnit.DAYS.toMillis(7))
        val res = nextcloudCalDavClient.upsertTaskTodo(
            task = task,
            vehicle = vehicle,
            spec = spec,
            dueDateMillis = dueMillis,
            completed = false
        )
        res.onSuccess { uid ->
            if (task.nextcloudUid != uid) {
                taskDao.updateTask(task.copy(nextcloudUid = uid))
            }
        }
        return res
    }

    suspend fun exportBackupJson(): String = backupManager.exportJson()
    suspend fun exportBackupCsv(): String = backupManager.exportServiceLogsCsv()
    suspend fun importBackupJson(rawJson: String): Result<Int> = backupManager.importJson(rawJson)

    suspend fun testServerSyncConnection(url: String, token: String): Result<String> =
        serverSyncClient.testConnection(url, token)

    suspend fun syncWithServer(): Result<Int> {
        val localJson = backupManager.exportJson()
        val res = serverSyncClient.syncBundle(localJson)
        return res.fold(
            onSuccess = { mergedJson -> backupManager.importJson(mergedJson) },
            onFailure = { Result.failure(it) }
        )
    }
}
