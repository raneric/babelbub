# Step 1 — Core cleanup

> Read [README.md](README.md) first for project facts and rules.

## Why

Small duplications make later steps harder. This step removes them and introduces two
building blocks used by steps 2 and 3, without touching the UI structure.

## Current problems

1. **Two Play Services `Task` wrappers.** `translate/OfflineModels.kt` defines
   `internal suspend fun <T> Task<T>.await()`. `ocr/TextExtractor.kt` writes its own
   `suspendCancellableCoroutine` around `recognizer.process(...)` instead of using it.
2. **`runCatching { OfflineModels.downloaded() }` repeated 3×** in `ui/MainScreen.kt`
   (on provider change, after download, after delete), each with a different fallback.
3. **Start rules computed twice** in `MainScreen.kt`: `providerReady`/`canStart` and the
   `startHint` `when` re-derive the same conditions independently.
4. `OfflineModels` is a global `object`; callers can't substitute it in tests.

## Tasks

### 1.1 Single `Task.await()`
- Create `core/Tasks.kt` containing the `Task<T>.await()` extension (move it from
  `OfflineModels.kt`, make it `internal` or public within the module).
- Use it in `OfflineModels`, `OfflineTranslator` (`client.translate(...).await()`,
  `identifyLanguage(...).await()`) and `TextExtractor` (`recognizer.process(image).await()`).
- Delete the hand-written `suspendCancellableCoroutine` in `TextExtractor`.

### 1.2 `LanguagePackRepository`
Create `provider/offline/LanguagePackRepository.kt` (the `provider/offline` package is new;
it's fine for it to hold only this file for now):

```kotlin
interface LanguagePackRepository {
    /** Codes of packs on the phone. Throws if ML Kit / Play services is unavailable. */
    suspend fun downloaded(): Set<String>
    suspend fun download(code: String, wifiOnly: Boolean)
    suspend fun delete(code: String)
}

class MlKitLanguagePackRepository : LanguagePackRepository { /* body moved from OfflineModels */ }
```

- Keep `OfflineModels.languages` and `OfflineModels.displayName()` (pure helpers) — either
  leave them in `OfflineModels` or move them to an `OfflineLanguages` object. Your choice;
  be consistent.
- For now, create one shared instance (e.g. a top-level `val` or a lazy in a temporary
  `object`); step 2 introduces `AppContainer` to own it.
- Replace all direct `OfflineModels.downloaded/download/delete` calls with the repository.
- In `MainScreen.kt`, replace the three `runCatching` blocks with one local
  `suspend fun refreshPacks()` that updates `downloadedPacks` and, on failure, sets
  `offlineError` to `R.string.offline_packs_check_failed` (current behaviour of the
  provider-change path). Keep download/delete error messages as they are.

### 1.3 `StartBlocker` — one source of truth for "can start"
Create `feature/setup/StartReadiness.kt`:

```kotlin
sealed interface StartBlocker {
    data object Loading : StartBlocker
    data object OverlayPermission : StartBlocker
    data class LanguagePack(val code: String) : StartBlocker
    data object ApiKey : StartBlocker
    data object Model : StartBlocker
    data object TargetLanguage : StartBlocker
}

/** Pure function; first missing requirement in display order, or null when Start is allowed. */
fun startBlocker(
    loaded: Boolean,
    overlayGranted: Boolean,
    onDevice: Boolean,
    offlineSource: String,
    offlineTarget: String,
    downloadedPacks: Set<String>,
    hasKey: Boolean,
    apiKeyInput: String,
    model: String,
    targetLanguage: String,
): StartBlocker?
```

Order must match today's hint logic exactly:
`Loading` → `OverlayPermission` → missing target pack → missing source pack (unless
`Settings.AUTO_DETECT`) → (cloud only) `ApiKey` (no saved key and blank input) → `Model` →
`TargetLanguage`.

In `MainScreen.kt`:
- `val blocker = startBlocker(...)`, `val canStart = blocker == null`.
- A small `@Composable fun StartBlocker.message(): String?` maps to the existing strings
  (`start_hint_overlay`, `start_hint_download_pack` with `OfflineModels.displayName(code)`,
  `start_hint_api_key`, `start_hint_model`, `start_hint_target_language`). `Loading` → `null`.
- Delete `providerReady`, `missingPack` and the old `startHint` `when`.

### 1.4 Tests
Add `app/src/test/java/app/tapslate/feature/setup/StartReadinessTest.kt` covering:
- not loaded → `Loading`; overlay missing wins over everything else;
- offline: target pack missing; source pack missing; auto-detect source skips the source check; all present → `null`;
- cloud: saved key OR typed key satisfies `ApiKey`; blank model; blank target language; all set → `null`.

## Acceptance criteria

- Only one `Task.await()` in the codebase; `TextExtractor` uses it.
- No `OfflineModels.downloaded()` calls outside the repository.
- `MainScreen.kt` computes readiness only through `startBlocker(...)`.
- Start button enabled/disabled and hint text identical to before for every case.
- `StartReadinessTest` passes along with the existing tests.

## Out of scope

ViewModel, splitting `MainScreen` into files, provider interface — later steps.

## Commit message

```
Deduplicate Task.await, pack listing and start readiness

- Move Task.await() to core/Tasks.kt and use it in TextExtractor
- Add LanguagePackRepository wrapping ML Kit pack list/download/delete
- Add StartBlocker + startBlocker(): the single source of truth for
  whether Start is enabled and which hint to show
- Unit tests for startBlocker()
```
