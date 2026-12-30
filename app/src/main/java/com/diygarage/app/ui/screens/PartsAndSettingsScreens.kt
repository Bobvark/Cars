package com.diygarage.app.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.diygarage.app.data.local.AppSettings
import com.diygarage.app.data.local.entity.PartsInventoryEntity
import com.diygarage.app.domain.AmazonLinkBuilder
import com.diygarage.app.ui.GarageViewModel
import kotlinx.coroutines.launch

@Composable
fun PartsShelfScreen(viewModel: GarageViewModel) {
    val context = LocalContext.current
    val inventory by viewModel.partsInventory.collectAsStateWithLifecycle()
    var showAddDialog by remember { mutableStateOf(false) }

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(onClick = { showAddDialog = true }) {
                Icon(Icons.Default.Add, contentDescription = "Add Part")
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Text("Garage Parts Shelf", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text(
                    "Shared consumables across all vehicles. Low-stock alerts trigger when quantity <= threshold (default 1).",
                    style = MaterialTheme.typography.bodySmall
                )
            }
            items(inventory, key = { it.partNumber }) { part ->
                val isLow = part.quantity <= part.lowStockThreshold
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = if (isLow) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surfaceVariant
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                if (isLow) Icon(Icons.Default.Warning, contentDescription = "Low stock", tint = MaterialTheme.colorScheme.error)
                                Text(part.name, fontWeight = FontWeight.Bold)
                            }
                            Text("${part.partNumber} • ${part.category}", style = MaterialTheme.typography.bodySmall)
                            if (part.notes.isNotBlank()) {
                                Text(part.notes, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = {
                                viewModel.upsertInventoryPart(part.copy(quantity = (part.quantity - 1).coerceAtLeast(0)))
                            }) {
                                Icon(Icons.Default.Remove, contentDescription = "Decrease")
                            }
                            Text("${part.quantity}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            IconButton(onClick = {
                                viewModel.upsertInventoryPart(part.copy(quantity = part.quantity + 1))
                            }) {
                                Icon(Icons.Default.Add, contentDescription = "Increase")
                            }
                            IconButton(onClick = {
                                val url = AmazonLinkBuilder.searchByPartNumber(part.partNumber)
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                            }) {
                                Icon(Icons.Default.ShoppingCart, contentDescription = "Order on Amazon")
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        var partNumber by remember { mutableStateOf("") }
        var name by remember { mutableStateOf("") }
        var category by remember { mutableStateOf("Filter") }
        var qtyStr by remember { mutableStateOf("2") }
        var notes by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text("Add Part to Shelf") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(partNumber, { partNumber = it }, label = { Text("Part Number *") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(name, { name = it }, label = { Text("Part Name *") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(category, { category = it }, label = { Text("Category") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(
                        qtyStr,
                        { qtyStr = it },
                        label = { Text("Quantity") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(notes, { notes = it }, label = { Text("Notes") }, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.upsertInventoryPart(
                            PartsInventoryEntity(
                                partNumber = partNumber.trim().uppercase(),
                                name = name.trim(),
                                category = category.trim(),
                                quantity = qtyStr.toIntOrNull() ?: 1,
                                notes = notes.trim()
                            )
                        )
                        showAddDialog = false
                    },
                    enabled = partNumber.isNotBlank() && name.isNotBlank()
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(viewModel: GarageViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val nextcloudResult by viewModel.nextcloudTestResult.collectAsStateWithLifecycle()
    val serverSyncStatus by viewModel.serverSyncStatus.collectAsStateWithLifecycle()

    var geminiKey by remember(settings.geminiApiKey) { mutableStateOf(settings.geminiApiKey) }
    var geminiModel by remember(settings.geminiModel) { mutableStateOf(settings.geminiModel) }
    var modelDropdownExpanded by remember { mutableStateOf(false) }

    var ncUrl by remember(settings.nextcloudUrl) { mutableStateOf(settings.nextcloudUrl) }
    var ncUser by remember(settings.nextcloudUsername) { mutableStateOf(settings.nextcloudUsername) }
    var ncPass by remember(settings.nextcloudAppPassword) { mutableStateOf(settings.nextcloudAppPassword) }

    var syncUrl by remember(settings.syncServerUrl) { mutableStateOf(settings.syncServerUrl) }
    var syncToken by remember(settings.syncServerToken) { mutableStateOf(settings.syncServerToken) }

    val exportJsonLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val json = viewModel.generateJsonBackup()
                context.contentResolver.openOutputStream(uri)?.use { it.write(json.toByteArray()) }
                viewModel.showMessage("Exported JSON backup")
            }
        }
    }

    val exportCsvLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val csv = viewModel.generateCsvBackup()
                context.contentResolver.openOutputStream(uri)?.use { it.write(csv.toByteArray()) }
                viewModel.showMessage("Exported Service Logs CSV")
            }
        }
    }

    val importJsonLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val raw = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }.orEmpty()
                viewModel.importJsonBackup(raw)
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Settings & Backup", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)

        // Gemini AI Settings
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Gemini AI Assistant (Encrypted Keystore)", style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(
                    value = geminiKey,
                    onValueChange = { geminiKey = it },
                    label = { Text("Personal Gemini API Key") },
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                ExposedDropdownMenuBox(
                    expanded = modelDropdownExpanded,
                    onExpandedChange = { modelDropdownExpanded = !modelDropdownExpanded }
                ) {
                    OutlinedTextField(
                        value = geminiModel,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Gemini Model") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = modelDropdownExpanded) },
                        modifier = Modifier
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                            .fillMaxWidth()
                    )
                    ExposedDropdownMenu(
                        expanded = modelDropdownExpanded,
                        onDismissRequest = { modelDropdownExpanded = false }
                    ) {
                        AppSettings.AVAILABLE_GEMINI_MODELS.forEach { m ->
                            DropdownMenuItem(
                                text = { Text(m) },
                                onClick = {
                                    geminiModel = m
                                    modelDropdownExpanded = false
                                }
                            )
                        }
                    }
                }
                Button(onClick = {
                    viewModel.updateSettings {
                        it.copy(geminiApiKey = geminiKey, geminiModel = geminiModel)
                    }
                    viewModel.showMessage("Gemini settings saved securely")
                }) {
                    Text("Save Gemini Settings")
                }
            }
        }

        // 4Car Garage Self-Hosted Server Sync
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("4Car Garage Server Sync", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Two-way sync with your self-hosted 4Car Garage server (server/ in GitHub repo).",
                    style = MaterialTheme.typography.bodySmall
                )
                OutlinedTextField(
                    value = syncUrl,
                    onValueChange = { syncUrl = it },
                    label = { Text("Server URL (e.g. http://192.168.1.50:8080)") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                OutlinedTextField(
                    value = syncToken,
                    onValueChange = { syncToken = it },
                    label = { Text("Sync Token (SYNC_TOKEN)") },
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = {
                        viewModel.updateSettings {
                            it.copy(syncServerUrl = syncUrl, syncServerToken = syncToken)
                        }
                        viewModel.showMessage("Server sync settings saved")
                    }) {
                        Text("Save")
                    }
                    OutlinedButton(onClick = { viewModel.testServerSync(syncUrl, syncToken) }) {
                        Text("Test")
                    }
                    Button(onClick = {
                        viewModel.updateSettings {
                            it.copy(syncServerUrl = syncUrl, syncServerToken = syncToken)
                        }
                        viewModel.syncWithServerNow()
                    }) {
                        Text("Sync Now")
                    }
                }
                serverSyncStatus?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                }
            }
        }

        // Nextcloud Tasks (CalDAV)
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Nextcloud Tasks (CalDAV)", style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(
                    value = ncUrl,
                    onValueChange = { ncUrl = it },
                    label = { Text("CalDAV Tasks URL") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                OutlinedTextField(
                    value = ncUser,
                    onValueChange = { ncUser = it },
                    label = { Text("Username") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                OutlinedTextField(
                    value = ncPass,
                    onValueChange = { ncPass = it },
                    label = { Text("Nextcloud App Password") },
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = {
                        viewModel.updateSettings {
                            it.copy(
                                nextcloudUrl = ncUrl,
                                nextcloudUsername = ncUser,
                                nextcloudAppPassword = ncPass
                            )
                        }
                        viewModel.showMessage("Nextcloud credentials saved")
                    }) {
                        Text("Save")
                    }
                    OutlinedButton(onClick = {
                        viewModel.testNextcloudConnection(ncUrl, ncUser, ncPass)
                    }) {
                        Text("Test Connection")
                    }
                }
                nextcloudResult?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                }
            }
        }

        // Backup & Export (Nextcloud / Local SAF)
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Local-First Backup & Export", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Export your entire SQLite garage database to JSON or service logs to CSV for your Nextcloud folder.",
                    style = MaterialTheme.typography.bodySmall
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { exportJsonLauncher.launch("diy_garage_backup.json") },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Export JSON")
                    }
                    OutlinedButton(
                        onClick = { exportCsvLauncher.launch("diy_garage_service_logs.csv") },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Export CSV")
                    }
                }
                OutlinedButton(
                    onClick = { importJsonLauncher.launch(arrayOf("application/json")) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Import JSON Backup")
                }
            }
        }
    }
}
