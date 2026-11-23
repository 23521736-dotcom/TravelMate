package com.example.travelmate.ui.screen.cccd

import android.Manifest
import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import com.example.travelmate.ui.theme.BluePrimary
import com.example.travelmate.ui.theme.GrayText
import com.example.travelmate.ui.viewmodel.AuthViewModel
import com.example.travelmate.util.CccdScanResult
import com.example.travelmate.util.CccdUtils
import com.example.travelmate.util.ParsedCccdData
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.common.InputImage
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

private enum class CccdScanState { CAMERA_SCANNER, RESULT_CARD }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CccdScannerScreen(
    onDismiss: () -> Unit,
    authViewModel: AuthViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    var scanState by remember { mutableStateOf(CccdScanState.CAMERA_SCANNER) }
    var parsedQrData by remember { mutableStateOf<ParsedCccdData?>(null) }
    var scanResult by remember { mutableStateOf<CccdScanResult?>(null) }
    var isSaving by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                android.content.pm.PackageManager.PERMISSION_GRANTED
        )
    }
    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { hasCameraPermission = it }
    )

    LaunchedEffect(Unit) {
        if (!hasCameraPermission) cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
    }

    fun vibrate() {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)
                    ?.defaultVibrator?.vibrate(VibrationEffect.createOneShot(100, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                (context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator)?.vibrate(100)
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        if (scanState == CccdScanState.CAMERA_SCANNER) "Quét mã QR mặt trước CCCD" else "Thông tin CCCD",
                        fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color.White
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Đóng", tint = Color.White)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Black)
            )
        },
        containerColor = Color.Black
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when (scanState) {
                CccdScanState.CAMERA_SCANNER -> if (hasCameraPermission) {
                    CameraQrScannerView { qrText ->
                        val parsed = CccdUtils.parseCccdQr(qrText)
                        if (parsed == null) {
                            errorMessage = "Mã QR không đúng định dạng CCCD. Vui lòng quét lại."
                            false
                        } else {
                            vibrate()
                            errorMessage = null
                            parsedQrData = parsed
                            scanResult = CccdScanResult(
                                docNumber = parsed.docNumber,
                                fullName = parsed.fullName,
                                dob = parsed.dobDdMmYyyy,
                                gender = parsed.gender
                            )
                            scanState = CccdScanState.RESULT_CARD
                            true
                        }
                    }
                } else {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("Cần quyền Camera để quét mã QR CCCD.", color = Color.White)
                    }
                }

                CccdScanState.RESULT_CARD -> scanResult?.let { result ->
                    CccdResultCard(
                        result = result,
                        parsedQr = parsedQrData,
                        isSaving = isSaving,
                        onSave = {
                            isSaving = true
                            authViewModel.saveCccdRead(
                                cccdNumber = result.docNumber,
                                fullName = result.fullName,
                                dob = result.dob,
                                gender = result.gender,
                                address = parsedQrData?.address.orEmpty()
                            ) { saved ->
                                isSaving = false
                                if (saved) onDismiss()
                                else errorMessage = "Không thể lưu thông tin CCCD. Vui lòng thử lại."
                            }
                        },
                        onScanNew = {
                            parsedQrData = null
                            scanResult = null
                            errorMessage = null
                            scanState = CccdScanState.CAMERA_SCANNER
                        }
                    )
                }
            }

            errorMessage?.let { message ->
                Surface(
                    modifier = Modifier.align(Alignment.BottomCenter).padding(20.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(message, Modifier.padding(12.dp), color = MaterialTheme.colorScheme.onErrorContainer, textAlign = TextAlign.Center)
                }
            }
        }
    }
}

@Composable
private fun CameraQrScannerView(onQrDetected: (String) -> Boolean) {
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    val executor = remember { Executors.newSingleThreadExecutor() }
    val providerRef = remember { AtomicReference<ProcessCameraProvider?>(null) }
    val delivered = remember { AtomicBoolean(false) }
    val scanner = remember {
        BarcodeScanning.getClient(
            com.google.mlkit.vision.barcode.BarcodeScannerOptions.Builder()
                .setBarcodeFormats(com.google.mlkit.vision.barcode.common.Barcode.FORMAT_QR_CODE)
                .build()
        )
    }

    DisposableEffect(Unit) {
        onDispose {
            providerRef.get()?.unbindAll()
            scanner.close()
            executor.shutdown()
        }
    }

    Box(Modifier.fillMaxSize()) {
        AndroidView(
            factory = { ctx ->
                val previewView = PreviewView(ctx).apply { scaleType = PreviewView.ScaleType.FILL_CENTER }
                val future = ProcessCameraProvider.getInstance(ctx)
                future.addListener({
                    val provider = future.get()
                    providerRef.set(provider)
                    val preview = Preview.Builder().setTargetResolution(android.util.Size(1920, 1080)).build()
                        .also { it.setSurfaceProvider(previewView.surfaceProvider) }
                    val analysis = ImageAnalysis.Builder()
                        .setTargetResolution(android.util.Size(1920, 1080))
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .build()
                    @androidx.camera.core.ExperimentalGetImage
                    analysis.setAnalyzer(executor) { proxy ->
                        val image = proxy.image ?: run { proxy.close(); return@setAnalyzer }
                        scanner.process(InputImage.fromMediaImage(image, proxy.imageInfo.rotationDegrees))
                            .addOnSuccessListener { barcodes ->
                                val value = barcodes.firstOrNull { !it.rawValue.isNullOrBlank() }?.rawValue
                                if (value != null && delivered.compareAndSet(false, true)) {
                                    if (!onQrDetected(value)) delivered.set(false)
                                }
                            }
                            .addOnCompleteListener { proxy.close() }
                    }
                    runCatching {
                        provider.unbindAll()
                        val camera = provider.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis)
                        val point = previewView.meteringPointFactory.createPoint(previewView.width / 2f, previewView.height / 2f)
                        camera.cameraControl.startFocusAndMetering(
                            FocusMeteringAction.Builder(point, FocusMeteringAction.FLAG_AF)
                                .setAutoCancelDuration(3, TimeUnit.SECONDS).build()
                        )
                    }.onFailure { android.util.Log.e("CccdScanner", "Camera binding failed", it) }
                }, ContextCompat.getMainExecutor(ctx))
                previewView
            },
            modifier = Modifier.fillMaxSize()
        )
        Box(Modifier.size(280.dp).align(Alignment.Center).border(3.dp, BluePrimary, RoundedCornerShape(20.dp)))
        Text(
            "Hướng ống kính về mã QR mặt trước CCCD", color = Color.White, fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 60.dp)
                .background(Color.Black.copy(alpha = .6f), RoundedCornerShape(12.dp))
                .padding(horizontal = 16.dp, vertical = 8.dp)
        )
    }
}

@Composable
private fun CccdResultCard(
    result: CccdScanResult,
    parsedQr: ParsedCccdData?,
    isSaving: Boolean,
    onSave: () -> Unit,
    onScanNew: () -> Unit
) {
    Surface(Modifier.fillMaxSize().padding(20.dp), RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surface) {
        Column(
            Modifier.fillMaxSize().padding(24.dp).verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Surface(color = Color(0xFFE8F5E9), shape = RoundedCornerShape(12.dp)) {
                Row(Modifier.padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.QrCodeScanner, null, tint = Color(0xFF2E7D32), modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Thông tin lấy từ mã QR CCCD", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color(0xFF2E7D32))
                }
            }
            Spacer(Modifier.height(20.dp))
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                CccdInfoRow("Số CCCD", result.docNumber)
                CccdInfoRow("Họ và tên", result.fullName)
                CccdInfoRow("Ngày sinh", result.dob)
                CccdInfoRow("Giới tính", result.gender)
                parsedQr?.address?.takeIf { it.isNotBlank() }?.let { CccdInfoRow("Địa chỉ", it) }
            }
            Spacer(Modifier.height(32.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(
                    onClick = onScanNew, modifier = Modifier.weight(1f).height(50.dp),
                    shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, BluePrimary)
                ) { Text("Quét lại", fontWeight = FontWeight.Bold, color = BluePrimary) }
                Button(
                    onClick = onSave, enabled = !isSaving, modifier = Modifier.weight(1f).height(50.dp),
                    shape = RoundedCornerShape(16.dp), colors = ButtonDefaults.buttonColors(containerColor = BluePrimary)
                ) { Text(if (isSaving) "Đang lưu..." else "Lưu thông tin", fontWeight = FontWeight.Bold, color = Color.White) }
            }
        }
    }
}

@Composable
private fun CccdInfoRow(label: String, value: String) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Color(0xFFF0F9FF))
            .padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, fontSize = 13.sp, color = GrayText, fontWeight = FontWeight.Medium)
        Text(
            value, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.End, modifier = Modifier.weight(1f, fill = false)
        )
    }
}
