package app.tapslate.overlay

import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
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
import app.tapslate.R
import app.tapslate.TapslateApp
import app.tapslate.capture.ScreenCapturer
import app.tapslate.core.AppContainer
import app.tapslate.translate.TranslateScreenUseCase
import app.tapslate.translate.TranslateScreenUseCase.Result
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
        private const val ACTION_STOP = "app.tapslate.STOP"
        private const val CHANNEL_ID = "tapslate_bubble"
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

    override fun onCreate() {
        super.onCreate()
        container = (application as TapslateApp).container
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
        }, Handler(Looper.getMainLooper()))
        projection = mediaProjection

        val (width, height) = windowManager.screenSize()
        capturer = ScreenCapturer(mediaProjection, width, height, resources.displayMetrics.densityDpi)
            .also { it.start() }

        bubble.show(width, height)
        _running.value = true
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        dismissResult()
        bubble.remove()
        capturer?.stop()
        capturer = null
        projection?.stop()
        projection = null
        container.offlineEngines.closeAll()
        container.textRecognizer.close()
        _running.value = false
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
                val bitmap = withContext(Dispatchers.Default) { capturer.latestBitmap() }
                bubble.dim()
                when (val result = translate(bitmap)) {
                    is Result.Translated -> showResult(result)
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

    private fun showResult(result: Result.Translated) {
        val view = ResultOverlay(this, result.segments, result.translations) { dismissResult() }
        windowManager.addView(view, fullScreenOverlayParams())
        resultView = view
        bubble.bringToFront()
    }

    private fun dismissResult() {
        resultView?.let { runCatching { windowManager.removeView(it) } }
        resultView = null
    }

    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_LONG).show()
}
