package com.newland.mt93.ocr.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Article
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.newland.mt93.ocr.data.CsvExporter
import com.newland.mt93.ocr.data.ScannedRecord
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class ProcessFilter(val label: String) {
    ALL("All"),
    IN("IN"),
    OUT("OUT")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecordsScreen(
    records: List<ScannedRecord>,
    onBack: () -> Unit,
    onDeleteRecord: (Long) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var selectedRecord by remember { mutableStateOf<ScannedRecord?>(null) }
    var pendingDelete by remember { mutableStateOf<ScannedRecord?>(null) }
    var rawModalText by remember { mutableStateOf<String?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var processFilter by remember { mutableStateOf(ProcessFilter.ALL) }
    val dateFormat = remember { SimpleDateFormat("dd MMM, HH:mm", Locale.getDefault()) }

    val filteredRecords = remember(records, searchQuery, processFilter) {
        val q = searchQuery.trim()
        records.filter { rec ->
            val matchesProcess = when (processFilter) {
                ProcessFilter.ALL -> true
                ProcessFilter.IN -> rec.processType.equals("IN", ignoreCase = true)
                ProcessFilter.OUT -> rec.processType.equals("OUT", ignoreCase = true)
            }
            val matchesSearch = q.isEmpty() ||
                rec.productCode.contains(q, ignoreCase = true) ||
                rec.productDescription.contains(q, ignoreCase = true) ||
                rec.manufacturer.contains(q, ignoreCase = true)
            matchesProcess && matchesSearch
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text("Scanned Records (${filteredRecords.size})") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    TextButton(
                        enabled = filteredRecords.isNotEmpty(),
                        onClick = {
                            val result = CsvExporter.exportToDownloads(context, filteredRecords)
                            scope.launch {
                                result.onSuccess { path ->
                                    snackbarHostState.showSnackbar("Exported CSV: $path")
                                }.onFailure { err ->
                                    snackbarHostState.showSnackbar("Export failed: ${err.message}")
                                }
                            }
                        }
                    ) {
                        Icon(Icons.Default.Download, contentDescription = "Export CSV", modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("CSV")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            if (records.isNotEmpty()) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search code, description, manufacturer...") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Default.Clear, contentDescription = "Clear search")
                            }
                        }
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ProcessFilter.entries.forEach { filter ->
                        FilterChip(
                            selected = processFilter == filter,
                            onClick = { processFilter = filter },
                            label = { Text(filter.label) }
                        )
                    }
                }
            }

            if (filteredRecords.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = if (records.isEmpty()) "No scanned records yet." else "No matching records.",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = if (records.isEmpty()) {
                            "Scan a product label to save it here."
                        } else {
                            "Try a different filter or search term."
                        },
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(filteredRecords, key = { it.id }) { record ->
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { selectedRecord = record }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        ProcessBadge(processType = record.processType)
                                        Text(
                                            text = record.productCode.ifBlank { "(No Code)" },
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = record.productDescription.ifBlank { "(No Description)" },
                                        style = MaterialTheme.typography.bodyMedium,
                                        maxLines = 2
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = dateFormat.format(Date(record.scannedAtMillis)),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = formatMrp(record.mrp),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(start = 12.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    selectedRecord?.let { record ->
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { selectedRecord = null },
            sheetState = sheetState
        ) {
            RecordDetailSheetContent(
                record = record,
                onViewRawText = { rawModalText = record.rawOcrText },
                onRequestDelete = { pendingDelete = record },
                onClose = { selectedRecord = null }
            )
        }
    }

    rawModalText?.let { raw ->
        RawOcrTextModal(
            rawText = raw,
            onDismiss = { rawModalText = null }
        )
    }

    pendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Delete Record?") },
            text = {
                Text("Remove ${target.productCode.ifBlank { "this scanned record" }} from saved history?")
            },
            confirmButton = {
                TextButton(onClick = {
                    onDeleteRecord(target.id)
                    pendingDelete = null
                    selectedRecord = null
                }) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun ProcessBadge(processType: String) {
    val isIn = processType.equals("IN", ignoreCase = true)
    Surface(
        color = if (isIn) Color(0xFFE8F5E9) else Color(0xFFFFF3E0),
        shape = RoundedCornerShape(6.dp)
    ) {
        Text(
            text = if (isIn) "IN" else "OUT",
            color = if (isIn) Color(0xFF2E7D32) else Color(0xFFE65100),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}

@Composable
private fun RecordDetailSheetContent(
    record: ScannedRecord,
    onViewRawText: () -> Unit,
    onRequestDelete: () -> Unit,
    onClose: () -> Unit
) {
    val dateFormat = remember { SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault()) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .padding(bottom = 24.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ProcessBadge(processType = record.processType)
                Text(
                    text = record.productCode.ifBlank { "Scan Details" },
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
            }
            IconButton(onClick = onRequestDelete) {
                Icon(
                    Icons.Default.Delete,
                    contentDescription = "Delete record",
                    tint = MaterialTheme.colorScheme.error
                )
            }
        }

        DetailRow("Product Code", record.productCode)
        DetailRow("Quantity", record.quantity)
        DetailRow("Description", record.productDescription)
        DetailRow("MRP", formatMrp(record.mrp))
        DetailRow("Packing Date", record.packingDate)
        DetailRow("Manufacturer", record.manufacturer)
        DetailRow("Scanned At", dateFormat.format(Date(record.scannedAtMillis)))

        HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))

        OutlinedButton(
            onClick = onViewRawText,
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Default.Article, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("View Raw OCR Text")
        }

        Spacer(modifier = Modifier.height(4.dp))
        TextButton(
            onClick = onClose,
            modifier = Modifier.align(Alignment.End)
        ) {
            Text("Close")
        }
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    Column {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
        Text(value.ifBlank { "-" }, style = MaterialTheme.typography.bodyLarge)
    }
}

private fun formatMrp(rawMrp: String): String {
    val trimmed = rawMrp.trim()
    if (trimmed.isEmpty()) return "-"
    return if (trimmed.startsWith("Rs", ignoreCase = true) || trimmed.startsWith("₹")) {
        trimmed
    } else {
        "Rs.$trimmed"
    }
}
