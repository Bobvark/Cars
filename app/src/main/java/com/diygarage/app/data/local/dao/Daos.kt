package com.diygarage.app.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.diygarage.app.data.local.entity.DiagnosticSnapshotEntity
import com.diygarage.app.data.local.entity.MaintenanceTaskEntity
import com.diygarage.app.data.local.entity.PartsInventoryEntity
import com.diygarage.app.data.local.entity.ServiceLogEntity
import com.diygarage.app.data.local.entity.VehicleEntity
import com.diygarage.app.data.local.entity.VehicleSpecEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface VehicleDao {
    @Query("SELECT * FROM vehicles WHERE isArchived = 0 ORDER BY id ASC")
    fun observeActiveVehicles(): Flow<List<VehicleEntity>>

    @Query("SELECT * FROM vehicles ORDER BY isArchived ASC, id ASC")
    fun observeAllVehicles(): Flow<List<VehicleEntity>>

    @Query("SELECT * FROM vehicles ORDER BY id ASC")
    suspend fun getAllVehiclesOnce(): List<VehicleEntity>

    @Query("SELECT * FROM vehicles WHERE id = :id")
    fun observeVehicle(id: Long): Flow<VehicleEntity?>

    @Query("SELECT * FROM vehicles WHERE id = :id")
    suspend fun getVehicleById(id: Long): VehicleEntity?

    @Query("SELECT * FROM vehicles WHERE UPPER(obdMacAddress) = UPPER(:macAddress) LIMIT 1")
    suspend fun getVehicleByMac(macAddress: String): VehicleEntity?

    @Query("SELECT * FROM vehicles WHERE UPPER(vin) = UPPER(:vin) LIMIT 1")
    suspend fun getVehicleByVin(vin: String): VehicleEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertVehicle(vehicle: VehicleEntity): Long

    @Update
    suspend fun updateVehicle(vehicle: VehicleEntity)

    @Delete
    suspend fun deleteVehicle(vehicle: VehicleEntity)

    @Query("UPDATE vehicles SET currentOdometer = :odometer, updatedAt = :updatedAt WHERE id = :vehicleId")
    suspend fun updateOdometer(vehicleId: Long, odometer: Int, updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE vehicles SET isArchived = :archived, updatedAt = :updatedAt WHERE id = :vehicleId")
    suspend fun setArchived(vehicleId: Long, archived: Boolean, updatedAt: Long = System.currentTimeMillis())
}

@Dao
interface VehicleSpecDao {
    @Query("SELECT * FROM vehicle_specs WHERE vehicleId = :vehicleId")
    fun observeSpec(vehicleId: Long): Flow<VehicleSpecEntity?>

    @Query("SELECT * FROM vehicle_specs WHERE vehicleId = :vehicleId")
    suspend fun getSpecOnce(vehicleId: Long): VehicleSpecEntity?

    @Query("SELECT * FROM vehicle_specs")
    suspend fun getAllSpecsOnce(): List<VehicleSpecEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSpec(spec: VehicleSpecEntity)
}

@Dao
interface MaintenanceTaskDao {
    @Query("SELECT * FROM maintenance_tasks WHERE vehicleId = :vehicleId ORDER BY id ASC")
    fun observeTasksForVehicle(vehicleId: Long): Flow<List<MaintenanceTaskEntity>>

    @Query("SELECT * FROM maintenance_tasks ORDER BY id ASC")
    fun observeAllTasks(): Flow<List<MaintenanceTaskEntity>>

    @Query("SELECT * FROM maintenance_tasks ORDER BY id ASC")
    suspend fun getAllTasksOnce(): List<MaintenanceTaskEntity>

    @Query("SELECT * FROM maintenance_tasks WHERE id = :taskId")
    suspend fun getTaskById(taskId: Long): MaintenanceTaskEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTask(task: MaintenanceTaskEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTasks(tasks: List<MaintenanceTaskEntity>)

    @Update
    suspend fun updateTask(task: MaintenanceTaskEntity)

    @Delete
    suspend fun deleteTask(task: MaintenanceTaskEntity)
}

@Dao
interface ServiceLogDao {
    @Query("SELECT * FROM service_logs WHERE vehicleId = :vehicleId ORDER BY completedDate DESC")
    fun observeLogsForVehicle(vehicleId: Long): Flow<List<ServiceLogEntity>>

    @Query("SELECT * FROM service_logs ORDER BY completedDate DESC")
    fun observeAllLogs(): Flow<List<ServiceLogEntity>>

    @Query("SELECT * FROM service_logs ORDER BY completedDate DESC")
    suspend fun getAllLogsOnce(): List<ServiceLogEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLog(log: ServiceLogEntity): Long

    @Delete
    suspend fun deleteLog(log: ServiceLogEntity)
}

@Dao
interface DiagnosticSnapshotDao {
    @Query("SELECT * FROM diagnostic_snapshots WHERE vehicleId = :vehicleId ORDER BY timestamp DESC")
    fun observeSnapshotsForVehicle(vehicleId: Long): Flow<List<DiagnosticSnapshotEntity>>

    @Query("SELECT * FROM diagnostic_snapshots ORDER BY timestamp DESC")
    suspend fun getAllSnapshotsOnce(): List<DiagnosticSnapshotEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSnapshot(snapshot: DiagnosticSnapshotEntity): Long

    @Update
    suspend fun updateSnapshot(snapshot: DiagnosticSnapshotEntity)
}

@Dao
interface PartsInventoryDao {
    @Query("SELECT * FROM parts_inventory ORDER BY category ASC, name ASC")
    fun observeInventory(): Flow<List<PartsInventoryEntity>>

    @Query("SELECT * FROM parts_inventory ORDER BY category ASC, name ASC")
    suspend fun getAllInventoryOnce(): List<PartsInventoryEntity>

    @Query("SELECT * FROM parts_inventory WHERE partNumber = :partNumber")
    suspend fun getPartByNumber(partNumber: String): PartsInventoryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPart(part: PartsInventoryEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertParts(parts: List<PartsInventoryEntity>)

    @Delete
    suspend fun deletePart(part: PartsInventoryEntity)

    @Query("UPDATE parts_inventory SET quantity = MAX(0, quantity - :amount) WHERE partNumber = :partNumber")
    suspend fun decrementQuantity(partNumber: String, amount: Int)
}
