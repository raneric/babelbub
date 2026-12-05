# Tapslate refactoring specs

A step-by-step plan to restructure Tapslate around SOLID (mainly SRP and OCP) and DRY,
using a feature-based package layout. Implement the steps **in order, one at a time**.
Each step must build, pass tests and keep the app behaving the same before the next starts.

| # | Spec | Goal | Risk |
|---|------|------|------|
| 1 | [01-core-cleanup.md](01-core-cleanup.md) | Remove duplicated helpers, add `LanguagePackRepository` and the `StartBlocker` type | Low |
| 2 | [02-setup-viewmodel-and-ui-split.md](02-setup-viewmodel-and-ui-split.md) | Move state/logic out of `MainScreen` into `SetupViewModel`; split UI into cards | Medium |
| 3 | [03-provider-plugins.md](03-provider-plugins.md) | `TranslationProvider` interface + `ProviderRegistry`; remove `when (provider)` branches | Medium |
| 4 | [04-per-provider-settings.md](04-per-provider-settings.md) | Each provider stores its own config; migrate existing saved settings | Medium |
| 5 | [05-translate-use-case-and-overlay-split.md](05-translate-use-case-and-overlay-split.md) | Extract `TranslateScreenUseCase` and `BubbleController` from `OverlayService`; add tests | Medium |

## Project facts (shared by all steps)

- Single Android app module `:app`, package `app.tapslate`, Kotlin + Jetpack Compose (Material 3).
- No DI framework. No ViewModel yet. Coroutines + DataStore Preferences + OkHttp + kotlinx.serialization.
- ML Kit: text recognition (Latin, Chinese, Japanese, Korean, Devanagari, all bundled), translate, language-id.
- Unit tests: `app/src/test/java/app/tapslate/translate/OfflinePlannerTest.kt`, `TranslationPromptTest.kt`.
  Run with `./gradlew :app:testDebugUnitTest`. Build with `./gradlew :app:assembleDebug`.

Current source layout (`app/src/main/java/app/tapslate/`):

```
MainActivity.kt                 hosts MainScreen, overlay permission, screen-capture consent
capture/ScreenCapturer.kt       MediaProjection frames → Bitmap
ocr/TextExtractor.kt            object; ML Kit OCR, picks recognizer by ScreenScript
overlay/OverlayService.kt       foreground service: bubble, capture → OCR → translate, result overlay
overlay/ResultOverlay.kt        draws translations over the original text
settings/KeyVault.kt            Keystore encryption of API keys
settings/Settings.kt            Provider enum, ScreenScript enum, Settings data class
settings/SettingsRepository.kt  DataStore read/write + encrypted API keys
translate/Translator.kt         Translator interface, TextSegment, TranslatorFactory (when), TranslationPrompt
translate/Providers.kt          Http helper + OpenAiCompatible/Anthropic/Gemini translators
translate/OfflineTranslator.kt  ML Kit offline translator + OfflineEngines object
translate/OfflinePlanner.kt     groups segments by detected language (pure, tested)
translate/OfflineModels.kt      object; list/download/delete ML Kit packs + Task.await()
ui/MainScreen.kt                ~330 lines: all setup state, persistence, validation and UI
ui/OfflineSection.kt            offline settings UI
ui/theme/Theme.kt
```

## Target layout (after step 5)

```
app.tapslate/
├── TapslateApp.kt               Application; creates AppContainer
├── MainActivity.kt
├── core/
│   ├── AppContainer.kt          manual DI
│   ├── Tasks.kt                 the only Task.await()
│   └── http/JsonHttp.kt
├── provider/
│   ├── TranslationProvider.kt   interface + Requirement
│   ├── ProviderRegistry.kt
│   ├── ProviderConfig.kt
│   ├── cloud/  LlmProvider.kt, gemini/, openai/, anthropic/
│   └── offline/ OfflineProvider.kt, OfflineTranslator.kt, OfflinePlanner.kt,
│                LanguagePackRepository.kt, ui/OfflineConfigSection.kt
├── ocr/        TextRecognizer.kt, ScreenScript.kt, MlKitTextRecognizer.kt
├── settings/   SettingsRepository.kt, KeyVault.kt, AppSettings.kt
├── translate/  Translator.kt, TranslationPrompt.kt, TranslateScreenUseCase.kt
├── overlay/    OverlayService.kt, BubbleController.kt, ResultOverlay.kt
└── feature/setup/
    ├── SetupViewModel.kt, SetupUiState.kt, StartReadiness.kt
    └── ui/ SetupScreen.kt, PermissionCard.kt, ProviderCard.kt,
            ScreenScriptCard.kt, StartButton.kt
```

## Rules for every step

1. **No behaviour change** unless the spec says so. User-visible strings stay in `res/values/strings.xml`.
2. Keep the existing code style: KDoc on public types, short comments explaining *why*, no Hilt, no new Gradle modules.
3. The app must build and `:app:testDebugUnitTest` must pass at the end of the step.
4. Move files with their history in mind: prefer moving and editing over rewriting from scratch.
5. Finish each step with the commit message given at the bottom of its spec (adjust if scope changed).
   Do not run git commands; the developer commits manually.

## Not in scope

Hilt/Koin, multi-module Gradle, a separate domain/data layer per feature, Navigation. Revisit only if the app grows well beyond its current size.
