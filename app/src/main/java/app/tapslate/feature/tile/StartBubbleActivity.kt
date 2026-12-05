package app.tapslate.feature.tile

import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.os.Bundle
import android.provider.Settings as AndroidSettings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.lifecycleScope
import app.tapslate.MainActivity
import app.tapslate.R
import app.tapslate.BabelbubApp
import app.tapslate.feature.setup.StartBlocker
import app.tapslate.feature.setup.savedStartBlocker
import app.tapslate.overlay.OverlayService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/**
 * Invisible activity opened by [BubbleTileService] to start the bubble: checks the saved
 * setup is complete, shows the screen-capture consent dialog, starts [OverlayService] and
 * closes. If setup is incomplete (overlay permission, API key, language pack…) it opens the
 * setup screen instead, which shows what is missing.
 */
class StartBubbleActivity : ComponentActivity() {

    companion object {
        fun intent(context: Context): Intent =
            Intent(context, StartBubbleActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    private val screenCapture =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            val data = result.data
            if (result.resultCode == RESULT_OK && data != null) {
                OverlayService.start(this, result.resultCode, data)
            }
            finish()
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Recreated while the consent dialog is up: its result still arrives here.
        if (savedInstanceState != null) return
        if (OverlayService.running.value) {
            finish()
            return
        }
        lifecycleScope.launch {
            val container = (application as BabelbubApp).container
            val blocker = try {
                savedStartBlocker(
                    settings = container.settingsRepository,
                    registry = container.providerRegistry,
                    overlayGranted = AndroidSettings.canDrawOverlays(this@StartBubbleActivity),
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                StartBlocker.Loading // couldn't check: let the setup screen show what's missing
            }
            if (blocker == null) {
                val mpm = getSystemService(MediaProjectionManager::class.java)
                screenCapture.launch(mpm.createScreenCaptureIntent())
            } else {
                openSetup(blocker)
            }
        }
    }

    private fun openSetup(blocker: StartBlocker) {
        val message = if (blocker == StartBlocker.OverlayPermission) {
            R.string.tile_hint_overlay
        } else {
            R.string.tile_hint_setup
        }
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
        startActivity(
            Intent(this, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        )
        finish()
    }
}
