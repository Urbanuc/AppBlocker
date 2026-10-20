package com.lockin.app.ui.friends

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lockin.app.social.UserProfile
import com.lockin.app.ui.theme.Gold
import com.lockin.app.ui.theme.GoldBright
import com.lockin.app.ui.theme.GoldDeep
import com.lockin.app.ui.theme.Serif

/** Decoded JPEG bytes -> bitmap, cached per byte array. */
@Composable
fun rememberJpeg(bytes: ByteArray?) = remember(bytes) {
    bytes?.let { BitmapFactory.decodeByteArray(it, 0, it.size)?.asImageBitmap() }
}

@Composable
fun PersonAvatar(profile: UserProfile, size: Dp, modifier: Modifier = Modifier) {
    val bitmap = rememberJpeg(profile.avatar)
    Box(
        modifier
            .size(size)
            .clip(CircleShape)
            .background(GoldDeep)
            .border(1.dp, Gold.copy(alpha = 0.5f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (bitmap != null) {
            Image(bitmap, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            Text(
                text = profile.displayName.trim().firstOrNull()?.uppercase() ?: "?",
                fontFamily = Serif,
                fontSize = (size.value * 0.46f).sp,
                color = GoldBright,
            )
        }
    }
}
