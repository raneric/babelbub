package app.babelbub.settings

import app.babelbub.ocr.ScreenScript

/**
 * Settings shared by every provider. Each provider's own values live in its
 * [app.babelbub.provider.ProviderConfig], stored separately.
 *
 * @param providerId the selected provider; "" (never saved) means the first one
 * @param screenScript used by every provider: the OCR runs on the phone before translation
 */
data class AppSettings(
    val providerId: String = "",
    val screenScript: ScreenScript = ScreenScript.LATIN,
)
