package com.newland.mt93.ocr.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Article
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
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
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.newland.mt93.ocr.model.ProcessType
import com.newland.mt93.ocr.model.ProductLabelData

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReviewScreen(
    items: List<ReviewLabelItem>,
    activeIndex: Int,
    onSelectLabel: (Int) -> Unit,
    onUpdateLabel: ((ProductLabelData) -> ProductLabelData) -> Unit,
    onDiscardCurrent: () -> Unit,
    onRescan: () -> Unit,
    onSaveCurrent: () -> Unit,
    onSaveAll: () -> Unit
) {
    val activeItem = items.getOrNull(activeIndex)
    val current = activeItem?.data
    var showRawModal by remember { mutableStateOf(false) }
    var showCropPreview by remember { mutableStateOf(true) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Review Extracted Label") },
                navigationIcon = {
                    IconButton(onClick = onRescan) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Rescan")
                    }
                },
                actions = {
                    if (current != null) {
                        IconButton(onClick = onDiscardCurrent) {
                            Icon(Icons.Default.Close, contentDescription = "Discard this label")
                        }
                    }
                    if (items.size > 1) {
                        TextButton(onClick = onSaveAll) {
                            Icon(Icons.Default.DoneAll, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Save All")
                        }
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
            if (items.size > 1) {
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    itemsIndexed(items) { idx, item ->
                        val isComplete = item.data.productCode.isNotBlank() && item.data.mrp.isNotBlank()
                        FilterChip(
                            selected = idx == activeIndex,
                            onClick = { onSelectLabel(idx) },
                            leadingIcon = {
                                Icon(
                                    imageVector = if (isComplete) Icons.Default.CheckCircle else Icons.Default.Warning,
                                    contentDescription = null,
                                    tint = if (isComplete) Color(0xFF2E7D32) else Color(0xFFEF6C00),
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            label = {
                                Text(item.data.productCode.ifBlank { "Label ${idx + 1}" })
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
                val previewBmp = activeItem.previewBitmap
                if (previewBmp != null && !previewBmp.isRecycled) {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "Cropped Label Image",
                                    style = MaterialTheme.typography.labelLarge,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(onClick = { showCropPreview = !showCropPreview }) {
                                    Text(if (showCropPreview) "Hide" else "Show")
                                }
                            }
                            if (showCropPreview) {
                                Image(
                                    bitmap = previewBmp.asImageBitmap(),
                                    contentDescription = "Cropped label preview",
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(max = 170.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(Color.Black)
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Process", style = MaterialTheme.typography.labelLarge)
                    SingleChoiceSegmentedButtonRow {
                        ProcessType.entries.forEachIndexed { index, type ->
                            SegmentedButton(
                                selected = current.processType == type,
                                onClick = { onUpdateLabel { it.copy(processType = type) } },
                                shape = SegmentedButtonDefaults.itemShape(
                                    index = index,
                                    count = ProcessType.entries.size
                                )
                            ) {
                                Text(type.label)
                            }
                        }
                    }
                }

                LabeledField(
                    value = current.productCode,
                    onValueChange = { v -> onUpdateLabel { it.copy(productCode = v) } },
                    label = "Product Code",
                    warnIfBlank = true
                )
                LabeledField(
                    value = current.quantity,
                    onValueChange = { v -> onUpdateLabel { it.copy(quantity = v) } },
                    label = "Quantity",
                    warnIfBlank = false
                )
                LabeledField(
                    value = current.productDescription,
                    onValueChange = { v -> onUpdateLabel { it.copy(productDescription = v) } },
                    label = "Part Name / Description",
                    maxLines = 3,
                    warnIfBlank = true
                )
                LabeledField(
                    value = current.mrp,
                    onValueChange = { v -> onUpdateLabel { it.copy(mrp = v) } },
                    label = "MRP",
                    warnIfBlank = true
                )
                LabeledField(
                    value = current.packingDate,
                    onValueChange = { v -> onUpdateLabel { it.copy(packingDate = v) } },
                    label = "Packing Date",
                    warnIfBlank = false
                )
                LabeledField(
                    value = current.manufacturer,
                    onValueChange = { v -> onUpdateLabel { it.copy(manufacturer = v) } },
                    label = "Manufacturer",
                    maxLines = 2,
                    warnIfBlank = false
                )

                OutlinedButton(
                    onClick = { showRawModal = true },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Article, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("View Raw OCR Text (Verify O/0, I/1, S/5)")
                }
            }

            Surface(tonalElevation = 4.dp, modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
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
            }
        }
    }

    if (showRawModal && current != null) {
        RawOcrTextModal(
            rawText = current.rawOcrText,
            onDismiss = { showRawModal = false }
        )
    }
}

@Composable
fun RawOcrTextModal(
    rawText: String,
    onDismiss: () -> Unit
) {
    val clipboard = LocalClipboardManager.current

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Raw OCR Text") },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Text(
                    text = rawText.ifBlank { "(empty)" },
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)
                )
            }
        },
        dismissButton = {
            TextButton(onClick = { clipboard.setText(AnnotatedString(rawText)) }) {
                Text("Copy")
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@Composable
private fun LabeledField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    maxLines: Int = 1,
    warnIfBlank: Boolean
) {
    val isMissing = warnIfBlank && value.isBlank()
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        singleLine = maxLines == 1,
        maxLines = maxLines,
        supportingText = if (isMissing) {
            { Text("Not detected — verify label image and enter manually") }
        } else {
            null
        },
        isError = isMissing,
        modifier = Modifier.fillMaxWidth()
    )
}
