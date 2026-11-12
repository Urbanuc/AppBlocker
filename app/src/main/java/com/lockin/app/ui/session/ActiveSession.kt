package com.lockin.app.ui.session

import android.os.SystemClock
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FlipCameraAndroid
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.lockin.app.session.LiveState
import com.lockin.app.session.Phase
import com.lockin.app.session.SessionService
import com.lockin.app.ui.common.CategoryDot
import com.lockin.app.ui.common.RoundIconButton
import com.lockin.app.ui.common.categoryColor
import com.lockin.app.ui.common.findActivity
import com.lockin.app.ui.common.formatClock
import com.lockin.app.ui.theme.Bone
import com.lockin.app.ui.theme.Danger
import com.lockin.app.ui.theme.Gold
import com.lockin.app.ui.theme.Ink
import com.lockin.app.ui.theme.Mist
import com.lockin.app.ui.theme.Surface2
import com.lockin.app.ui.theme.TimerStyle
import kotlinx.coroutines.delay

/** Seconds of no touching before the screen goes black. */
private const val DIM_AFTER_MS = 10_000L

/** Window brightness while dimmed: as low as it goes without risking the backlight switching off entirely. */
private const val DIM_BRIGHTNESS = 0.01f

@Composable
fun ActiveSession(live: LiveState, categories: List<com.lockin.app.data.CategoryEntity>) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    var dimmed by remember { mutableStateOf(false) }
    var lastTouch by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    var confirmStop by remember { mutableStateOf(false) }

    val countingDown = live.phase == Phase.COUNTDOWN
    val paused = live.phase == Phase.PAUSED
    val canDim = live.phase == Phase.RECORDING || live.phase == Phase.PAUSED

    // Full-screen camera view that keeps the screen on while a session is running.
    DisposableEffect(activity) {
        val window = activity?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        controller?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller?.hide(WindowInsetsCompat.Type.systemBars())
        window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose {
            controller?.show(WindowInsetsCompat.Type.systemBars())
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            window?.let { w ->
                val params = w.attributes
                params.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                w.attributes = params
            }
        }
    }

    // Dimming = lowest window brightness + a black overlay (drawn below).
    LaunchedEffect(dimmed, activity) {
        activity?.window?.let { w ->
            val params = w.attributes
            params.screenBrightness = if (dimmed) DIM_BRIGHTNESS else WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
            w.attributes = params
        }
    }

    LaunchedEffect(canDim) {
        if (canDim) {
            while (true) {
                delay(1000)
                if (!dimmed && SystemClock.elapsedRealtime() - lastTouch >= DIM_AFTER_MS) dimmed = true
            }
        } else {
            dimmed = false
        }
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { lastTouch = SystemClock.elapsedRealtime() }

    BackHandler(enabled = dimmed) { dimmed = false }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            // Watches every touch without consuming it, to restart the idle timer / wake the screen.
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        awaitPointerEvent(PointerEventPass.Initial)
                        lastTouch = SystemClock.elapsedRealtime()
                        if (dimmed) dimmed = false
                    }
                }
            },
    ) {
        // While dimmed nothing under the black overlay is composed: no preview, and no timer
        // that changes every second and would keep the display redrawing.
        if (!dimmed) {
            CameraPreview(enabled = true, modifier = Modifier.fillMaxSize())

            Box(
                Modifier
                    .fillMaxWidth()
                    .height(200.dp)
                    .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.65f), Color.Transparent))),
            )
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(280.dp)
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.75f)))),
            )

            Column(
                Modifier
                    .fillMaxSize()
                    .safeDrawingPadding()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
            ) {
                TopBar(live, categories)
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    if (countingDown) CountdownBlock(live.countdown) else TimerBlock(live, paused)
                }
                Controls(
                    countingDown = countingDown,
                    paused = paused,
                    onFlip = { SessionService.switchCamera(context) },
                    onMain = {
                        when {
                            countingDown -> SessionService.skipCountdown(context)
                            paused -> SessionService.resume(context)
                            else -> SessionService.pause(context)
                        }
                    },
                    onStop = { if (countingDown) SessionService.stop(context) else confirmStop = true },
                )
            }
        }

        AnimatedVisibility(
            visible = dimmed,
            enter = fadeIn(tween(800)),
            exit = fadeOut(tween(120)),
        ) {
            DimOverlay()
        }
    }

    if (confirmStop) {
        AlertDialog(
            onDismissRequest = { confirmStop = false },
            containerColor = Surface2,
            titleContentColor = Bone,
            textContentColor = Mist,
            title = { Text("Finish this session?", style = MaterialTheme.typography.headlineSmall) },
            text = { Text("You've focused for ${formatClock(live.elapsedMs)}. The timelapse will be saved.") },
            confirmButton = {
                TextButton(onClick = { confirmStop = false; SessionService.stop(context) }) {
                    Text("Finish", color = Gold)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmStop = false }) { Text("Keep going", color = Mist) }
            },
        )
    }
}

@Composable
private fun TopBar(live: LiveState, categories: List<com.lockin.app.data.CategoryEntity>) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            Modifier
                .clip(RoundedCornerShape(50))
                .background(Color.Black.copy(alpha = 0.4f))
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CategoryDot(categoryColor(live.category, categories))
            Spacer(Modifier.size(8.dp))
            Text(live.category, style = MaterialTheme.typography.labelLarge, color = Bone)
        }

        val status = when (live.phase) {
            Phase.RECORDING -> "REC · ${live.frames} frames"
            Phase.PAUSED -> "PAUSED · ${live.frames} frames"
            else -> "GET READY"
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(if (live.phase == Phase.RECORDING) Danger else Mist),
            )
            Spacer(Modifier.size(8.dp))
            Text(status, style = MaterialTheme.typography.labelMedium, color = Bone.copy(alpha = 0.85f))
        }
    }
}

@Composable
private fun TimerBlock(live: LiveState, paused: Boolean) {
    val longSession = live.elapsedMs >= 3_600_000L
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = formatClock(live.elapsedMs),
            style = TimerStyle.copy(
                fontSize = if (longSession) 76.sp else 104.sp,
                lineHeight = if (longSession) 80.sp else 108.sp,
                shadow = Shadow(Color.Black.copy(alpha = 0.55f), Offset(0f, 2f), 24f),
            ),
            color = if (paused) Bone.copy(alpha = 0.55f) else Bone,
            maxLines = 1,
        )
        if (live.goalMs > 0) {
            Spacer(Modifier.height(12.dp))
            val reached = live.elapsedMs >= live.goalMs
            LinearProgressIndicator(
                progress = { (live.elapsedMs.toFloat() / live.goalMs).coerceIn(0f, 1f) },
                modifier = Modifier.size(width = 180.dp, height = 2.dp),
                color = Gold,
                trackColor = Color.White.copy(alpha = 0.18f),
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = if (reached) "Goal reached" else "Goal ${formatClock(live.goalMs)}",
                style = MaterialTheme.typography.labelMedium,
                color = if (reached) Gold else Bone.copy(alpha = 0.7f),
            )
        }
        if (paused) {
            Spacer(Modifier.height(14.dp))
            Text("Paused", style = MaterialTheme.typography.titleLarge, color = Bone.copy(alpha = 0.8f))
        }
    }
}

@Composable
private fun CountdownBlock(seconds: Int) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = seconds.toString(),
            style = TimerStyle.copy(
                fontSize = 160.sp,
                lineHeight = 164.sp,
                shadow = Shadow(Color.Black.copy(alpha = 0.55f), Offset(0f, 2f), 24f),
            ),
            color = Bone,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            "Get in frame - recording starts soon",
            style = MaterialTheme.typography.bodyMedium,
            color = Bone.copy(alpha = 0.8f),
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun Controls(
    countingDown: Boolean,
    paused: Boolean,
    onFlip: () -> Unit,
    onMain: () -> Unit,
    onStop: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(bottom = 16.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RoundIconButton(Icons.Rounded.FlipCameraAndroid, "Switch camera", onClick = onFlip)

        val mainIcon = if (countingDown || paused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause
        val mainLabel = when {
            countingDown -> "Start now"
            paused -> "Resume"
            else -> "Pause"
        }
        RoundIconButton(mainIcon, mainLabel, size = 84.dp, container = Gold, tint = Ink, onClick = onMain)

        RoundIconButton(
            if (countingDown) Icons.Rounded.Close else Icons.Rounded.Stop,
            if (countingDown) "Cancel" else "Finish session",
            onClick = onStop,
        )
    }
}

@Composable
private fun DimOverlay() {
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            // Swallows the wake-up touch so it can't press a button underneath.
            .pointerInput(Unit) { detectTapGestures { } },
    ) {
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 48.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                Modifier
                    .clip(RoundedCornerShape(50))
                    .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(50))
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
                Text(
                    "Screen off, battery saved",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White.copy(alpha = 0.38f),
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                "tap to wake",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.22f),
            )
        }
    }
}
