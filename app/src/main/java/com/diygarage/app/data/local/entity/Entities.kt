package com.diygarage.app.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

@Serializable
@Entity(tableName = "vehicles")
data class VehicleEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val nickname: String,
    val year: Int,
    val make: String,
    val model: String,
    val engine: String,
    val vin: String = "",
    val licensePlate: String = "",
    val paintCode: String = "",
    val trimCode: String = "",
    val buildDate: String = "",
    val gvwr: String = "",
    val currentOdometer: Int = 0,
    val obdMacAddress: String = "",
    val diyNotes: String = "",
    val isArchived: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Serializable
@Entity(
    tableName = "vehicle_specs",
    foreignKeys = [
        ForeignKey(
            entity = VehicleEntity::class,
            parentColumns = ["id"],
            childColumns = ["vehicleId"],
            onDelete = ForeignKey.CASCADE
        )
    ]
)
data class VehicleSpecEntity(
    @PrimaryKey
    val vehicleId: Long,
    val oilWeight: String = "",
    val oilCapacityQuarts: String = "",
    val oilFilterPart: String = "",
    val drainPlugWasherPart: String = "",
    val drainPlugSizeMm: String = "",
    val drainPlugTorqueFtLbs: String = "",
    val wiperDriverInches: String = "",
    val wiperPassengerInches: String = "",
    val wiperRearInches: String = "",
    val wiperConnectorType: String = "",
    val engineAirFilterPart: String = "",
    val cabinAirFilterPart: String = "",
    val cabinFilterLocationNote: String = "",
    val brakeFluidType: String = "",
    val coolantType: String = "",
    val tireSizeAndPsi: String = "",
    val lastFetchedAt: Long = System.currentTimeMillis()
)

@Serializable
enum class MaintenanceTaskType {
    OIL_CHANGE,
    BRAKE_FLUID,
    WIPERS,
    ENGINE_AIR_FILTER,
    CABIN_AIR_FILTER,
    TIRE_ROTATION,
    COOLANT,
    CUSTOM
}

@Serializable
@Entity(
    tableName = "maintenance_tasks",
    foreignKeys = [
        ForeignKey(
            entity = VehicleEntity::class,
            parentColumns = ["id"],
            childColumns = ["vehicleId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("vehicleId")]
)
data class MaintenanceTaskEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val vehicleId: Long,
    val title: String,
    val taskType: String = MaintenanceTaskType.CUSTOM.name,
    val intervalMiles: Int? = null,
    val intervalDays: Int? = null,
    val lastCompletedOdometer: Int? = null,
    val lastCompletedDate: Long? = null,
    val customAlarmEpochMillis: Long? = null,
    val toolsNeeded: String = "",
    val torqueSpecs: String = "",
    val quickNotes: String = "",
    val consumablePartNumber: String? = null,
    val consumableQuantityUsed: Int = 1,
    val nextcloudUid: String? = null,
    val snoozedUntilEpochMillis: Long? = null
)

@Serializable
@Entity(
    tableName = "service_logs",
    foreignKeys = [
        ForeignKey(
            entity = VehicleEntity::class,
            parentColumns = ["id"],
            childColumns = ["vehicleId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("vehicleId")]
)
data class ServiceLogEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val vehicleId: Long,
    val taskId: Long? = null,
    val taskTitle: String,
    val completedDate: Long = System.currentTimeMillis(),
    val odometer: Int,
    val partsCost: Double = 0.0,
    val notes: String = "",
    val photoUri: String? = null
)

@Serializable
@Entity(
    tableName = "diagnostic_snapshots",
    foreignKeys = [
        ForeignKey(
            entity = VehicleEntity::class,
            parentColumns = ["id"],
            childColumns = ["vehicleId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("vehicleId")]
)
data class DiagnosticSnapshotEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val vehicleId: Long,
    val timestamp: Long = System.currentTimeMillis(),
    val storedCodes: String = "",
    val pendingCodes: String = "",
    val rpm: Int? = null,
    val coolantTempC: Int? = null,
    val speedKmh: Int? = null,
    val shortTermFuelTrimPct: Double? = null,
    val longTermFuelTrimPct: Double? = null,
    val batteryVoltage: Double? = null,
    val imReadinessReady: Boolean? = null,
    val imReadinessSummary: String = "",
    val aiDiagnosisSummary: String? = null,
    val aiRecommendedParts: String? = null,
    val wasCleared: Boolean = false
)

@Serializable
@Entity(tableName = "parts_inventory")
data class PartsInventoryEntity(
    @PrimaryKey
    val partNumber: String,
    val name: String,
    val category: String,
    val quantity: Int,
    val lowStockThreshold: Int = 1,
    val unitCost: Double = 0.0,
    val notes: String = ""
)
