package com.diygarage.app.obd2

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

data class DiscoveredBleDevice(
    val name: String,
    val macAddress: String,
    val rssi: Int
)

enum class ObdConnectionStage {
    IDLE,
    SCANNING,
    CONNECTING,
    CONNECTED_TO_DONGLE,
    READING_ECU,
    READY,
    ERROR
}

data class ObdLiveTelemetry(
    val vin: String? = null,
    val batteryVoltage: Double? = null,
    val voltageWarning: String? = null,
    val rpm: Int? = null,
    val coolantTempC: Int? = null,
    val speedKmh: Int? = null,
    val distanceSinceClearMiles: Int? = null,
    val storedDtcs: List<String> = emptyList(),
    val pendingDtcs: List<String> = emptyList(),
    val imReadiness: ImReadinessResult? = null,
    val freezeFrameRpm: Int? = null,
    val freezeFrameCoolantC: Int? = null,
    val freezeFrameSpeedKmh: Int? = null,
    val freezeFrameStftPct: Double? = null,
    val freezeFrameLtftPct: Double? = null
)

@Singleton
class VeepeakBleManager @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val bluetoothManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private val adapter: BluetoothAdapter? get() = bluetoothManager?.adapter

    private val _stage = MutableStateFlow(ObdConnectionStage.IDLE)
    val stage: StateFlow<ObdConnectionStage> = _stage.asStateFlow()

    private val _statusMessage = MutableStateFlow("Not connected")
    val statusMessage: StateFlow<String> = _statusMessage.asStateFlow()

    private val _discoveredDevices = MutableStateFlow<List<DiscoveredBleDevice>>(emptyList())
    val discoveredDevices: StateFlow<List<DiscoveredBleDevice>> = _discoveredDevices.asStateFlow()

    private val _connectedMac = MutableStateFlow<String?>(null)
    val connectedMac: StateFlow<String?> = _connectedMac.asStateFlow()

    private var gatt: BluetoothGatt? = null
    private var writeChar: BluetoothGattCharacteristic? = null
    private var notifyChar: BluetoothGattCharacteristic? = null

    private val commandMutex = Mutex()
    private val connectionMutex = Mutex()
    private val responseBuffer = StringBuilder()
    private var pendingResponse: CompletableDeferred<String>? = null
    private var connectDeferred: CompletableDeferred<Boolean>? = null
    private var activeScanCallback: ScanCallback? = null

    fun isBluetoothEnabled(): Boolean = adapter?.isEnabled == true

    @SuppressLint("MissingPermission")
    fun startVeepeakScan() {
        val btAdapter = adapter
        if (btAdapter == null || !btAdapter.isEnabled) {
            _stage.value = ObdConnectionStage.ERROR
            _statusMessage.value = "Bluetooth is turned off. Enable Bluetooth and retry."
            return
        }
        stopScan()
        _discoveredDevices.value = emptyList()
        _stage.value = ObdConnectionStage.SCANNING
        _statusMessage.value = "Scanning for VEEPEAK BLE adapters..."

        val scanner = btAdapter.bluetoothLeScanner ?: run {
            _stage.value = ObdConnectionStage.ERROR
            _statusMessage.value = "BLE Scanner unavailable on this device."
            return
        }

        val callback = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                val device = result.device ?: return
                val name = result.scanRecord?.deviceName ?: device.name ?: return
                if (!name.contains("VEEPEAK", ignoreCase = true) && !name.contains("OBD", ignoreCase = true)) {
                    return
                }
                val entry = DiscoveredBleDevice(
                    name = name,
                    macAddress = device.address,
                    rssi = result.rssi
                )
                val current = _discoveredDevices.value.toMutableList()
                val idx = current.indexOfFirst { it.macAddress.equals(entry.macAddress, ignoreCase = true) }
                if (idx >= 0) current[idx] = entry else current.add(entry)
                _discoveredDevices.value = current.sortedByDescending { it.rssi }
            }

            override fun onScanFailed(errorCode: Int) {
                _stage.value = ObdConnectionStage.ERROR
                _statusMessage.value = "BLE scan failed (code $errorCode). Ensure Bluetooth & Location services are enabled."
            }
        }
        activeScanCallback = callback
        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .build()
        scanner.startScan(null, settings, callback)
    }

    @SuppressLint("MissingPermission")
    fun stopScan() {
        val cb = activeScanCallback ?: return
        runCatching { adapter?.bluetoothLeScanner?.stopScan(cb) }
        activeScanCallback = null
        if (_stage.value == ObdConnectionStage.SCANNING) {
            _stage.value = ObdConnectionStage.IDLE
            _statusMessage.value = "Scan stopped"
        }
    }

    @SuppressLint("MissingPermission")
    suspend fun connectAndInitialize(macAddress: String): Result<Unit> = withContext(Dispatchers.IO) {
        connectionMutex.withLock {
            val btAdapter = adapter
            if (btAdapter == null || !btAdapter.isEnabled) {
                _stage.value = ObdConnectionStage.ERROR
                _statusMessage.value = "Bluetooth is off. Turn on Bluetooth and tap Retry."
                return@withContext Result.failure(IllegalStateException("Bluetooth disabled"))
            }
            stopScan()

            val device: BluetoothDevice = try {
                btAdapter.getRemoteDevice(macAddress.uppercase())
            } catch (e: IllegalArgumentException) {
                _stage.value = ObdConnectionStage.ERROR
                _statusMessage.value = "Invalid Bluetooth MAC address: $macAddress"
                return@withContext Result.failure(e)
            }

            // Reuse existing live GATT connection if already connected to this exact Veepeak
            val isAlreadyConnected = gatt != null &&
                writeChar != null &&
                _connectedMac.value.equals(macAddress, ignoreCase = true) &&
                bluetoothManager?.getConnectionState(device, BluetoothProfile.GATT) == BluetoothProfile.STATE_CONNECTED

            if (isAlreadyConnected) {
                _stage.value = ObdConnectionStage.READING_ECU
                _statusMessage.value = "Reusing active connection — Reading ECU..."
                return@withContext Result.success(Unit)
            }

            if (gatt != null) {
                disconnect()
                // Give Veepeak BLE peripheral time to release link and resume advertising
                delay(500L)
            }

            _stage.value = ObdConnectionStage.CONNECTING
            _statusMessage.value = "Connecting to $macAddress..."

            val readyDeferred = CompletableDeferred<Boolean>()
            connectDeferred = readyDeferred

            gatt = device.connectGatt(context, false, gattCallback, BluetoothDevice.TRANSPORT_LE)
            val connected = withTimeoutOrNull(15_000L) { readyDeferred.await() } ?: false

            if (!connected) {
                disconnect()
                _stage.value = ObdConnectionStage.ERROR
                _statusMessage.value = "Could not connect to Veepeak ($macAddress). Verify ignition is ON and no other OBD2 app is connected."
                return@withContext Result.failure(IllegalStateException("BLE GATT connection timeout"))
            }

            _connectedMac.value = macAddress.uppercase()
            _stage.value = ObdConnectionStage.CONNECTED_TO_DONGLE
            _statusMessage.value = "Connected to Dongle — Initializing ELM327..."

            for (cmd in Elm327Protocol.INIT_COMMANDS) {
                val res = sendCommand(cmd, timeoutMs = 3000L)
                if (res.isFailure) {
                    _stage.value = ObdConnectionStage.ERROR
                    _statusMessage.value = "ELM327 init failed on $cmd. Verify ignition is ON and retry."
                    return@withContext Result.failure(res.exceptionOrNull() ?: IllegalStateException("Init failed"))
                }
                delay(80)
            }

            sendCommand("ATAL", 2000L)

            _stage.value = ObdConnectionStage.READING_ECU
            _statusMessage.value = "Reading ECU..."
            Result.success(Unit)
        }
    }

    suspend fun readVinFromEcu(): Result<String> = withContext(Dispatchers.IO) {
        if (gatt == null || writeChar == null) {
            return@withContext Result.failure(IllegalStateException("Dongle not connected"))
        }
        _stage.value = ObdConnectionStage.READING_ECU
        _statusMessage.value = "Reading VIN (Mode 09 02)..."
        val raw = sendCommand("0902", 5000L).getOrElse {
            _stage.value = ObdConnectionStage.READY
            return@withContext Result.failure(it)
        }
        _stage.value = ObdConnectionStage.READY
        _statusMessage.value = "Ready"
        val parsed = Elm327Protocol.parseVin(raw)
        if (parsed != null) {
            Result.success(parsed)
        } else {
            Result.failure(IllegalStateException("ECU did not return a valid 17-char VIN (raw: ${raw.trim().take(60)})"))
        }
    }

    suspend fun pollFullTelemetry(): Result<ObdLiveTelemetry> = withContext(Dispatchers.IO) {
        if (gatt == null || writeChar == null) {
            return@withContext Result.failure(IllegalStateException("Dongle not connected"))
        }
        _stage.value = ObdConnectionStage.READING_ECU
        _statusMessage.value = "Reading ECU & Trouble Codes..."

        val vin = sendCommand("0902", 5000L).getOrNull()?.let { Elm327Protocol.parseVin(it) }
        val rpm = sendCommand("010C", 2500L).getOrNull()?.let { Elm327Protocol.parseRpm(it) }
        val coolant = sendCommand("0105", 2500L).getOrNull()?.let { Elm327Protocol.parseCoolantTempC(it) }
        val speed = sendCommand("010D", 2500L).getOrNull()?.let { Elm327Protocol.parseSpeedKmh(it) }
        val distClear = sendCommand("0131", 2500L).getOrNull()?.let { Elm327Protocol.parseDistanceSinceClearMiles(it) }
        val voltageRaw = sendCommand("ATRV", 2500L).getOrNull()
        val voltage = voltageRaw?.let { Elm327Protocol.parseVoltage(it) }
        val engineRunning = (rpm ?: 0) > 300
        val voltageEval = voltage?.let { Elm327Protocol.evaluateVoltage(it, engineRunning) }

        val imReadiness = sendCommand("0101", 2500L).getOrNull()?.let { Elm327Protocol.parseImReadiness(it) }
        val storedDtcs = sendCommand("03", 3500L).getOrNull()?.let { Elm327Protocol.parseDtcResponse(it, "03") }.orEmpty()
        val pendingDtcs = sendCommand("07", 3500L).getOrNull()?.let { Elm327Protocol.parseDtcResponse(it, "07") }.orEmpty()

        // Mode 02 Freeze Frame Snapshot (frame 00)
        val ffRpm = sendCommand("020C00", 2500L).getOrNull()?.let { Elm327Protocol.parseRpm(it) } ?: rpm
        val ffCoolant = sendCommand("020500", 2500L).getOrNull()?.let { Elm327Protocol.parseCoolantTempC(it) } ?: coolant
        val ffSpeed = sendCommand("020D00", 2500L).getOrNull()?.let { Elm327Protocol.parseSpeedKmh(it) } ?: speed
        val ffStft = sendCommand("020600", 2500L).getOrNull()?.let { Elm327Protocol.parseFuelTrimPct(it) }
        val ffLtft = sendCommand("020700", 2500L).getOrNull()?.let { Elm327Protocol.parseFuelTrimPct(it) }

        _stage.value = ObdConnectionStage.READY
        _statusMessage.value = "Ready"

        Result.success(
            ObdLiveTelemetry(
                vin = vin,
                batteryVoltage = voltage,
                voltageWarning = voltageEval?.warningMessage,
                rpm = rpm,
                coolantTempC = coolant,
                speedKmh = speed,
                distanceSinceClearMiles = distClear,
                storedDtcs = storedDtcs,
                pendingDtcs = pendingDtcs,
                imReadiness = imReadiness,
                freezeFrameRpm = ffRpm,
                freezeFrameCoolantC = ffCoolant,
                freezeFrameSpeedKmh = ffSpeed,
                freezeFrameStftPct = ffStft,
                freezeFrameLtftPct = ffLtft
            )
        )
    }

    suspend fun clearTroubleCodes(): Result<Unit> = withContext(Dispatchers.IO) {
        sendCommand("04", 4000L).map { Unit }
    }

    @SuppressLint("MissingPermission")
    suspend fun sendCommand(command: String, timeoutMs: Long = 3000L): Result<String> = commandMutex.withLock {
        val currentGatt = gatt ?: return@withLock Result.failure(IllegalStateException("Not connected"))
        val wc = writeChar ?: return@withLock Result.failure(IllegalStateException("OBD write characteristic missing"))

        responseBuffer.clear()
        val deferred = CompletableDeferred<String>()
        pendingResponse = deferred

        val payload = "$command\r".toByteArray(Charsets.US_ASCII)
        @Suppress("DEPRECATION")
        wc.value = payload
        @Suppress("DEPRECATION")
        val sent = currentGatt.writeCharacteristic(wc)
        if (!sent) {
            pendingResponse = null
            return@withLock Result.failure(IllegalStateException("Failed to write BLE command $command"))
        }

        val reply = withTimeoutOrNull(timeoutMs) { deferred.await() }
        pendingResponse = null
        if (reply == null) {
            Result.failure(IllegalStateException("Timeout waiting for ELM327 response to $command"))
        } else {
            Result.success(reply)
        }
    }

    @SuppressLint("MissingPermission")
    fun disconnect() {
        runCatching {
            gatt?.disconnect()
            gatt?.close()
        }
        gatt = null
        writeChar = null
        notifyChar = null
        _connectedMac.value = null
        if (_stage.value != ObdConnectionStage.ERROR) {
            _stage.value = ObdConnectionStage.IDLE
            _statusMessage.value = "Disconnected"
        }
    }

    private val gattCallback = object : BluetoothGattCallback() {
        @SuppressLint("MissingPermission")
        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
            if (newState == BluetoothProfile.STATE_CONNECTED) {
                gatt.discoverServices()
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                connectDeferred?.complete(false)
                _connectedMac.value = null
                _stage.value = ObdConnectionStage.IDLE
                _statusMessage.value = "Dongle disconnected"
            }
        }

        @SuppressLint("MissingPermission")
        override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
            if (status != BluetoothGatt.GATT_SUCCESS) {
                connectDeferred?.complete(false)
                return
            }
            val found = findUartCharacteristics(gatt)
            if (found == null) {
                connectDeferred?.complete(false)
                return
            }
            writeChar = found.first
            notifyChar = found.second

            gatt.setCharacteristicNotification(notifyChar, true)
            val cccd = notifyChar?.getDescriptor(UUID.fromString(CCCD_UUID))
            if (cccd != null) {
                @Suppress("DEPRECATION")
                cccd.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                @Suppress("DEPRECATION")
                gatt.writeDescriptor(cccd)
            } else {
                connectDeferred?.complete(true)
            }
        }

        override fun onDescriptorWrite(
            gatt: BluetoothGatt,
            descriptor: BluetoothGattDescriptor,
            status: Int
        ) {
            connectDeferred?.complete(status == BluetoothGatt.GATT_SUCCESS)
        }

        @Deprecated("Deprecated in API 33")
        override fun onCharacteristicChanged(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic
        ) {
            @Suppress("DEPRECATION")
            val chunk = characteristic.value?.toString(Charsets.US_ASCII).orEmpty()
            handleIncomingChunk(chunk)
        }

        override fun onCharacteristicChanged(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            value: ByteArray
        ) {
            handleIncomingChunk(value.toString(Charsets.US_ASCII))
        }
    }

    private fun handleIncomingChunk(chunk: String) {
        responseBuffer.append(chunk)
        if (responseBuffer.contains(">")) {
            val full = responseBuffer.toString()
            pendingResponse?.complete(full)
        }
    }

    private fun findUartCharacteristics(gatt: BluetoothGatt): Pair<BluetoothGattCharacteristic, BluetoothGattCharacteristic>? {
        val candidatePairs = listOf(
            // Veepeak OBDCheck BLE primary FFF0 service
            Triple("0000fff0-0000-1000-8000-00805f9b34fb", "0000fff2-0000-1000-8000-00805f9b34fb", "0000fff1-0000-1000-8000-00805f9b34fb"),
            // Common ELM327 BLE FFE0 service
            Triple("0000ffe0-0000-1000-8000-00805f9b34fb", "0000ffe1-0000-1000-8000-00805f9b34fb", "0000ffe1-0000-1000-8000-00805f9b34fb"),
            // Nordic UART service
            Triple("6e400001-b5a3-f393-e0a9-e50e24dcca9e", "6e400002-b5a3-f393-e0a9-e50e24dcca9e", "6e400003-b5a3-f393-e0a9-e50e24dcca9e")
        )
        for ((svcUuid, writeUuid, notifyUuid) in candidatePairs) {
            val svc = gatt.getService(UUID.fromString(svcUuid)) ?: continue
            val wc = svc.getCharacteristic(UUID.fromString(writeUuid))
            val nc = svc.getCharacteristic(UUID.fromString(notifyUuid))
            if (wc != null && nc != null) return wc to nc
        }
        return null
    }

    companion object {
        private const val CCCD_UUID = "00002902-0000-1000-8000-00805f9b34fb"
    }
}
