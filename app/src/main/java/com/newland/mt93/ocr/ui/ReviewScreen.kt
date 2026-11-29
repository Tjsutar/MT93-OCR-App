package com.newland.mt93.ocr.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.newland.mt93.ocr.model.ProductLabelData

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReviewScreen(
    labels: List<ProductLabelData>,
    activeIndex: Int,
    onSelectLabel: (Int) -> Unit,
    onUpdateLabel: ((ProductLabelData) -> ProductLabelData) -> Unit,
    onRescan: () -> Unit,
    onSaveCurrent: () -> Unit,
    onSaveAll: () -> Unit
) {
    val current = labels.getOrNull(activeIndex)
    var showRawOcr by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Review Extracted Label") },
                navigationIcon = {
                    IconButton(onClick = onRescan) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Rescan")
                    }
                }
            )
        }
    ) { padding ->
        if (current == null) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("No extracted label data to review.")
                Spacer(modifier = Modifier.height(12.dp))
                Button(onClick = onRescan) { Text("Back to Scanner") }
            }
            return@Scaffold
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            if (labels.size > 1) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    labels.forEachIndexed { idx, item ->
                        FilterChip(
                            selected = idx == activeIndex,
                            onClick = { onSelectLabel(idx) },
                            label = {
                                Text(
                                    item.productCode.ifBlank { "Label ${idx + 1}" }
                                )
                            }
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = current.productCode,
                    onValueChange = { v -> onUpdateLabel { it.copy(productCode = v) } },
                    label = { Text("Product Code") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = current.quantity,
                    onValueChange = { v -> onUpdateLabel { it.copy(quantity = v) } },
                    label = { Text("Quantity") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = current.productDescription,
                    onValueChange = { v -> onUpdateLabel { it.copy(productDescription = v) } },
                    label = { Text("Product Description") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = current.mrp,
                    onValueChange = { v -> onUpdateLabel { it.copy(mrp = v) } },
                    label = { Text("MRP") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = current.packingDate,
                    onValueChange = { v -> onUpdateLabel { it.copy(packingDate = v) } },
                    label = { Text("Packing Date") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = current.manufacturer,
                    onValueChange = { v -> onUpdateLabel { it.copy(manufacturer = v) } },
                    label = { Text("Manufacturer") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )

                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        TextButton(
                            onClick = { showRawOcr = !showRawOcr },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Original OCR Text (Verify O/0, I/1, S/5)")
                            Spacer(modifier = Modifier.weight(1f))
                            Icon(
                                if (showRawOcr) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                contentDescription = null
                            )
                        }
                        if (showRawOcr) {
                            Text(
                                text = current.rawOcrText.ifBlank { "(empty)" },
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        }
                    }
                }
            }

            Surface(tonalElevation = 4.dp, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onRescan,
                            modifier = Modifier
                                .weight(1f)
                                .height(52.dp)
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Rescan")
                        }
                        Button(
                            onClick = onSaveCurrent,
                            modifier = Modifier
                                .weight(1.4f)
                                .height(52.dp)
                        ) {
                            Icon(Icons.Default.Check, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Confirm & Save")
                        }
                    }
                    if (labels.size > 1) {
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = onSaveAll,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                        ) {
                            Icon(Icons.Default.DoneAll, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Save All ${labels.size} Labels")
                        }
                    }
                }
            }
        }
    }
}
