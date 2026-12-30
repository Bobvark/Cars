package com.diygarage.app.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.diygarage.app.data.local.entity.MaintenanceTaskEntity
import com.diygarage.app.data.local.entity.MaintenanceTaskType
import com.diygarage.app.data.local.entity.VehicleEntity
import com.diygarage.app.data.local.entity.VehicleSpecEntity
import com.diygarage.app.domain.AmazonLinkBuilder
import com.diygarage.app.domain.MaintenanceCalculator
import com.diygarage.app.ui.GarageViewModel
import kotlinx.coroutines.launch
import java.util.UUID
import java.util.concurrent.TimeUnit

@Composable
fun AddVehicleDialog(
    viewModel: GarageViewModel,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var nickname by remember { mutableStateOf("") }
    var vin by remember { mutableStateOf("") }
    var yearStr by remember { mutableStateOf("2018") }
    var make by remember { mutableStateOf("") }
    var model by remember { mutableStateOf("") }
    var engine by remember { mutableStateOf("") }
    var odometerStr by remember { mutableStateOf("0") }
    var notes by remember { mutableStateOf("") }

    var oilWeight by remember { mutableStateOf("") }
    var oilCapacity by remember { mutableStateOf("") }
    var oilFilter by remember { mutableStateOf("") }
    var washerPart by remember { mutableStateOf("") }
    var drainSize by remember { mutableStateOf("") }
    var drainTorque by remember { mutableStateOf("") }
    var wiperDriver by remember { mutableStateOf("") }
    var wiperPassenger by remember { mutableStateOf("") }
    var wiperRear by remember { mutableStateOf("") }
    var wiperConnector by remember { mutableStateOf("") }
    var engineAirFilter by remember { mutableStateOf("") }
    var cabinAirFilter by remember { mutableStateOf("") }
    var cabinNote by remember { mutableStateOf("") }
    var brakeFluid by remember { mutableStateOf("") }
    var coolantType by remember { mutableStateOf("") }
    var tireSizePsi by remember { mutableStateOf("") }

    var statusMsg by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Vehicle") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (loading) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                statusMsg?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                }

                OutlinedTextField(
                    value = vin,
                    onValueChange = { vin = it.uppercase() },
                    label = { Text("VIN (17 chars, optional)") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                OutlinedButton(
                    onClick = {
                        scope.launch {
                            loading = true
                            val res = viewModel.decodeVin(vin)
                            loading = false
                            res.onSuccess { d ->
                                d.year?.let { yearStr = it.toString() }
                                make = d.make
                                model = d.model
                                engine = d.engine
                                if (nickname.isBlank()) nickname = "${d.make} ${d.model}".trim()
                                statusMsg = "Decoded VIN via NHTSA vPIC"
                            }.onFailure {
                                statusMsg = "VIN lookup failed (offline or invalid): ${it.message}. Enter details manually."
                            }
                        }
                    },
                    enabled = vin.trim().length == 17 && !loading,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("1-Tap NHTSA VIN Lookup")
                }

                OutlinedTextField(
                    value = nickname,
                    onValueChange = { nickname = it },
                    label = { Text("Nickname *") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = yearStr,
                        onValueChange = { yearStr = it },
                        label = { Text("Year *") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = odometerStr,
                        onValueChange = { odometerStr = it },
                        label = { Text("Odometer") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                        singleLine = true
                    )
                }
                OutlinedTextField(
                    value = make,
                    onValueChange = { make = it },
                    label = { Text("Make *") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                OutlinedTextField(
                    value = model,
                    onValueChange = { model = it },
                    label = { Text("Model *") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                OutlinedTextField(
                    value = engine,
                    onValueChange = { engine = it },
                    label = { Text("Engine (e.g. 2.5L I4)") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )

                Button(
                    onClick = {
                        val yr = yearStr.toIntOrNull() ?: 2018
                        scope.launch {
                            loading = true
                            val res = viewModel.fetchSpecsOnceFromGemini(yr, make, model, engine)
                            loading = false
                            res.onSuccess { s ->
                                oilWeight = s.oilWeight
                                oilCapacity = s.oilCapacityQuarts
                                oilFilter = s.oilFilterPart
                                washerPart = s.drainPlugWasherPart
                                drainSize = s.drainPlugSizeMm
                                drainTorque = s.drainPlugTorqueFtLbs
                                wiperDriver = s.wiperDriverInches
                                wiperPassenger = s.wiperPassengerInches
                                wiperRear = s.wiperRearInches
                                wiperConnector = s.wiperConnectorType
                                engineAirFilter = s.engineAirFilterPart
                                cabinAirFilter = s.cabinAirFilterPart
                                cabinNote = s.cabinFilterLocationNote
                                brakeFluid = s.brakeFluidType
                                coolantType = s.coolantType
                                tireSizePsi = s.tireSizeAndPsi
                                statusMsg = "Fetched specs! Verify or edit below before saving."
                            }.onFailure {
                                statusMsg = "Gemini spec fetch failed: ${it.message}"
                            }
                        }
                    },
                    enabled = make.isNotBlank() && model.isNotBlank() && !loading,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.AutoAwesome, contentDescription = null)
                    Text(" Fetch Maintenance Specs (Once)")
                }

                HorizontalDivider()
                Text("Maintenance Specs (Cached Locally)", style = MaterialTheme.typography.titleSmall)
                OutlinedTextField(oilWeight, { oilWeight = it }, label = { Text("Oil Weight") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(oilCapacity, { oilCapacity = it }, label = { Text("Oil Capacity (qt)") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(oilFilter, { oilFilter = it }, label = { Text("Oil Filter Part #") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(washerPart, { washerPart = it }, label = { Text("Crush Washer Part #") }, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(drainSize, { drainSize = it }, label = { Text("Plug Size (mm)") }, modifier = Modifier.weight(1f))
                    OutlinedTextField(drainTorque, { drainTorque = it }, label = { Text("Torque (ft-lbs)") }, modifier = Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(wiperDriver, { wiperDriver = it }, label = { Text("Driver Wiper") }, modifier = Modifier.weight(1f))
                    OutlinedTextField(wiperPassenger, { wiperPassenger = it }, label = { Text("Pass. Wiper") }, modifier = Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(wiperRear, { wiperRear = it }, label = { Text("Rear Wiper") }, modifier = Modifier.weight(1f))
                    OutlinedTextField(wiperConnector, { wiperConnector = it }, label = { Text("Connector") }, modifier = Modifier.weight(1f))
                }
                OutlinedTextField(engineAirFilter, { engineAirFilter = it }, label = { Text("Engine Air Filter #") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(cabinAirFilter, { cabinAirFilter = it }, label = { Text("Cabin Air Filter #") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(cabinNote, { cabinNote = it }, label = { Text("Cabin Filter Location Note") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(brakeFluid, { brakeFluid = it }, label = { Text("Brake Fluid Type") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(coolantType, { coolantType = it }, label = { Text("Coolant Type") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(tireSizePsi, { tireSizePsi = it }, label = { Text("Tire Size & PSI") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(notes, { notes = it }, label = { Text("DIY Notes") }, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val vehicle = VehicleEntity(
                        nickname = nickname.ifBlank { "$make $model".trim() },
                        year = yearStr.toIntOrNull() ?: 2018,
                        make = make.trim(),
                        model = model.trim(),
                        engine = engine.trim(),
                        vin = vin.trim().uppercase(),
                        currentOdometer = odometerStr.toIntOrNull() ?: 0,
                        diyNotes = notes.trim()
                    )
                    val spec = VehicleSpecEntity(
                        vehicleId = 0L,
                        oilWeight = oilWeight.trim(),
                        oilCapacityQuarts = oilCapacity.trim(),
                        oilFilterPart = oilFilter.trim(),
                        drainPlugWasherPart = washerPart.trim(),
                        drainPlugSizeMm = drainSize.trim(),
                        drainPlugTorqueFtLbs = drainTorque.trim(),
                        wiperDriverInches = wiperDriver.trim(),
                        wiperPassengerInches = wiperPassenger.trim(),
                        wiperRearInches = wiperRear.trim(),
                        wiperConnectorType = wiperConnector.trim(),
                        engineAirFilterPart = engineAirFilter.trim(),
                        cabinAirFilterPart = cabinAirFilter.trim(),
                        cabinFilterLocationNote = cabinNote.trim(),
                        brakeFluidType = brakeFluid.trim(),
                        coolantType = coolantType.trim(),
                        tireSizeAndPsi = tireSizePsi.trim()
                    )
                    viewModel.saveNewVehicle(vehicle, spec)
                    onDismiss()
                },
                enabled = make.isNotBlank() && model.isNotBlank()
            ) {
                Text("Save Vehicle")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun EditSpecsDialog(
    vehicle: VehicleEntity,
    existingSpec: VehicleSpecEntity?,
    viewModel: GarageViewModel,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val s = existingSpec ?: VehicleSpecEntity(vehicleId = vehicle.id)
    var oilWeight by remember { mutableStateOf(s.oilWeight) }
    var oilCapacity by remember { mutableStateOf(s.oilCapacityQuarts) }
    var oilFilter by remember { mutableStateOf(s.oilFilterPart) }
    var washerPart by remember { mutableStateOf(s.drainPlugWasherPart) }
    var drainSize by remember { mutableStateOf(s.drainPlugSizeMm) }
    var drainTorque by remember { mutableStateOf(s.drainPlugTorqueFtLbs) }
    var wiperDriver by remember { mutableStateOf(s.wiperDriverInches) }
    var wiperPassenger by remember { mutableStateOf(s.wiperPassengerInches) }
    var wiperRear by remember { mutableStateOf(s.wiperRearInches) }
    var wiperConnector by remember { mutableStateOf(s.wiperConnectorType) }
    var engineAirFilter by remember { mutableStateOf(s.engineAirFilterPart) }
    var cabinAirFilter by remember { mutableStateOf(s.cabinAirFilterPart) }
    var cabinNote by remember { mutableStateOf(s.cabinFilterLocationNote) }
    var brakeFluid by remember { mutableStateOf(s.brakeFluidType) }
    var coolantType by remember { mutableStateOf(s.coolantType) }
    var tireSizePsi by remember { mutableStateOf(s.tireSizeAndPsi) }
    var loading by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit Specs — ${vehicle.nickname}") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (loading) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                msg?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary) }

                OutlinedButton(
                    onClick = {
                        scope.launch {
                            loading = true
                            val res = viewModel.fetchSpecsOnceFromGemini(vehicle.year, vehicle.make, vehicle.model, vehicle.engine)
                            loading = false
                            res.onSuccess { fetched ->
                                oilWeight = fetched.oilWeight
                                oilCapacity = fetched.oilCapacityQuarts
                                oilFilter = fetched.oilFilterPart
                                washerPart = fetched.drainPlugWasherPart
                                drainSize = fetched.drainPlugSizeMm
                                drainTorque = fetched.drainPlugTorqueFtLbs
                                wiperDriver = fetched.wiperDriverInches
                                wiperPassenger = fetched.wiperPassengerInches
                                wiperRear = fetched.wiperRearInches
                                wiperConnector = fetched.wiperConnectorType
                                engineAirFilter = fetched.engineAirFilterPart
                                cabinAirFilter = fetched.cabinAirFilterPart
                                cabinNote = fetched.cabinFilterLocationNote
                                brakeFluid = fetched.brakeFluidType
                                coolantType = fetched.coolantType
                                tireSizePsi = fetched.tireSizeAndPsi
                                msg = "Re-fetched specs. Review and tap Save."
                            }.onFailure {
                                msg = "Re-fetch failed: ${it.message}"
                            }
                        }
                    },
                    enabled = !loading,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.AutoAwesome, contentDescription = null)
                    Text(" Re-fetch Specs from Gemini")
                }

                OutlinedTextField(oilWeight, { oilWeight = it }, label = { Text("Oil Weight") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(oilCapacity, { oilCapacity = it }, label = { Text("Oil Capacity (qt)") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(oilFilter, { oilFilter = it }, label = { Text("Oil Filter Part #") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(washerPart, { washerPart = it }, label = { Text("Crush Washer Part #") }, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(drainSize, { drainSize = it }, label = { Text("Plug Size") }, modifier = Modifier.weight(1f))
                    OutlinedTextField(drainTorque, { drainTorque = it }, label = { Text("Torque") }, modifier = Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(wiperDriver, { wiperDriver = it }, label = { Text("Driver Wiper") }, modifier = Modifier.weight(1f))
                    OutlinedTextField(wiperPassenger, { wiperPassenger = it }, label = { Text("Pass. Wiper") }, modifier = Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(wiperRear, { wiperRear = it }, label = { Text("Rear Wiper") }, modifier = Modifier.weight(1f))
                    OutlinedTextField(wiperConnector, { wiperConnector = it }, label = { Text("Connector") }, modifier = Modifier.weight(1f))
                }
                OutlinedTextField(engineAirFilter, { engineAirFilter = it }, label = { Text("Engine Air Filter #") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(cabinAirFilter, { cabinAirFilter = it }, label = { Text("Cabin Air Filter #") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(cabinNote, { cabinNote = it }, label = { Text("Cabin Filter Location Note") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(brakeFluid, { brakeFluid = it }, label = { Text("Brake Fluid Type") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(coolantType, { coolantType = it }, label = { Text("Coolant Type") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(tireSizePsi, { tireSizePsi = it }, label = { Text("Tire Size & PSI") }, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(onClick = {
                viewModel.saveVehicleSpecs(
                    VehicleSpecEntity(
                        vehicleId = vehicle.id,
                        oilWeight = oilWeight.trim(),
                        oilCapacityQuarts = oilCapacity.trim(),
                        oilFilterPart = oilFilter.trim(),
                        drainPlugWasherPart = washerPart.trim(),
                        drainPlugSizeMm = drainSize.trim(),
                        drainPlugTorqueFtLbs = drainTorque.trim(),
                        wiperDriverInches = wiperDriver.trim(),
                        wiperPassengerInches = wiperPassenger.trim(),
                        wiperRearInches = wiperRear.trim(),
                        wiperConnectorType = wiperConnector.trim(),
                        engineAirFilterPart = engineAirFilter.trim(),
                        cabinAirFilterPart = cabinAirFilter.trim(),
                        cabinFilterLocationNote = cabinNote.trim(),
                        brakeFluidType = brakeFluid.trim(),
                        coolantType = coolantType.trim(),
                        tireSizeAndPsi = tireSizePsi.trim()
                    )
                )
                onDismiss()
            }) {
                Text("Save Specs")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun JobCardDialog(
    task: MaintenanceTaskEntity,
    vehicle: VehicleEntity,
    spec: VehicleSpecEntity?,
    viewModel: GarageViewModel,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var odometerStr by remember { mutableStateOf(vehicle.currentOdometer.toString()) }
    var costStr by remember { mutableStateOf("0.00") }
    var notes by remember { mutableStateOf(task.quickNotes) }
    var photoUri by remember { mutableStateOf<String?>(null) }
    var markNextcloudComplete by remember { mutableStateOf(false) }

    val photoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) photoUri = uri.toString()
    }

    val specPairs = remember(task, spec) {
        MaintenanceCalculator.resolveTaskPartsAndSpecs(task, vehicle, spec)
    }
    val amazonUrl = remember(task, vehicle, spec) {
        MaintenanceCalculator.primaryAmazonSearchUrl(task, vehicle, spec)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${task.title} — Job Card") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    "${vehicle.year} ${vehicle.make} ${vehicle.model} (${vehicle.engine})",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold
                )

                if (specPairs.isNotEmpty()) {
                    Text("Specs & Part Numbers:", style = MaterialTheme.typography.labelLarge)
                    specPairs.forEach { (label, value) ->
                        Text("• $label: $value", style = MaterialTheme.typography.bodySmall)
                    }
                }
                if (task.toolsNeeded.isNotBlank()) {
                    Text("Tools Needed: ${task.toolsNeeded}", style = MaterialTheme.typography.bodySmall)
                }
                if (task.torqueSpecs.isNotBlank()) {
                    Text("Torque Specs: ${task.torqueSpecs}", style = MaterialTheme.typography.bodySmall)
                }

                OutlinedButton(
                    onClick = {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(amazonUrl)))
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.ShoppingCart, contentDescription = null)
                    Text(" Search Parts on Amazon")
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { viewModel.syncTaskToNextcloud(task, vehicle) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.CloudUpload, contentDescription = null)
                        Text(" Nextcloud")
                    }
                    OutlinedButton(
                        onClick = {
                            val tomorrow9am = System.currentTimeMillis() + TimeUnit.DAYS.toMillis(1)
                            viewModel.scheduleCustomAlarm(task, vehicle, tomorrow9am)
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.NotificationsActive, contentDescription = null)
                        Text(" Alarm +1d")
                    }
                }

                HorizontalDivider()
                Text("Log Completion", style = MaterialTheme.typography.titleSmall)

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = odometerStr,
                        onValueChange = { odometerStr = it },
                        label = { Text("Odometer") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = costStr,
                        onValueChange = { costStr = it },
                        label = { Text("Parts Cost ($)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f),
                        singleLine = true
                    )
                }

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("DIY Notes") },
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedButton(
                    onClick = {
                        photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.PhotoCamera, contentDescription = null)
                    Text(if (photoUri == null) " Attach Receipt / Part Photo" else " Change Attached Photo")
                }

                if (photoUri != null) {
                    AsyncImage(
                        model = photoUri,
                        contentDescription = "Receipt photo",
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(140.dp)
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = markNextcloudComplete,
                        onCheckedChange = { markNextcloudComplete = it }
                    )
                    Text("Mark completed in Nextcloud Tasks", style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                viewModel.completeMaintenanceTask(
                    task = task,
                    odometer = odometerStr.toIntOrNull() ?: vehicle.currentOdometer,
                    partsCost = costStr.toDoubleOrNull() ?: 0.0,
                    notes = notes,
                    photoUri = photoUri,
                    markNextcloudComplete = markNextcloudComplete
                )
                onDismiss()
            }) {
                Text("Mark Complete")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@Composable
fun AddCustomTaskDialog(
    vehicleId: Long,
    currentOdometer: Int,
    viewModel: GarageViewModel,
    onDismiss: () -> Unit
) {
    var title by remember { mutableStateOf("") }
    var milesStr by remember { mutableStateOf("10000") }
    var daysStr by remember { mutableStateOf("365") }
    var tools by remember { mutableStateOf("") }
    var torque by remember { mutableStateOf("") }
    var partNum by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Custom Maintenance Task") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(title, { title = it }, label = { Text("Task Name *") }, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        milesStr,
                        { milesStr = it },
                        label = { Text("Interval Miles") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        daysStr,
                        { daysStr = it },
                        label = { Text("Interval Days") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(tools, { tools = it }, label = { Text("Tools Needed") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(torque, { torque = it }, label = { Text("Torque Specs") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(partNum, { partNum = it }, label = { Text("Inventory Part # (optional)") }, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    viewModel.saveMaintenanceTask(
                        MaintenanceTaskEntity(
                            vehicleId = vehicleId,
                            title = title.trim(),
                            taskType = MaintenanceTaskType.CUSTOM.name,
                            intervalMiles = milesStr.toIntOrNull(),
                            intervalDays = daysStr.toIntOrNull(),
                            lastCompletedOdometer = currentOdometer,
                            lastCompletedDate = System.currentTimeMillis(),
                            toolsNeeded = tools.trim(),
                            torqueSpecs = torque.trim(),
                            consumablePartNumber = partNum.trim().ifBlank { null },
                            nextcloudUid = "diygarage-$vehicleId-custom-${UUID.randomUUID()}"
                        )
                    )
                    onDismiss()
                },
                enabled = title.isNotBlank()
            ) {
                Text("Add Task")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}


@Composable
fun EditVehicleDialog(
    vehicle: VehicleEntity,
    viewModel: GarageViewModel,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var nickname by remember { mutableStateOf(vehicle.nickname) }
    var vin by remember { mutableStateOf(vehicle.vin) }
    var licensePlate by remember { mutableStateOf(vehicle.licensePlate) }
    var paintCode by remember { mutableStateOf(vehicle.paintCode) }
    var trimCode by remember { mutableStateOf(vehicle.trimCode) }
    var buildDate by remember { mutableStateOf(vehicle.buildDate) }
    var gvwr by remember { mutableStateOf(vehicle.gvwr) }
    var yearStr by remember { mutableStateOf(vehicle.year.toString()) }
    var make by remember { mutableStateOf(vehicle.make) }
    var model by remember { mutableStateOf(vehicle.model) }
    var engine by remember { mutableStateOf(vehicle.engine) }
    var odometerStr by remember { mutableStateOf(vehicle.currentOdometer.toString()) }
    var notes by remember { mutableStateOf(vehicle.diyNotes) }
    var loading by remember { mutableStateOf(false) }
    var statusMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit Vehicle") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (loading) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                statusMsg?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                }

                OutlinedTextField(
                    value = nickname,
                    onValueChange = { nickname = it },
                    label = { Text("Nickname * (e.g. Automatic Versa)") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                OutlinedTextField(
                    value = vin,
                    onValueChange = { vin = it.uppercase() },
                    label = { Text("VIN (17 chars)") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                OutlinedButton(
                    onClick = {
                        scope.launch {
                            loading = true
                            val res = viewModel.decodeVin(vin)
                            loading = false
                            res.onSuccess { d ->
                                d.year?.let { yearStr = it.toString() }
                                if (d.make.isNotBlank()) make = d.make
                                if (d.model.isNotBlank()) model = d.model
                                if (d.engine.isNotBlank()) engine = d.engine
                                statusMsg = "Decoded VIN via NHTSA vPIC"
                            }.onFailure {
                                statusMsg = "VIN lookup failed: ${it.message}"
                            }
                        }
                    },
                    enabled = vin.trim().length == 17 && !loading,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("1-Tap NHTSA VIN Lookup")
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = yearStr,
                        onValueChange = { yearStr = it },
                        label = { Text("Year *") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = odometerStr,
                        onValueChange = { odometerStr = it },
                        label = { Text("Odometer") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                        singleLine = true
                    )
                }
                OutlinedTextField(
                    value = make,
                    onValueChange = { make = it },
                    label = { Text("Make *") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                OutlinedTextField(
                    value = model,
                    onValueChange = { model = it },
                    label = { Text("Model *") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                OutlinedTextField(
                    value = engine,
                    onValueChange = { engine = it },
                    label = { Text("Engine") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = licensePlate,
                        onValueChange = { licensePlate = it.uppercase() },
                        label = { Text("License Plate") },
                        modifier = Modifier.weight(1f),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = paintCode,
                        onValueChange = { paintCode = it },
                        label = { Text("Paint Code / Color") },
                        modifier = Modifier.weight(1f),
                        singleLine = true
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = trimCode,
                        onValueChange = { trimCode = it },
                        label = { Text("Trim Code") },
                        modifier = Modifier.weight(1f),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = buildDate,
                        onValueChange = { buildDate = it },
                        label = { Text("Build Date") },
                        modifier = Modifier.weight(1f),
                        singleLine = true
                    )
                }
                OutlinedTextField(
                    value = gvwr,
                    onValueChange = { gvwr = it },
                    label = { Text("GVWR") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("DIY Notes") },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    viewModel.updateVehicle(
                        vehicle.copy(
                            nickname = nickname.trim().ifBlank { "$make $model".trim() },
                            vin = vin.trim().uppercase(),
                            licensePlate = licensePlate.trim().uppercase(),
                            paintCode = paintCode.trim(),
                            trimCode = trimCode.trim(),
                            buildDate = buildDate.trim(),
                            gvwr = gvwr.trim(),
                            year = yearStr.toIntOrNull() ?: vehicle.year,
                            make = make.trim(),
                            model = model.trim(),
                            engine = engine.trim(),
                            currentOdometer = odometerStr.toIntOrNull() ?: vehicle.currentOdometer,
                            diyNotes = notes.trim()
                        )
                    )
                    onDismiss()
                },
                enabled = make.isNotBlank() && model.isNotBlank()
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
