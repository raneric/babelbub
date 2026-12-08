package app.babelbub.overlay

import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.graphics.Bitmap
import android.hardware.display.DisplayManager
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.WindowManager
import android.widget.Toast
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import app.babelbub.R
import app.babelbub.BabelbubApp
import app.babelbub.capture.ScreenCapturer
import app.babelbub.core.AppContainer
import app.babelbub.feature.tile.BubbleTileService
import app.babelbub.price.PriceAnnotator
import app.babelbub.translate.TranslateScreenUseCase
import app.babelbub.translate.TranslateScreenUseCase.Result
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Foreground service that keeps the floating bubble on screen and owns the screen-capture
 * session. Only lifecycle, notification and wiring live here: the bubble is
 * [BubbleController], the translate flow is [TranslateScreenUseCase].
 */
class OverlayService : LifecycleService() {

    companion object {
        private const val EXTRA_RESULT_CODE = "result_code"
        private const val EXTRA_RESULT_DATA = "result_data"
        private const val ACTION_STOP = "app.babelbub.STOP"
        private const val CHANNEL_ID = "babelbub_bubble"
        private const val NOTIFICATION_ID = 1

        private val _running = MutableStateFlow(false)
        val running: StateFlow<Boolean> = _running

        fun start(context: Context, resultCode: Int, data: Intent) {
            val intent = Intent(context, OverlayService::class.java)
                .putExtra(EXTRA_RESULT_CODE, resultCode)
                .putExtra(EXTRA_RESULT_DATA, data)
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            context.startService(stopIntent(context))
        }

        private fun stopIntent(context: Context) =
            Intent(context, OverlayService::class.java).setAction(ACTION_STOP)
    }

    private lateinit var container: AppContainer
    private lateinit var windowManager: WindowManager
    private lateinit var bubble: BubbleController
    private lateinit var translate: TranslateScreenUseCase<Bitmap>
    private var projection: MediaProjection? = null
    private var capturer: ScreenCapturer? = null
    private var resultView: View? = null
    private var busy = false
    private var screenSize = 0 to 0
    private val mainHandler = Handler(Looper.getMainLooper())

    /** Rotation, unfolding, resolution change: anything that changes the screen's size. */
    private val displayListener = object : DisplayManager.DisplayListener {
        override fun onDisplayChanged(displayId: Int) = onScreenMaybeResized()
        override fun onDisplayAdded(displayId: Int) = Unit
        override fun onDisplayRemoved(displayId: Int) = Unit
    }

    override fun onCreate() {
        super.onCreate()
        container = (application as BabelbubApp).container
        translate = container.translateScreen
        windowManager = getSystemService(WindowManager::class.java)
        bubble = BubbleController(this, windowManager, onTap = { translateScreen() })
        createNotificationChannel(this, CHANNEL_ID)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)

        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (capturer != null) return START_NOT_STICKY

        // Must be in the foreground before asking for the projection (Android 14+).
        ServiceCompat.startForeground(
            this,
            NOTIFICATION_ID,
            buildNotification(this, CHANNEL_ID, stopIntent = stopIntent(this)),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION,
        )

        val resultCode = intent?.getIntExtra(EXTRA_RESULT_CODE, 0) ?: 0
        val data = intent?.let { IntentCompat.getParcelableExtra(it, EXTRA_RESULT_DATA, Intent::class.java) }
        val mpm = getSystemService(MediaProjectionManager::class.java)
        val mediaProjection = data?.let { mpm.getMediaProjection(resultCode, it) }
        if (mediaProjection == null) {
            stopSelf()
            return START_NOT_STICKY
        }
        mediaProjection.registerCallback(object : MediaProjection.Callback() {
            override fun onStop() = stopSelf()
        }, mainHandler)
        projection = mediaProjection

        val (width, height) = windowManager.screenSize()
        screenSize = width to height
        capturer = ScreenCapturer(mediaProjection, width, height, resources.displayMetrics.densityDpi)
            .also { it.start() }

        bubble.show(width, height)
        lifecycleScope.launch { container.refreshRatesIfEnabled() }
        getSystemService(DisplayManager::class.java).registerDisplayListener(displayListener, mainHandler)
        _running.value = true
        BubbleTileService.requestUpdate(this)
        return START_NOT_STICKY
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        onScreenMaybeResized()
    }

    /**
     * Called on any display or configuration change. If the screen size changed, the capture
     * follows the new size, the bubble stays on screen, and translations drawn for the old
     * layout are closed because they no longer line up with the text.
     */
    private fun onScreenMaybeResized() {
        val capturer = capturer ?: return
        val size = windowManager.screenSize()
        if (size == screenSize) return
        screenSize = size
        capturer.resize(size.first, size.second, resources.displayMetrics.densityDpi)
        bubble.onScreenResized(size.first, size.second)
        dismissResult()
    }

    override fun onDestroy() {
        getSystemService(DisplayManager::class.java).unregisterDisplayListener(displayListener)
        dismissResult()
        bubble.remove()
        capturer?.stop()
        capturer = null
        projection?.stop()
        projection = null
        container.offlineEngines.closeAll()
        container.textRecognizer.close()
        _running.value = false
        BubbleTileService.requestUpdate(this)
        super.onDestroy()
    }

    private fun translateScreen() {
        if (busy) return
        val capturer = capturer ?: return
        busy = true
        lifecycleScope.launch {
            try {
                dismissResult()
                bubble.hideForCapture()
                delay(200) // let the screen redraw without the bubble
                onScreenMaybeResized()
                val sizeAtCapture = screenSize
                val frame = withContext(Dispatchers.Default) { capturer.latestBitmap() }
                // A frame from before the rotation would put the boxes in the wrong places.
                val bitmap = if (frame != null && !frame.matches(sizeAtCapture)) {
                    frame.recycle()
                    null
                } else {
                    frame
                }
                bubble.dim()
                // Converted prices are shown as soon as they're known; the translation replaces
                // them when it arrives, unless the user closed them meanwhile.
                var shownEarly = false
                val result = translate(bitmap) { early ->
                    if (screenSize == sizeAtCapture) {
                        showResult(early)
                        shownEarly = true
                    }
                }
                val closedEarly = shownEarly && resultView == null
                when (result) {
                    // Rotated while translating: the boxes would land in the wrong places.
                    is Result.Translated -> if (screenSize == sizeAtCapture) {
                        if (!closedEarly) showResult(result)
                        if (result.ratesMissing) {
                            toast(getString(R.string.error_no_rates))
                            launch { container.refreshRatesIfEnabled() }
                        }
                    } else {
                        toast(getString(R.string.error_rotated))
                    }
                    Result.NoFrame -> toast(getString(R.string.error_no_frame))
                    Result.NoText -> toast(getString(R.string.error_no_text))
                    Result.MissingApiKey -> toast(getString(R.string.error_no_key))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                toast(e.message ?: e.javaClass.simpleName)
            } finally {
                bubble.restore()
                busy = false
            }
        }
    }

    /** Shows [result], replacing whatever result is on screen. */
    private fun showResult(result: Result.Translated) {
        dismissResult()
        val texts = PriceAnnotator.annotate(result.segments, result.translations, result.prices)
        val view = ResultOverlay(this, result.segments, texts, screenSize) { dismissResult() }
        windowManager.addView(view, fullScreenOverlayParams())
        resultView = view
        bubble.bringToFront()
    }

    private fun dismissResult() {
        resultView?.let { runCatching { windowManager.removeView(it) } }
        resultView = null
    }

    private fun Bitmap.matches(size: Pair<Int, Int>) = width == size.first && height == size.second

    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_LONG).show()
}
