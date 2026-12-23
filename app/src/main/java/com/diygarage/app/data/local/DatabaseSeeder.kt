package com.diygarage.app.data.local

import com.diygarage.app.data.local.entity.MaintenanceTaskEntity
import com.diygarage.app.data.local.entity.MaintenanceTaskType
import com.diygarage.app.data.local.entity.PartsInventoryEntity
import com.diygarage.app.data.local.entity.VehicleEntity
import com.diygarage.app.data.local.entity.VehicleSpecEntity
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DatabaseSeeder @Inject constructor(
    private val database: AppDatabase
) {
    suspend fun seedIfEmpty() {
        val vehicleDao = database.vehicleDao()
        if (vehicleDao.getAllVehiclesOnce().isNotEmpty()) return

        val specDao = database.vehicleSpecDao()
        val taskDao = database.maintenanceTaskDao()
        val inventoryDao = database.partsInventoryDao()

        val now = System.currentTimeMillis()

        // 1. Nissan Altima (2014-2018)
        val altimaId = vehicleDao.insertVehicle(
            VehicleEntity(
                nickname = "Altima",
                year = 2016,
                make = "Nissan",
                model = "Altima",
                engine = "2.5L QR25DE I4",
                currentOdometer = 85000,
                diyNotes = "2014-2018 Nissan Altima. Uses Castrol EDGE 0W-20 & OEM filter 15208-9E01A."
            )
        )
        specDao.upsertSpec(
            VehicleSpecEntity(
                vehicleId = altimaId,
                oilWeight = "Castrol EDGE 0W-20",
                oilCapacityQuarts = "4.9 qt",
                oilFilterPart = "15208-9E01A",
                drainPlugWasherPart = "11026-01M02",
                drainPlugSizeMm = "14mm",
                drainPlugTorqueFtLbs = "25 ft-lbs",
                wiperDriverInches = "28\"",
                wiperPassengerInches = "16\"",
                wiperRearInches = "",
                wiperConnectorType = "J-Hook",
                engineAirFilterPart = "16546-3TA0A",
                cabinAirFilterPart = "27277-3JC1A",
                cabinFilterLocationNote = "Behind lower glove box / passenger footwell side panel",
                brakeFluidType = "DOT 3",
                coolantType = "Nissan Long Life Blue (50/50)",
                tireSizeAndPsi = "215/60R16 — 32 PSI",
                lastFetchedAt = now
            )
        )
        taskDao.insertTasks(defaultTasksForVehicle(altimaId, 85000, "15208-9E01A"))

        // 2. Nissan Frontier (2014-2018)
        val frontierId = vehicleDao.insertVehicle(
            VehicleEntity(
                nickname = "Frontier",
                year = 2016,
                make = "Nissan",
                model = "Frontier",
                engine = "4.0L VQ40DE V6",
                currentOdometer = 92000,
                diyNotes = "2014-2018 Nissan Frontier. Uses Castrol EDGE 5W-30 & OEM filter 15208-9E01A."
            )
        )
        specDao.upsertSpec(
            VehicleSpecEntity(
                vehicleId = frontierId,
                oilWeight = "Castrol EDGE 5W-30",
                oilCapacityQuarts = "5.4 qt",
                oilFilterPart = "15208-9E01A",
                drainPlugWasherPart = "11026-01M02",
                drainPlugSizeMm = "14mm",
                drainPlugTorqueFtLbs = "25 ft-lbs",
                wiperDriverInches = "24\"",
                wiperPassengerInches = "16\"",
                wiperRearInches = "",
                wiperConnectorType = "J-Hook",
                engineAirFilterPart = "16546-EA000",
                cabinAirFilterPart = "27274-EA000",
                cabinFilterLocationNote = "Behind glove box (2-piece filter)",
                brakeFluidType = "DOT 3",
                coolantType = "Nissan Long Life Blue (50/50)",
                tireSizeAndPsi = "265/70R16 — 35 PSI",
                lastFetchedAt = now
            )
        )
        taskDao.insertTasks(defaultTasksForVehicle(frontierId, 92000, "15208-9E01A"))

        // 3. Nissan Versa #1 (2014-2018)
        val versa1Id = vehicleDao.insertVehicle(
            VehicleEntity(
                nickname = "Versa #1",
                year = 2016,
                make = "Nissan",
                model = "Versa",
                engine = "1.6L HR16DE I4",
                currentOdometer = 78000,
                diyNotes = "2014-2018 Nissan Versa #1. Uses Castrol EDGE 5W-30 & OEM filter 15208-9E01A."
            )
        )
        specDao.upsertSpec(
            VehicleSpecEntity(
                vehicleId = versa1Id,
                oilWeight = "Castrol EDGE 5W-30",
                oilCapacityQuarts = "4.3 qt",
                oilFilterPart = "15208-9E01A",
                drainPlugWasherPart = "11026-01M02",
                drainPlugSizeMm = "14mm",
                drainPlugTorqueFtLbs = "25 ft-lbs",
                wiperDriverInches = "26\"",
                wiperPassengerInches = "14\"",
                wiperRearInches = "",
                wiperConnectorType = "J-Hook",
                engineAirFilterPart = "16546-1HK0A",
                cabinAirFilterPart = "27278-1KK0A",
                cabinFilterLocationNote = "Lower center console, passenger side footwell",
                brakeFluidType = "DOT 3",
                coolantType = "Nissan Long Life Blue (50/50)",
                tireSizeAndPsi = "185/65R15 — 33 PSI",
                lastFetchedAt = now
            )
        )
        taskDao.insertTasks(defaultTasksForVehicle(versa1Id, 78000, "15208-9E01A"))

        // 4. Nissan Versa #2 (2014-2018)
        val versa2Id = vehicleDao.insertVehicle(
            VehicleEntity(
                nickname = "Versa #2",
                year = 2016,
                make = "Nissan",
                model = "Versa",
                engine = "1.6L HR16DE I4",
                currentOdometer = 74000,
                diyNotes = "2014-2018 Nissan Versa #2. Uses Castrol EDGE 5W-30 & OEM filter 15208-9E01A."
            )
        )
        specDao.upsertSpec(
            VehicleSpecEntity(
                vehicleId = versa2Id,
                oilWeight = "Castrol EDGE 5W-30",
                oilCapacityQuarts = "4.3 qt",
                oilFilterPart = "15208-9E01A",
                drainPlugWasherPart = "11026-01M02",
                drainPlugSizeMm = "14mm",
                drainPlugTorqueFtLbs = "25 ft-lbs",
                wiperDriverInches = "26\"",
                wiperPassengerInches = "14\"",
                wiperRearInches = "",
                wiperConnectorType = "J-Hook",
                engineAirFilterPart = "16546-1HK0A",
                cabinAirFilterPart = "27278-1KK0A",
                cabinFilterLocationNote = "Lower center console, passenger side footwell",
                brakeFluidType = "DOT 3",
                coolantType = "Nissan Long Life Blue (50/50)",
                tireSizeAndPsi = "185/65R15 — 33 PSI",
                lastFetchedAt = now
            )
        )
        taskDao.insertTasks(defaultTasksForVehicle(versa2Id, 74000, "15208-9E01A"))

        // Pre-seed shared Garage Inventory ("Parts Shelf")
        inventoryDao.upsertParts(
            listOf(
                PartsInventoryEntity(
                    partNumber = "15208-9E01A",
                    name = "Nissan OEM Oil Filter",
                    category = "Oil Filter",
                    quantity = 4,
                    lowStockThreshold = 1,
                    unitCost = 8.50,
                    notes = "Fits Altima, Frontier, Versa #1, Versa #2"
                ),
                PartsInventoryEntity(
                    partNumber = "11026-01M02",
                    name = "Nissan Oil Drain Plug Crush Washer (14mm)",
                    category = "Crush Washer",
                    quantity = 8,
                    lowStockThreshold = 1,
                    unitCost = 1.25,
                    notes = "Replace at every oil change"
                )
            )
        )
    }

    fun defaultTasksForVehicle(
        vehicleId: Long,
        currentOdometer: Int,
        oilFilterPart: String = "15208-9E01A"
    ): List<MaintenanceTaskEntity> {
        val now = System.currentTimeMillis()
        return listOf(
            MaintenanceTaskEntity(
                vehicleId = vehicleId,
                title = "Oil Change",
                taskType = MaintenanceTaskType.OIL_CHANGE.name,
                intervalMiles = 5000,
                intervalDays = 180,
                lastCompletedOdometer = currentOdometer,
                lastCompletedDate = now,
                toolsNeeded = "14mm socket, 65mm 14-flute filter wrench, drain pan, funnel, wheel chocks",
                torqueSpecs = "Drain plug: 25 ft-lbs (new crush washer)",
                quickNotes = "Hand-tighten filter + 3/4 turn after gasket contact.",
                consumablePartNumber = oilFilterPart,
                consumableQuantityUsed = 1,
                nextcloudUid = "diygarage-$vehicleId-oil-${UUID.randomUUID()}"
            ),
            MaintenanceTaskEntity(
                vehicleId = vehicleId,
                title = "Brake Fluid Flush",
                taskType = MaintenanceTaskType.BRAKE_FLUID.name,
                intervalMiles = 30000,
                intervalDays = 730,
                lastCompletedOdometer = currentOdometer,
                lastCompletedDate = now,
                toolsNeeded = "10mm flare wrench, bleed bottle, turkey baster, jack & stands",
                torqueSpecs = "Bleeder screws: snug (7-9 ft-lbs)",
                quickNotes = "Use fresh DOT 3 from sealed bottle; bleed RR -> LR -> RF -> LF.",
                nextcloudUid = "diygarage-$vehicleId-brake-${UUID.randomUUID()}"
            ),
            MaintenanceTaskEntity(
                vehicleId = vehicleId,
                title = "Windshield Wipers",
                taskType = MaintenanceTaskType.WIPERS.name,
                intervalMiles = null,
                intervalDays = 365,
                lastCompletedOdometer = currentOdometer,
                lastCompletedDate = now,
                toolsNeeded = "Microfiber towel (protect glass when arm is raised)",
                torqueSpecs = "N/A",
                quickNotes = "Clean windshield and check J-Hook latch.",
                nextcloudUid = "diygarage-$vehicleId-wipers-${UUID.randomUUID()}"
            ),
            MaintenanceTaskEntity(
                vehicleId = vehicleId,
                title = "Engine Air Filter",
                taskType = MaintenanceTaskType.ENGINE_AIR_FILTER.name,
                intervalMiles = 15000,
                intervalDays = 365,
                lastCompletedOdometer = currentOdometer,
                lastCompletedDate = now,
                toolsNeeded = "No tools / flathead screwdriver for airbox clips",
                torqueSpecs = "N/A",
                quickNotes = "Inspect airbox for leaves/debris before dropping new filter.",
                nextcloudUid = "diygarage-$vehicleId-engair-${UUID.randomUUID()}"
            ),
            MaintenanceTaskEntity(
                vehicleId = vehicleId,
                title = "Cabin Air Filter",
                taskType = MaintenanceTaskType.CABIN_AIR_FILTER.name,
                intervalMiles = 15000,
                intervalDays = 365,
                lastCompletedOdometer = currentOdometer,
                lastCompletedDate = now,
                toolsNeeded = "Trim tool or Phillips screwdriver",
                torqueSpecs = "N/A",
                quickNotes = "Check airflow arrow direction on filter frame.",
                nextcloudUid = "diygarage-$vehicleId-cabair-${UUID.randomUUID()}"
            ),
            MaintenanceTaskEntity(
                vehicleId = vehicleId,
                title = "Tire Rotation",
                taskType = MaintenanceTaskType.TIRE_ROTATION.name,
                intervalMiles = 5000,
                intervalDays = 180,
                lastCompletedOdometer = currentOdometer,
                lastCompletedDate = now,
                toolsNeeded = "Floor jack, 4 jack stands, 21mm socket, torque wrench",
                torqueSpecs = "Lug nuts: 83 ft-lbs (Altima/Versa) / 98 ft-lbs (Frontier)",
                quickNotes = "Check tread depth and set cold PSI.",
                nextcloudUid = "diygarage-$vehicleId-tires-${UUID.randomUUID()}"
            ),
            MaintenanceTaskEntity(
                vehicleId = vehicleId,
                title = "Coolant Check",
                taskType = MaintenanceTaskType.COOLANT.name,
                intervalMiles = 30000,
                intervalDays = 730,
                lastCompletedOdometer = currentOdometer,
                lastCompletedDate = now,
                toolsNeeded = "Funnel, coolant tester / refractometer",
                torqueSpecs = "Drain petcock: hand tight",
                quickNotes = "Check cold reservoir level; never open hot radiator cap.",
                nextcloudUid = "diygarage-$vehicleId-coolant-${UUID.randomUUID()}"
            )
        )
    }
}
