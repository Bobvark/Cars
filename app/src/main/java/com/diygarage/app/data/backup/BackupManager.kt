package com.diygarage.app.data.backup

import com.diygarage.app.data.local.AppDatabase
import com.diygarage.app.data.local.entity.DiagnosticSnapshotEntity
import com.diygarage.app.data.local.entity.MaintenanceTaskEntity
import com.diygarage.app.data.local.entity.PartsInventoryEntity
import com.diygarage.app.data.local.entity.ServiceLogEntity
import com.diygarage.app.data.local.entity.VehicleEntity
import com.diygarage.app.data.local.entity.VehicleSpecEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
data class GarageBackupBundle(
    val schemaVersion: Int = 1,
    val exportedAt: Long = System.currentTimeMillis(),
    val vehicles: List<VehicleEntity> = emptyList(),
    val specs: List<VehicleSpecEntity> = emptyList(),
    val tasks: List<MaintenanceTaskEntity> = emptyList(),
    val serviceLogs: List<ServiceLogEntity> = emptyList(),
    val diagnosticSnapshots: List<DiagnosticSnapshotEntity> = emptyList(),
    val partsInventory: List<PartsInventoryEntity> = emptyList()
)

@Singleton
class BackupManager @Inject constructor(
    private val database: AppDatabase,
    private val json: Json
) {
    suspend fun exportJson(): String = withContext(Dispatchers.IO) {
        val bundle = GarageBackupBundle(
            vehicles = database.vehicleDao().getAllVehiclesOnce(),
            specs = database.vehicleSpecDao().getAllSpecsOnce(),
            tasks = database.maintenanceTaskDao().getAllTasksOnce(),
            serviceLogs = database.serviceLogDao().getAllLogsOnce(),
            diagnosticSnapshots = database.diagnosticSnapshotDao().getAllSnapshotsOnce(),
            partsInventory = database.partsInventoryDao().getAllInventoryOnce()
        )
        json.encodeToString(bundle)
    }

    suspend fun exportServiceLogsCsv(): String = withContext(Dispatchers.IO) {
        val vehiclesById = database.vehicleDao().getAllVehiclesOnce().associateBy { it.id }
        val logs = database.serviceLogDao().getAllLogsOnce()
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)

        buildString {
            appendLine("LogId,Vehicle,Year,Make,Model,Task,Date,Odometer,PartsCost,Notes")
            for (log in logs) {
                val v = vehiclesById[log.vehicleId]
                val dateStr = sdf.format(Date(log.completedDate))
                appendLine(
                    listOf(
                        log.id.toString(),
                        csvEscape(v?.nickname ?: "Vehicle ${log.vehicleId}"),
                        (v?.year ?: 0).toString(),
                        csvEscape(v?.make.orEmpty()),
                        csvEscape(v?.model.orEmpty()),
                        csvEscape(log.taskTitle),
                        dateStr,
                        log.odometer.toString(),
                        "%.2f".format(Locale.US, log.partsCost),
                        csvEscape(log.notes)
                    ).joinToString(",")
                )
            }
        }
    }

    suspend fun importJson(rawJson: String): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val bundle = json.decodeFromString<GarageBackupBundle>(rawJson)
            for (v in bundle.vehicles) {
                database.vehicleDao().insertVehicle(v)
            }
            for (s in bundle.specs) {
                database.vehicleSpecDao().upsertSpec(s)
            }
            if (bundle.tasks.isNotEmpty()) {
                database.maintenanceTaskDao().insertTasks(bundle.tasks)
            }
            for (l in bundle.serviceLogs) {
                database.serviceLogDao().insertLog(l)
            }
            for (d in bundle.diagnosticSnapshots) {
                database.diagnosticSnapshotDao().insertSnapshot(d)
            }
            if (bundle.partsInventory.isNotEmpty()) {
                database.partsInventoryDao().upsertParts(bundle.partsInventory)
            }
            bundle.vehicles.size
        }
    }

    private fun csvEscape(value: String): String {
        val escaped = value.replace("\"", "\"\"")
        return "\"$escaped\""
    }
}
