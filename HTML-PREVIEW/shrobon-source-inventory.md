# Shrobon: Screen Inventory and Flow Map

## Scope and evidence

Static inspection of `G:\darwish.cc\Shrobon`. The linked repository remains unchanged. The current Kotlin code is authoritative; `docs/CURRENT_UI_INVENTORY.md` and `docs/SHROBON_UI_REVAMP_SPEC.md` describe older or proposed layouts and conflict with the current Home screen.

Source references below are relative to `app/src/main/java/com/shrobon/`, unless prefixed with `app/`. No Android build, emulator, device test or audio test was performed. No credentials or local configuration were inspected.

## Screen inventory

| Screen / route | Composition and reusable parts | Navigation and behavior | Evidence |
|---|---|---|---|
| Home / `home` | Scrollable image-backed column; Shrobon header; theme/settings circles; 224dp hearing switch; status; seven-bar meter; hearing volume; device card; Speech clarity switch; expandable Automatic voice preferences | Default destination. Start/stop hearing; adjust volume in 5% steps; device radio dialogs; direct light/dark toggle; open Settings. Main UI remains on Home while audio state changes. | `ui/ShrobonApp.kt:234-320`; `ui/HomeScreen.kt:208-332,389-1042` |
| Settings / `settings` | Solid background; back header; language; Hearing; Advanced speech tuning; Accessibility; Audio devices; App behavior; Advanced; About; developer credit | Preferences save immediately. Advanced controls reveals channel sliders and higher-boost switch. About links to the remaining three routes. Back returns Home. | `ui/SettingsScreen.kt:168-499`; `ui/ShrobonApp.kt:322-369` |
| Open-source licenses / `licenses` | Back header and one long-form card; library notices; Apache notice | Read-only, Back to Settings. Oboe, GTCRN/ONNX, Compose/Material, DataStore and Kotlin entries. | `ui/SettingsScreen.kt:599-702`; `ui/ShrobonApp.kt:371-373` |
| Privacy / `privacy` | Back header and one long-form card; introduction and five privacy pillars | Read-only, Back to Settings. This page contains author claims, not independent security verification. | `ui/SettingsScreen.kt:704-807`; `ui/ShrobonApp.kt:374-376` |
| Diagnostic Console / `diagnostic_console` | Always-dark monospace event list; Back, Copy, Clear | Loads a snapshot on entry, copies exported text, clears storage and reloads. Despite “live” copy, no live subscription or polling is implemented. | `ui/DiagnosticConsoleScreen.kt:64-197`; `diagnostics/DiagnosticLog.kt:52-92` |

There is no sign-in, account, server catalog, onboarding, tab bar or bottom navigation. Processing is local. The manifest declares a microphone foreground service but not INTERNET permission.

## Overlay and system-surface inventory

| Surface | Entry / behavior | Evidence |
|---|---|---|
| Microphone / Audio output picker | Home or Settings. Automatic selection always appears; available generic device kinds follow. Selection applies and dismisses; Cancel leaves preferences unchanged. No scan CTA or custom empty state. | `ui/AudioDeviceUi.kt:32-124`; `ui/HomeScreen.kt:169-205` |
| Bluetooth delay notice | Relevant Bluetooth output without saved acknowledgement; Got it/dismiss acknowledges per device-kind key. | `ui/ShrobonApp.kt:65-67,305-310`; `ui/AudioDeviceUi.kt:171-198` |
| Language, Text size, Appearance | Immediate-apply radio selection. System/light/dark; Standard/Large/Extra large; system plus 14 explicit language choices. | `ui/SettingsScreen.kt:809-940`; `data/AppSettings.kt:33-60` |
| Extra volume safety preview | Enabling Extra volume opens levels, safety warning, preview and confirmation. Readiness/headphone availability gates preview; unavailable TTS has inline error. | `ui/SettingsScreen.kt:553-585,941-1030` |
| Higher volume warning | Confirm before enabling extended boost; Cancel preserves previous value. | `ui/SettingsScreen.kt:588-595,1031-1063` |
| Keep Shrobon running | Informational battery guidance, reviewed toggle and Done; does not open Android battery settings. | `ui/SettingsScreen.kt:1064-1104` |
| Reset settings? | Destructive confirmation with Cancel/Reset. Restores defaults, not an account or audio-recording reset. | `ui/SettingsScreen.kt:543-550,1107-1149` |
| Android permission prompts | RECORD_AUDIO and Android 13+ POST_NOTIFICATIONS requested as needed; microphone grant is required, notification denial does not block start. Bluetooth connect permission requested for relevant pickers. Native prompt appearance is OS/OEM-dependent. | `ui/ShrobonApp.kt:72-143` |
| Ongoing notification | Pause/Resume; disconnected notification offers neither action. Tap opens app. No Stop action in notification. System-owned surface, not another app route. | `audio/HearingService.kt:665-712` |

## Navigation map

```text
Launch
  -> Home <-> Microphone picker
       |   <-> Audio output picker -> Bluetooth notice (when relevant)
       |   <-> Permission prompts (on start)
       |   -> Theme toggle (same screen)
       |   -> Automatic voice preferences (inline expansion)
       |
       -> Settings
            |-> Language / Text size / Appearance dialogs
            |-> Device pickers
            |-> Extra volume / Higher boost / Battery guidance / Reset dialogs
            |-> Advanced controls (inline expansion)
            |-> Open-source licenses -> Back to Settings
            |-> Privacy -> Back to Settings
            `-> Diagnostic Console -> Back to Settings
       <- Back from Settings
```

## Main hearing flow

```text
OFF / Ready
  -> Tap hearing control
  -> Resolve a safe headphone output
       none -> ERROR / headphone instruction -> connect output -> retry
       present -> request missing microphone (+ notification) permission
                    denied microphone -> ERROR / microphone access required -> retry
                    allowed -> validate selected microphone and output
                                 missing selected mic -> DEVICE_DISCONNECTED
                                 valid -> STARTING / Preparing audio...
                                          -> audio focus + Bluetooth route + native engine
                                               success and safe actual output -> ACTIVE / Listening
                                               input conflict -> PAUSED_MIC_CONFLICT
                                               fatal engine error -> ERROR
ACTIVE -> change volume / clarity / tuning -> applies to DSP configuration
ACTIVE -> change devices -> route restart if IDs change -> ACTIVE or failure
ACTIVE / STARTING -> tap hearing control -> stop streams/service -> OFF / Ready
ACTIVE -> notification Pause -> PAUSED_USER -> Resume / Home start -> STARTING
ACTIVE -> call/media focus loss -> pause -> focus gain -> restart
ACTIVE -> severe thermal event -> pause -> cool down -> restart
ACTIVE -> disconnect -> DEVICE_DISCONNECTED -> available route while app composed -> restart
```

Evidence: `ui/ShrobonApp.kt:109-143,145-201,419-458`; `audio/HearingService.kt:197-259,310-486`; `audio/AudioRouteRestartPolicy.kt:10-14`.

## Loading, empty, error and success states

| State | Implemented visual / outcome | Recovery / qualification |
|---|---|---|
| Initial / idle | Hearing is off; Tap to start; Ready; meter at seven resting dashes | Default session OFF; saved preferences load with defaults first, no skeleton |
| STARTING | Starting...; Preparing audio...; enabled-color circle | Can stop while preparing; service outcome decides next state |
| ACTIVE / success | Hearing is on; Tap to stop; Listening; live meter; actual device route labels | No success modal; successful hearing is the state |
| PAUSED_USER | Hearing paused; Paused from the notification | Notification Resume or Home start |
| PAUSED_MEDIA | Hearing paused; Paused while another app uses audio | Focus gain retries, or manual retry |
| PAUSED_CALL | Hearing paused; Paused during a call | Mode-based focus classification; focus gain retries |
| PAUSED_MIC_CONFLICT | Hearing paused; microphone/device availability message | Manual retry; no dedicated mic recovery listener found |
| PAUSED_THERMAL | Hearing paused; Paused while the phone cools down | Lower thermal status retries |
| DEVICE_DISCONNECTED | Warning circle; Hearing paused; disconnected detail or headphones instruction | Composed app route effect may recover; not autonomous after activity disposal |
| ERROR / permission | Off-style circle; Microphone access is required for hearing assistance | Retry; no permanent-denial settings shortcut |
| ERROR / engine | Off-style circle; Hearing assistance could not start | Retry after correcting cause |
| No safe output | Headphone instruction; start blocked | Wired, USB, Bluetooth headset or hearing device required; no phone-speaker route |
| Route fallback | ACTIVE plus unsupported-combination warning; actual route labels | Not a separate session state |
| Feedback | ACTIVE plus move-phone/lower-volume message; native temporary mute | Five-second UI notice; not a separate session state |
| Empty device list | Only Automatic selection and Cancel | No explicit loading/empty/error/retry content |
| Missing saved device | Audio unavailable; output label uses warning color | Pick available device / reconnect |
| Unknown Bluetooth battery | Indicator omitted | No invented percentage or fallback battery text |
| Bluetooth permission denied | Catalog refresh, no dedicated error UI | Device/runtime behavior remains dependent on Android |
| TTS preview unavailable | Offline speech preview is unavailable on this device | Inline failure; no fabricated successful playback |
| Empty diagnostics | Export metadata and No diagnostic events recorded | Read errors collapse into same state |
| Copy / Clear success | Native toast; Clear reloads snapshot | Clear write failures are suppressed in source |
| Reset success | Dialog closes and settings return to defaults | No separate success screen |

Evidence: `audio/HearingSession.kt:7-96`; `ui/HomeScreen.kt:389-588,711-813`; `ui/AudioDeviceUi.kt:40-88,132-168`; `ui/DiagnosticConsoleScreen.kt:64-165`; `diagnostics/DiagnosticLog.kt:52-73`.

## Components, colors, typography and assets

- Full visual contract is in `brand-spec.md`. Fresh defaults: volume 75, Speech clarity on, Extra large text (1.3x), system theme; noise preference 85%, maximum voice gain 3.0x, voice preference 1.5. Source: `data/AppSettings.kt:3-42`.
- Reusable components: screen header, translucent cards, titled section, preference row, full-row toggle, slider row, balance slider, segmented level chooser, divider, 53x24dp battery, Material radio dialog. Source: `ui/components/`.
- Source colors: light background `#F5F7F5`, primary `#006B4D`, text `#17201B`; dark background `#0D1210`, primary `#67DBAC`, text `#F0F4F1`. Light/dark warning and error pairs are in `ui/theme/Color.kt:5-72`. High contrast has separate overrides in `ui/theme/Theme.kt:96-162`.
- Source font is Android SansSerif, usually Roboto; no bundled font. Prototype embeds a Google Fonts Roboto Latin webfont and retains its license. OEM fonts and system font scale remain unknown.
- Reused images: `app/src/main/res/drawable/bg_day.png`, `bg_night.png`. No substitute scenery. Dimensions and byte provenance are recorded by the build in `asset-manifest.json`. These are decorative crops, not content images.
- Reused vector path data: `ic_ear_on.xml`, `ic_ear_off.xml`, `ic_theme_sun.xml`, `ic_theme_moon.xml`. Home renders ear icons at 52dp. Other symbols correspond to Material filled icons.
- Launcher ear/leaf vector is not a Home header logo. Notification drawable is a speaker/waves glyph. Neither should be inserted into the main screen as decoration.

## Implementation gaps and uncertainties

1. **Start automatically is stored but not wired to fresh connection startup.** Do not portray this as working automation. `data/AppSettings.kt:30`; `data/SettingsRepository.kt:204-205,256,383`; `ui/ShrobonApp.kt:412`; `app/src/main/AndroidManifest.xml:16-45`.
2. **Diagnostic Console is snapshot-based, not live.** `ui/DiagnosticConsoleScreen.kt:64-79`.
3. **Boost copy and policy disagree.** Strings say unlock levels 4 and 5, while current policy exposes five normal and seven extended levels, up to 300% maximum depending on level. Preserve actual policy in prototype and flag old text. `audio/AudioSafetyPolicy.kt:7-15,39-49`; `app/src/main/res/values/strings.xml:81-84`.
4. **Reconnect focus deserves device testing.** Disconnect abandons focus; route recovery calls `startAudio(requestFocus=false)`. `audio/HearingService.kt:242-245,473-478`.
5. **Device choices are generic kinds, not product catalogs.** Catalog deduplicates by kind and stores kind-based keys. Never invent branded headphones or hardware IDs. `audio/AudioDeviceCatalog.kt:135-146,204-218`.
6. **No visual screenshot baseline exists in inspected files.** PNGs cannot be visually inspected in this session; exact bytes and measured dimensions can be reused. No claim of pixel-perfect reproduction.
7. **Native-only behavior remains unverified:** actual latency, DSP quality, permissions, battery, call/focus, Bluetooth pairing, thermal state, haptics, clipboard policies, background survival and OS chrome.
8. **Privacy/license copy is reproduced from source, not endorsed as a full audit.** The app's absolute privacy assertions and dependency licensing need independent review before publication.

## Prototype scope and mock contract

The delivered HTML files recreate all five routes, the main hearing journey, device dialogs, appearance/text accessibility controls, volume/clarity/tuning, safety confirmations, reset, and read-only information screens. Each app route has its own file; `index.html` is the analysis/flow-map launcher, not part of the Android app.

There is no backend to mock. Hardware, Android permissions, processing outcomes, meter activity and diagnostic events are simulated. No microphone permission is requested from the browser, no audio is recorded/played and no real device is connected. Preferences are stored in browser localStorage; current simulated hearing session is stored in sessionStorage so navigating between HTML screens preserves it. Mock data is clearly identified on the launcher and outside the app viewport.

State examples are opened from the separate analysis launcher, not a designer control panel inside the app. Denying the simulated permission also exposes an in-flow error. Empty/disconnected/error examples do not invent Connect or Retry controls absent from the source. English-only UI is deliberate; the native app's other language options are inventoried but not translated in this prototype.
