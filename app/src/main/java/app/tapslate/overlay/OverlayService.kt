package app.tapslate.overlay

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.ImageView
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import app.tapslate.MainActivity
import app.tapslate.R
import app.tapslate.TapslateApp
import app.tapslate.capture.ScreenCapturer
import app.tapslate.ocr.TextExtractor
import app.tapslate.provider.ProviderRegistry
import app.tapslate.provider.offline.OfflineEngines
import app.tapslate.settings.SettingsStore
import app.tapslate.settings.configFor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs

/**
 * Keeps the floating bubble on screen and owns the screen-capture session.
 * Tap the bubble → capture → on-device OCR → user's AI provider (or on-device ML Kit
 * translation in offline mode) → draw translations.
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
            context.startService(Intent(context, OverlayService::class.java).setAction(ACTION_STOP))
        }
    }

    private lateinit var windowManager: WindowManager
    private lateinit var settings: SettingsStore
    private lateinit var registry: ProviderRegistry
    private var projection: MediaProjection? = null
    private var capturer: ScreenCapturer? = null
    private var bubble: ImageView? = null
    private var bubbleParams: WindowManager.LayoutParams? = null
    private var resultView: View? = null
    private var busy = false

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WindowManager::class.java)
        val container = (application as TapslateApp).container
        settings = container.settingsRepository
        registry = container.providerRegistry
        createChannel()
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
            buildNotification(),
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

        val (width, height) = screenSize()
        capturer = ScreenCapturer(mediaProjection, width, height, resources.displayMetrics.densityDpi)
            .also { it.start() }

        showBubble(width, height)
        _running.value = true
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        dismissResult()
        bubble?.let { runCatching { windowManager.removeView(it) } }
        bubble = null
        capturer?.stop()
        capturer = null
        projection?.stop()
        projection = null
        OfflineEngines.closeAll()
        TextExtractor.close()
        _running.value = false
        super.onDestroy()
    }

    // region Translation

    private fun translateScreen() {
        if (busy) return
        val capturer = capturer ?: return
        val bubble = bubble ?: return
        busy = true

        lifecycleScope.launch {
            try {
                dismissResult()
                bubble.visibility = View.INVISIBLE
                delay(200) // let the screen redraw without the bubble
                val bitmap = withContext(Dispatchers.Default) { capturer.latestBitmap() }
                bubble.visibility = View.VISIBLE
                bubble.alpha = 0.5f
                checkNotNull(bitmap) { getString(R.string.error_no_frame) }

                val current = settings.settings.first()
                val segments = try {
                    TextExtractor.extract(bitmap, current.screenScript)
                } finally {
                    bitmap.recycle()
                }
                if (segments.isEmpty()) {
                    toast(getString(R.string.error_no_text))
                    return@launch
                }

                val provider = registry.byId(current.providerId)
                val config = current.configFor(provider)
                val key = if (provider.needsApiKey) {
                    checkNotNull(settings.apiKey(provider.id)) { getString(R.string.error_no_key) }
                } else {
                    null
                }

                val translations = provider.createTranslator(config, key).translate(segments)
                showResult(ResultOverlay(this@OverlayService, segments, translations) { dismissResult() })
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                toast(e.message ?: e.javaClass.simpleName)
            } finally {
                bubble.visibility = View.VISIBLE
                bubble.alpha = 1f
                busy = false
            }
        }
    }

    private fun showResult(view: View) {
        val params = overlayParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
        ).apply {
            flags = flags or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
        }
        windowManager.addView(view, params)
        resultView = view
        // Re-add the bubble so it stays above the translations.
        bubble?.let { b ->
            windowManager.removeView(b)
            windowManager.addView(b, bubbleParams)
        }
    }

    private fun dismissResult() {
        resultView?.let { runCatching { windowManager.removeView(it) } }
        resultView = null
    }

    // endregion

    // region Bubble

    @SuppressLint("ClickableViewAccessibility")
    private fun showBubble(screenWidth: Int, screenHeight: Int) {
        val size = (56 * resources.displayMetrics.density).toInt()
        val pad = (14 * resources.displayMetrics.density).toInt()

        val view = ImageView(this).apply {
            setImageResource(R.drawable.ic_bubble)
            setColorFilter(Color.WHITE)
            setPadding(pad, pad, pad, pad)
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(ContextCompat.getColor(this@OverlayService, R.color.tapslate_primary))
            }
            elevation = 8f
            contentDescription = getString(R.string.bubble_description)
        }

        val params = overlayParams(size, size).apply {
            x = screenWidth - size - pad
            y = screenHeight / 3
        }

        val slop = ViewConfiguration.get(this).scaledTouchSlop
        var downX = 0f
        var downY = 0f
        var startX = 0
        var startY = 0
        var dragging = false

        view.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.rawX; downY = event.rawY
                    startX = params.x; startY = params.y
                    dragging = false
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - downX
                    val dy = event.rawY - downY
                    if (!dragging && (abs(dx) > slop || abs(dy) > slop)) dragging = true
                    if (dragging) {
                        params.x = startX + dx.toInt()
                        params.y = startY + dy.toInt()
                        windowManager.updateViewLayout(v, params)
                    }
                }
                MotionEvent.ACTION_UP -> if (!dragging) translateScreen()
            }
            true
        }

        windowManager.addView(view, params)
        bubble = view
        bubbleParams = params
    }

    private fun overlayParams(width: Int, height: Int) = WindowManager.LayoutParams(
        width,
        height,
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
        PixelFormat.TRANSLUCENT,
    ).apply {
        gravity = Gravity.TOP or Gravity.START
        layoutInDisplayCutoutMode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        } else {
            WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
    }

    // endregion

    // region Helpers

    private fun screenSize(): Pair<Int, Int> =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = windowManager.maximumWindowMetrics.bounds
            bounds.width() to bounds.height()
        } else {
            val metrics = android.util.DisplayMetrics()
            @Suppress("DEPRECATION")
            windowManager.defaultDisplay.getRealMetrics(metrics)
            metrics.widthPixels to metrics.heightPixels
        }

    private fun createChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.channel_name),
            NotificationManager.IMPORTANCE_LOW,
        )
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    private fun buildNotification(): Notification {
        val openApp = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val stop = PendingIntent.getService(
            this, 1, Intent(this, OverlayService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_bubble)
            .setContentTitle(getString(R.string.notification_title))
            .setContentText(getString(R.string.notification_text))
            .setContentIntent(openApp)
            .addAction(0, getString(R.string.stop), stop)
            .setOngoing(true)
            .build()
    }

    private fun toast(message: String) =
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()

    // endregion
}
