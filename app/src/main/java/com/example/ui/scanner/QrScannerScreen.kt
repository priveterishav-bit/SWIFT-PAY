package com.example.ui.scanner

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.mlkit.vision.MlKitAnalyzer
import androidx.camera.view.CameraController
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AlternateEmail
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FlashlightOff
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Science
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.data.model.TxType
import com.example.data.model.UpiRecipient
import com.example.ui.components.BankChip
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.util.QrParseResult
import com.example.util.UpiQrParser
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QrScannerScreen(
    onBack: () -> Unit,
    onOpenMyQr: () -> Unit = {},
    onRecipientScanned: (UpiRecipient) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var torchEnabled by remember { mutableStateOf(false) }
    var useFrontCamera by remember { mutableStateOf(false) }
    var scanError by remember { mutableStateOf<String?>(null) }
    var hasDecodedOnce by remember { mutableStateOf(false) }
    var showManualSheet by remember { mutableStateOf(false) }
    var showSampleQrSheet by remember { mutableStateOf(false) }
    var lastFrameCheckMs by remember { mutableLongStateOf(0L) }

    val barcodeScanner = remember {
        val options = BarcodeScannerOptions.Builder()
            .setBarcodeFormats(Barcode.FORMAT_QR_CODE)
            .build()
        BarcodeScanning.getClient(options)
    }

    DisposableEffect(Unit) {
        onDispose {
            try {
                barcodeScanner.close()
            } catch (_: Exception) {
            }
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission) {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scanError = null
            try {
                val image = InputImage.fromFilePath(context, uri)
                barcodeScanner.process(image)
                    .addOnSuccessListener { barcodes ->
                        val raw = barcodes.firstNotNullOfOrNull { it.rawValue }
                        if (raw.isNullOrBlank()) {
                            scanError = "No QR code detected in the selected image."
                        } else {
                            when (val parsed = UpiQrParser.parse(raw)) {
                                is QrParseResult.ValidUpi -> onRecipientScanned(parsed.recipient)
                                is QrParseResult.UnsupportedQr -> {
                                    scanError = "QR found (${parsed.rawValue.take(40)}), but it is not a valid UPI payment QR."
                                }
                            }
                        }
                    }
                    .addOnFailureListener { e ->
                        scanError = e.localizedMessage ?: "Failed to decode QR image."
                    }
            } catch (e: Exception) {
                scanError = e.localizedMessage ?: "Unable to read selected photo."
            }
        }
    }

    val cameraController = remember(context) {
        LifecycleCameraController(context).apply {
            setEnabledUseCases(CameraController.IMAGE_ANALYSIS)
        }
    }

    val bindAnalyzerAndCamera = remember(cameraController, barcodeScanner, lifecycleOwner) {
        {
            if (hasCameraPermission && !hasDecodedOnce) {
                val mainExecutor = ContextCompat.getMainExecutor(context)
                cameraController.setImageAnalysisAnalyzer(
                    mainExecutor,
                    MlKitAnalyzer(
                        listOf(barcodeScanner),
                        CameraController.COORDINATE_SYSTEM_VIEW_REFERENCED,
                        mainExecutor
                    ) { result ->
                        if (hasDecodedOnce) return@MlKitAnalyzer
                        val now = System.currentTimeMillis()
                        if (now - lastFrameCheckMs < 80L) return@MlKitAnalyzer
                        lastFrameCheckMs = now
                        val barcodes = result?.getValue(barcodeScanner).orEmpty()
                        val raw = barcodes.firstNotNullOfOrNull { it.rawValue }
                        if (!raw.isNullOrBlank()) {
                            when (val parsed = UpiQrParser.parse(raw)) {
                                is QrParseResult.ValidUpi -> {
                                    hasDecodedOnce = true
                                    try {
                                        cameraController.enableTorch(false)
                                        cameraController.clearImageAnalysisAnalyzer()
                                        cameraController.unbind()
                                    } catch (_: Exception) {
                                    }
                                    onRecipientScanned(parsed.recipient)
                                }
                                is QrParseResult.UnsupportedQr -> {
                                    scanError = "Detected non-UPI QR: ${parsed.rawValue.take(36)}"
                                }
                            }
                        }
                    }
                )
                try {
                    cameraController.bindToLifecycle(lifecycleOwner)
                } catch (_: Exception) {
                    scanError = "Camera preview unavailable on this device. Upload a QR image, enter UPI ID, or test with Sample QR."
                }
            }
        }
    }

    LaunchedEffect(hasCameraPermission) {
        if (hasCameraPermission) {
            bindAnalyzerAndCamera()
        }
    }

    // Automatically stop torch & release analyzer when backgrounded or disposed
    DisposableEffect(lifecycleOwner, cameraController) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> {
                    torchEnabled = false
                    try {
                        cameraController.enableTorch(false)
                        cameraController.clearImageAnalysisAnalyzer()
                        cameraController.unbind()
                    } catch (_: Exception) {
                    }
                }
                Lifecycle.Event.ON_RESUME -> {
                    if (hasCameraPermission && !hasDecodedOnce) {
                        bindAnalyzerAndCamera()
                    }
                }
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            try {
                cameraController.enableTorch(false)
                cameraController.clearImageAnalysisAnalyzer()
                cameraController.unbind()
            } catch (_: Exception) {
            }
        }
    }

    LaunchedEffect(torchEnabled, hasCameraPermission) {
        if (hasCameraPermission) {
            try {
                cameraController.enableTorch(torchEnabled)
            } catch (_: Exception) {
            }
        }
    }

    LaunchedEffect(useFrontCamera, hasCameraPermission) {
        if (hasCameraPermission) {
            try {
                cameraController.cameraSelector = if (useFrontCamera) {
                    CameraSelector.DEFAULT_FRONT_CAMERA
                } else {
                    CameraSelector.DEFAULT_BACK_CAMERA
                }
            } catch (_: Exception) {
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0A0A0A))
    ) {
        if (hasCameraPermission) {
            AndroidView(
                factory = { ctx ->
                    PreviewView(ctx).apply {
                        controller = cameraController
                        scaleType = PreviewView.ScaleType.FILL_CENTER
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
            ScannerLaserOverlay()
        } else {
            // Permission rationale / fallback screen
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 32.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Surface(
                    shape = CircleShape,
                    color = Color.White.copy(alpha = 0.12f),
                    modifier = Modifier.size(84.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.QrCodeScanner,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(40.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(20.dp))
                Text(
                    text = stringResource(R.string.camera_permission_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.camera_permission_rationale),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.72f),
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(20.dp))
                Button(
                    onClick = { cameraPermissionLauncher.launch(Manifest.permission.CAMERA) },
                    colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color(0xFF0A0A0A)),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.testTag("grant_camera_button")
                ) {
                    Text(
                        text = stringResource(R.string.grant_camera_permission),
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // Frame 4 Top Bar: Close X | Scan QR | Camera Switch
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.5f))
                    .testTag("scanner_back_button")
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Close scanner",
                    tint = Color.White
                )
            }

            Text(
                text = "Scan QR",
                style = MaterialTheme.typography.titleMedium,
                color = Color.White,
                fontWeight = FontWeight.Bold
            )

            IconButton(
                onClick = { useFrontCamera = !useFrontCamera },
                enabled = hasCameraPermission,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.5f))
                    .testTag("scanner_switch_camera_button")
            ) {
                Icon(
                    imageVector = Icons.Default.Cameraswitch,
                    contentDescription = "Switch camera",
                    tint = Color.White
                )
            }
        }

        // Frame 4 Bottom Controls: Quick Pills + Flashlight Square (left) & Upload from Gallery (right)
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            AnimatedVisibility(visible = scanError != null) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xFF991B1B).copy(alpha = 0.92f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = scanError.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color.White.copy(alpha = 0.14f),
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(onClick = onOpenMyQr)
                        .testTag("scanner_my_qr_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Default.QrCode2, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                        Text("My QR", style = MaterialTheme.typography.labelMedium, color = Color.White, fontWeight = FontWeight.SemiBold)
                    }
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color.White.copy(alpha = 0.14f),
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { showSampleQrSheet = true }
                        .testTag("test_sample_qr_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Default.Science, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                        Text("Sample QR", style = MaterialTheme.typography.labelMedium, color = Color.White, fontWeight = FontWeight.SemiBold)
                    }
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color.White.copy(alpha = 0.14f),
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { showManualSheet = true }
                        .testTag("manual_upi_fallback_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Default.AlternateEmail, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                        Text("UPI ID", style = MaterialTheme.typography.labelMedium, color = Color.White, fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            // Frame 4 Bottom Bar: Left Rounded Square Flashlight | Right Upload from Gallery Pill
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (torchEnabled) Color.White else Color(0xFF262626),
                    onClick = { torchEnabled = !torchEnabled },
                    enabled = hasCameraPermission,
                    modifier = Modifier
                        .size(54.dp)
                        .testTag("scanner_torch_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (torchEnabled) Icons.Default.FlashlightOn else Icons.Default.FlashlightOff,
                            contentDescription = "Toggle flashlight",
                            tint = if (torchEnabled) Color(0xFF0A0A0A) else Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }

                Button(
                    onClick = {
                        photoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF262626),
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(54.dp)
                        .testTag("upload_qr_gallery_button")
                ) {
                    Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.upload_from_gallery),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }

    if (showSampleQrSheet) {
        val samplePayloads = remember {
            listOf(
                Triple(
                    "Swift Cafe",
                    "upi://pay?pa=swiftcafe@okicici&pn=Swift%20Cafe&cu=INR&am=249",
                    "ICICI Bank"
                ),
                Triple(
                    "Metro Books",
                    "upi://pay?pa=metrobooks@oksbi&pn=Metro%20Books&cu=INR&am=580",
                    "State Bank of India"
                ),
                Triple(
                    "Kiran Fresh Store",
                    "upi://pay?pa=kiranstore@ybl&pn=Kiran%20Fresh%20Store&cu=INR&am=150",
                    "Yes Bank / PhonePe"
                )
            )
        }

        ModalBottomSheet(onDismissRequest = { showSampleQrSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Default.QrCode2, contentDescription = null)
                    Text(
                        text = "Sample UPI QR Generator",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
                Text(
                    text = "Tap any demo merchant QR payload below to run it straight through the UPI URI parser.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                samplePayloads.forEach { (title, uri, bankHint) ->
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .clickable {
                                val parsed = UpiQrParser.parse(uri)
                                if (parsed is QrParseResult.ValidUpi) {
                                    hasDecodedOnce = true
                                    showSampleQrSheet = false
                                    onRecipientScanned(parsed.recipient)
                                }
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = title,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = uri,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = JetBrainsMonoFamily,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            BankChip(bankName = bankHint)
                        }
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    if (showManualSheet) {
        var manualInput by remember { mutableStateOf("") }
        var manualName by remember { mutableStateOf("") }
        var manualError by remember { mutableStateOf<String?>(null) }

        ModalBottomSheet(onDismissRequest = { showManualSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = stringResource(R.string.enter_upi_manually),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Enter any UPI ID (e.g., chaipoint@okicici) or 10-digit mobile number.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = manualInput,
                    onValueChange = {
                        manualInput = it
                        manualError = null
                    },
                    label = { Text("UPI ID or 10-Digit Mobile") },
                    placeholder = { Text("merchant@okhdfcbank") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("scanner_manual_input")
                )
                OutlinedTextField(
                    value = manualName,
                    onValueChange = { if (it.length <= 60) manualName = it },
                    label = { Text("Payee Name (Optional)") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                manualError?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                Button(
                    onClick = {
                        val recipient = UpiQrParser.fromManualInput(
                            input = manualInput,
                            customName = manualName,
                            txType = TxType.PAYMENT
                        )
                        if (recipient == null) {
                            manualError = "Please enter a valid UPI ID (name@bank) or 10-digit mobile."
                        } else {
                            showManualSheet = false
                            onRecipientScanned(recipient)
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("scanner_manual_proceed_button")
                ) {
                    Text("Verify & Continue")
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun ScannerLaserOverlay() {
    val infiniteTransition = rememberInfiniteTransition(label = "laser")
    val laserProgress by infiniteTransition.animateFloat(
        initialValue = 0.08f,
        targetValue = 0.92f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1900, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "laser_y"
    )

    Canvas(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    ) {
        val frameSize = size.minDimension * 0.66f
        val left = (size.width - frameSize) / 2f
        val top = (size.height - frameSize) / 2f - 40.dp.toPx()

        // Dimmed backdrop
        drawRect(color = Color.Black.copy(alpha = 0.58f))

        // Clear viewfinder hole
        drawRoundRect(
            color = Color.Transparent,
            topLeft = Offset(left, top),
            size = Size(frameSize, frameSize),
            cornerRadius = CornerRadius(24.dp.toPx(), 24.dp.toPx()),
            blendMode = BlendMode.Clear
        )

        // Monochrome white corner brackets
        val strokeW = 4.dp.toPx()
        val cornerLen = 34.dp.toPx()
        val r = 24.dp.toPx()
        val frameWhite = Color.White

        // Top-left
        drawLine(frameWhite, Offset(left + r, top), Offset(left + cornerLen, top), strokeW, StrokeCap.Round)
        drawLine(frameWhite, Offset(left, top + r), Offset(left, top + cornerLen), strokeW, StrokeCap.Round)
        drawArc(frameWhite, 180f, 90f, false, Offset(left, top), Size(r * 2, r * 2), style = Stroke(strokeW))

        // Top-right
        drawLine(frameWhite, Offset(left + frameSize - cornerLen, top), Offset(left + frameSize - r, top), strokeW, StrokeCap.Round)
        drawLine(frameWhite, Offset(left + frameSize, top + r), Offset(left + frameSize, top + cornerLen), strokeW, StrokeCap.Round)
        drawArc(frameWhite, 270f, 90f, false, Offset(left + frameSize - r * 2, top), Size(r * 2, r * 2), style = Stroke(strokeW))

        // Bottom-left
        drawLine(frameWhite, Offset(left, top + frameSize - cornerLen), Offset(left, top + frameSize - r), strokeW, StrokeCap.Round)
        drawLine(frameWhite, Offset(left + r, top + frameSize), Offset(left + cornerLen, top + frameSize), strokeW, StrokeCap.Round)
        drawArc(frameWhite, 90f, 90f, false, Offset(left, top + frameSize - r * 2), Size(r * 2, r * 2), style = Stroke(strokeW))

        // Bottom-right
        drawLine(frameWhite, Offset(left + frameSize, top + frameSize - cornerLen), Offset(left + frameSize, top + frameSize - r), strokeW, StrokeCap.Round)
        drawLine(frameWhite, Offset(left + frameSize - cornerLen, top + frameSize), Offset(left + frameSize - r, top + frameSize), strokeW, StrokeCap.Round)
        drawArc(frameWhite, 0f, 90f, false, Offset(left + frameSize - r * 2, top + frameSize - r * 2), Size(r * 2, r * 2), style = Stroke(strokeW))

        // Crisp white animated laser beam
        val laserY = top + frameSize * laserProgress
        drawLine(
            brush = Brush.horizontalGradient(
                colors = listOf(Color.Transparent, Color.White.copy(alpha = 0.85f), Color.White, Color.White.copy(alpha = 0.85f), Color.Transparent),
                startX = left + 12.dp.toPx(),
                endX = left + frameSize - 12.dp.toPx()
            ),
            start = Offset(left + 12.dp.toPx(), laserY),
            end = Offset(left + frameSize - 12.dp.toPx(), laserY),
            strokeWidth = 2.5.dp.toPx(),
            cap = StrokeCap.Round
        )
    }
}
