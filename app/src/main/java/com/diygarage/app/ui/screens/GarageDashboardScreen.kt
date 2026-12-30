package com.diygarage.app.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.FileProvider
import java.io.File
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.windowsizeclass.WindowSizeClass
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.diygarage.app.data.local.entity.MaintenanceTaskEntity
import com.diygarage.app.data.local.entity.ServiceLogEntity
import com.diygarage.app.data.local.entity.VehicleEntity
import com.diygarage.app.data.local.entity.VehicleSpecEntity
import com.diygarage.app.domain.AmazonLinkBuilder
import com.diygarage.app.domain.MaintenanceCalculator
import com.diygarage.app.domain.NhtsaLinks
import com.diygarage.app.domain.TaskUrgency
import com.diygarage.app.ui.GarageViewModel
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
fun GarageDashboardScreen(
    windowSizeClass: WindowSizeClass,
    viewModel: GarageViewModel
) {
    val isTwoPane = windowSizeClass.widthSizeClass != WindowWidthSizeClass.Compact

    val vehicles by viewModel.vehicles.collectAsStateWithLifecycle()
    val selectedVehicle by viewModel.selectedVehicle.collectAsStateWithLifecycle()
    val selectedSpec by viewModel.selectedVehicleSpec.collectAsStateWithLifecycle()
    val tasks by viewModel.selectedVehicleTasks.collectAsStateWithLifecycle()
    val logs by viewModel.selectedVehicleLogs.collectAsStateWithLifecycle()
    val snapshots by viewModel.selectedVehicleDiagnostics.collectAsStateWithLifecycle()
    val fleetYearlyCost by viewModel.fleetYearlyCost.collectAsStateWithLifecycle()
    val showArchived by viewModel.showArchived.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()

    var showAddVehicle by remember { mutableStateOf(false) }
    var compactShowDetail by remember { mutableStateOf(false) }

    if (isTwoPane) {
        // Galaxy Z Fold6 Unfolded Inner Screen: Two-pane Master/Detail
        Row(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .weight(0.38f)
                    .fillMaxHeight()
            ) {
                VehicleMasterList(
                    vehicles = vehicles,
                    selectedVehicleId = selectedVehicle?.id,
                    fleetYearlyCost = fleetYearlyCost,
                    showArchived = showArchived,
                    hasServerSync = settings.syncServerUrl.isNotBlank(),
                    onSyncNow = { viewModel.syncWithServerNow() },
                    onToggleArchived = { viewModel.toggleShowArchived() },
                    onSelectVehicle = { viewModel.selectVehicle(it) },
                    onAddVehicle = { showAddVehicle = true }
                )
            }
            HorizontalDivider(
                modifier = Modifier
                    .fillMaxHeight()
                    .width(1.dp)
            )
            Box(
                modifier = Modifier
                    .weight(0.62f)
                    .fillMaxHeight()
            ) {
                val v = selectedVehicle
                if (v == null) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("Select a vehicle from your garage")
                    }
                } else {
                    VehicleDetailPane(
                        vehicle = v,
                        spec = selectedSpec,
                        tasks = tasks,
                        logs = logs,
                        snapshots = snapshots,
                        showBackButton = false,
                        onBack = {},
                        viewModel = viewModel
                    )
                }
            }
        }
    } else {
        // Galaxy Z Fold6 Cover Screen: Single-column Master -> Detail
        val v = selectedVehicle
        if (compactShowDetail && v != null) {
            VehicleDetailPane(
                vehicle = v,
                spec = selectedSpec,
                tasks = tasks,
                logs = logs,
                snapshots = snapshots,
                showBackButton = true,
                onBack = { compactShowDetail = false },
                viewModel = viewModel
            )
        } else {
                VehicleMasterList(
                vehicles = vehicles,
                selectedVehicleId = selectedVehicle?.id,
                fleetYearlyCost = fleetYearlyCost,
                showArchived = showArchived,
                hasServerSync = settings.syncServerUrl.isNotBlank(),
                onSyncNow = { viewModel.syncWithServerNow() },
                onToggleArchived = { viewModel.toggleShowArchived() },
                onSelectVehicle = {
                    viewModel.selectVehicle(it)
                    compactShowDetail = true
                },
                onAddVehicle = { showAddVehicle = true }
            )
        }
    }

    if (showAddVehicle) {
        AddVehicleDialog(
            viewModel = viewModel,
            onDismiss = { showAddVehicle = false }
        )
    }
}

@Composable
private fun VehicleMasterList(
    vehicles: List<VehicleEntity>,
    selectedVehicleId: Long?,
    fleetYearlyCost: Double,
    showArchived: Boolean,
    hasServerSync: Boolean,
    onSyncNow: () -> Unit,
    onToggleArchived: () -> Unit,
    onSelectVehicle: (Long) -> Unit,
    onAddVehicle: () -> Unit
) {
    Scaffold(
        floatingActionButton = {
            FloatingActionButton(onClick = onAddVehicle) {
                Icon(Icons.Default.Add, contentDescription = "Add Vehicle")
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("My Garage", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                        Text(
                            "Fleet YTD Parts: $${"%.2f".format(Locale.US, fleetYearlyCost)}",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (hasServerSync) {
                            IconButton(onClick = onSyncNow) {
                                Icon(Icons.Default.Sync, contentDescription = "Sync with Server")
                            }
                        }
                        FilterChip(
                            selected = showArchived,
                            onClick = onToggleArchived,
                            label = { Text("Archived") }
                        )
                    }
                }
            }
            items(vehicles, key = { it.id }) { vehicle ->
                val isSelected = vehicle.id == selectedVehicleId
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelectVehicle(vehicle.id) },
                    colors = CardDefaults.cardColors(
                        containerColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant
                    )
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(vehicle.nickname, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            if (vehicle.isArchived) {
                                Text("Archived", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                        Text(
                            "${vehicle.year} ${vehicle.make} ${vehicle.model} • ${vehicle.engine}",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Text(
                            "${vehicle.currentOdometer} mi" +
                                if (vehicle.obdMacAddress.isNotBlank()) " • OBD2: ${vehicle.obdMacAddress}" else " • No OBD2 paired",
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun VehicleDetailPane(
    vehicle: VehicleEntity,
    spec: VehicleSpecEntity?,
    tasks: List<MaintenanceTaskEntity>,
    logs: List<ServiceLogEntity>,
    snapshots: List<com.diygarage.app.data.local.entity.DiagnosticSnapshotEntity>,
    showBackButton: Boolean,
    onBack: () -> Unit,
    viewModel: GarageViewModel
) {
    val context = LocalContext.current
    var selectedSubTab by remember { mutableIntStateOf(0) }
    var activeJobCardTask by remember { mutableStateOf<MaintenanceTaskEntity?>(null) }
    var showEditSpecs by remember { mutableStateOf(false) }
    var showEditVehicle by remember { mutableStateOf(false) }
    var showEditOdo by remember { mutableStateOf(false) }
    var showPairBle by remember { mutableStateOf(false) }
    var showAddTask by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    val stickerTempFile = remember(context) {
        val dir = File(context.filesDir, "photos").apply { mkdirs() }
        File(dir, "door_sticker_tmp.jpg")
    }
    val stickerTempUri = remember(context, stickerTempFile) {
        FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            stickerTempFile
        )
    }
    val doorStickerCamera = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicture()
    ) { success ->
        if (success && stickerTempFile.exists()) {
            val bytes = stickerTempFile.readBytes()
            stickerTempFile.delete()
            viewModel.scanDoorJambPhoto(vehicle, bytes)
        } else {
            stickerTempFile.delete()
        }
    }

    val plateTempFile = remember(context) {
        val dir = File(context.filesDir, "photos").apply { mkdirs() }
        File(dir, "plate_tmp.jpg")
    }
    val plateTempUri = remember(context, plateTempFile) {
        FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            plateTempFile
        )
    }
    val plateCamera = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicture()
    ) { success ->
        if (success && plateTempFile.exists()) {
            val bytes = plateTempFile.readBytes()
            plateTempFile.delete()
            viewModel.scanLicensePlatePhoto(vehicle, bytes)
        } else {
            plateTempFile.delete()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                if (showBackButton) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
                Column {
                    Text(vehicle.nickname, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text("${vehicle.year} ${vehicle.make} ${vehicle.model} (${vehicle.engine})", style = MaterialTheme.typography.bodySmall)
                    val metaParts = listOfNotNull(
                        vehicle.licensePlate.takeIf { it.isNotBlank() }?.let { "Plate: $it" },
                        vehicle.paintCode.takeIf { it.isNotBlank() }?.let { "Paint: $it" }
                    )
                    if (metaParts.isNotEmpty()) {
                        Text(metaParts.joinToString(" • "), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
            Row {
                IconButton(onClick = { showEditVehicle = true }) {
                    Icon(Icons.Default.Edit, contentDescription = "Edit Vehicle")
                }
                IconButton(onClick = { viewModel.archiveVehicle(vehicle.id, !vehicle.isArchived) }) {
                    Icon(
                        if (vehicle.isArchived) Icons.Default.Unarchive else Icons.Default.Archive,
                        contentDescription = if (vehicle.isArchived) "Unarchive" else "Archive"
                    )
                }
                IconButton(onClick = { showDeleteConfirm = true }) {
                    Icon(Icons.Default.Delete, contentDescription = "Delete Vehicle")
                }
            }
        }

        // Quick Action Bar (2 rows of 3 compact buttons)
        val compactBtnPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                OutlinedButton(
                    onClick = { showEditOdo = true },
                    contentPadding = compactBtnPadding,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.Edit, contentDescription = null)
                    Text(" ${vehicle.currentOdometer} mi", maxLines = 1, softWrap = false)
                }
                OutlinedButton(
                    onClick = { showPairBle = true },
                    contentPadding = compactBtnPadding,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.Bluetooth, contentDescription = null)
                    Text(
                        if (vehicle.obdMacAddress.isBlank()) " Pair OBD2" else " Re-pair",
                        maxLines = 1,
                        softWrap = false
                    )
                }
                OutlinedButton(
                    onClick = { showEditVehicle = true },
                    contentPadding = compactBtnPadding,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.Info, contentDescription = null)
                    Text(" Vehicle Info", maxLines = 1, softWrap = false)
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        doorStickerCamera.launch(stickerTempUri)
                    },
                    contentPadding = compactBtnPadding,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.PhotoCamera, contentDescription = "Scan Door Sticker")
                    Text(" Sticker", maxLines = 1, softWrap = false)
                }
                OutlinedButton(
                    onClick = {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(NhtsaLinks.recallCheckUrl(vehicle.vin))))
                    },
                    contentPadding = compactBtnPadding,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = "NHTSA Recalls")
                    Text(" Recalls", maxLines = 1, softWrap = false)
                }
                OutlinedButton(
                    onClick = { plateCamera.launch(plateTempUri) },
                    contentPadding = compactBtnPadding,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.PhotoCamera, contentDescription = "Update License Plate")
                    Text(" Update License Plate", maxLines = 1, softWrap = false)
                }
            }
        }

        TabRow(selectedTabIndex = selectedSubTab) {
            Tab(selected = selectedSubTab == 0, onClick = { selectedSubTab = 0 }, text = { Text("Service", maxLines = 1, softWrap = false) })
            Tab(selected = selectedSubTab == 1, onClick = { selectedSubTab = 1 }, text = { Text("OBD2 & AI", maxLines = 1, softWrap = false) })
            Tab(selected = selectedSubTab == 2, onClick = { selectedSubTab = 2 }, text = { Text("Specs", maxLines = 1, softWrap = false) })
            Tab(selected = selectedSubTab == 3, onClick = { selectedSubTab = 3 }, text = { Text("History", maxLines = 1, softWrap = false) })
        }

        Box(modifier = Modifier.weight(1f)) {
            when (selectedSubTab) {
                0 -> MaintenanceTab(
                    vehicle = vehicle,
                    tasks = tasks,
                    onOpenTask = { activeJobCardTask = it },
                    onAddTask = { showAddTask = true }
                )
                1 -> ObdDiagnosticsTab(
                    vehicle = vehicle,
                    snapshots = snapshots,
                    viewModel = viewModel
                )
                2 -> CachedSpecsTab(
                    vehicle = vehicle,
                    spec = spec,
                    onEditSpecs = { showEditSpecs = true }
                )
                3 -> ServiceHistoryTab(logs = logs)
            }
        }
    }

    activeJobCardTask?.let { task ->
        JobCardDialog(
            task = task,
            vehicle = vehicle,
            spec = spec,
            viewModel = viewModel,
            onDismiss = { activeJobCardTask = null }
        )
    }

    if (showEditSpecs) {
        EditSpecsDialog(
            vehicle = vehicle,
            existingSpec = spec,
            viewModel = viewModel,
            onDismiss = { showEditSpecs = false }
        )
    }

    if (showEditVehicle) {
        EditVehicleDialog(
            vehicle = vehicle,
            viewModel = viewModel,
            onDismiss = { showEditVehicle = false }
        )
    }

    if (showPairBle) {
        VeepeakPairingDialog(
            vehicle = vehicle,
            viewModel = viewModel,
            onDismiss = { showPairBle = false }
        )
    }

    if (showAddTask) {
        AddCustomTaskDialog(
            vehicleId = vehicle.id,
            currentOdometer = vehicle.currentOdometer,
            viewModel = viewModel,
            onDismiss = { showAddTask = false }
        )
    }

    if (showEditOdo) {
        var odoInput by remember { mutableStateOf(vehicle.currentOdometer.toString()) }
        AlertDialog(
            onDismissRequest = { showEditOdo = false },
            title = { Text("Update Odometer — ${vehicle.nickname}") },
            text = {
                OutlinedTextField(
                    value = odoInput,
                    onValueChange = { odoInput = it },
                    label = { Text("Current Mileage") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true
                )
            },
            confirmButton = {
                Button(onClick = {
                    odoInput.toIntOrNull()?.let { viewModel.updateOdometer(vehicle.id, it) }
                    showEditOdo = false
                }) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showEditOdo = false }) { Text("Cancel") }
            }
        )
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete ${vehicle.nickname}?") },
            text = { Text("This permanently deletes this vehicle, its cached specs, maintenance tasks, service logs, and diagnostic history.") },
            confirmButton = {
                Button(onClick = {
                    viewModel.deleteVehicle(vehicle)
                    showDeleteConfirm = false
                }) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun MaintenanceTab(
    vehicle: VehicleEntity,
    tasks: List<MaintenanceTaskEntity>,
    onOpenTask: (MaintenanceTaskEntity) -> Unit,
    onAddTask: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("DIY Recipe Cards", style = MaterialTheme.typography.titleMedium)
                OutlinedButton(onClick = onAddTask) {
                    Icon(Icons.Default.Add, contentDescription = null)
                    Text(" Custom Task")
                }
            }
        }
        items(tasks, key = { it.id }) { task ->
            val status = remember(task, vehicle.currentOdometer) {
                MaintenanceCalculator.computeDueStatus(task, vehicle.currentOdometer)
            }
            val cardColor = when (status.urgency) {
                TaskUrgency.OVERDUE -> MaterialTheme.colorScheme.errorContainer
                TaskUrgency.DUE_SOON -> MaterialTheme.colorScheme.tertiaryContainer
                TaskUrgency.OK -> MaterialTheme.colorScheme.surfaceVariant
            }
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpenTask(task) },
                colors = CardDefaults.cardColors(containerColor = cardColor)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(task.title, fontWeight = FontWeight.Bold)
                        Text(status.summaryText, style = MaterialTheme.typography.bodySmall)
                    }
                    Badge {
                        Text(
                            when (status.urgency) {
                                TaskUrgency.OVERDUE -> "OVERDUE"
                                TaskUrgency.DUE_SOON -> "DUE SOON"
                                TaskUrgency.OK -> "OK"
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CachedSpecsTab(
    vehicle: VehicleEntity,
    spec: VehicleSpecEntity?,
    onEditSpecs: () -> Unit
) {
    val context = LocalContext.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Cached Vehicle Specs (Offline)", style = MaterialTheme.typography.titleMedium)
            OutlinedButton(onClick = onEditSpecs) {
                Icon(Icons.Default.Edit, contentDescription = null)
                Text(" Edit / Re-fetch")
            }
        }

        if (spec == null) {
            Text("No cached specs yet. Tap Edit / Re-fetch to add or fetch from Gemini.")
        } else {
            val rows = listOf(
                "License Plate" to vehicle.licensePlate,
                "VIN" to vehicle.vin,
                "Paint Code / Color" to vehicle.paintCode,
                "Trim Code" to vehicle.trimCode,
                "Build Date" to vehicle.buildDate,
                "GVWR" to vehicle.gvwr,
                "Oil Weight" to spec.oilWeight,
                "Oil Capacity" to spec.oilCapacityQuarts,
                "Oil Filter Part #" to spec.oilFilterPart,
                "Drain Plug Washer #" to spec.drainPlugWasherPart,
                "Drain Plug Size" to spec.drainPlugSizeMm,
                "Drain Plug Torque" to spec.drainPlugTorqueFtLbs,
                "Driver Wiper" to spec.wiperDriverInches,
                "Passenger Wiper" to spec.wiperPassengerInches,
                "Rear Wiper" to spec.wiperRearInches,
                "Wiper Connector" to spec.wiperConnectorType,
                "Engine Air Filter #" to spec.engineAirFilterPart,
                "Cabin Air Filter #" to spec.cabinAirFilterPart,
                "Cabin Filter Location" to spec.cabinFilterLocationNote,
                "Brake Fluid" to spec.brakeFluidType,
                "Coolant" to spec.coolantType,
                "Tire Size & PSI" to spec.tireSizeAndPsi
            ).filter { it.second.isNotBlank() }

            rows.forEach { (label, value) ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(label, style = MaterialTheme.typography.labelMedium)
                        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                    }
                    if (label.contains("#")) {
                        IconButton(onClick = {
                            val url = AmazonLinkBuilder.searchByPartNumber(value)
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                        }) {
                            Icon(Icons.Default.ShoppingCart, contentDescription = "Search Amazon")
                        }
                    }
                }
                HorizontalDivider()
            }
        }

        if (vehicle.diyNotes.isNotBlank()) {
            Text("DIY Notes: ${vehicle.diyNotes}", style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun ServiceHistoryTab(logs: List<ServiceLogEntity>) {
    val sdf = remember { SimpleDateFormat("MMM d, yyyy", Locale.US) }
    val cal = Calendar.getInstance()
    val currentYear = cal.get(Calendar.YEAR)
    val yearlyTotal = remember(logs) {
        logs.filter {
            cal.timeInMillis = it.completedDate
            cal.get(Calendar.YEAR) == currentYear
        }.sumOf { it.partsCost }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            Text(
                "This Car's $currentYear Parts Total: $${"%.2f".format(Locale.US, yearlyTotal)}",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
        }
        if (logs.isEmpty()) {
            item {
                Text("No service logs recorded yet. Open any Maintenance Job Card to log work.", style = MaterialTheme.typography.bodySmall)
            }
        } else {
            items(logs, key = { it.id }) { log ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(log.taskTitle, fontWeight = FontWeight.Bold)
                            Text("$${"%.2f".format(Locale.US, log.partsCost)}", fontWeight = FontWeight.SemiBold)
                        }
                        Text("${sdf.format(Date(log.completedDate))} • ${log.odometer} mi", style = MaterialTheme.typography.bodySmall)
                        if (log.notes.isNotBlank()) {
                            Text(log.notes, style = MaterialTheme.typography.bodySmall)
                        }
                        log.photoUri?.let { uri ->
                            AsyncImage(
                                model = uri,
                                contentDescription = "Service receipt",
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(120.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
