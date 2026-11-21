package com.lockin.app.ui.feed

import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.core.content.FileProvider
import com.lockin.app.data.SessionEntity
import com.lockin.app.lockIn
import com.lockin.app.ui.common.displayCategory
import com.lockin.app.ui.common.formatClock

/** Opens the Android share sheet with the MP4 (Instagram, WhatsApp, Messages, ...). */
fun shareSession(context: Context, session: SessionEntity) {
    val file = context.lockIn.repository.fileOf(session.videoFile)
    if (file == null || !file.exists()) {
        Toast.makeText(context, "This session has no video to share.", Toast.LENGTH_SHORT).show()
        return
    }
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val text = buildString {
        append(formatClock(session.durationMs)).append(" of ").append(displayCategory(session.category))
        if (session.caption.isNotBlank()) append(" - ").append(session.caption)
    }
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "video/mp4"
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_TEXT, text)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(send, "Share timelapse"))
}
