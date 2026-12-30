package com.example.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.util.Size
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Backspace
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DirectionsWalk
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.data.WakeUpSession
import com.example.service.RingingState
import com.example.ui.theme.BrandBlue
import com.example.ui.theme.BrandGreen
import com.example.ui.theme.BrandOrange
import com.example.ui.theme.BrandPurple
import com.example.ui.theme.BrandRed
import com.example.ui.theme.LocalAppColors
import com.example.util.WakeUpChallengeEngine
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.common.HybridBinarizer
import kotlinx.coroutines.delay
import java.util.concurrent.Executors

/**
 * Fully offline CameraX + ZXing QR code scanner view.
 * No Google Play Services or network access is used.
 */
@Composable
fun OfflineQrScannerView(
    modifier: Modifier = Modifier,
    onQrDetected: (String) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var torchEnabled by remember { mutableStateOf(false) }
    var cameraRef by remember { mutableStateOf<Camera?>(null) }
    var cameraError by remember { mutableStateOf<String?>(null) }
    val currentOnQr by rememberUpdatedState(onQrDetected)

    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }
    val qrReader = remember {
        MultiFormatReader().apply {
            setHints(
                mapOf(
                    DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE),
                    DecodeHintType.TRY_HARDER to true
                )
            )
        }
    }

    var lastDecodeTimeMs by remember { mutableLongStateOf(0L) }

    DisposableEffect(Unit) {
        onDispose {
            try {
                cameraRef?.cameraControl?.enableTorch(false)
            } catch (_: Exception) {}
            analysisExecutor.shutdown()
        }
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .background(Color.Black)
    ) {
        AndroidView(
            factory = { ctx ->
                val previewView = PreviewView(ctx).apply {
                    scaleType = PreviewView.ScaleType.FILL_CENTER
                }
                val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)
                cameraProviderFuture.addListener({
                    try {
                        val cameraProvider = cameraProviderFuture.get()
                        val preview = Preview.Builder().build().also {
                            it.surfaceProvider = previewView.surfaceProvider
                        }
                        @Suppress("DEPRECATION")
                        val imageAnalysis = ImageAnalysis.Builder()
                            .setTargetResolution(Size(960, 720))
                            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                            .build()
                            .also { analysis ->
                                analysis.setAnalyzer(analysisExecutor) { imageProxy ->
                                    val now = System.currentTimeMillis()
                                    if (now - lastDecodeTimeMs >= 180L) {
                                        lastDecodeTimeMs = now
                                        decodeQrFromProxy(imageProxy, qrReader)?.let { decoded ->
                                            ContextCompat.getMainExecutor(ctx).execute {
                                                currentOnQr(decoded)
                                            }
                                        }
                                    }
                                    imageProxy.close()
                                }
                            }

                        cameraProvider.unbindAll()
                        val cam = cameraProvider.bindToLifecycle(
                            lifecycleOwner,
                            CameraSelector.DEFAULT_BACK_CAMERA,
                            preview,
                            imageAnalysis
                        )
                        cameraRef = cam
                    } catch (e: Exception) {
                        cameraError = e.localizedMessage ?: "Camera unavailable"
                    }
                }, ContextCompat.getMainExecutor(ctx))
                previewView
            },
            modifier = Modifier.fillMaxSize()
        )

        // Targeting frame overlay
        Box(
            modifier = Modifier
                .size(190.dp)
                .align(Alignment.Center)
                .border(BorderStroke(2.5.dp, BrandGreen.copy(alpha = 0.85f)), RoundedCornerShape(18.dp))
        )

        // Torch toggle for dark rooms
        IconButton(
            onClick = {
                val next = !torchEnabled
                torchEnabled = next
                try {
                    cameraRef?.cameraControl?.enableTorch(next)
                } catch (_: Exception) {}
            },
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(10.dp)
                .size(40.dp)
                .background(Color.Black.copy(alpha = 0.55f), CircleShape)
        ) {
            Icon(
                imageVector = if (torchEnabled) Icons.Default.FlashOn else Icons.Default.FlashOff,
                contentDescription = "Toggle flashlight",
                tint = if (torchEnabled) Color(0xFFFFD54F) else Color.White,
                modifier = Modifier.size(20.dp)
            )
        }

        if (cameraError != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.82f)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = cameraError ?: "",
                    color = Color.White,
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(16.dp)
                )
            }
        }
    }
}

private fun decodeQrFromProxy(imageProxy: ImageProxy, reader: MultiFormatReader): String? {
    return try {
        val plane = imageProxy.planes.firstOrNull() ?: return null
        val buffer = plane.buffer
        val data = ByteArray(buffer.remaining())
        buffer.get(data)
        val width = imageProxy.width
        val height = imageProxy.height
        val rowStride = plane.rowStride

        val source = PlanarYUVLuminanceSource(
            data,
            rowStride,
            height,
            0,
            0,
            width,
            height,
            false
        )
        val bitmap = BinaryBitmap(HybridBinarizer(source))
        val result = reader.decodeWithState(bitmap)
        result.text?.trim()?.takeIf { it.isNotEmpty() }
    } catch (_: Exception) {
        null
    } finally {
        reader.reset()
    }
}

/**
 * Dialog used in the alarm editor to register or test-verify a QR code placed away from the bed.
 */
@Composable
fun QrCodeRegisterDialog(
    existingQrCode: String,
    isTestMode: Boolean = false,
    onDismiss: () -> Unit,
    onQrRegistered: (String) -> Unit
) {
    val context = LocalContext.current
    val c = LocalAppColors.current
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

    var feedbackMessage by remember { mutableStateOf<String?>(null) }
    var isSuccess by remember { mutableStateOf(false) }

    LaunchedEffect(isSuccess) {
        if (isSuccess) {
            delay(750L)
            onDismiss()
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            shape = RoundedCornerShape(24.dp),
            color = c.surfaceColor,
            border = BorderStroke(1.dp, c.outlineColor)
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.QrCodeScanner,
                            contentDescription = null,
                            tint = BrandGreen,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (isTestMode) stringResource(R.string.wakeup_qr_test_title)
                            else stringResource(R.string.wakeup_qr_register_title),
                            color = c.textPrimary,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 17.sp
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = c.textSecondary)
                    }
                }

                Spacer(Modifier.height(6.dp))
                Text(
                    text = if (isTestMode) {
                        stringResource(R.string.wakeup_qr_test_hint)
                    } else {
                        stringResource(R.string.wakeup_qr_register_hint)
                    },
                    color = c.textSecondary,
                    fontSize = 12.sp,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(14.dp))

                if (!hasCameraPermission) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp)
                            .background(c.surfaceVariant, RoundedCornerShape(18.dp))
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            Icons.Default.QrCodeScanner,
                            contentDescription = null,
                            tint = BrandBlue,
                            modifier = Modifier.size(44.dp)
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(
                            stringResource(R.string.wakeup_camera_perm_desc),
                            color = c.textPrimary,
                            fontSize = 13.sp,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(14.dp))
                        Button(
                            onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                            colors = ButtonDefaults.buttonColors(containerColor = BrandBlue)
                        ) {
                            Text(stringResource(R.string.wakeup_grant_camera))
                        }
                    }
                } else {
                    OfflineQrScannerView(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(280.dp),
                        onQrDetected = { scanned ->
                            if (isSuccess) return@OfflineQrScannerView
                            if (isTestMode) {
                                if (WakeUpChallengeEngine.matchesQrCode(existingQrCode, scanned)) {
                                    isSuccess = true
                                    feedbackMessage = context.getString(R.string.wakeup_qr_match_ok)
                                } else {
                                    feedbackMessage = context.getString(R.string.wakeup_qr_wrong)
                                }
                            } else {
                                isSuccess = true
                                feedbackMessage = context.getString(R.string.wakeup_qr_registered_ok)
                                onQrRegistered(scanned)
                            }
                        }
                    )
                }

                if (feedbackMessage != null) {
                    Spacer(Modifier.height(12.dp))
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (isSuccess) BrandGreen.copy(alpha = 0.16f) else BrandRed.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, if (isSuccess) BrandGreen else BrandRed)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (isSuccess) Icons.Default.Verified else Icons.Default.Close,
                                contentDescription = null,
                                tint = if (isSuccess) BrandGreen else BrandRed,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = feedbackMessage ?: "",
                                color = if (isSuccess) BrandGreen else BrandRed,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Active Wake-Up Challenge UI displayed on the ringing screen after the final snooze
 * (or when the user taps "Complete Challenge Now" to wake up early).
 */
@Composable
fun WakeUpChallengeContent(
    session: RingingState.ActiveAlarm,
    onCompleted: () -> Unit,
    onCancelToRinging: (() -> Unit)? = null
) {
    when (session.effectiveChallengeType) {
        WakeUpSession.CHALLENGE_QR -> QrWakeUpChallenge(
            expectedQr = session.wakeUpQrCode,
            onCompleted = onCompleted,
            onCancel = onCancelToRinging
        )
        WakeUpSession.CHALLENGE_STEPS -> StepsWakeUpChallenge(
            targetSteps = session.wakeUpStepsTarget.coerceIn(10, 200),
            onCompleted = onCompleted,
            onCancel = onCancelToRinging
        )
        else -> MathWakeUpChallenge(
            difficulty = session.wakeUpMathDifficulty,
            totalProblems = session.wakeUpMathCount.coerceIn(1, 5),
            onCompleted = onCompleted,
            onCancel = onCancelToRinging
        )
    }
}

@Composable
private fun QrWakeUpChallenge(
    expectedQr: String,
    onCompleted: () -> Unit,
    onCancel: (() -> Unit)?
) {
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

    var wrongQrBanner by remember { mutableStateOf(false) }
    var useEmergencyMath by remember { mutableStateOf(false) }

    if (useEmergencyMath) {
        MathWakeUpChallenge(
            difficulty = WakeUpSession.DIFFICULTY_HARD,
            totalProblems = 3,
            onCompleted = onCompleted,
            onCancel = { useEmergencyMath = false }
        )
        return
    }

    LaunchedEffect(wrongQrBanner) {
        if (wrongQrBanner) {
            delay(2000L)
            wrongQrBanner = false
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = BrandGreen.copy(alpha = 0.16f),
            border = BorderStroke(1.dp, BrandGreen.copy(alpha = 0.5f))
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.QrCodeScanner, contentDescription = null, tint = BrandGreen, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    stringResource(R.string.wakeup_challenge_qr_title),
                    color = BrandGreen,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 12.sp
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            stringResource(R.string.wakeup_challenge_qr_desc),
            color = Color.White.copy(alpha = 0.8f),
            fontSize = 13.sp,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(14.dp))

        if (!hasCameraPermission) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = Color.White.copy(alpha = 0.08f)
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        stringResource(R.string.wakeup_camera_perm_desc),
                        color = Color.White,
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(12.dp))
                    Button(
                        onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                        colors = ButtonDefaults.buttonColors(containerColor = BrandGreen, contentColor = Color.Black)
                    ) {
                        Text(stringResource(R.string.wakeup_grant_camera), fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.height(8.dp))
                    TextButton(onClick = { useEmergencyMath = true }) {
                        Text(
                            stringResource(R.string.wakeup_qr_fallback_math),
                            color = Color.White.copy(alpha = 0.7f),
                            fontSize = 12.sp
                        )
                    }
                }
            }
        } else {
            OfflineQrScannerView(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(270.dp),
                onQrDetected = { scanned ->
                    if (WakeUpChallengeEngine.matchesQrCode(expectedQr, scanned)) {
                        onCompleted()
                    } else {
                        wrongQrBanner = true
                    }
                }
            )
            if (wrongQrBanner) {
                Spacer(Modifier.height(10.dp))
                Text(
                    stringResource(R.string.wakeup_qr_wrong),
                    color = BrandRed,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp
                )
            }
        }

        if (onCancel != null) {
            Spacer(Modifier.height(10.dp))
            TextButton(onClick = onCancel) {
                Text(stringResource(R.string.wakeup_back_to_alarm), color = Color.White.copy(alpha = 0.75f))
            }
        }
    }
}

@Composable
private fun MathWakeUpChallenge(
    difficulty: String,
    totalProblems: Int,
    onCompleted: () -> Unit,
    onCancel: (() -> Unit)?
) {
    var solvedCount by remember { mutableIntStateOf(0) }
    var problem by remember(solvedCount, difficulty) {
        mutableStateOf(WakeUpChallengeEngine.generateMathProblem(difficulty))
    }
    var answerInput by remember { mutableStateOf("") }
    var isWrong by remember { mutableStateOf(false) }

    LaunchedEffect(isWrong) {
        if (isWrong) {
            delay(700L)
            isWrong = false
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = BrandBlue.copy(alpha = 0.16f),
            border = BorderStroke(1.dp, BrandBlue.copy(alpha = 0.5f))
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.Calculate, contentDescription = null, tint = BrandBlue, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    stringResource(R.string.wakeup_challenge_math_progress, solvedCount + 1, totalProblems),
                    color = BrandBlue,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 12.sp
                )
            }
        }

        Spacer(Modifier.height(14.dp))
        Text(
            text = problem.prompt,
            color = Color.White,
            fontSize = 36.sp,
            fontWeight = FontWeight.Black,
            fontFamily = FontFamily.Monospace
        )
        Spacer(Modifier.height(10.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth(0.75f)
                .height(54.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(if (isWrong) BrandRed.copy(alpha = 0.25f) else Color.White.copy(alpha = 0.1f))
                .border(
                    BorderStroke(1.5.dp, if (isWrong) BrandRed else BrandBlue.copy(alpha = 0.5f)),
                    RoundedCornerShape(16.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = answerInput.ifEmpty { "—" },
                color = if (isWrong) BrandRed else Color.White,
                fontSize = 26.sp,
                fontWeight = FontWeight.ExtraBold,
                fontFamily = FontFamily.Monospace
            )
        }

        Spacer(Modifier.height(14.dp))

        // Sleepy-friendly built-in numeric keypad
        val rows = listOf(
            listOf("1", "2", "3"),
            listOf("4", "5", "6"),
            listOf("7", "8", "9"),
            listOf("DEL", "0", "OK")
        )
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            rows.forEach { row ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    row.forEach { key ->
                        val isSubmit = key == "OK"
                        val isDel = key == "DEL"
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .height(54.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .clickable {
                                    when {
                                        isDel -> if (answerInput.isNotEmpty()) {
                                            answerInput = answerInput.dropLast(1)
                                        }
                                        isSubmit -> {
                                            if (WakeUpChallengeEngine.isMathAnswerCorrect(answerInput, problem.answer)) {
                                                answerInput = ""
                                                val next = solvedCount + 1
                                                if (next >= totalProblems) {
                                                    onCompleted()
                                                } else {
                                                    solvedCount = next
                                                }
                                            } else {
                                                isWrong = true
                                                answerInput = ""
                                            }
                                        }
                                        else -> if (answerInput.length < 5) answerInput += key
                                    }
                                },
                            color = when {
                                isSubmit -> BrandGreen
                                isDel -> Color.White.copy(alpha = 0.12f)
                                else -> Color.White.copy(alpha = 0.10f)
                            },
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                when {
                                    isDel -> Icon(Icons.Default.Backspace, contentDescription = "Delete", tint = Color.White)
                                    isSubmit -> Icon(Icons.Default.CheckCircle, contentDescription = "Submit", tint = Color(0xFF003314))
                                    else -> Text(
                                        key,
                                        color = Color.White,
                                        fontSize = 22.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (onCancel != null) {
            Spacer(Modifier.height(8.dp))
            TextButton(onClick = onCancel) {
                Text(stringResource(R.string.wakeup_back_to_alarm), color = Color.White.copy(alpha = 0.75f))
            }
        }
    }
}

@Composable
private fun StepsWakeUpChallenge(
    targetSteps: Int,
    onCompleted: () -> Unit,
    onCancel: (() -> Unit)?
) {
    val context = LocalContext.current
    var stepsTaken by remember { mutableIntStateOf(0) }
    var sensorModeLabel by remember { mutableStateOf("") }
    var hasActivityPerm by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ContextCompat.checkSelfPermission(context, Manifest.permission.ACTIVITY_RECOGNITION) ==
                    PackageManager.PERMISSION_GRANTED
            } else true
        )
    }
    val permLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasActivityPerm = granted
    }

    val currentOnCompleted by rememberUpdatedState(onCompleted)

    DisposableEffect(hasActivityPerm, targetSteps) {
        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val stepDetector = if (hasActivityPerm) sensorManager.getDefaultSensor(Sensor.TYPE_STEP_DETECTOR) else null
        val accelSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val fallbackDetector = WakeUpChallengeEngine.StepPulseDetector()

        val activeSensor = stepDetector ?: accelSensor
        sensorModeLabel = when {
            stepDetector != null -> context.getString(R.string.wakeup_steps_sensor_hw)
            accelSensor != null -> context.getString(R.string.wakeup_steps_sensor_accel)
            else -> context.getString(R.string.wakeup_steps_sensor_none)
        }

        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent?) {
                event ?: return
                val incremented = if (event.sensor.type == Sensor.TYPE_STEP_DETECTOR) {
                    true
                } else {
                    fallbackDetector.onAccelerometerSample(
                        event.values[0],
                        event.values[1],
                        event.values[2],
                        System.currentTimeMillis()
                    )
                }
                if (incremented) {
                    val next = stepsTaken + 1
                    stepsTaken = next
                    if (next >= targetSteps) {
                        currentOnCompleted()
                    }
                }
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
        }

        if (activeSensor != null) {
            sensorManager.registerListener(listener, activeSensor, SensorManager.SENSOR_DELAY_UI)
        }

        onDispose {
            sensorManager.unregisterListener(listener)
        }
    }

    val progress by animateFloatAsState(
        targetValue = (stepsTaken.toFloat() / targetSteps.coerceAtLeast(1)).coerceIn(0f, 1f),
        label = "stepProgress"
    )

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = BrandOrange.copy(alpha = 0.16f),
            border = BorderStroke(1.dp, BrandOrange.copy(alpha = 0.5f))
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.DirectionsWalk, contentDescription = null, tint = BrandOrange, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    stringResource(R.string.wakeup_challenge_steps_title),
                    color = BrandOrange,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 12.sp
                )
            }
        }

        Spacer(Modifier.height(18.dp))

        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(180.dp)) {
            CircularProgressIndicator(
                progress = { 1f },
                modifier = Modifier.fillMaxSize(),
                color = Color.White.copy(alpha = 0.12f),
                strokeWidth = 12.dp
            )
            CircularProgressIndicator(
                progress = { progress },
                modifier = Modifier.fillMaxSize(),
                color = BrandOrange,
                strokeWidth = 12.dp
            )
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    "$stepsTaken",
                    color = Color.White,
                    fontSize = 48.sp,
                    fontWeight = FontWeight.Black,
                    fontFamily = FontFamily.Monospace
                )
                Text(
                    "/ $targetSteps steps",
                    color = Color.White.copy(alpha = 0.72f),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        Spacer(Modifier.height(14.dp))
        Text(
            stringResource(R.string.wakeup_challenge_steps_desc, targetSteps),
            color = Color.White.copy(alpha = 0.85f),
            fontSize = 13.sp,
            textAlign = TextAlign.Center
        )
        if (sensorModeLabel.isNotEmpty()) {
            Spacer(Modifier.height(4.dp))
            Text(
                sensorModeLabel,
                color = Color.White.copy(alpha = 0.5f),
                fontSize = 11.sp
            )
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && !hasActivityPerm) {
            Spacer(Modifier.height(10.dp))
            OutlinedButton(
                onClick = { permLauncher.launch(Manifest.permission.ACTIVITY_RECOGNITION) },
                border = BorderStroke(1.dp, BrandOrange)
            ) {
                Text(stringResource(R.string.wakeup_grant_activity), color = BrandOrange, fontSize = 12.sp)
            }
        }

        if (onCancel != null) {
            Spacer(Modifier.height(10.dp))
            TextButton(onClick = onCancel) {
                Text(stringResource(R.string.wakeup_back_to_alarm), color = Color.White.copy(alpha = 0.75f))
            }
        }
    }
}
