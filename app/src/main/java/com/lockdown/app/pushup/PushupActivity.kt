package com.lockdown.app.pushup

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Bundle
import android.os.SystemClock
import android.util.Size
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.pose.PoseDetection
import com.google.mlkit.vision.pose.PoseLandmark
import com.google.mlkit.vision.pose.defaults.PoseDetectorOptions
import com.lockdown.app.data.LockdownStore
import com.lockdown.app.ui.components.BigButton
import com.lockdown.app.ui.theme.LockdownColors
import com.lockdown.app.ui.theme.LockdownTheme
import java.util.concurrent.Executors
import kotlin.math.max
import kotlin.math.min

/** Earn unlock time: 5 push-ups = 1 minute of all apps. */
class PushupActivity : ComponentActivity() {

    companion object {
        fun intent(context: Context) = Intent(context, PushupActivity::class.java)
    }

    private val vm: PushupViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContent {
            LockdownTheme {
                PushupScreen(vm, onFinish = ::finishAndCredit, onCancel = ::finish)
            }
        }
    }

    private fun finishAndCredit() {
        credit()
        finish()
    }

    private fun credit() {
        if (vm.credited) return
        vm.credited = true
        LockdownStore.addPushups(vm.reps)
    }

    override fun onStop() {
        super.onStop()
        // Leaving without tapping Finish still counts what you did.
        if (!isChangingConfigurations && vm.reps > 0) {
            credit()
            finish()
        }
    }
}

private val bones = listOf(
    PoseLandmark.LEFT_SHOULDER to PoseLandmark.RIGHT_SHOULDER,
    PoseLandmark.LEFT_HIP to PoseLandmark.RIGHT_HIP,
    PoseLandmark.LEFT_SHOULDER to PoseLandmark.LEFT_HIP,
    PoseLandmark.RIGHT_SHOULDER to PoseLandmark.RIGHT_HIP,
    PoseLandmark.LEFT_SHOULDER to PoseLandmark.LEFT_ELBOW,
    PoseLandmark.LEFT_ELBOW to PoseLandmark.LEFT_WRIST,
    PoseLandmark.RIGHT_SHOULDER to PoseLandmark.RIGHT_ELBOW,
    PoseLandmark.RIGHT_ELBOW to PoseLandmark.RIGHT_WRIST,
    PoseLandmark.LEFT_HIP to PoseLandmark.LEFT_KNEE,
    PoseLandmark.LEFT_KNEE to PoseLandmark.LEFT_ANKLE,
    PoseLandmark.RIGHT_HIP to PoseLandmark.RIGHT_KNEE,
    PoseLandmark.RIGHT_KNEE to PoseLandmark.RIGHT_ANKLE,
)

private val leftArm = setOf(PoseLandmark.LEFT_SHOULDER, PoseLandmark.LEFT_ELBOW, PoseLandmark.LEFT_WRIST)
private val rightArm = setOf(PoseLandmark.RIGHT_SHOULDER, PoseLandmark.RIGHT_ELBOW, PoseLandmark.RIGHT_WRIST)

@Composable
private fun PushupScreen(vm: PushupViewModel, onFinish: () -> Unit, onCancel: () -> Unit) {
    val context = LocalContext.current
    var cameraGranted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        cameraGranted = granted
        if (!granted) vm.mode = CountMode.PROXIMITY
    }
    LaunchedEffect(vm.mode) {
        if (vm.mode == CountMode.CAMERA && !cameraGranted) permissionLauncher.launch(Manifest.permission.CAMERA)
    }

    BoxWithConstraints(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        val landscape = maxWidth > maxHeight
        if (landscape) {
            Row(Modifier.fillMaxSize().safeDrawingPadding()) {
                Box(Modifier.weight(1.4f).fillMaxHeight().padding(12.dp)) { Sensing(vm, cameraGranted) }
                Column(Modifier.weight(1f).fillMaxHeight().padding(12.dp)) { Controls(vm, onFinish, onCancel) }
            }
        } else {
            Column(Modifier.fillMaxSize().safeDrawingPadding()) {
                Box(Modifier.weight(1f).fillMaxWidth().padding(12.dp)) { Sensing(vm, cameraGranted) }
                Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp)) { Controls(vm, onFinish, onCancel) }
            }
        }
    }
}

@Composable
private fun Sensing(vm: PushupViewModel, cameraGranted: Boolean) {
    Box(
        Modifier.fillMaxSize().clip(RoundedCornerShape(28.dp)).background(MaterialTheme.colorScheme.surfaceContainer),
        contentAlignment = Alignment.Center,
    ) {
        when {
            vm.mode == CountMode.PROXIMITY -> ProximityCounter(vm)
            cameraGranted -> CameraCounter(vm)
            else -> Text(
                "Camera permission is needed to count push-ups.\nYou can use Proximity mode instead.",
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(24.dp),
            )
        }
    }
}

@Composable
private fun CameraCounter(vm: PushupViewModel) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val previewView = remember { PreviewView(context).apply { scaleType = PreviewView.ScaleType.FILL_CENTER } }
    var cameraError by remember { mutableStateOf<String?>(null) }

    DisposableEffect(lifecycleOwner) {
        val executor = Executors.newSingleThreadExecutor()
        val detector = PoseDetection.getClient(
            PoseDetectorOptions.Builder().setDetectorMode(PoseDetectorOptions.STREAM_MODE).build(),
        )
        val providerFuture = ProcessCameraProvider.getInstance(context)
        providerFuture.addListener({
            try {
                val provider = providerFuture.get()
                val previewSelector = ResolutionSelector.Builder()
                    .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
                    .build()
                // Small frames keep pose detection fast (fast push-ups need a high frame rate).
                val analysisSelector = ResolutionSelector.Builder()
                    .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
                    .setResolutionStrategy(
                        ResolutionStrategy(Size(640, 480), ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER),
                    )
                    .build()
                val preview = Preview.Builder().setResolutionSelector(previewSelector).build()
                preview.setSurfaceProvider(previewView.surfaceProvider)
                val analysis = ImageAnalysis.Builder()
                    .setResolutionSelector(analysisSelector)
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                    .build()
                analysis.setAnalyzer(executor) { imageProxy ->
                    val rotation = imageProxy.imageInfo.rotationDegrees
                    val bitmap = try {
                        imageProxy.toBitmap()
                    } catch (e: Exception) {
                        imageProxy.close()
                        return@setAnalyzer
                    }
                    val sideways = rotation == 90 || rotation == 270
                    val width = if (sideways) bitmap.height else bitmap.width
                    val height = if (sideways) bitmap.width else bitmap.height
                    detector.process(InputImage.fromBitmap(bitmap, rotation))
                        .addOnSuccessListener { pose -> vm.onPose(pose, width, height) }
                        .addOnCompleteListener { imageProxy.close() }
                }
                provider.unbindAll()
                provider.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_FRONT_CAMERA, preview, analysis)
            } catch (e: Exception) {
                cameraError = "Couldn't start the front camera. Try Proximity mode."
            }
        }, ContextCompat.getMainExecutor(context))

        onDispose {
            runCatching { providerFuture.get().unbindAll() }
            detector.close()
            executor.shutdown()
            vm.clearSkeleton()
        }
    }

    Box(Modifier.fillMaxSize()) {
        AndroidView(factory = { previewView }, modifier = Modifier.fillMaxSize())
        SkeletonOverlay(vm.skeleton)
        val angle = vm.elbowAngle
        Text(
            when {
                cameraError != null -> cameraError!!
                angle == null -> "Turn sideways so the camera sees your arm"
                else -> "Elbow ${angle.toInt()}° · ${if (vm.isDown) "DOWN" else "UP"} · ${vm.fps} fps"
            },
            style = MaterialTheme.typography.labelLarge,
            color = Color.White,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(12.dp)
                .clip(RoundedCornerShape(50))
                .background(Color.Black.copy(alpha = 0.55f))
                .padding(horizontal = 14.dp, vertical = 6.dp),
        )
    }
}

@Composable
private fun SkeletonOverlay(skeleton: Skeleton?) {
    val accent = LockdownColors.Unlock
    val arm = LockdownColors.Warning
    Canvas(Modifier.fillMaxSize()) {
        val s = skeleton ?: return@Canvas
        if (s.imageWidth == 0 || s.imageHeight == 0) return@Canvas
        // PreviewView fills and crops the 4:3 frame, and mirrors the front camera.
        val scale = max(size.width / s.imageWidth, size.height / s.imageHeight)
        val dx = (size.width - s.imageWidth * scale) / 2f
        val dy = (size.height - s.imageHeight * scale) / 2f
        fun map(type: Int): Offset? {
            val p = s.points[type] ?: return null
            return Offset(size.width - (p.x * scale + dx), p.y * scale + dy)
        }
        val activeArm = when (s.armSide) {
            0 -> leftArm
            1 -> rightArm
            else -> emptySet()
        }
        for ((a, b) in bones) {
            val pa = map(a) ?: continue
            val pb = map(b) ?: continue
            val highlighted = a in activeArm && b in activeArm
            drawLine(
                color = if (highlighted) arm else accent,
                start = pa,
                end = pb,
                strokeWidth = if (highlighted) 10f else 6f,
                cap = StrokeCap.Round,
            )
        }
        for (type in s.points.keys) {
            val p = map(type) ?: continue
            drawCircle(Color.White, radius = 7f, center = p)
        }
    }
}

@Composable
private fun ProximityCounter(vm: PushupViewModel) {
    val context = LocalContext.current
    var missing by remember { mutableStateOf(false) }
    var near by remember { mutableStateOf(false) }
    DisposableEffect(Unit) {
        val sm = context.getSystemService(SensorManager::class.java)
        val sensor = sm?.getDefaultSensor(Sensor.TYPE_PROXIMITY)
        if (sm == null || sensor == null) {
            missing = true
            onDispose { }
        } else {
            val threshold = min(5f, sensor.maximumRange)
            val listener = object : SensorEventListener {
                private var wasNear = false
                private var lastRep = 0L
                override fun onSensorChanged(event: SensorEvent) {
                    val isNear = event.values[0] < threshold
                    if (isNear && !wasNear) {
                        val t = SystemClock.elapsedRealtime()
                        if (t - lastRep > 600L) {
                            lastRep = t
                            vm.onProximityRep()
                        }
                    }
                    wasNear = isNear
                    near = isNear
                }

                override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
            }
            sm.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_GAME)
            onDispose { sm.unregisterListener(listener) }
        }
    }
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        if (missing) {
            Text("This phone has no proximity sensor.", textAlign = TextAlign.Center)
        } else {
            Text(
                if (near) "DOWN" else "UP",
                style = MaterialTheme.typography.displayMedium,
                color = if (near) LockdownColors.Warning else LockdownColors.Unlock,
            )
            Spacer(Modifier.height(12.dp))
            Text(
                "Put the phone on the floor under your face, screen up. Each time your face gets close to it = 1 push-up.",
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun Controls(vm: PushupViewModel, onFinish: () -> Unit, onCancel: () -> Unit) {
    val carry = LockdownStore.current.pushupCarry
    val total = carry + vm.reps
    val minutes = total / LockdownStore.PUSHUPS_PER_MINUTE
    val toNext = LockdownStore.PUSHUPS_PER_MINUTE - total % LockdownStore.PUSHUPS_PER_MINUTE

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = vm.mode == CountMode.CAMERA, onClick = { vm.mode = CountMode.CAMERA }, label = { Text("Camera") })
            FilterChip(selected = vm.mode == CountMode.PROXIMITY, onClick = { vm.mode = CountMode.PROXIMITY }, label = { Text("Proximity") })
        }
        Text(
            "${vm.reps}",
            style = MaterialTheme.typography.displayLarge,
            fontFamily = FontFamily.Monospace,
            color = MaterialTheme.colorScheme.primary,
        )
        Text("push-ups", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(8.dp))
        Text(
            "$minutes min earned · $toNext more for the next minute",
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(12.dp))
        BigButton(
            text = if (minutes > 0) "Finish · unlock $minutes min" else "Finish",
            onClick = onFinish,
            icon = Icons.Rounded.LockOpen,
            container = LockdownColors.Unlock,
            content = Color(0xFF00281A),
        )
        if (vm.mode == CountMode.CAMERA) {
            Spacer(Modifier.height(8.dp))
            val feedback = when {
                vm.tooShallow != null -> "Go lower: you reached ${vm.tooShallow}°, need under ${vm.depth.downAngle.toInt()}°"
                vm.lastRepRange != null -> "Last rep: ${vm.lastRepRange!!.first}° → ${vm.lastRepRange!!.second}°"
                else -> "Down below ${vm.depth.downAngle.toInt()}°, up above ${vm.depth.upAngle.toInt()}° = 1 rep"
            }
            Text(
                feedback,
                style = MaterialTheme.typography.bodyMedium,
                color = if (vm.tooShallow != null) LockdownColors.Warning else MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Depth.entries.forEach { d ->
                    FilterChip(
                        selected = vm.depth == d,
                        onClick = { vm.changeDepth(d) },
                        label = { Text(d.label) },
                    )
                }
            }
            Text(
                "Phone on its side (landscape), leaning on the floor about 2 m away, " +
                    "so your side and the arm closest to the phone are in view.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
        TextButton(onClick = onCancel, modifier = Modifier.width(200.dp)) { Text("Cancel") }
    }
}
