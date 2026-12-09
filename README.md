# Babelbub

<img src="docs/icon-preview.png" alt="Babelbub icon" width="480">

**Tap the bubble, translate the screen.** A free Android app that translates the text of whatever app is open, using **your own AI provider and API key** (BYOK).

- **Free forever.** No subscription, no Babelbub account.
- **No backend.** Text goes straight from your phone to the provider you picked, under your own account. Nothing passes through a Babelbub server.
- **Your model.** Google Gemini (free tier available), Anthropic, or any OpenAI-compatible endpoint (OpenAI, OpenRouter, Mistral, Groq, DeepSeek, Ollama, LM Studio…).
- **Or fully offline.** Pick *Offline (on-device)* to translate with Google ML Kit on the phone: no API key, no network once the language packs (~30 MB each) are downloaded.

> A ChatGPT Plus or Claude Pro *chat* subscription does not include API access. You need an API key from the provider's developer console.

## How it works

```
tap bubble ──► hide bubble, grab one frame (MediaProjection)
           ──► on-device OCR (ML Kit, bundled model, no network)
           ──► lines grouped into paragraphs ──► paragraphs as JSON ──► your AI provider
           ──► translations drawn over the original text (overlay)
```

OCR lines are grouped into paragraphs before translating, so the provider sees whole sentences and each translation gets the whole paragraph's space. A translation that still doesn't fit grows into free space next to it (without covering other text) before its text shrinks, and text never goes below 12 sp.

When you rotate the phone, the capture follows the new screen size, the bubble stays on its side, and any translations still on screen are closed since the text has moved.

The screenshot itself never leaves the phone. Only the recognised text is sent to your provider.

### Quick Settings tile

Add the **Babelbub** tile to Quick Settings (pull down the notification shade twice, tap the pencil, drag the tile in) to turn the bubble on and off without opening the app. The tile is lit while the bubble is on. Turning it on still shows Android's screen-capture dialog, since Android asks for every capture session. If setup isn't finished (overlay permission, API key, language pack…), the tile opens the setup screen instead.

### Offline mode

With the *Offline (on-device)* provider, the last step is replaced by ML Kit Translation running on the phone:

```
paragraphs ──► ML Kit language ID (auto-detect, optional) ──► ML Kit Translate (on-device)
```

- Language packs are managed in the settings screen (download, delete, Wi-Fi only). A tap on the bubble never downloads anything; if a pack is missing, it tells you which one to get.
- Auto-detect identifies each long paragraph separately and falls back to the screen's dominant language for short ones, so a page mixing two languages works if both packs are installed.
- Paragraphs already in the target language, or in a language whose pack is missing, are left as they are.

### Prices in your currency

Made for Chinese shopping apps like Taobao. Turn on **Prices in your currency** in the app and pick a currency (it defaults to your phone's region). Each tap then also finds the prices on screen and writes the conversion into the translation, highlighted, right after the price it converts: "after discount ¥699 **≈ 483,500 Ar+** | before ¥823 **≈ 569,300 Ar+**" (green for what you pay, grey for the price before discount). If the translation doesn't contain the amount, the original price and its conversion are added at the end of that label ("¥16.46+ ≈ 11,386 Ar+"):

```
OCR lines ──► PriceParser (on the phone, no AI) ──► last saved exchange rate ──► PriceAnnotator (into the labels)
```

- An amount counts as a price only with a currency marker (`¥`, `￥`, `元`, `RMB`) or right after a price word (`券后`, `原价`, `到手价`…). Sales counts, sizes, dates, countdowns and `88折` are left alone.
- Ranges (`¥29-59`), "from" prices (`¥329起`), `万`, and the before/after-discount wording (`优惠前`, `优惠后`, `省59元`) are understood.
- Amounts the app already shows in another currency (Taobao's `约$49.71`) are never converted. When the app's figure is already in your currency, that price isn't converted again.
- `¥` is read as yuan, except with *Japanese* screen text, where it's yen.
- Exchange rates come from [open.er-api.com](https://www.exchangerate-api.com) ([Rates By Exchange Rate API](https://www.exchangerate-api.com)), with [fawazahmed0/exchange-api](https://github.com/fawazahmed0/exchange-api) as a fallback. They're downloaded at most twice a day in the background, saved on the phone, and keep working offline. A tap never waits for them.
- Converted prices show up as soon as the screen is read, before the translation arrives: until then, the paragraphs holding prices show their original text with the conversions written in. The translation replaces them when it's ready (unless you've closed them).
- Text that is only a price (`¥726`, `約$49.71`) isn't sent to your provider: there's nothing to translate, so it costs no tokens.
- Converted prices are approximate: banks and cards add their own fees.

Why not AccessibilityService? Google Play restricts it to real accessibility tools, so Babelbub uses screen capture + OCR instead.

## Project layout

```
app/src/main/java/app/babelbub/
├── BabelbubApp.kt             # Application; creates the AppContainer
├── MainActivity.kt            # permissions + start/stop
├── core/                      # AppContainer (manual DI), Task.await(), JSON HTTP
├── feature/setup/             # SetupViewModel + Compose setup screen (cards)
├── feature/tile/              # Quick Settings tile + invisible activity for capture consent
├── provider/                  # TranslationProvider interface + ProviderRegistry
│   ├── cloud/                 # LlmProvider base; Gemini, OpenAI-compatible, Anthropic
│   └── offline/               # on-device ML Kit translation, language packs
├── translate/                 # Translator, prompt, TranslateScreenUseCase (OCR → translate)
├── layout/                    # ParagraphMerger (lines → paragraphs), LabelLayout (where labels go)
├── price/                     # PriceParser (prices in OCR lines), PriceConverter, PriceAnnotator (into labels)
│   └── rates/                 # exchange-rate sources, ExchangeRateRepository (saved on the phone)
├── ocr/                       # TextRecognizer (ML Kit), ScreenScript
├── overlay/                   # foreground service, BubbleController, ResultOverlay
├── capture/ScreenCapturer.kt  # MediaProjection → ImageReader, keeps newest frame, follows rotation
└── settings/                  # DataStore settings per provider, migration, Keystore-encrypted API keys
```

To add a translation provider, write one `TranslationProvider` class and add it to
`ProviderRegistry` in `core/AppContainer.kt`.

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
- [ ] **Phase 1 – MVP**: onboarding with permission explanations, Room translation cache, ~~rotation support~~ done, better text fitting
- [ ] **Phase 2 – Quality**: vision mode (send screenshot to multimodal models for scripts ML Kit can't read), streaming, region select, glossary/custom prompt, cost estimate
- [ ] **Phase 3 – Release**: privacy policy, Play Data Safety form, F-Droid build, closed beta
- [ ] **Phase 4 – Extras**: ~~offline mode (ML Kit Translate)~~ done, Gemini Nano, auto-translate on screen change, quick-settings tile, "Translate" in text-selection menu

## Known limitations (Phase 0)

- Apps using `FLAG_SECURE` (banking, some streaming apps) appear black and can't be translated.
- ML Kit's Latin model is used; Chinese, Japanese, Korean, Devanagari need their extra model; Arabic/Cyrillic need vision mode (Phase 2).
- Overlay alignment may be slightly off on some devices with unusual cutouts.

## Privacy

Babelbub has no server and no analytics. Your API key is encrypted with a key stored in the Android Keystore and is excluded from backups. Screen text is sent only to the AI provider you configure; their privacy terms apply to that request. In offline mode, screen text never leaves the phone; the only network use is downloading ML Kit language packs from Google.

With *Prices in your currency* on (it's off by default), the app also downloads exchange rates from open.er-api.com or currency-api (jsDelivr). Those requests contain only the base currency code, never anything from your screen.
