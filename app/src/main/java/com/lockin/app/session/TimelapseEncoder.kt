package com.lockin.app.session

import android.media.Image
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.os.SystemClock
import android.util.Log
import java.io.File

/**
 * Encodes captured frames into an H.264 MP4 at a fixed [FPS], whatever the real time between frames was.
 *
 * Frames are handed over as ARGB pixels and converted to YUV by hand. That is cheap at one frame every
 * two seconds, and unlike a Surface input it lets us stamp every frame with an exact presentation time
 * (frame N = N / 30 s), so the encoder's rate control sees a normal 30 fps stream and the file stays small.
 */
class TimelapseEncoder(
    val file: File,
    private val width: Int,
    private val height: Int,
    private val fps: Int = FPS,
    private val bitRate: Int = BIT_RATE,
) {
    private val codec: MediaCodec
    private val muxer: MediaMuxer
    private val info = MediaCodec.BufferInfo()

    private var trackIndex = -1
    private var muxerStarted = false
    private var frameIndex = 0
    private var samplesWritten = 0

    val framesEncoded: Int get() = frameIndex

    init {
        val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible)
            setInteger(MediaFormat.KEY_BIT_RATE, bitRate)
            setInteger(MediaFormat.KEY_FRAME_RATE, fps)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
            setInteger(MediaFormat.KEY_BITRATE_MODE, MediaCodecInfo.EncoderCapabilities.BITRATE_MODE_VBR)
            setInteger(MediaFormat.KEY_COLOR_STANDARD, MediaFormat.COLOR_STANDARD_BT709)
            setInteger(MediaFormat.KEY_COLOR_RANGE, MediaFormat.COLOR_RANGE_LIMITED)
            setInteger(MediaFormat.KEY_COLOR_TRANSFER, MediaFormat.COLOR_TRANSFER_SDR_VIDEO)
        }
        codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        muxer = try {
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            codec.start()
            MediaMuxer(file.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        } catch (t: Throwable) {
            runCatching { codec.release() }
            throw t
        }
    }

    /** Encodes one upright [width] x [height] ARGB frame. Call from a single thread. */
    fun encode(argb: IntArray) {
        val inputIndex = dequeueInputIndex()
        val image = codec.getInputImage(inputIndex) ?: error("Encoder gave no input image")
        fillImage(image, argb)
        codec.queueInputBuffer(inputIndex, 0, width * height * 3 / 2, presentationTimeUs(frameIndex), 0)
        frameIndex++
        drain(untilEndOfStream = false)
    }

    /** Flushes the encoder and closes the MP4. Returns true if a playable file was written. */
    fun finish(): Boolean {
        var ok = false
        try {
            if (frameIndex > 0) {
                val inputIndex = dequeueInputIndex()
                codec.queueInputBuffer(inputIndex, 0, 0, presentationTimeUs(frameIndex), MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                drain(untilEndOfStream = true)
                ok = muxerStarted && samplesWritten > 0
            }
        } catch (t: Throwable) {
            Log.e(TAG, "Finishing the video failed", t)
        } finally {
            release()
        }
        if (!ok) file.delete()
        return ok
    }

    /** Throws the video away. */
    fun abort() {
        release()
        file.delete()
    }

    private fun release() {
        runCatching { codec.stop() }
        runCatching { codec.release() }
        runCatching { if (muxerStarted) muxer.stop() }
        runCatching { muxer.release() }
        muxerStarted = false
    }

    private fun presentationTimeUs(index: Int): Long = index * 1_000_000L / fps

    private fun dequeueInputIndex(): Int {
        repeat(200) {
            val index = codec.dequeueInputBuffer(20_000)
            if (index >= 0) return index
            drain(untilEndOfStream = false)
        }
        error("Encoder stopped accepting frames")
    }

    private fun drain(untilEndOfStream: Boolean) {
        val deadline = SystemClock.elapsedRealtime() + DRAIN_TIMEOUT_MS
        while (true) {
            val index = codec.dequeueOutputBuffer(info, if (untilEndOfStream) 10_000 else 0)
            when {
                index == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                    if (!untilEndOfStream) return
                    if (SystemClock.elapsedRealtime() > deadline) error("Timed out waiting for the encoder")
                }
                index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    trackIndex = muxer.addTrack(codec.outputFormat)
                    muxer.start()
                    muxerStarted = true
                }
                index >= 0 -> {
                    val buffer = codec.getOutputBuffer(index)
                    if (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0) info.size = 0 // already in the format
                    if (buffer != null && info.size > 0 && muxerStarted) {
                        buffer.position(info.offset)
                        buffer.limit(info.offset + info.size)
                        muxer.writeSampleData(trackIndex, buffer, info)
                        samplesWritten++
                    }
                    codec.releaseOutputBuffer(index, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return
                }
            }
        }
    }

    /** ARGB -> BT.709 limited-range YUV 4:2:0, written through the Image's own strides. */
    private fun fillImage(image: Image, argb: IntArray) {
        val planes = image.planes
        val yBuffer = planes[0].buffer
        val uBuffer = planes[1].buffer
        val vBuffer = planes[2].buffer
        val yRow = planes[0].rowStride
        val yStep = planes[0].pixelStride
        val uRow = planes[1].rowStride
        val uStep = planes[1].pixelStride
        val vRow = planes[2].rowStride
        val vStep = planes[2].pixelStride

        for (y in 0 until height) {
            val src = y * width
            val yBase = y * yRow
            val chromaRow = (y and 1) == 0
            for (x in 0 until width) {
                val c = argb[src + x]
                val r = (c shr 16) and 0xFF
                val g = (c shr 8) and 0xFF
                val b = c and 0xFF
                yBuffer.put(yBase + x * yStep, (((47 * r + 157 * g + 16 * b + 128) shr 8) + 16).toByte())
                if (chromaRow && (x and 1) == 0) {
                    val u = (((-26 * r - 87 * g + 112 * b + 128) shr 8) + 128).coerceIn(16, 240)
                    val v = (((112 * r - 102 * g - 10 * b + 128) shr 8) + 128).coerceIn(16, 240)
                    uBuffer.put((y shr 1) * uRow + (x shr 1) * uStep, u.toByte())
                    vBuffer.put((y shr 1) * vRow + (x shr 1) * vStep, v.toByte())
                }
            }
        }
    }

    companion object {
        /** Playback speed of the timelapse: 30 captured frames per second of video. */
        const val FPS = 30
        private const val BIT_RATE = 4_000_000
        private const val DRAIN_TIMEOUT_MS = 10_000L
        private const val TAG = "TimelapseEncoder"
    }
}
