package com.lockin.app.ui.session

import androidx.camera.view.PreviewView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lockin.app.session.LiveSession

/**
 * Shows the service's camera preview. The camera itself belongs to the service, so this only
 * attaches a surface while the screen is visible ([enabled]) - when the activity stops or the screen
 * is dimmed the surface is detached and the recording carries on without the preview.
 */
@Composable
fun CameraPreview(enabled: Boolean, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val preview by LiveSession.preview.collectAsStateWithLifecycle()
    val owner = LocalLifecycleOwner.current
    val previewView = remember {
        PreviewView(context).apply {
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            // FIT shows exactly what ends up in the video instead of cropping the sides.
            scaleType = PreviewView.ScaleType.FIT_CENTER
            setBackgroundColor(android.graphics.Color.BLACK)
        }
    }

    DisposableEffect(preview, owner, enabled) {
        val useCase = preview
        if (useCase == null || !enabled) {
            onDispose { }
        } else {
            val observer = LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_START -> useCase.setSurfaceProvider(previewView.surfaceProvider)
                    Lifecycle.Event.ON_STOP -> useCase.setSurfaceProvider(null)
                    else -> Unit
                }
            }
            owner.lifecycle.addObserver(observer)
            onDispose {
                owner.lifecycle.removeObserver(observer)
                useCase.setSurfaceProvider(null)
            }
        }
    }

    AndroidView(factory = { previewView }, modifier = modifier)
}
