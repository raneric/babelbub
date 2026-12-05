# Step 3 — Provider plugins (OCP)

> Read [README.md](README.md) first. Requires steps 1–2.

## Why

Adding a provider today means editing: the `Provider` enum (`settings/Settings.kt`), the
`when` in `TranslatorFactory` (`translate/Translator.kt`), `if (provider.isOnDevice)` /
`provider == Provider.OPENAI_COMPATIBLE` branches in the provider card, and the readiness
logic in `startBlocker()`. That violates OCP. The three cloud translators in
`translate/Providers.kt` also each repeat "build prompt → POST → pull text → parse" (DRY).

Goal: **adding a provider = one new class + one line in `ProviderRegistry`.**
`ScreenScript` gets the same treatment on a smaller scale.

## Design

### 3.1 Interface

`provider/TranslationProvider.kt`:

```kotlin
interface TranslationProvider {
    /** Stable id persisted in settings. Must equal the old enum name (GEMINI, OPENAI_COMPATIBLE, ANTHROPIC, OFFLINE). */
    val id: String
    val label: String
    val needsApiKey: Boolean
    val defaultConfig: ProviderConfig

    /** First missing requirement, or null when ready. */
    suspend fun missingRequirement(config: ProviderConfig, hasApiKey: Boolean): Requirement?

    fun createTranslator(config: ProviderConfig, apiKey: String?): Translator

    /** The provider's own settings fields. */
    @Composable
    fun ConfigSection(config: ProviderConfig, onChange: (ProviderConfig) -> Unit, apiKey: ApiKeyField)
}

sealed interface Requirement {
    data object ApiKey : Requirement
    data object Model : Requirement
    data object TargetLanguage : Requirement
    data class LanguagePack(val code: String) : Requirement
}
```

`ApiKeyField` is a small holder for the API key text field (`value`, `hasSaved`, `onChange`)
so providers that need a key render it consistently; on-device providers ignore it.
A shared `@Composable fun ApiKeyTextField(field: ApiKeyField)` lives in `provider/cloud/ui/` (DRY).

Putting a `@Composable` on the interface is a deliberate, pragmatic choice for a single-module
app: it keeps each provider self-contained. If you prefer pure Kotlin providers, use a
separate `ProviderConfigUi` map keyed by id instead — but keep "one place per provider".

### 3.2 ProviderConfig (temporary shape)

Until step 4, providers read/write the existing `Settings` fields. Define:

```kotlin
/** Provider-specific values. Step 4 changes how they're stored, not this API. */
@JvmInline value class ProviderConfig(val values: Map<String, String>) {
    operator fun get(key: String): String = values[key].orEmpty()
    fun with(key: String, value: String) = ProviderConfig(values + (key to value))
}
```

Keys used now: `model`, `baseUrl`, `targetLanguage` (cloud); `source`, `target`, `wifiOnly` (offline).
Add a mapping `Settings ↔ ProviderConfig` in one place (`SettingsRepository` or a mapper file) so
step 4 can replace it.

### 3.3 Registry

`provider/ProviderRegistry.kt`:

```kotlin
class ProviderRegistry(val all: List<TranslationProvider>) {
    fun byId(id: String): TranslationProvider = all.firstOrNull { it.id == id } ?: all.first()
}
```

Built in `AppContainer`:
`ProviderRegistry(listOf(GeminiProvider(), OpenAiCompatibleProvider(), AnthropicProvider(), OfflineProvider(languagePacks)))`.
The order is the chip order on screen (keep today's order).

### 3.4 Shared cloud base (DRY)

`provider/cloud/LlmProvider.kt`:

```kotlin
abstract class LlmProvider : TranslationProvider {
    override val needsApiKey = true
    protected abstract fun url(config: ProviderConfig): String
    protected abstract fun headers(apiKey: String): Map<String, String>
    protected abstract fun body(config: ProviderConfig, system: String, user: String): JsonObject
    protected abstract fun extractText(response: JsonObject): String

    final override fun createTranslator(config: ProviderConfig, apiKey: String?): Translator =
        Translator { segments, _ ->
            val target = config["targetLanguage"]
            val response = JsonHttp.post(url(config), headers(apiKey.orEmpty()),
                body(config, TranslationPrompt.system(target), TranslationPrompt.user(segments)))
            TranslationPrompt.parse(extractText(response))
        }

    override suspend fun missingRequirement(config: ProviderConfig, hasApiKey: Boolean) = when {
        !hasApiKey -> Requirement.ApiKey
        config["model"].isBlank() -> Requirement.Model
        config["targetLanguage"].isBlank() -> Requirement.TargetLanguage
        else -> null
    }
}
```

(`Translator` may need to become a `fun interface`.) Move the `Http` object to
`core/http/JsonHttp.kt` unchanged.

Concrete providers, each in its own package under `provider/cloud/`:
- `gemini/GeminiProvider` — URL `$baseUrl/models/$model:generateContent`, header `x-goog-api-key`, body with `systemInstruction`/`contents`, text from `candidates[0].content.parts[*].text`.
- `openai/OpenAiCompatibleProvider` — URL `$baseUrl/chat/completions`, `Authorization: Bearer`, `temperature 0.2`; **keep the list-of-parts content handling** (`messageText()` for Mistral Magistral). Its `ConfigSection` also shows the Base URL field with `R.string.base_url_hint`. Note: it currently allows a blank API key in the header (local servers like Ollama); keep `createTranslator` behaviour, but `missingRequirement` keeps requiring a key as today.
- `anthropic/AnthropicProvider` — URL `$baseUrl/messages`, headers `x-api-key` + `anthropic-version: 2023-06-01`, `max_tokens 4096`, first `type == "text"` block.

Copy request/response details exactly from today's `translate/Providers.kt`; then delete that file.

### 3.5 Offline provider

Move to `provider/offline/`: `OfflineProvider.kt` (new), `OfflineTranslator.kt`,
`OfflinePlanner.kt` (+ move its test package accordingly), `LanguagePackRepository.kt`,
`OfflineModels.kt` (language list/display names), and `ui/OfflineConfigSection.kt`
(was `OfflineSection.kt`).

- `needsApiKey = false`.
- `missingRequirement` returns `LanguagePack(target)` then `LanguagePack(source)` (unless auto-detect), using `LanguagePackRepository.downloaded()`. **Download state stays in `SetupViewModel`** (it's screen state), so `ConfigSection` for offline needs extra inputs (downloaded/downloading/error/onDownload/onDelete). Handle this by giving `OfflineProvider` a richer UI entry point that `ProviderCard` calls when `provider is OfflineProvider`, **or** by passing a generic `ProviderUiContext` to `ConfigSection`. Pick one and document it in KDoc; avoid `when(id)` strings in the card.
- `OfflineTranslator` should use `missingRequirement`-style logic via the repository rather than its own `OfflineModels.downloaded()` copy where practical.

### 3.6 Wire it up

- Delete the `Provider` enum and `TranslatorFactory`. `Settings.provider` becomes `providerId: String` (persisted value unchanged: enum names were stored, ids equal them).
- `SetupUiState.provider` → `providerId` + `providerConfig`; the VM resolves `registry.byId(...)`.
- `startBlocker()` becomes: `Loading` → `OverlayPermission` → `Provider(requirement)` from `provider.missingRequirement(...)`. Replace the per-field blockers with `data class Provider(val requirement: Requirement)`. The VM computes it (suspend) and stores it in state. Update `StartReadinessTest`.
- `ProviderCard` loops `registry.all` for chips and calls `provider.ConfigSection(...)`. No `if/when` on a specific provider.
- `OverlayService` gets the translator via `registry.byId(settings.providerId).createTranslator(config, key)`; `needsApiKey` replaces `requiresApiKey`.
- On provider switch the VM uses `provider.defaultConfig` (replaces `defaultModel`/`defaultBaseUrl`).

### 3.7 ScreenScript (same idea, small)

Move to `ocr/ScreenScript.kt` and give each entry its recognizer options and join rule so
`TextExtractor` has no `when`:

```kotlin
enum class ScreenScript(val label: String, val joinsWithoutSpace: Boolean) {
    LATIN(...) { override fun options() = TextRecognizerOptions.DEFAULT_OPTIONS }, ...
    abstract fun options(): TextRecognizerOptionsInterface
}
```

Keep `forLanguage()`. Optionally introduce `ocr/TextRecognizer` interface +
`MlKitTextRecognizer` class (replacing the `TextExtractor` object) — required by step 5, so
doing it now is fine.

### 3.8 Tests
- `StartReadinessTest` updated.
- New: `LlmProviderTest` per provider — given a canned JSON response, `extractText` returns the text (include the OpenAI list-of-parts and the empty-content error cases). Make `extractText`/`body` `internal` for testing.
- `OfflineProviderTest` — `missingRequirement` with a fake `LanguagePackRepository`.

## Acceptance criteria

- `grep -r "Provider\.\(GEMINI\|OPENAI_COMPATIBLE\|ANTHROPIC\|OFFLINE\)"` finds nothing; no `when` over providers anywhere.
- Adding a fake provider to the registry in a test (or locally) makes it appear as a chip and work without touching other files.
- Users' saved provider selection still loads (ids equal old enum names).
- Requests sent to each provider are byte-for-byte equivalent to before (same URL, headers, JSON fields).
- All tests pass.

## Out of scope

Changing how config is persisted (step 4).

## Commit message

```
Turn translation providers into plugins behind a registry

- Add TranslationProvider interface, Requirement and ProviderRegistry;
  each provider owns its config UI, readiness rules and translator
- Share the prompt → HTTP → parse flow in LlmProvider (Gemini,
  OpenAI-compatible, Anthropic); move Http to core/http/JsonHttp
- Move offline translation into provider/offline
- Remove the Provider enum and TranslatorFactory `when`
- ScreenScript owns its ML Kit options; TextExtractor has no `when`
- Tests for provider response parsing and offline readiness
```
