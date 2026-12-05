# Step 4 — Per-provider settings storage

> Read [README.md](README.md) first. Requires steps 1–3.

## Why

`Settings` is one flat data class; every provider field (model, baseUrl, offline source,
offline target, wifiOnly, …) lives in it, and `SettingsRepository` lists each field twice
(read and write). Each new provider forces edits to `Settings`, the repository and the
mapper from step 3 — an OCP and DRY problem. It also means switching provider loses the
previous provider's model/URL (one shared `model` key).

## Target

- `settings/AppSettings.kt`: only cross-provider settings:
  ```kotlin
  data class AppSettings(val providerId: String, val screenScript: ScreenScript)
  ```
- Each provider's `ProviderConfig` is stored under its own namespaced keys:
  `provider.<id>.<key>` (e.g. `provider.OPENAI_COMPATIBLE.model`, `provider.OFFLINE.target`).
- API keys keep their existing per-provider keys (`api_key_<PROVIDER>`, encrypted via `KeyVault`). Do not change them.

## Tasks

### 4.1 Repository API
```kotlin
interface SettingsStore {
    val appSettings: Flow<AppSettings>
    suspend fun saveAppSettings(settings: AppSettings)

    fun providerConfig(provider: TranslationProvider): Flow<ProviderConfig>   // falls back to provider.defaultConfig per key
    suspend fun saveProviderConfig(providerId: String, config: ProviderConfig)

    suspend fun hasApiKey(providerId: String): Boolean
    suspend fun apiKey(providerId: String): String?
    suspend fun saveApiKey(providerId: String, key: String)
    suspend fun clearApiKey(providerId: String)
}
```
- Implementation stores each config entry as a `stringPreferencesKey("provider.$id.$key")`.
  Values are strings; providers parse booleans themselves (e.g. `wifiOnly`). Trim on save
  for text values; `baseUrl` keeps today's `trimEnd('/')` — put that normalisation in
  `OpenAiCompatibleProvider` (or a provider-level `normalize(config)` hook), not in the store.
- Delete the old flat keys usage and the `Settings ↔ ProviderConfig` mapper from step 3.
- Delete `Settings` data class (or reduce to `AppSettings`). `Settings.AUTO_DETECT` moves to the offline provider (e.g. `OfflineProvider.AUTO_DETECT`).

### 4.2 Migration (must not lose user data)
Existing installs have flat keys: `provider`, `model`, `base_url`, `target_language`,
`offline_source_language`, `offline_target_language`, `offline_wifi_only`, `screen_script`.

Use a DataStore `DataMigration<Preferences>` passed to `preferencesDataStore(produceMigrations = ...)`:
- `shouldMigrate`: old `model` or `offline_source_language` or `provider` key present and a marker key `settings_version` < 2.
- `migrate`:
  - `provider` → keep as is (ids equal old enum names) — it becomes `AppSettings.providerId`; the key name may stay `provider`.
  - `model`, `base_url`, `target_language` → copy to `provider.<storedProvider>.model/baseUrl/targetLanguage` **only for the stored provider** (they belonged to it). Other cloud providers start from defaults.
  - `target_language` → also copy into the other cloud providers' `targetLanguage` (it's a user preference, not provider-specific in practice).
  - `offline_*` → `provider.OFFLINE.source/target/wifiOnly`.
  - `screen_script` → unchanged.
  - Remove migrated flat keys; set `settings_version = 2`.
- `cleanUp`: nothing.

### 4.3 ViewModel
- Hold one `ProviderConfig` per provider in memory while the screen is open, so switching chips back and forth keeps unsaved edits for each provider (behaviour improvement — the only intended user-visible change in this step).
- On switch, load that provider's saved config (no more resetting to defaults if the user had saved one).
- `save()` writes `AppSettings` + the current provider's config + typed API key.

### 4.4 Consumers
- `OverlayService` / translation path: read `appSettings.providerId`, then `providerConfig(provider)`, then `apiKey(id)` if `needsApiKey`.

### 4.5 Tests
- Migration test: build a `Preferences` with old keys (cover cloud-selected and offline-selected installs), run the migration, assert new keys and removal of old ones. `mutablePreferencesOf(...)` works without Android.
- Store round-trip test with an in-memory/temp-file DataStore (`PreferenceDataStoreFactory.create(scope, produceFile = { tmp })`).
- ViewModel: switching provider A → B → A keeps A's unsaved model.

## Acceptance criteria

- Adding a provider requires no change to `AppSettings`, the store or the migration.
- After upgrading over the previous build, the user's provider, model, base URL, target language, offline languages, Wi-Fi-only flag, screen script and API keys are all intact.
- Each provider remembers its own model/URL independently.
- All tests pass.

## Commit message

```
Store settings per provider and migrate existing installs

- AppSettings keeps only cross-provider values (provider id, screen script)
- Each provider's config is saved under provider.<id>.<key>, so adding a
  provider needs no settings changes
- DataStore migration moves the old flat keys to the new layout without
  losing user data; API keys are untouched
- Switching provider keeps each provider's own model and URL
- Tests for the migration, the store and provider switching
```
