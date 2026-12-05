# Tapslate

**Tap the bubble, translate the screen.** A free Android app that translates the text of whatever app is open, using **your own AI provider and API key** (BYOK).

- **Free forever.** No subscription, no Tapslate account.
- **No backend.** Text goes straight from your phone to the provider you picked, under your own account. Nothing passes through a Tapslate server.
- **Your model.** Google Gemini (free tier available), Anthropic, or any OpenAI-compatible endpoint (OpenAI, OpenRouter, Mistral, Groq, DeepSeek, Ollama, LM Studio…).
- **Or fully offline.** Pick *Offline (on-device)* to translate with Google ML Kit on the phone: no API key, no network once the language packs (~30 MB each) are downloaded.

> A ChatGPT Plus or Claude Pro *chat* subscription does not include API access. You need an API key from the provider's developer console.

## How it works

```
tap bubble ──► hide bubble, grab one frame (MediaProjection)
           ──► on-device OCR (ML Kit, bundled model, no network)
           ──► text blocks as JSON ──► your AI provider
           ──► translations drawn over the original text (overlay)
```

The screenshot itself never leaves the phone. Only the recognised text is sent to your provider.

### Offline mode

With the *Offline (on-device)* provider, the last step is replaced by ML Kit Translation running on the phone:

```
text blocks ──► ML Kit language ID (auto-detect, optional) ──► ML Kit Translate (on-device)
```

- Language packs are managed in the settings screen (download, delete, Wi-Fi only). A tap on the bubble never downloads anything; if a pack is missing, it tells you which one to get.
- Auto-detect identifies each long text block separately and falls back to the screen's dominant language for short ones, so a page mixing two languages works if both packs are installed.
- Blocks already in the target language, or in a language whose pack is missing, are left as they are.

Why not AccessibilityService? Google Play restricts it to real accessibility tools, so Tapslate uses screen capture + OCR instead.

## Project layout

```
app/src/main/java/app/tapslate/
├── MainActivity.kt            # permissions + start/stop
├── ui/                        # Compose settings screen, theme
├── overlay/OverlayService.kt  # foreground service, bubble, capture → OCR → translate
├── overlay/ResultOverlay.kt   # draws translations over the screen
├── capture/ScreenCapturer.kt  # MediaProjection → ImageReader, keeps newest frame
├── ocr/TextExtractor.kt       # ML Kit text recognition
├── translate/                 # Translator interface, prompt, Gemini/OpenAI/Anthropic, offline ML Kit
└── settings/                  # DataStore settings, Keystore-encrypted API keys
```

## Build

Requirements: Android Studio (recent stable), JDK 17, Android SDK 36.

```bash
./gradlew assembleDebug      # build
./gradlew installDebug       # install on a connected device
./gradlew test               # unit tests
```

Min Android version: 10 (API 29).

## Roadmap

- [x] **Phase 0 – Prototype**: bubble, capture, OCR, 3 providers, overlay, encrypted keys
- [ ] **Phase 1 – MVP**: onboarding with permission explanations, Room translation cache, rotation support, better text fitting
- [ ] **Phase 2 – Quality**: vision mode (send screenshot to multimodal models for scripts ML Kit can't read), streaming, region select, glossary/custom prompt, cost estimate
- [ ] **Phase 3 – Release**: privacy policy, Play Data Safety form, F-Droid build, closed beta
- [ ] **Phase 4 – Extras**: ~~offline mode (ML Kit Translate)~~ done, Gemini Nano, auto-translate on screen change, quick-settings tile, "Translate" in text-selection menu

## Known limitations (Phase 0)

- Apps using `FLAG_SECURE` (banking, some streaming apps) appear black and can't be translated.
- ML Kit's Latin model is used; Chinese, Japanese, Korean, Devanagari need their extra model; Arabic/Cyrillic need vision mode (Phase 2).
- Screen rotation after starting isn't handled yet. Restart the bubble after rotating.
- Overlay alignment may be slightly off on some devices with unusual cutouts.

## Privacy

Tapslate has no server and no analytics. Your API key is encrypted with a key stored in the Android Keystore and is excluded from backups. Screen text is sent only to the AI provider you configure; their privacy terms apply to that request. In offline mode, screen text never leaves the phone; the only network use is downloading ML Kit language packs from Google.
