package app.babelbub.capture

import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.Image
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.os.Handler
import android.os.HandlerThread

/**
 * Mirrors the screen into an [ImageReader] and always keeps the newest frame,
 * so a tap on the bubble can grab the current screen instantly.
 *
 * When the screen size changes (rotation, foldable unfolding), call [resize]: it swaps in an
 * [ImageReader] of the new size and resizes the same [VirtualDisplay]. Android 14+ allows only
 * one virtual display per projection token, so the display is never recreated.
 *
 * All reader and display changes run on the capture thread, so they never race the frame listener.
 */
class ScreenCapturer(
    private val projection: MediaProjection,
    private var width: Int,
    private var height: Int,
    private var densityDpi: Int,
) : FrameSource {
    private val thread = HandlerThread("babelbub-capture").apply { start() }
    private val handler = Handler(thread.looper)
    private val lock = Any()
    @Volatile private var reader: ImageReader? = null
    private var latest: Image? = null
    private var virtualDisplay: VirtualDisplay? = null

    fun start() {
        val first = newReader(width, height)
        reader = first
        virtualDisplay = projection.createVirtualDisplay(
            "babelbub",
            width,
            height,
            densityDpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            first.surface,
            null,
            handler,
        )
    }

    /** Follows a new screen size. Frames of the old size are dropped. */
    fun resize(newWidth: Int, newHeight: Int, newDensityDpi: Int) {
        handler.post {
            val display = virtualDisplay ?: return@post
            if (newWidth == width && newHeight == height && newDensityDpi == densityDpi) return@post
            width = newWidth
            height = newHeight
            densityDpi = newDensityDpi

            val old = reader
            val fresh = newReader(newWidth, newHeight)
            reader = fresh
            display.surface = fresh.surface
            display.resize(newWidth, newHeight, newDensityDpi)

            synchronized(lock) {
                latest?.close()
                latest = null
            }
            old?.setOnImageAvailableListener(null, null)
            old?.close()
        }
    }

    override suspend fun latestBitmap(): Bitmap? = synchronized(lock) { latest?.toBitmap() }

    fun stop() {
        handler.post {
            virtualDisplay?.release()
            virtualDisplay = null
            synchronized(lock) {
                latest?.close()
                latest = null
            }
            reader?.setOnImageAvailableListener(null, null)
            reader?.close()
            reader = null
        }
        thread.quitSafely() // runs the teardown above first
    }

    private fun newReader(w: Int, h: Int): ImageReader =
        ImageReader.newInstance(w, h, PixelFormat.RGBA_8888, 3).apply {
            setOnImageAvailableListener({ r ->
                // A frame still queued for a reader that was just replaced: ignore it.
                if (r !== reader) return@setOnImageAvailableListener
                val image = try {
                    r.acquireLatestImage()
                } catch (_: IllegalStateException) {
                    null
                } ?: return@setOnImageAvailableListener
                synchronized(lock) {
                    latest?.close()
                    latest = image
                }
            }, handler)
        }

    private fun Image.toBitmap(): Bitmap {
        val plane = planes[0]
        val pixelStride = plane.pixelStride
        val rowPadding = plane.rowStride - pixelStride * width
        val padded = Bitmap.createBitmap(
            width + rowPadding / pixelStride,
            height,
            Bitmap.Config.ARGB_8888,
        )
        plane.buffer.rewind()
        padded.copyPixelsFromBuffer(plane.buffer)
        if (rowPadding == 0) return padded
        return Bitmap.createBitmap(padded, 0, 0, width, height).also { padded.recycle() }
    }
}
