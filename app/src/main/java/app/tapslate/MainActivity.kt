package app.tapslate

import android.Manifest
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings as AndroidSettings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import app.tapslate.feature.setup.SetupViewModel
import app.tapslate.feature.setup.SetupViewModelFactory
import app.tapslate.feature.setup.ui.SetupRoute
import app.tapslate.overlay.OverlayService
import app.tapslate.ui.theme.BabelbubTheme

class MainActivity : ComponentActivity() {

    private val viewModel: SetupViewModel by viewModels { SetupViewModelFactory }

    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    private val screenCapture =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            val data = result.data
            if (result.resultCode == RESULT_OK && data != null) {
                OverlayService.start(this, result.resultCode, data)
                moveTaskToBack(true)
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        setContent {
            BabelbubTheme {
                SetupRoute(
                    viewModel = viewModel,
                    onGrantOverlay = ::openOverlaySettings,
                    onStart = ::requestScreenCapture,
                    onStop = { OverlayService.stop(this) },
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.onOverlayPermissionChanged(AndroidSettings.canDrawOverlays(this))
    }

    private fun openOverlaySettings() {
        startActivity(
            Intent(
                AndroidSettings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:$packageName"),
            ),
        )
    }

    private fun requestScreenCapture() {
        val mpm = getSystemService(MediaProjectionManager::class.java)
        screenCapture.launch(mpm.createScreenCaptureIntent())
    }
}
