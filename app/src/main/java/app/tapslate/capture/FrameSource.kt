package app.tapslate.capture

import android.graphics.Bitmap

/** Where screenshots come from. [ScreenCapturer] is the real one. */
interface FrameSource {
    /** A copy of the newest frame, or null if nothing has been drawn yet. The caller recycles it. */
    suspend fun latestBitmap(): Bitmap?
}
