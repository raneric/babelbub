# Step 2 — SetupViewModel and UI split

> Read [README.md](README.md) first. Requires step 1 (`StartBlocker`, `LanguagePackRepository`, `core/Tasks.kt`).

## Why

`ui/MainScreen.kt` (~330 lines) holds ~15 `remember { mutableStateOf }` values, loads and
saves settings, encrypts the API key, downloads/deletes language packs, computes readiness
and renders everything. That violates SRP, loses typed input on rotation (plain `remember`)
and can't be unit-tested.

## Target

```
BabelbubApp.kt                       Application subclass, owns AppContainer
core/AppContainer.kt                 manual DI
feature/setup/
├── SetupUiState.kt
├── SetupViewModel.kt
├── StartReadiness.kt                (from step 1)
└── ui/
    ├── SetupScreen.kt               stateless root, ~60 lines
    ├── PermissionCard.kt
    ├── ProviderCard.kt              provider chips + provider fields / OfflineSection
    ├── ScreenScriptCard.kt          "Screen text" chips
    └── StartButton.kt               Start/Stop button + hint
```

Delete `ui/MainScreen.kt` at the end. Move `ui/OfflineSection.kt` to
`feature/setup/ui/OfflineSection.kt` for now (step 3 moves it again under the offline provider).
Keep `ui/theme/` where it is.

## Tasks

### 2.1 AppContainer + Application
```kotlin
class AppContainer(context: Context) {
    val settingsRepository = SettingsRepository(context)
    val languagePacks: LanguagePackRepository = MlKitLanguagePackRepository()
}

class BabelbubApp : Application() {
    lateinit var container: AppContainer private set
    override fun onCreate() { super.onCreate(); container = AppContainer(this) }
}
```
- Register `android:name=".BabelbubApp"` in `AndroidManifest.xml`.
- `MainActivity` and `OverlayService` get `SettingsRepository` from the container instead
  of constructing their own (check both; keep a single instance app-wide).
- Remove the temporary shared `LanguagePackRepository` instance from step 1.

### 2.2 SetupUiState
One immutable data class with everything the screen renders, e.g.:

```kotlin
data class SetupUiState(
    val loaded: Boolean = false,
    val overlayGranted: Boolean = false,
    val running: Boolean = false,
    val provider: Provider = Provider.GEMINI,
    val model: String = "",
    val baseUrl: String = "",
    val targetLanguage: String = "",
    val apiKeyInput: String = "",
    val hasSavedKey: Boolean = false,
    val screenScript: ScreenScript = ScreenScript.LATIN,
    val offline: OfflineUiState = OfflineUiState(),
    val savedMessageVisible: Boolean = false,
) {
    val startBlocker: StartBlocker? get() = startBlocker(/* fields */)
    val canStart: Boolean get() = startBlocker == null
}

data class OfflineUiState(
    val source: String = Settings.AUTO_DETECT,
    val target: String = "en",
    val wifiOnly: Boolean = true,
    val downloaded: Set<String> = emptySet(),
    val downloading: Set<String> = emptySet(),
    val error: OfflineError? = null,   // typed; UI maps to strings
)
```

Errors must not be pre-formatted strings in the ViewModel (no `Context` in the VM). Use a
small sealed type, e.g. `OfflineError.PacksCheckFailed(detail)`,
`OfflineError.DownloadFailed(code, detail)`, `OfflineError.Other(detail)`, and map them to
`R.string.offline_packs_check_failed` / `R.string.offline_download_failed` in the UI.

### 2.3 SetupViewModel
- Constructor: `SettingsRepository`, `LanguagePackRepository`, `runningFlow: StateFlow<Boolean>`
  (pass `OverlayService.running`). Provide a `ViewModelProvider.Factory` (or
  `viewModelFactory { initializer { ... } }`) that reads from `BabelbubApp.container`.
- Exposes `val state: StateFlow<SetupUiState>`.
- `init`: load settings + `hasApiKey` once (replaces the first `LaunchedEffect`).
- Intents (public functions), each mirroring current behaviour:
  - `onOverlayPermissionChanged(granted)` — called from `MainActivity.onResume`.
  - `onProviderSelected(p)` — if different: set provider, `model = p.defaultModel`,
    `baseUrl = p.defaultBaseUrl`, clear `apiKeyInput`, refresh `hasSavedKey`; if on-device, refresh packs.
  - `onModelChanged`, `onBaseUrlChanged`, `onApiKeyChanged`, `onTargetLanguageChanged`.
  - `onScreenScriptSelected(s)`.
  - `onOfflineSourceChanged(code)` — also sets `screenScript = ScreenScript.forLanguage(code)` unless `AUTO_DETECT`.
  - `onOfflineTargetChanged`, `onWifiOnlyChanged`.
  - `onDownloadPack(code)`, `onDeletePack(code)` — same guards, error handling and refresh as today.
  - `save()` — persists settings, saves API key if typed (then clears input, `hasSavedKey = true`), shows saved message.
  - `suspend fun saveForStart()` or `saveThen(onSaved: () -> Unit)` — the Start button must
    save first, then call `onStart()` (current behaviour: "Save first so the bubble uses what is on screen").
- Use `viewModelScope`; rethrow `CancellationException`.
- Keep the typed API key in memory only (do not put it in `SavedStateHandle`; it's a secret).
  Other fields may use `SavedStateHandle` if you want process-death survival — optional.

### 2.4 Split the UI
- `SetupScreen(state, actions...)` is stateless; a thin `SetupRoute(viewModel, onGrantOverlay, onStart, onStop)` collects state with `collectAsStateWithLifecycle()` and wires callbacks. Add `androidx.lifecycle:lifecycle-viewmodel-compose` and `lifecycle-runtime-compose` to `libs.versions.toml` using the existing `lifecycle` version ref.
- Each card file contains one composable taking only the state/callbacks it needs (ISP — no passing the whole `SetupUiState` into small cards unless it truly needs most of it).
- `StartButton` renders Stop when running, otherwise Start + hint via `StartBlocker.message()` (from step 1, move it here).
- Add `@Preview`s for `SetupScreen` with a few states (fresh install, offline missing pack, ready).

### 2.5 MainActivity
- `setContent { BabelbubTheme { SetupRoute(...) } }`.
- In `onResume`, call `viewModel.onOverlayPermissionChanged(Settings.canDrawOverlays(this))`
  instead of holding its own `mutableStateOf`.

### 2.6 Tests
Add `SetupViewModelTest` with fake `SettingsRepository`-like and `LanguagePackRepository`
fakes. If `SettingsRepository` is a concrete class tied to DataStore, extract a
`SettingsStore` interface it implements (keep the concrete class name) so the VM can be tested.
Use `kotlinx-coroutines-test` (`StandardTestDispatcher`, `Dispatchers.setMain`). Cover:
provider switch resets model/baseUrl/key input; offline source sets screen script;
download failure produces `OfflineError.DownloadFailed`; pack check failure produces
`PacksCheckFailed`; save stores key and flips `hasSavedKey`.

## Acceptance criteria

- `ui/MainScreen.kt` is gone; no composable in `feature/setup/ui` holds business state (`remember` only for pure UI bits like dropdown expanded).
- Rotation keeps all typed values.
- Visual layout, strings and behaviour unchanged (compare with the app before the step).
- New tests pass; existing tests pass.

## Out of scope

Provider plugin interface (step 3). Per-provider storage (step 4).

## Commit message

```
Move setup screen state into SetupViewModel and split UI into cards

- Add BabelbubApp + AppContainer (manual DI) and share one SettingsRepository
- SetupViewModel owns settings loading/saving, API key, pack download/delete
  and exposes SetupUiState; errors are typed, mapped to strings in the UI
- Replace MainScreen with stateless SetupScreen built from PermissionCard,
  ProviderCard, ScreenScriptCard and StartButton, with previews
- State survives rotation
- Unit tests for SetupViewModel
```
