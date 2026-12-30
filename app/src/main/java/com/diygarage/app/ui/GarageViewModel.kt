package com.diygarage.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.diygarage.app.data.GarageRepository
import com.diygarage.app.data.local.AppSettings
import com.diygarage.app.data.local.DtcEntry
import com.diygarage.app.data.local.SecurePrefs
import com.diygarage.app.data.local.entity.DiagnosticSnapshotEntity
import com.diygarage.app.data.local.entity.MaintenanceTaskEntity
import com.diygarage.app.data.local.entity.PartsInventoryEntity
import com.diygarage.app.data.local.entity.ServiceLogEntity
import com.diygarage.app.data.local.entity.VehicleEntity
import com.diygarage.app.data.local.entity.VehicleSpecEntity
import com.diygarage.app.data.remote.ChatTurn
import com.diygarage.app.data.remote.FetchedVehicleSpecs
import com.diygarage.app.data.remote.GeminiDiagnosisResult
import com.diygarage.app.data.remote.VinDecodeResult
import com.diygarage.app.notifications.MaintenanceAlarmScheduler
import com.diygarage.app.notifications.NotificationHelper
import com.diygarage.app.obd2.DiscoveredBleDevice
import com.diygarage.app.obd2.ObdAutoConnectBus
import com.diygarage.app.obd2.ObdConnectionStage
import com.diygarage.app.obd2.ObdLiveTelemetry
import com.diygarage.app.obd2.VeepeakBleManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Calendar
import javax.inject.Inject

enum class AppTab {
    GARAGE,
    PARTS_SHELF,
    SETTINGS
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class GarageViewModel @Inject constructor(
    private val repository: GarageRepository,
    private val securePrefs: SecurePrefs,
    private val bleManager: VeepeakBleManager,
    private val alarmScheduler: MaintenanceAlarmScheduler,
    private val notificationHelper: NotificationHelper
) : ViewModel() {

    private val _selectedTab = MutableStateFlow(AppTab.GARAGE)
    val selectedTab: StateFlow<AppTab> = _selectedTab.asStateFlow()

    private val _showArchived = MutableStateFlow(false)
    val showArchived: StateFlow<Boolean> = _showArchived.asStateFlow()

    val vehicles: StateFlow<List<VehicleEntity>> = _showArchived.flatMapLatest { archived ->
        if (archived) repository.observeAllVehicles() else repository.observeActiveVehicles()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _selectedVehicleId = MutableStateFlow<Long?>(null)
    val selectedVehicleId: StateFlow<Long?> = _selectedVehicleId.asStateFlow()

    val selectedVehicle: StateFlow<VehicleEntity?> = _selectedVehicleId.flatMapLatest { id ->
        if (id == null) flowOf(null) else repository.observeVehicle(id)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val selectedVehicleSpec: StateFlow<VehicleSpecEntity?> = _selectedVehicleId.flatMapLatest { id ->
        if (id == null) flowOf(null) else repository.observeSpec(id)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val selectedVehicleTasks: StateFlow<List<MaintenanceTaskEntity>> = _selectedVehicleId.flatMapLatest { id ->
        if (id == null) flowOf(emptyList()) else repository.observeTasks(id)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val selectedVehicleLogs: StateFlow<List<ServiceLogEntity>> = _selectedVehicleId.flatMapLatest { id ->
        if (id == null) flowOf(emptyList()) else repository.observeServiceLogs(id)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val selectedVehicleDiagnostics: StateFlow<List<DiagnosticSnapshotEntity>> = _selectedVehicleId.flatMapLatest { id ->
        if (id == null) flowOf(emptyList()) else repository.observeDiagnostics(id)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allTasks: StateFlow<List<MaintenanceTaskEntity>> = repository.observeAllTasks()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val partsInventory: StateFlow<List<PartsInventoryEntity>> = repository.observeInventory()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val fleetYearlyCost: StateFlow<Double> = repository.observeAllServiceLogs().map { logs ->
        val cal = Calendar.getInstance()
        val currentYear = cal.get(Calendar.YEAR)
        logs.filter {
            cal.timeInMillis = it.completedDate
            cal.get(Calendar.YEAR) == currentYear
        }.sumOf { it.partsCost }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0.0)

    val settings: StateFlow<AppSettings> = securePrefs.settings

    // BLE / OBD2 state
    val bleStage: StateFlow<ObdConnectionStage> = bleManager.stage
    val bleStatusMessage: StateFlow<String> = bleManager.statusMessage
    val discoveredBleDevices: StateFlow<List<DiscoveredBleDevice>> = bleManager.discoveredDevices
    val connectedMac: StateFlow<String?> = bleManager.connectedMac

    private val _liveTelemetryByVehicle = MutableStateFlow<Map<Long, ObdLiveTelemetry>>(emptyMap())
    val liveTelemetryByVehicle: StateFlow<Map<Long, ObdLiveTelemetry>> = _liveTelemetryByVehicle.asStateFlow()

    // UI transient states
    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _geminiDiagnosis = MutableStateFlow<GeminiDiagnosisResult?>(null)
    val geminiDiagnosis: StateFlow<GeminiDiagnosisResult?> = _geminiDiagnosis.asStateFlow()

    private val _chatHistory = MutableStateFlow<List<ChatTurn>>(emptyList())
    val chatHistory: StateFlow<List<ChatTurn>> = _chatHistory.asStateFlow()

    private val _nextcloudTestResult = MutableStateFlow<String?>(null)
    val nextcloudTestResult: StateFlow<String?> = _nextcloudTestResult.asStateFlow()

    private val _serverSyncStatus = MutableStateFlow<String?>(null)
    val serverSyncStatus: StateFlow<String?> = _serverSyncStatus.asStateFlow()

    init {
        viewModelScope.launch {
            repository.ensureSeeded()
            repository.observeActiveVehicles().collect { list ->
                if (_selectedVehicleId.value == null && list.isNotEmpty()) {
                    _selectedVehicleId.value = list.first().id
                }
            }
        }
        viewModelScope.launch {
            ObdAutoConnectBus.pendingVehicleId.collect { (vehicleId, mac) ->
                val activeMac = bleManager.connectedMac.value
                val currentStage = bleManager.stage.value
                val alreadyBusyOrConnected = activeMac.equals(mac, ignoreCase = true) &&
                    currentStage in setOf(
                        ObdConnectionStage.CONNECTING,
                        ObdConnectionStage.CONNECTED_TO_DONGLE,
                        ObdConnectionStage.READING_ECU,
                        ObdConnectionStage.READY
                    )
                if (!alreadyBusyOrConnected) {
                    _selectedVehicleId.value = vehicleId
                    _selectedTab.value = AppTab.GARAGE
                    connectAndPollVehicle(vehicleId, mac)
                }
            }
        }
    }

    fun selectTab(tab: AppTab) {
        _selectedTab.value = tab
    }

    fun selectVehicle(vehicleId: Long?) {
        if (_selectedVehicleId.value != vehicleId) {
            _geminiDiagnosis.value = null
            _chatHistory.value = emptyList()
        }
        _selectedVehicleId.value = vehicleId
    }

    fun toggleShowArchived() {
        _showArchived.value = !_showArchived.value
    }

    fun clearSnackbar() {
        _snackbarMessage.value = null
    }

    fun showMessage(msg: String) {
        _snackbarMessage.value = msg
    }

    // --- Vehicle CRUD & VIN / Gemini Spec Lookup ---

    suspend fun decodeVin(vin: String): Result<VinDecodeResult> {
        _isBusy.value = true
        return try {
            repository.decodeVin(vin)
        } finally {
            _isBusy.value = false
        }
    }

    suspend fun fetchSpecsOnceFromGemini(
        year: Int,
        make: String,
        model: String,
        engine: String
    ): Result<FetchedVehicleSpecs> {
        _isBusy.value = true
        return try {
            repository.fetchSpecsFromGemini(year, make, model, engine)
        } finally {
            _isBusy.value = false
        }
    }

    fun scanDoorJambPhoto(
        vehicle: VehicleEntity,
        imageBytes: ByteArray,
        mimeType: String = "image/jpeg"
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            try {
                val res = repository.scanDoorJambPhoto(imageBytes, mimeType)
                res.onSuccess { scan ->
                    val combinedPaint = listOf(scan.paintCode, scan.paintColorName)
                        .filter { it.isNotBlank() }
                        .joinToString(" — ")
                    val extraNote = scan.transmissionOrAxle.takeIf { it.isNotBlank() }
                        ?.let { "Trans/Axle: $it" }
                    val mergedNotes = listOfNotNull(
                        vehicle.diyNotes.takeIf { it.isNotBlank() },
                        extraNote?.takeIf { !vehicle.diyNotes.contains(it) }
                    ).joinToString("\n")

                    var updated = vehicle.copy(
                        vin = scan.vin.trim().uppercase().ifBlank { vehicle.vin },
                        paintCode = combinedPaint.ifBlank { vehicle.paintCode },
                        trimCode = scan.trimCode.ifBlank { vehicle.trimCode },
                        buildDate = scan.buildDate.ifBlank { vehicle.buildDate },
                        gvwr = scan.gvwr.ifBlank { vehicle.gvwr },
                        diyNotes = mergedNotes
                    )
                    repository.updateVehicle(updated)

                    // Update tire size & PSI in cached specs if extracted
                    if (scan.tireSizeAndPsi.isNotBlank()) {
                        val existingSpec = repository.getSpecOnce(vehicle.id)
                            ?: VehicleSpecEntity(vehicleId = vehicle.id)
                        if (existingSpec.tireSizeAndPsi.isBlank()) {
                            repository.saveSpecs(existingSpec.copy(tireSizeAndPsi = scan.tireSizeAndPsi))
                        }
                    }

                    // If VIN was found and year/make/model are helpful, optionally enrich via NHTSA
                    if (scan.vin.length == 17) {
                        repository.decodeVin(scan.vin).onSuccess { decoded ->
                            updated = updated.copy(
                                year = decoded.year ?: updated.year,
                                make = decoded.make.ifBlank { updated.make },
                                model = decoded.model.ifBlank { updated.model },
                                engine = decoded.engine.ifBlank { updated.engine }
                            )
                            repository.updateVehicle(updated)
                        }
                    }

                    _snackbarMessage.value = buildString {
                        append("Scanned door sticker!")
                        if (combinedPaint.isNotBlank()) append(" Paint: $combinedPaint.")
                        if (scan.vin.isNotBlank()) append(" VIN: ${scan.vin}.")
                    }
                }.onFailure { err ->
                    _snackbarMessage.value = "Door sticker scan failed: ${err.message}"
                }
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun scanLicensePlatePhoto(
        vehicle: VehicleEntity,
        imageBytes: ByteArray,
        mimeType: String = "image/jpeg"
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            try {
                val res = repository.scanLicensePlatePhoto(imageBytes, mimeType)
                res.onSuccess { scan ->
                    val plate = scan.licensePlate.trim().uppercase()
                    if (plate.isNotBlank()) {
                        repository.updateVehicle(vehicle.copy(licensePlate = plate))
                        val stateNote = scan.stateOrRegion.takeIf { it.isNotBlank() }?.let { " ($it)" } ?: ""
                        _snackbarMessage.value = "Updated license plate: $plate$stateNote"
                    } else {
                        _snackbarMessage.value = "Could not read a license plate from the photo."
                    }
                }.onFailure { err ->
                    _snackbarMessage.value = "License plate scan failed: ${err.message}"
                }
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun saveNewVehicle(vehicle: VehicleEntity, spec: VehicleSpecEntity) {
        viewModelScope.launch {
            val id = repository.createVehicleWithDefaults(vehicle, spec)
            _selectedVehicleId.value = id
            _snackbarMessage.value = "Added ${vehicle.nickname}"
        }
    }

    fun updateVehicle(vehicle: VehicleEntity) {
        viewModelScope.launch {
            repository.updateVehicle(vehicle)
            _snackbarMessage.value = "Updated ${vehicle.nickname}"
        }
    }

    fun saveVehicleSpecs(spec: VehicleSpecEntity) {
        viewModelScope.launch {
            repository.saveSpecs(spec)
            _snackbarMessage.value = "Specs saved locally"
        }
    }

    fun updateOdometer(vehicleId: Long, odometer: Int) {
        viewModelScope.launch {
            repository.updateOdometer(vehicleId, odometer)
            _snackbarMessage.value = "Odometer updated to $odometer mi"
        }
    }

    fun archiveVehicle(vehicleId: Long, archived: Boolean) {
        viewModelScope.launch {
            repository.setArchived(vehicleId, archived)
            if (archived && _selectedVehicleId.value == vehicleId) {
                _selectedVehicleId.value = null
            }
            _snackbarMessage.value = if (archived) "Vehicle archived" else "Vehicle restored"
        }
    }

    fun deleteVehicle(vehicle: VehicleEntity) {
        viewModelScope.launch {
            repository.deleteVehicle(vehicle)
            if (_selectedVehicleId.value == vehicle.id) {
                _selectedVehicleId.value = null
            }
            _snackbarMessage.value = "Deleted ${vehicle.nickname}"
        }
    }

    // --- Maintenance Tasks & Job Cards ---

    fun saveMaintenanceTask(task: MaintenanceTaskEntity) {
        viewModelScope.launch {
            repository.insertOrUpdateTask(task)
            _snackbarMessage.value = "Saved task: ${task.title}"
        }
    }

    fun deleteMaintenanceTask(task: MaintenanceTaskEntity) {
        viewModelScope.launch {
            repository.deleteTask(task)
            _snackbarMessage.value = "Deleted task: ${task.title}"
        }
    }

    fun completeMaintenanceTask(
        task: MaintenanceTaskEntity,
        odometer: Int,
        partsCost: Double,
        notes: String,
        photoUri: String?,
        markNextcloudComplete: Boolean
    ) {
        viewModelScope.launch {
            repository.completeMaintenanceTask(
                task = task,
                odometer = odometer,
                partsCost = partsCost,
                notes = notes,
                photoUri = photoUri,
                markNextcloudComplete = markNextcloudComplete
            )
            _snackbarMessage.value = "Completed ${task.title}"
        }
    }

    fun scheduleCustomAlarm(task: MaintenanceTaskEntity, vehicle: VehicleEntity, triggerAtMillis: Long) {
        viewModelScope.launch {
            repository.insertOrUpdateTask(task.copy(customAlarmEpochMillis = triggerAtMillis))
            alarmScheduler.scheduleCustomTaskAlarm(
                taskId = task.id,
                vehicleId = vehicle.id,
                triggerAtMillis = triggerAtMillis,
                title = "[${vehicle.nickname}] ${task.title}",
                body = "Scheduled reminder for ${vehicle.year} ${vehicle.make} ${vehicle.model}"
            )
            _snackbarMessage.value = "Custom reminder scheduled"
        }
    }

    fun syncTaskToNextcloud(task: MaintenanceTaskEntity, vehicle: VehicleEntity) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.syncTaskToNextcloud(task, vehicle)
            _isBusy.value = false
            _snackbarMessage.value = res.fold(
                onSuccess = { "Synced to Nextcloud Tasks" },
                onFailure = { "Nextcloud sync failed: ${it.message}" }
            )
        }
    }

    // --- Parts Shelf Inventory ---

    fun upsertInventoryPart(part: PartsInventoryEntity) {
        viewModelScope.launch {
            repository.upsertInventoryPart(part)
            _snackbarMessage.value = "Saved ${part.partNumber}"
        }
    }

    fun deleteInventoryPart(part: PartsInventoryEntity) {
        viewModelScope.launch {
            repository.deleteInventoryPart(part)
        }
    }

    // --- OBD2 BLE & ELM327 ---

    fun startVeepeakScan() = bleManager.startVeepeakScan()
    fun stopVeepeakScan() = bleManager.stopScan()

    fun pairMacToVehicle(vehicle: VehicleEntity, macAddress: String) {
        viewModelScope.launch {
            repository.updateVehicle(vehicle.copy(obdMacAddress = macAddress.uppercase()))
            _snackbarMessage.value = "Paired $macAddress to ${vehicle.nickname}"
        }
    }

    fun connectAndPollSelectedVehicle() {
        val vehicle = selectedVehicle.value ?: return
        if (vehicle.obdMacAddress.isBlank()) {
            _snackbarMessage.value = "No Veepeak MAC paired to ${vehicle.nickname}. Tap 'Pair OBD2 Sensor' first."
            return
        }
        connectAndPollVehicle(vehicle.id, vehicle.obdMacAddress)
    }

    fun connectAndPollVehicle(vehicleId: Long, macAddress: String) {
        viewModelScope.launch {
            val connRes = bleManager.connectAndInitialize(macAddress)
            if (connRes.isFailure) return@launch

            val telemetryRes = bleManager.pollFullTelemetry()
            telemetryRes.onSuccess { telemetry ->
                // Secondary VIN verification via Mode 09 PID 02
                val matchedByVin = telemetry.vin?.let { repository.getVehicleByVin(it) }
                val activeVehicle = matchedByVin ?: repository.getVehicleById(vehicleId)
                if (matchedByVin != null && matchedByVin.id != vehicleId) {
                    _selectedVehicleId.value = matchedByVin.id
                    _snackbarMessage.value = "VIN matched ${matchedByVin.nickname} (${telemetry.vin})"
                }

                val targetVehicleId = activeVehicle?.id ?: vehicleId
                _liveTelemetryByVehicle.value = _liveTelemetryByVehicle.value + (targetVehicleId to telemetry)

                // Save OBD2-read VIN onto vehicle if its VIN was blank
                if (activeVehicle != null && activeVehicle.vin.isBlank() && !telemetry.vin.isNullOrBlank()) {
                    repository.updateVehicle(activeVehicle.copy(vin = telemetry.vin))
                }
                val allCodes = (telemetry.storedDtcs + telemetry.pendingDtcs).distinct()

                // Urgent alerts for DTCs, overheating coolant, or low battery/alternator voltage
                if (allCodes.isNotEmpty()) {
                    notificationHelper.showUrgentAlert(
                        targetVehicleId,
                        "OBD2 Trouble Code(s) Detected",
                        "${activeVehicle?.nickname ?: "Vehicle"}: ${allCodes.joinToString(", ")}"
                    )
                }
                if ((telemetry.coolantTempC ?: 0) >= 105) {
                    notificationHelper.showUrgentAlert(
                        targetVehicleId,
                        "Engine Overheating Alert",
                        "${activeVehicle?.nickname ?: "Vehicle"} coolant at ${telemetry.coolantTempC}°C!"
                    )
                }
                if (telemetry.voltageWarning != null) {
                    notificationHelper.showUrgentAlert(
                        targetVehicleId,
                        "Battery / Alternator Alert",
                        "${activeVehicle?.nickname ?: "Vehicle"}: ${telemetry.voltageWarning}"
                    )
                }

                // Automatically save Freeze Frame snapshot to history
                val snapshot = DiagnosticSnapshotEntity(
                    vehicleId = targetVehicleId,
                    storedCodes = telemetry.storedDtcs.joinToString(","),
                    pendingCodes = telemetry.pendingDtcs.joinToString(","),
                    rpm = telemetry.freezeFrameRpm,
                    coolantTempC = telemetry.freezeFrameCoolantC,
                    speedKmh = telemetry.freezeFrameSpeedKmh,
                    shortTermFuelTrimPct = telemetry.freezeFrameStftPct,
                    longTermFuelTrimPct = telemetry.freezeFrameLtftPct,
                    batteryVoltage = telemetry.batteryVoltage,
                    imReadinessReady = telemetry.imReadiness?.allReady,
                    imReadinessSummary = telemetry.imReadiness?.summary.orEmpty()
                )
                repository.saveDiagnosticSnapshot(snapshot)
            }.onFailure {
                _snackbarMessage.value = "OBD2 poll error: ${it.message}"
            }
        }
    }

    fun clearObd2Codes(vehicleId: Long) {
        viewModelScope.launch {
            val latest = selectedVehicleDiagnostics.value.firstOrNull()
            // Freeze frame is already saved before clearing; mark it cleared
            val res = bleManager.clearTroubleCodes()
            res.onSuccess {
                if (latest != null) {
                    repository.updateDiagnosticSnapshot(latest.copy(wasCleared = true))
                }
                _liveTelemetryByVehicle.value[vehicleId]?.let { current ->
                    _liveTelemetryByVehicle.value = _liveTelemetryByVehicle.value + (
                        vehicleId to current.copy(storedDtcs = emptyList(), pendingDtcs = emptyList())
                    )
                }
                _snackbarMessage.value = "Freeze frame saved & trouble codes cleared"
            }.onFailure {
                _snackbarMessage.value = "Failed to clear codes: ${it.message}"
            }
        }
    }

    fun disconnectObd2() {
        bleManager.disconnect()
    }

    fun pullCarInfoFromObd2(vehicle: VehicleEntity) {
        if (vehicle.obdMacAddress.isBlank()) {
            _snackbarMessage.value = "Pair a Veepeak OBD2 adapter to ${vehicle.nickname} first."
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            try {
                val connRes = bleManager.connectAndInitialize(vehicle.obdMacAddress)
                if (connRes.isFailure) {
                    _snackbarMessage.value = "OBD2 connection failed: ${connRes.exceptionOrNull()?.message}"
                    return@launch
                }

                val vinRes = bleManager.readVinFromEcu()
                val vin = vinRes.getOrElse { err ->
                    _snackbarMessage.value = "Could not read VIN from ECU: ${err.message}"
                    return@launch
                }

                // Save VIN immediately even if offline
                var updatedVehicle = vehicle.copy(vin = vin)
                repository.updateVehicle(updatedVehicle)

                // Now decode Year/Make/Model/Engine via NHTSA vPIC
                val nhtsaRes = repository.decodeVin(vin)
                nhtsaRes.onSuccess { decoded ->
                    updatedVehicle = updatedVehicle.copy(
                        year = decoded.year ?: updatedVehicle.year,
                        make = decoded.make.ifBlank { updatedVehicle.make },
                        model = decoded.model.ifBlank { updatedVehicle.model },
                        engine = decoded.engine.ifBlank { updatedVehicle.engine }
                    )
                    repository.updateVehicle(updatedVehicle)
                    _snackbarMessage.value =
                        "Pulled VIN $vin → ${updatedVehicle.year} ${updatedVehicle.make} ${updatedVehicle.model} (${updatedVehicle.engine})"
                }.onFailure { err ->
                    _snackbarMessage.value =
                        "Saved VIN $vin from OBD2 (NHTSA lookup offline/failed: ${err.message})"
                }
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun lookupDtc(code: String): DtcEntry = repository.lookupDtc(code)

    // --- Gemini AI Diagnostic Assistant ---

    fun askGeminiForDiagnosis(
        vehicle: VehicleEntity,
        codes: List<String>,
        snapshot: DiagnosticSnapshotEntity?,
        userNote: String
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            _geminiDiagnosis.value = null
            _chatHistory.value = emptyList()
            val res = repository.diagnoseWithGemini(vehicle, codes, snapshot, userNote)
            _isBusy.value = false
            res.onSuccess { result ->
                _geminiDiagnosis.value = result
                if (snapshot != null) {
                    repository.updateDiagnosticSnapshot(
                        snapshot.copy(
                            aiDiagnosisSummary = "${result.severity}: ${result.summary}",
                            aiRecommendedParts = result.recommendedParts.joinToString(",")
                        )
                    )
                }
            }.onFailure { err ->
                _snackbarMessage.value = "Gemini unavailable (${err.message}). Showing offline DTC dictionary."
            }
        }
    }

    fun sendFollowUpChat(vehicle: VehicleEntity, question: String) {
        if (question.isBlank()) return
        viewModelScope.launch {
            val updated = _chatHistory.value + ChatTurn(isUser = true, text = question)
            _chatHistory.value = updated
            val summary = _geminiDiagnosis.value?.let { "${it.severity}: ${it.summary}" } ?: "General DIY repair"
            val res = repository.followUpGeminiChat(vehicle, summary, updated, question)
            res.onSuccess { reply ->
                _chatHistory.value = _chatHistory.value + ChatTurn(isUser = false, text = reply)
            }.onFailure { err ->
                _chatHistory.value = _chatHistory.value + ChatTurn(isUser = false, text = "Error: ${err.message}")
            }
        }
    }

    // --- Settings & Backup ---

    fun updateSettings(transform: (AppSettings) -> AppSettings) {
        securePrefs.updateSettings(transform)
        alarmScheduler.scheduleDailyWork()
    }

    fun testNextcloudConnection(url: String, user: String, pass: String) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.testNextcloudConnection(url, user, pass)
            _isBusy.value = false
            _nextcloudTestResult.value = res.fold(
                onSuccess = { it },
                onFailure = { "Error: ${it.message}" }
            )
        }
    }

    suspend fun generateJsonBackup(): String = repository.exportBackupJson()
    suspend fun generateCsvBackup(): String = repository.exportBackupCsv()

    fun importJsonBackup(rawJson: String) {
        viewModelScope.launch {
            val res = repository.importBackupJson(rawJson)
            _snackbarMessage.value = res.fold(
                onSuccess = { "Imported $it vehicle(s) successfully" },
                onFailure = { "Import failed: ${it.message}" }
            )
        }
    }

    fun testServerSync(url: String, token: String) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.testServerSyncConnection(url, token)
            _isBusy.value = false
            _serverSyncStatus.value = res.fold(
                onSuccess = { it },
                onFailure = { "Error: ${it.message}" }
            )
        }
    }

    fun syncWithServerNow() {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.syncWithServer()
            _isBusy.value = false
            val msg = res.fold(
                onSuccess = { count -> "Synced $count vehicle(s) with 4Car Garage Server" },
                onFailure = { err -> "Server sync failed: ${err.message}" }
            )
            _serverSyncStatus.value = msg
            _snackbarMessage.value = msg
        }
    }
}
