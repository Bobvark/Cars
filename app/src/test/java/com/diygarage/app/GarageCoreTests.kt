package com.diygarage.app

import com.diygarage.app.data.local.entity.MaintenanceTaskEntity
import com.diygarage.app.data.local.entity.MaintenanceTaskType
import com.diygarage.app.data.local.entity.VehicleEntity
import com.diygarage.app.data.local.entity.VehicleSpecEntity
import com.diygarage.app.domain.AmazonLinkBuilder
import com.diygarage.app.domain.MaintenanceCalculator
import com.diygarage.app.domain.NhtsaLinks
import com.diygarage.app.domain.TaskUrgency
import com.diygarage.app.obd2.Elm327Protocol
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.TimeUnit

class GarageCoreTests {

    @Test
    fun `elm327 parses stored and pending dtc codes accurately`() {
        val stored = Elm327Protocol.parseDtcResponse("43 02 01 71 11 48 >", "03")
        assertEquals(listOf("P0171", "P1148"), stored)

        val pending = Elm327Protocol.parseDtcResponse("47 04 20 00 00 >", "07")
        assertEquals(listOf("P0420"), pending)

        val empty = Elm327Protocol.parseDtcResponse("NO DATA >", "03")
        assertTrue(empty.isEmpty())
    }

    @Test
    fun `elm327 parses rpm, coolant, speed, fuel trim, voltage, and im readiness`() {
        assertEquals(2000, Elm327Protocol.parseRpm("41 0C 1F 40 >"))
        assertEquals(90, Elm327Protocol.parseCoolantTempC("41 05 82 >"))
        assertEquals(65, Elm327Protocol.parseSpeedKmh("41 0D 41 >"))
        assertEquals(0.0, Elm327Protocol.parseFuelTrimPct("41 06 80 >")!!, 0.1)
        assertEquals(14.2, Elm327Protocol.parseVoltage("14.2V >")!!, 0.01)

        val imReady = Elm327Protocol.parseImReadiness("41 01 00 07 65 00 >")
        assertNotNull(imReady)
        assertTrue(imReady!!.allReady)
        assertFalse(imReady.milOn)

        val lowVoltOff = Elm327Protocol.evaluateVoltage(11.9, engineRunning = false)
        assertTrue(lowVoltOff.isWarning)

        val lowVoltRunning = Elm327Protocol.evaluateVoltage(13.1, engineRunning = true)
        assertTrue(lowVoltRunning.isWarning)

        val healthyRunning = Elm327Protocol.evaluateVoltage(14.2, engineRunning = true)
        assertFalse(healthyRunning.isWarning)
    }

    @Test
    fun `maintenance calculator detects overdue, due soon, and ok states`() {
        val now = 1_700_000_000_000L
        val task = MaintenanceTaskEntity(
            id = 1L,
            vehicleId = 1L,
            title = "Oil Change",
            taskType = MaintenanceTaskType.OIL_CHANGE.name,
            intervalMiles = 5000,
            intervalDays = 180,
            lastCompletedOdometer = 80000,
            lastCompletedDate = now - TimeUnit.DAYS.toMillis(30)
        )

        val okStatus = MaintenanceCalculator.computeDueStatus(task, currentOdometer = 82000, nowMillis = now)
        assertEquals(TaskUrgency.OK, okStatus.urgency)

        val dueSoonStatus = MaintenanceCalculator.computeDueStatus(task, currentOdometer = 84600, nowMillis = now)
        assertEquals(TaskUrgency.DUE_SOON, dueSoonStatus.urgency)

        val overdueStatus = MaintenanceCalculator.computeDueStatus(task, currentOdometer = 85100, nowMillis = now)
        assertEquals(TaskUrgency.OVERDUE, overdueStatus.urgency)
    }

    @Test
    fun `dynamic amazon and nhtsa links format properly`() {
        assertEquals(
            "https://www.amazon.com/s?k=15208-9E01A",
            AmazonLinkBuilder.searchByPartNumber("15208-9E01A")
        )
        assertEquals(
            "https://www.amazon.com/s?k=2016+Nissan+Altima+Mass+Air+Flow+Sensor",
            AmazonLinkBuilder.searchByVehicleAndPart(2016, "Nissan", "Altima", "Mass Air Flow Sensor")
        )
        assertEquals(
            "https://www.nhtsa.gov/recalls?vin=1N4AL3AP8GC123456",
            NhtsaLinks.recallCheckUrl("1n4al3ap8gc123456")
        )
    }

    @Test
    fun `resolveTaskPartsAndSpecs pulls cached oil and filter specs`() {
        val vehicle = VehicleEntity(id = 1L, nickname = "Altima", year = 2016, make = "Nissan", model = "Altima", engine = "2.5L")
        val spec = VehicleSpecEntity(
            vehicleId = 1L,
            oilWeight = "Castrol EDGE 0W-20",
            oilCapacityQuarts = "4.9 qt",
            oilFilterPart = "15208-9E01A",
            drainPlugWasherPart = "11026-01M02",
            drainPlugSizeMm = "14mm",
            drainPlugTorqueFtLbs = "25 ft-lbs"
        )
        val task = MaintenanceTaskEntity(
            id = 1L,
            vehicleId = 1L,
            title = "Oil Change",
            taskType = MaintenanceTaskType.OIL_CHANGE.name
        )
        val resolved = MaintenanceCalculator.resolveTaskPartsAndSpecs(task, vehicle, spec)
        assertEquals(3, resolved.size)
        assertTrue(resolved.any { it.second.contains("15208-9E01A") })
        assertTrue(resolved.any { it.second.contains("Castrol EDGE 0W-20") })
    }
}
