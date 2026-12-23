package com.diygarage.app.domain

import com.diygarage.app.data.local.entity.MaintenanceTaskEntity
import com.diygarage.app.data.local.entity.MaintenanceTaskType
import com.diygarage.app.data.local.entity.VehicleEntity
import com.diygarage.app.data.local.entity.VehicleSpecEntity
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.concurrent.TimeUnit

object AmazonLinkBuilder {
    fun searchByPartNumber(partNumber: String): String {
        val encoded = URLEncoder.encode(partNumber.trim(), StandardCharsets.UTF_8.toString())
        return "https://www.amazon.com/s?k=$encoded"
    }

    fun searchByVehicleAndPart(
        year: Int,
        make: String,
        model: String,
        partName: String
    ): String {
        val query = "$year $make $model $partName".trim()
        val encoded = URLEncoder.encode(query, StandardCharsets.UTF_8.toString())
        return "https://www.amazon.com/s?k=$encoded"
    }
}

object NhtsaLinks {
    fun recallCheckUrl(vin: String): String {
        val cleanVin = vin.trim().uppercase()
        return if (cleanVin.isNotBlank()) {
            "https://www.nhtsa.gov/recalls?vin=$cleanVin"
        } else {
            "https://www.nhtsa.gov/recalls"
        }
    }
}

enum class TaskUrgency {
    OVERDUE,
    DUE_SOON,
    OK
}

data class TaskDueStatus(
    val urgency: TaskUrgency,
    val milesRemaining: Int?,
    val daysRemaining: Int?,
    val dueDateMillis: Long?,
    val summaryText: String
)

object MaintenanceCalculator {
    const val DUE_SOON_MILES = 500
    const val DUE_SOON_DAYS = 14

    fun computeDueStatus(
        task: MaintenanceTaskEntity,
        currentOdometer: Int,
        nowMillis: Long = System.currentTimeMillis()
    ): TaskDueStatus {
        val milesRemaining = if (task.intervalMiles != null && task.lastCompletedOdometer != null) {
            (task.lastCompletedOdometer + task.intervalMiles) - currentOdometer
        } else null

        val dueDateMillis = if (task.intervalDays != null && task.lastCompletedDate != null) {
            task.lastCompletedDate + TimeUnit.DAYS.toMillis(task.intervalDays.toLong())
        } else null

        val daysRemaining = dueDateMillis?.let { due ->
            val diff = due - nowMillis
            TimeUnit.MILLISECONDS.toDays(diff).toInt()
        }

        val isOverdue = (milesRemaining != null && milesRemaining <= 0) ||
            (daysRemaining != null && daysRemaining <= 0)

        val isDueSoon = !isOverdue && (
            (milesRemaining != null && milesRemaining <= DUE_SOON_MILES) ||
                (daysRemaining != null && daysRemaining <= DUE_SOON_DAYS)
            )

        val urgency = when {
            isOverdue -> TaskUrgency.OVERDUE
            isDueSoon -> TaskUrgency.DUE_SOON
            else -> TaskUrgency.OK
        }

        val parts = mutableListOf<String>()
        if (milesRemaining != null) {
            if (milesRemaining <= 0) parts.add("${-milesRemaining} mi overdue")
            else parts.add("$milesRemaining mi left")
        }
        if (daysRemaining != null) {
            if (daysRemaining <= 0) parts.add("${-daysRemaining}d overdue")
            else parts.add("${daysRemaining}d left")
        }
        val summary = if (parts.isEmpty()) "No interval set" else parts.joinToString(" • ")

        return TaskDueStatus(
            urgency = urgency,
            milesRemaining = milesRemaining,
            daysRemaining = daysRemaining,
            dueDateMillis = dueDateMillis,
            summaryText = summary
        )
    }

    fun resolveTaskPartsAndSpecs(
        task: MaintenanceTaskEntity,
        vehicle: VehicleEntity,
        spec: VehicleSpecEntity?
    ): List<Pair<String, String>> {
        if (spec == null) return emptyList()
        return when (runCatching { MaintenanceTaskType.valueOf(task.taskType) }.getOrDefault(MaintenanceTaskType.CUSTOM)) {
            MaintenanceTaskType.OIL_CHANGE -> listOfNotNull(
                spec.oilWeight.takeIf { it.isNotBlank() }?.let { "Oil" to "$it (${spec.oilCapacityQuarts})" },
                spec.oilFilterPart.takeIf { it.isNotBlank() }?.let { "Oil Filter" to it },
                spec.drainPlugWasherPart.takeIf { it.isNotBlank() }?.let { "Crush Washer" to "$it (${spec.drainPlugSizeMm}, ${spec.drainPlugTorqueFtLbs})" }
            )
            MaintenanceTaskType.BRAKE_FLUID -> listOfNotNull(
                spec.brakeFluidType.takeIf { it.isNotBlank() }?.let { "Brake Fluid" to it }
            )
            MaintenanceTaskType.WIPERS -> listOfNotNull(
                spec.wiperDriverInches.takeIf { it.isNotBlank() }?.let { "Driver Wiper" to "${spec.wiperDriverInches} (${spec.wiperConnectorType})" },
                spec.wiperPassengerInches.takeIf { it.isNotBlank() }?.let { "Passenger Wiper" to "${spec.wiperPassengerInches} (${spec.wiperConnectorType})" },
                spec.wiperRearInches.takeIf { it.isNotBlank() }?.let { "Rear Wiper" to it }
            )
            MaintenanceTaskType.ENGINE_AIR_FILTER -> listOfNotNull(
                spec.engineAirFilterPart.takeIf { it.isNotBlank() }?.let { "Engine Air Filter" to it }
            )
            MaintenanceTaskType.CABIN_AIR_FILTER -> listOfNotNull(
                spec.cabinAirFilterPart.takeIf { it.isNotBlank() }?.let { "Cabin Air Filter" to it },
                spec.cabinFilterLocationNote.takeIf { it.isNotBlank() }?.let { "Location" to it }
            )
            MaintenanceTaskType.TIRE_ROTATION -> listOfNotNull(
                spec.tireSizeAndPsi.takeIf { it.isNotBlank() }?.let { "Tire & PSI" to it }
            )
            MaintenanceTaskType.COOLANT -> listOfNotNull(
                spec.coolantType.takeIf { it.isNotBlank() }?.let { "Coolant" to it }
            )
            MaintenanceTaskType.CUSTOM -> emptyList()
        }
    }

    fun primaryAmazonSearchUrl(
        task: MaintenanceTaskEntity,
        vehicle: VehicleEntity,
        spec: VehicleSpecEntity?
    ): String {
        val partNumber = task.consumablePartNumber?.takeIf { it.isNotBlank() } ?: when (
            runCatching { MaintenanceTaskType.valueOf(task.taskType) }.getOrDefault(MaintenanceTaskType.CUSTOM)
        ) {
            MaintenanceTaskType.OIL_CHANGE -> spec?.oilFilterPart
            MaintenanceTaskType.ENGINE_AIR_FILTER -> spec?.engineAirFilterPart
            MaintenanceTaskType.CABIN_AIR_FILTER -> spec?.cabinAirFilterPart
            else -> null
        }
        return if (!partNumber.isNullOrBlank()) {
            AmazonLinkBuilder.searchByPartNumber(partNumber)
        } else {
            AmazonLinkBuilder.searchByVehicleAndPart(vehicle.year, vehicle.make, vehicle.model, task.title)
        }
    }
}
