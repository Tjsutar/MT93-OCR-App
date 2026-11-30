package com.newland.mt93.ocr

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.newland.mt93.ocr.ui.RecordsScreen
import com.newland.mt93.ocr.ui.ReviewScreen
import com.newland.mt93.ocr.ui.ScanScreen
import com.newland.mt93.ocr.ui.ScanViewModel
import com.newland.mt93.ocr.ui.theme.Mt93OcrTheme

private object Routes {
    const val SCAN = "scan"
    const val REVIEW = "review"
    const val RECORDS = "records"
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            Mt93OcrTheme {
                Mt93OcrApp()
            }
        }
    }
}

@Composable
private fun Mt93OcrApp(viewModel: ScanViewModel = viewModel()) {
    val context = LocalContext.current
    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    if (!hasCameraPermission) {
        PermissionRequiredScreen(
            onRequestPermission = { permissionLauncher.launch(Manifest.permission.CAMERA) }
        )
        return
    }

    val navController = rememberNavController()
    val uiState by viewModel.uiState.collectAsState()
    val savedRecords by viewModel.savedRecords.collectAsState()

    NavHost(navController = navController, startDestination = Routes.SCAN) {
        composable(Routes.SCAN) {
            ScanScreen(
                uiState = uiState,
                autoCaptureTrigger = viewModel.autoCaptureTrigger,
                onProcessTypeChange = viewModel::setProcessType,
                onAimerModeChange = viewModel::setAimerMode,
                onAutoCaptureChange = viewModel::setAutoCaptureEnabled,
                onUpdateLiveAimer = viewModel::updateLiveAimerRect,
                onLiveAnalysis = viewModel::onLiveAnalysis,
                onSelectTemplate = viewModel::selectTemplate,
                onSaveCustomTemplate = viewModel::saveCustomTemplate,
                onCapturing = viewModel::setCapturing,
                onPhotoCaptured = viewModel::onPhotoCaptured,
                onCaptureError = viewModel::onCaptureError,
                onAddCropRegion = viewModel::addCropRegion,
                onUpdateCropRegion = viewModel::updateCropRegion,
                onRemoveCropRegion = viewModel::removeCropRegion,
                onProcessOcr = {
                    viewModel.processCapturedImage {
                        navController.navigate(Routes.REVIEW)
                    }
                },
                onRetake = viewModel::retake,
                onOpenRecords = { navController.navigate(Routes.RECORDS) }
            )
        }

        composable(Routes.REVIEW) {
            ReviewScreen(
                items = uiState.reviewItems,
                activeIndex = uiState.activeLabelIndex,
                onSelectLabel = viewModel::selectLabelIndex,
                onUpdateLabel = viewModel::updateActiveLabel,
                onDiscardCurrent = {
                    viewModel.discardActiveLabel {
                        viewModel.retake()
                        navController.popBackStack(Routes.SCAN, inclusive = false)
                    }
                },
                onRescan = {
                    viewModel.retake()
                    navController.popBackStack(Routes.SCAN, inclusive = false)
                },
                onSaveCurrent = {
                    viewModel.saveActiveLabel { remaining ->
                        if (remaining == 0) {
                            viewModel.retake()
                            navController.navigate(Routes.RECORDS) {
                                popUpTo(Routes.SCAN)
                            }
                        }
                    }
                },
                onSaveAll = {
                    viewModel.saveAllLabels {
                        viewModel.retake()
                        navController.navigate(Routes.RECORDS) {
                            popUpTo(Routes.SCAN)
                        }
                    }
                }
            )
        }

        composable(Routes.RECORDS) {
            RecordsScreen(
                records = savedRecords,
                onBack = { navController.popBackStack() },
                onDeleteRecord = viewModel::deleteRecord
            )
        }
    }
}

@Composable
private fun PermissionRequiredScreen(onRequestPermission: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = "Camera Permission Required",
            style = MaterialTheme.typography.titleLarge
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "Camera access is needed on the NLS-MT93 to scan product labels.",
            style = MaterialTheme.typography.bodyMedium
        )
        Spacer(modifier = Modifier.height(16.dp))
        Button(onClick = onRequestPermission) {
            Text("Grant Camera Permission")
        }
    }
}
