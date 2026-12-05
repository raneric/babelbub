# Step 5 — TranslateScreenUseCase and OverlayService split

> Read [README.md](README.md) first. Requires steps 1–4.

## Why

`overlay/OverlayService.kt` (~340 lines) mixes: foreground-service lifecycle and
notification, MediaProjection setup, the floating bubble view (dragging, visibility),
the translate flow (hide bubble → capture → OCR → load settings/key → translate) and the
result overlay. The core flow can't be tested and the service changes for unrelated reasons (SRP).
It also calls global objects directly (`TextExtractor`, `OfflineEngines`) — DIP.

## Target

```
translate/TranslateScreenUseCase.kt   capture → OCR → translate, pure coroutine code
overlay/OverlayService.kt             lifecycle, notification, wiring only
overlay/BubbleController.kt           bubble view: add/remove, drag, show/hide/dim
overlay/ResultOverlay.kt              unchanged (maybe a tiny controller for show/dismiss)
ocr/TextRecognizer.kt                 interface (if not done in step 3)
capture/ScreenCapturer.kt             behind a small interface
```

## Tasks

### 5.1 Interfaces
```kotlin
interface FrameSource { suspend fun latestBitmap(): Bitmap? }            // ScreenCapturer implements it
interface TextRecognizer { suspend fun recognize(bitmap: Bitmap, script: ScreenScript): List<TextSegment>; fun close() }
```
`MlKitTextRecognizer` implements `TextRecognizer` (replaces the `TextExtractor` object,
keeping its one-recognizer-at-a-time cache and the CJK line-join rule).

`OfflineEngines` (global object holding ML Kit translators/identifier) becomes a class owned
by `AppContainer` and injected into `OfflineProvider`; `closeAll()` is still called when the service stops.

### 5.2 Use case
```kotlin
class TranslateScreenUseCase(
    private val settings: SettingsStore,
    private val registry: ProviderRegistry,
    private val recognizer: TextRecognizer,
) {
    sealed interface Result {
        data class Translated(val segments: List<TextSegment>, val translations: Map<Int, String>) : Result
        data object NoFrame : Result
        data object NoText : Result
        data object MissingApiKey : Result
    }

    /** Takes ownership of [bitmap] and recycles it. Throws provider/network errors. */
    suspend operator fun invoke(bitmap: Bitmap?): Result
}
```
Logic must match today's `translateScreen()` exactly:
1. `bitmap == null` → `NoFrame`.
2. Read `AppSettings`; recognize with `screenScript`; recycle the bitmap in `finally`.
3. Empty segments → `NoText`.
4. Resolve provider; if `needsApiKey` and no key → `MissingApiKey`.
5. `createTranslator(config, key).translate(segments, …)` → `Translated`.

The service maps `NoFrame/NoText/MissingApiKey` to the existing strings
(`error_no_frame`, `error_no_text`, `error_no_key`) and other exceptions to a toast of
`e.message ?: e.javaClass.simpleName`, as now. Rethrow `CancellationException`.

### 5.3 BubbleController
Move all bubble `View`/`WindowManager.LayoutParams` code (creation, drag handling, click,
`visibility`/`alpha` changes, removal) into `BubbleController(context, windowManager, onTap)` with
methods like `show()`, `hideForCapture()`, `dim()`, `restore()`, `remove()`. Keep the
existing `overlayParams(...)` helper shared between bubble and result overlay (move to a small
`OverlayWindows.kt` if both need it — DRY).

### 5.4 OverlayService after the split
Roughly:
```kotlin
private fun translateScreen() {
    if (busy) return
    busy = true
    lifecycleScope.launch {
        try {
            dismissResult()
            bubble.hideForCapture()
            delay(200) // let the screen redraw without the bubble
            val bitmap = withContext(Dispatchers.Default) { capturer.latestBitmap() }
            bubble.dim()
            when (val r = translateScreenUseCase(bitmap)) { ... }
        } catch (e: CancellationException) { throw e
        } catch (e: Exception) { toast(e.message ?: e.javaClass.simpleName)
        } finally { bubble.restore(); busy = false }
    }
}
```
Dependencies come from `(application as TapslateApp).container`. In `onDestroy`, close the
recognizer and offline engines as today.

### 5.5 Tests
`TranslateScreenUseCaseTest` with fakes (`FakeSettingsStore`, `FakeTextRecognizer`,
a fake provider in a `ProviderRegistry`). `Bitmap` is an Android class: either use
Robolectric for this test, or change the use case to take a `FrameSource`-agnostic
`Image` wrapper / pass a `recycle: () -> Unit` lambda so the test stays plain JVM. Prefer
the plain-JVM option (no new test framework). Cover: null frame, no text, missing key for
a key-requiring provider, offline provider needs no key, success returns translator output,
bitmap recycled on success and on exception.

## Acceptance criteria

- `OverlayService.kt` under ~150 lines; no OCR/translation logic inside it.
- No global `object` left for `TextExtractor` or `OfflineEngines`.
- Tap-to-translate behaves exactly as before: bubble hides during capture, dims while working, same toasts, same result overlay.
- Use-case tests pass with the rest of the suite.

## Commit message

```
Extract TranslateScreenUseCase and BubbleController from OverlayService

- TranslateScreenUseCase runs capture → OCR → translate behind
  interfaces (TextRecognizer, SettingsStore, ProviderRegistry) and
  returns a typed result
- BubbleController owns the floating bubble view and its states
- OverlayService keeps only lifecycle, notification and wiring
- TextExtractor and OfflineEngines become injected classes
- Unit tests for the use case
```
