package com.diygarage.app.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.automirrored.filled.BluetoothSearching
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.diygarage.app.data.local.entity.DiagnosticSnapshotEntity
import com.diygarage.app.data.local.entity.VehicleEntity
import com.diygarage.app.domain.AmazonLinkBuilder
import com.diygarage.app.obd2.ObdConnectionStage
import com.diygarage.app.ui.GarageViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun VeepeakPairingDialog(
    vehicle: VehicleEntity,
    viewModel: GarageViewModel,
    onDismiss: () -> Unit
) {
    val devices by viewModel.discoveredBleDevices.collectAsStateWithLifecycle()
    val stage by viewModel.bleStage.collectAsStateWithLifecycle()
    val statusMsg by viewModel.bleStatusMessage.collectAsStateWithLifecycle()

    DisposableEffect(Unit) {
        viewModel.startVeepeakScan()
        onDispose { viewModel.stopVeepeakScan() }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Pair OBD2 Sensor — ${vehicle.nickname}") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    "Sit in ${vehicle.nickname} with ignition ON. Select the strongest VEEPEAK signal (closest RSSI) to save its unique MAC address.",
                    style = MaterialTheme.typography.bodySmall
                )
                if (stage == ObdConnectionStage.SCANNING) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
                Text(statusMsg, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)

                if (devices.isEmpty()) {
                    Text(
                        "No VEEPEAK BLE devices found yet. Ensure ignition is ON, Bluetooth is enabled, and no other OBD2 app is connected.",
                        style = MaterialTheme.typography.bodySmall
                    )
                } else {
                    devices.forEach { dev ->
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    viewModel.pairMacToVehicle(vehicle, dev.macAddress)
                                    onDismiss()
                                }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(dev.name, fontWeight = FontWeight.Bold)
                                    Text(dev.macAddress, style = MaterialTheme.typography.bodySmall)
                                }
                                Text("${dev.rssi} dBm", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            OutlinedButton(onClick = { viewModel.startVeepeakScan() }) {
                Icon(Icons.Default.Refresh, contentDescription = null)
                Text(" Rescan")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@Composable
fun ObdConnectionStatusBar(
    stage: ObdConnectionStage,
    statusMessage: String,
    hasPairedMac: Boolean,
    onRetry: () -> Unit
) {
    val containerColor = when (stage) {
        ObdConnectionStage.READY -> MaterialTheme.colorScheme.secondaryContainer
        ObdConnectionStage.ERROR -> MaterialTheme.colorScheme.errorContainer
        ObdConnectionStage.IDLE -> MaterialTheme.colorScheme.surfaceVariant
        else -> MaterialTheme.colorScheme.primaryContainer
    }
    Surface(
        color = containerColor,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        if (stage == ObdConnectionStage.SCANNING) Icons.AutoMirrored.Filled.BluetoothSearching else Icons.Default.Bluetooth,
                        contentDescription = null
                    )
                    Column {
                        Text(
                            text = when (stage) {
                                ObdConnectionStage.IDLE -> "OBD2 Idle"
                                ObdConnectionStage.SCANNING -> "Scanning..."
                                ObdConnectionStage.CONNECTING -> "Connecting..."
                                ObdConnectionStage.CONNECTED_TO_DONGLE -> "Connected to Dongle"
                                ObdConnectionStage.READING_ECU -> "Reading ECU..."
                                ObdConnectionStage.READY -> "Ready"
                                ObdConnectionStage.ERROR -> "Connection Failed"
                            },
                            fontWeight = FontWeight.SemiBold,
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(statusMessage, style = MaterialTheme.typography.bodySmall)
                    }
                }
                if (hasPairedMac) {
                    OutlinedButton(onClick = onRetry) {
                        Text(if (stage == ObdConnectionStage.ERROR) "Retry" else "Poll")
                    }
                }
            }
            if (stage == ObdConnectionStage.ERROR) {
                Text(
                    "Troubleshooting: Verify ignition is ON (accessory/run), confirm no other OBD2 app is connected, and tap Retry.",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun ObdDiagnosticsTab(
    vehicle: VehicleEntity,
    snapshots: List<DiagnosticSnapshotEntity>,
    viewModel: GarageViewModel
) {
    val context = LocalContext.current
    val stage by viewModel.bleStage.collectAsStateWithLifecycle()
    val statusMsg by viewModel.bleStatusMessage.collectAsStateWithLifecycle()
    val telemetryMap by viewModel.liveTelemetryByVehicle.collectAsStateWithLifecycle()
    val telemetry = telemetryMap[vehicle.id]
    val connectedMac by viewModel.connectedMac.collectAsStateWithLifecycle()
    val isThisVehicleConnected = vehicle.obdMacAddress.isNotBlank() &&
        connectedMac.equals(vehicle.obdMacAddress, ignoreCase = true)
    val geminiResult by viewModel.geminiDiagnosis.collectAsStateWithLifecycle()
    val chatHistory by viewModel.chatHistory.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()

    var userNote by remember { mutableStateOf("") }
    var showClearConfirm by remember { mutableStateOf(false) }
    var showChatDrawer by remember { mutableStateOf(false) }
    var chatInput by remember { mutableStateOf("") }

    val latestSnapshot = snapshots.firstOrNull()
    val storedCodes = telemetry?.storedDtcs ?: latestSnapshot?.storedCodes?.split(",")?.filter { it.isNotBlank() }.orEmpty()
    val pendingCodes = telemetry?.pendingDtcs ?: latestSnapshot?.pendingCodes?.split(",")?.filter { it.isNotBlank() }.orEmpty()
    val allCodes = (storedCodes + pendingCodes).distinct()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        ObdConnectionStatusBar(
            stage = if (isThisVehicleConnected || telemetry != null || vehicle.obdMacAddress.isNotBlank()) stage else com.diygarage.app.obd2.ObdConnectionStage.IDLE,
            statusMessage = if (vehicle.obdMacAddress.isBlank()) "No OBD2 adapter paired to ${vehicle.nickname}" else statusMsg,
            hasPairedMac = vehicle.obdMacAddress.isNotBlank(),
            onRetry = { viewModel.connectAndPollSelectedVehicle() }
        )

        if (vehicle.obdMacAddress.isNotBlank()) {
            OutlinedButton(
                onClick = { viewModel.pullCarInfoFromObd2(vehicle) },
                enabled = !isBusy,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Pull Car Info (OBD2 VIN + NHTSA Lookup)")
            }
        }
        if (vehicle.vin.isNotBlank()) {
            Text(
                "VIN: ${vehicle.vin}",
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold
            )
        }

        // Battery & Alternator Voltage + I/M Readiness + Trip Distance
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val volt = telemetry?.batteryVoltage ?: latestSnapshot?.batteryVoltage
            val voltWarning = telemetry?.voltageWarning
            Card(
                modifier = Modifier.weight(1f),
                colors = CardDefaults.cardColors(
                    containerColor = if (voltWarning != null) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surfaceVariant
                )
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text("Battery / Alt", style = MaterialTheme.typography.labelMedium)
                    Text(
                        volt?.let { "%.2f V".format(it) } ?: "—",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    if (voltWarning != null) {
                        Text(voltWarning, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    }
                }
            }

            val imReady = telemetry?.imReadiness?.allReady ?: latestSnapshot?.imReadinessReady
            val imSummary = telemetry?.imReadiness?.summary ?: latestSnapshot?.imReadinessSummary.orEmpty()
            Card(
                modifier = Modifier.weight(1f),
                colors = CardDefaults.cardColors(
                    containerColor = when (imReady) {
                        true -> MaterialTheme.colorScheme.secondaryContainer
                        false -> MaterialTheme.colorScheme.tertiaryContainer
                        null -> MaterialTheme.colorScheme.surfaceVariant
                    }
                )
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Icon(
                            if (imReady == true) Icons.Default.CheckCircle else Icons.Default.Warning,
                            contentDescription = null
                        )
                        Text("I/M Readiness", style = MaterialTheme.typography.labelMedium)
                    }
                    Text(
                        imSummary.ifBlank { "Poll ECU to check" },
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        telemetry?.distanceSinceClearMiles?.let { tripMiles ->
            Text(
                "OBD2 Distance Since Codes Cleared (PID 0x31): $tripMiles miles",
                style = MaterialTheme.typography.bodySmall
            )
        }

        // Trouble Codes (Offline Dictionary + Clear with Freeze Frame Protection)
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Trouble Codes (${allCodes.size})", style = MaterialTheme.typography.titleMedium)
                    if (allCodes.isNotEmpty() && stage == ObdConnectionStage.READY) {
                        OutlinedButton(onClick = { showClearConfirm = true }) {
                            Icon(Icons.Default.DeleteSweep, contentDescription = null)
                            Text(" Clear Codes")
                        }
                    }
                }

                if (allCodes.isEmpty()) {
                    Text("No active or pending trouble codes.", style = MaterialTheme.typography.bodySmall)
                } else {
                    allCodes.forEach { code ->
                        val entry = remember(code) { viewModel.lookupDtc(code) }
                        val tag = if (code in storedCodes) "Stored" else "Pending"
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("${entry.code} ($tag) — ${entry.title}", fontWeight = FontWeight.Bold)
                            Text(entry.description, style = MaterialTheme.typography.bodySmall)
                            if (entry.likelyParts.isNotEmpty()) {
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    entry.likelyParts.forEach { part ->
                                        AssistChip(
                                            onClick = {
                                                val url = AmazonLinkBuilder.searchByVehicleAndPart(
                                                    vehicle.year, vehicle.make, vehicle.model, part
                                                )
                                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                                            },
                                            label = { Text(part) },
                                            leadingIcon = { Icon(Icons.Default.ShoppingCart, contentDescription = null) }
                                        )
                                    }
                                }
                            }
                            HorizontalDivider()
                        }
                    }
                }

                // Ask Gemini section
                OutlinedTextField(
                    value = userNote,
                    onValueChange = { userNote = it },
                    label = { Text("Symptom note for Gemini (e.g. rough idle when cold)") },
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            viewModel.askGeminiForDiagnosis(vehicle, allCodes, latestSnapshot, userNote)
                        },
                        enabled = !isBusy,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null)
                        Text(" Ask Gemini")
                    }
                    OutlinedButton(
                        onClick = { showChatDrawer = true },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Follow-up Chat")
                    }
                }
            }
        }

        if (isBusy) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())

        geminiResult?.let { diag ->
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Gemini AI Diagnosis — ${diag.severity}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(diag.summary, style = MaterialTheme.typography.bodyMedium)
                    Text("Likely Causes:", fontWeight = FontWeight.SemiBold)
                    diag.likelyCauses.forEachIndexed { idx, c -> Text("${idx + 1}. $c", style = MaterialTheme.typography.bodySmall) }
                    Text("Driveway DIY Checks:", fontWeight = FontWeight.SemiBold)
                    diag.diyChecks.forEachIndexed { idx, c -> Text("${idx + 1}. $c", style = MaterialTheme.typography.bodySmall) }
                    if (diag.recommendedParts.isNotEmpty()) {
                        Text("Recommended Parts (Tap to search Amazon):", fontWeight = FontWeight.SemiBold)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            diag.recommendedParts.forEach { part ->
                                AssistChip(
                                    onClick = {
                                        val url = AmazonLinkBuilder.searchByVehicleAndPart(
                                            vehicle.year, vehicle.make, vehicle.model, part
                                        )
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                                    },
                                    label = { Text(part) },
                                    leadingIcon = { Icon(Icons.Default.ShoppingCart, contentDescription = null) }
                                )
                            }
                        }
                    }
                }
            }
        }

        // Freeze Frame History
        if (snapshots.isNotEmpty()) {
            Text("Saved Freeze Frame History", style = MaterialTheme.typography.titleSmall)
            val sdf = remember { SimpleDateFormat("MMM d, yyyy h:mm a", Locale.US) }
            snapshots.take(5).forEach { snap ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text(
                            "${sdf.format(Date(snap.timestamp))} ${if (snap.wasCleared) "(Cleared)" else ""}",
                            fontWeight = FontWeight.SemiBold,
                            style = MaterialTheme.typography.bodySmall
                        )
                        Text(
                            "RPM: ${snap.rpm ?: "—"} | Coolant: ${snap.coolantTempC?.let { "$it°C" } ?: "—"} | Speed: ${snap.speedKmh ?: "—"} km/h | STFT: ${snap.shortTermFuelTrimPct ?: "—"}% | LTFT: ${snap.longTermFuelTrimPct ?: "—"}%",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        }
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = { Text("Clear Trouble Codes?") },
            text = { Text("Your Freeze Frame snapshot has already been saved to this vehicle's diagnostic history. Proceed with Mode 04 Clear DTCs?") },
            confirmButton = {
                Button(onClick = {
                    viewModel.clearObd2Codes(vehicle.id)
                    showClearConfirm = false
                }) {
                    Text("Clear Codes")
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) { Text("Cancel") }
            }
        )
    }

    if (showChatDrawer) {
        ModalBottomSheet(onDismissRequest = { showChatDrawer = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Gemini Repair Follow-Up", style = MaterialTheme.typography.titleMedium)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(260.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (chatHistory.isEmpty()) {
                        Text("Ask any follow-up question about tools, torque specs, or troubleshooting steps.", style = MaterialTheme.typography.bodySmall)
                    }
                    chatHistory.forEach { turn ->
                        Surface(
                            color = if (turn.isUser) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = (if (turn.isUser) "You: " else "Mechanic: ") + turn.text,
                                modifier = Modifier.padding(10.dp),
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = chatInput,
                        onValueChange = { chatInput = it },
                        label = { Text("Ask a follow-up...") },
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = {
                        viewModel.sendFollowUpChat(vehicle, chatInput)
                        chatInput = ""
                    }) {
                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send")
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }
}
