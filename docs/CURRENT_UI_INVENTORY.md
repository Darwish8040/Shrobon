# Shrobon — Current UI Inventory & Visual Specification

> **Document Purpose**: Comprehensive, pixel-accurate visual and structural inventory of the current Shrobon Android application interface. This document acts as an exhaustive source-of-truth for designers, researchers, and LLMs who have never seen the codebase, enabling exact mental reconstruction and informed UI redesign ideation.
> **Implementation Baseline**: Kotlin, Jetpack Compose, Material 3, Single Activity (`MainActivity`), Compose Navigation.

---

# TABLE OF CONTENTS
1. [Global UI System & Design Tokens](#1-global-ui-system--design-tokens)
2. [Screen Inventory](#2-screen-inventory)
   - [Screen 1: Home Screen (`HomeScreen`)](#screen-1-home-screen-homescreen)
   - [Screen 2: Settings Screen (`SettingsScreen`)](#screen-2-settings-screen-settingsscreen)
   - [Screen 3: Open Source Licenses Screen (`LicensesScreen`)](#screen-3-open-source-licenses-screen-licensesscreen)
   - [Screen 4: Privacy Policy Screen (`PrivacyScreen`)](#screen-4-privacy-policy-screen-privacyscreen)
3. [Dialogs, Sheets & Overlays](#3-dialogs-sheets--overlays)
4. [Navigation Map & Routing Architecture](#4-navigation-map--routing-architecture)
5. [Reusable Component Inventory](#5-reusable-component-inventory)
6. [Design Token Summary](#6-design-token-summary)
7. [Screen Summary Table](#7-screen-summary-table)
8. [Final Design Observations & Critical Audit](#8-final-design-observations--critical-audit)

---

# 1. GLOBAL UI SYSTEM & DESIGN TOKENS

## Platform & Technical Architecture
* **UI Framework**: Jetpack Compose (Material 3 with Compose BOM).
* **Target / Min SDK**: Target SDK 36 (Android 15+), Min SDK 24 (Android 7.0 Nougat).
* **Window Insets / Edge-to-Edge**: `enableEdgeToEdge()` enabled at Activity level; screens apply `Modifier.safeDrawingPadding()`.
* **Navigation Architecture**: Single-activity pattern (`MainActivity`), declarative Jetpack Navigation Compose `NavHost` with 4 distinct top-level routes (`home`, `settings`, `licenses`, `privacy`).
* **Localization & Dynamic Scaling**: Multi-locale system (9 languages: English, Bengali, Hindi, Simplified Chinese, Italian, Spanish, Arabic [RTL], Turkish, System). Dynamic text scaling override (`Normal` 1.0x, `Large` 1.15x, `ExtraLarge` 1.3x) via custom `CompositionLocalProvider` wrapping `LocalDensity` and `LocalLayoutDirection`.

---

## Color System

The application palette is grounded in clinical emerald/teal tones paired with crisp, cool-slate neutrals. It avoids warm cream or yellow undertones to maintain high legibility and medical-grade sobriety.

### Light Theme Palette
| Semantic Role | Compose Token | Hex Value | Visual Appearance / Role |
| :--- | :--- | :--- | :--- |
| **Primary Accent** | `PrimaryLight` | `#006B4D` | Deep clinical emerald green; hero toggle on-state, active meter bars, checkmarks |
| **On Primary** | `OnPrimaryLight` | `#FFFFFF` | Pure white text/icons on primary surfaces |
| **Primary Container** | `PrimaryContainerLight` | `#C7F3DE` | Soft mint green tint; background of active hero hearing button |
| **On Primary Container**| `OnPrimaryContainerLight` | `#002115` | Deep forest black-green; hero button text when hearing is active |
| **Secondary** | `SecondaryLight` | `#4C6358` | Cool slate-green; auxiliary accents |
| **On Secondary** | `OnSecondaryLight` | `#FFFFFF` | Text on secondary elements |
| **Secondary Container**| `SecondaryContainerLight` | `#CEE9DB` | Muted seafoam container tint |
| **On Secondary Container**| `OnSecondaryContainerLight`| `#082017` | Dark charcoal-green text |
| **Background** | `BackgroundLight` | `#F7F9F7` | Cool off-white with faint green-grey cast; main canvas |
| **On Background** | `OnBackgroundLight` | `#181C1A` | Dark neutral charcoal (near-black); screen titles, primary headers |
| **Primary Surface** | `SurfaceLight` | `#FFFFFF` | Crisp pure white; cards, dialog sheets, containers |
| **On Surface** | `OnSurfaceLight` | `#181C1A` | Primary body text, labels, active values |
| **Surface Variant** | `SurfaceVariantLight` | `#E2E9E2` | Cool grey-green tint; hero toggle off-state background |
| **On Surface Variant** | `OnSurfaceVariantLight`| `#404943` | Muted grey; subtitles, helper texts, chevrons, inactive meter bars |
| **Outline** | `OutlineLight` | `#707973` | Mid-tone neutral grey; inactive meter bars |
| **Outline Variant** | `OutlineVariantLight` | `#C0C9C2` | Soft divider/border line (rendered at 60% alpha: `0x99C0C9C2`) |
| **Error** | `ErrorLight` | `#BA1A1A` | Deep crimson; destructive actions, error banners, reset label |
| **Error Container** | `ErrorContainerLight` | `#FFDAD6` | Pale pastel pink-red |
| **On Error** | `OnErrorLight` | `#FFFFFF` | White text on error surfaces |

### Dark Theme Palette
| Semantic Role | Compose Token | Hex Value | Visual Appearance / Role |
| :--- | :--- | :--- | :--- |
| **Primary Accent** | `PrimaryDark` | `#67DBAC` | Luminous mint emerald; active highlights, icons, meter |
| **On Primary** | `OnPrimaryDark` | `#003825` | Deep pine green on primary buttons |
| **Primary Container** | `PrimaryContainerDark` | `#00523A` | Dark pine green; active hero button container |
| **On Primary Container**| `OnPrimaryContainerDark` | `#86F8C8` | Vivid mint text on dark active containers |
| **Secondary** | `SecondaryDark` | `#B3CCBF` | Soft sage-grey |
| **Background** | `BackgroundDark` | `#101412` | Deep charcoal-black with faint pine undertone |
| **On Background** | `OnBackgroundDark` | `#E0E3DF` | Crisp pale grey text |
| **Primary Surface** | `SurfaceDark` | `#141916` | Slightly elevated charcoal surface for cards |
| **On Surface** | `OnSurfaceDark` | `#E0E3DF` | Primary text and labels |
| **Surface Variant** | `SurfaceVariantDark` | `#222B25` | Inactive hero toggle circle |
| **On Surface Variant** | `OnSurfaceVariantDark` | `#A0ABA3` | Secondary text, summary strings |
| **Outline Variant** | `OutlineVariantDark` | `#333E37` | Subtle dark borders and dividers (rendered at 60% alpha) |
| **Error** | `ErrorDark` | `#FFB4AB` | Light salmon red |

### High-Contrast Accessibility Overrides
* **High Contrast Light**: Primary `#003825`, Background `#FFFFFF`, Surface `#FFFFFF`, Surface Variant `#EFEFEF`, Text `#000000`, Outlines `#000000`.
* **High Contrast Dark**: Primary `#7EFFCB`, Primary Container `#67DBAC`, Background `#000000`, Surface `#000000`, Text `#FFFFFF`, Outlines `#FFFFFF`.

### Visual Feel of Color System
The palette feels **strictly utilitarian, clinical, and calm**. The combination of emerald greens and slate-greys prevents the app from feeling like a generic blue tech utility or a high-energy consumer app, positioning it clearly as an accessible assistive health tool.

---

## Typography Hierarchy

Built on `FontFamily.SansSerif` (Android system Roboto default).

| Style | Size (`sp`) | Line Height (`sp`) | Weight | Tracking | Current Visual Role in App |
| :--- | :--- | :--- | :--- | :--- | :--- |
| `displaySmall` | 32sp | 40sp | SemiBold (600) | 0sp | Not currently bound to static screen text |
| `headlineLarge`| 28sp | 36sp | SemiBold (600) | 0sp | Unused |
| `headlineMedium`| 24sp | 32sp | SemiBold (600) | 0sp | App Title in Home Header ("Shrobon"), Hero Button State ("ON" / "OFF"), Volume Display ("75%") |
| `headlineSmall`| 20sp | 28sp | SemiBold (600) | 0sp | Child Screen Title in Header ("Settings", "Licenses", "Privacy") |
| `titleLarge` | 20sp | 26sp | SemiBold (600) | 0sp | Hero Button Sub-label ("HEARING ASSISTANCE"), Stepper "+ / −" Button symbols |
| `titleMedium` | 16sp | 24sp | Medium (500) | 0.15sp | Listening status label ("Ready to listen", "Listening…"), Stepper numeric value |
| `titleSmall` | 14sp | 20sp | Medium (500) | 0.1sp | Device status indicator ("Phone microphone"), Section header titles ("HEARING", "AUDIO") |
| `bodyLarge` | 16sp | 24sp | Normal (400) | 0.25sp | Preference row titles, Dialog body text, Privacy policy paragraphs |
| `bodyMedium` | 14sp | 20sp | Normal (400) | 0.25sp | Preference row secondary summaries, footer disclaimers |
| `bodySmall` | 12sp | 16sp | Normal (400) | 0.4sp | Fine print |
| `labelLarge` | 14sp | 20sp | SemiBold (600) | 0.1sp | Volume header label ("Hearing volume"), Status indicators ("On", "Off") |
| `labelMedium` | 12sp | 16sp | Medium (500) | 0.2sp | Summary row category label ("Microphone", "Audio output") |
| `labelSmall` | 11sp | 16sp | Medium (500) | 0.2sp | Unused |
| *Custom Text* | 9sp | N/A | Bold (700) | N/A | Battery percentage number rendered inside battery canvas indicator |

### Typography Density & Sizing Impression
Typography is **understated, clean, and highly legible**, but lacks expressive personality. Font weights are largely binary (Normal 400 vs SemiBold 600). Because it relies exclusively on system `SansSerif` without custom letter spacing or display weights, it feels like a standard Android system utility.

---

## Shapes & Radii
Configured via `ShrobonShapes`:
* **Extra Small (`4.dp`)**: Status indicator dot on Home screen, small icon badges.
* **Small (`8.dp`)**: Secondary button containers, canvas meter bar rounded caps.
* **Medium (`12.dp`)**: Standard card container corner radius (`ShrobonCard` and all grouped sections).
* **Large (`16.dp`)**: Material 3 Alert Dialog background surfaces.
* **Extra Large (`24.dp`)**: Top sheets or floating pills (unused).
* **Full Circle (`CircleShape` / `50%`)**: Central Hero Hearing Button (224dp diameter circle).

The UI relies consistently on **12dp rounded cards** for grouped content and **circular geometry** for the hero control and touch targets.

---

## Spacing & Rhythm
Derived from a strict 4dp grid via `ShrobonSpacing`:
* `micro`: `2.dp`
* `extraSmall`: `4.dp` (spacing between header title & summary, vertical label offsets)
* `small`: `8.dp` (spacing between icons and labels, section titles and card containers)
* `medium`: `16.dp` (card internal padding, horizontal row padding, general list item separation)
* `large`: `24.dp` (screen horizontal margins, vertical gaps between major content cards)
* `extraLarge`: `32.dp` (bottom scroll padding for navigation bar clearance)
* `minTouchTarget`: `48.dp` (enforced minimum height/width for all interactive icon and text buttons)

---

## Elevation, Borders & Dividers
* **Card Elevation**: `tonalElevation = 1.dp` with no drop shadow (flat M3 tonal elevation).
* **Card Borders**: Subtle 1dp outline: `BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))`.
* **Dividers**: `ShrobonDivider` renders `HorizontalDivider` with 1dp thickness and `outlineVariant.copy(alpha = 0.6f)`.
* **Visual Impression**: Flat, clean, non-skeuomorphic, with soft hairline boundaries separating grouped settings rows.

---

## Icons
* **Icon Library**: `androidx.compose.material.icons` (Filled & AutoMirrored).
* **Icon Set**:
  * `Icons.Default.Settings` (24dp, top-right header gear)
  * `Icons.AutoMirrored.Filled.ArrowBack` (24dp, top-left back navigation arrow)
  * `Icons.AutoMirrored.Filled.ArrowForward` (24dp, trailing preference row chevron)
  * `Icons.Default.KeyboardArrowDown` (24dp, selector dropdown indicator)
  * `Icons.Default.Add` (24dp, volume & stepper increment)
  * `Icons.Default.Check` (24dp, green confirmation checkmark)
  * `R.drawable.ic_hearing_notification` (System notification ear icon)
* **Custom Drawn Vector Components**:
  * Realtime Audio Activity Meter (11 dynamic rounded vertical bars rendered via Compose Canvas).
  * Bluetooth Battery Indicator (custom-drawn pill battery with 1.5dp stroke, terminal nib, fill level, and 9sp overlay text).

---

# 2. SCREEN INVENTORY

---

# SCREEN 1: Home Screen (`HomeScreen`)

## Purpose
The primary operational dashboard of Shrobon. It allows the user to immediately toggle hearing assistance on or off, monitor live microphone input levels, adjust master hearing volume, inspect connected audio devices, and jump to settings.

## Entry Point
Default start destination (`"home"`) when the application launches.

## Overall Layout
A single-column, vertically scrolling page (`LazyColumn`) with `16dp` horizontal margins, `16dp` top margin, and `32dp` bottom clearance. From top to bottom:
1. **Top Header**: Left-aligned "Shrobon" title with a right-aligned Settings gear button.
2. **Device Route Status Line**: A small 10dp rounded green square dot beside the active audio output label ("Phone speaker", "Wired headphones", etc.).
3. **Hero Hearing Assistance Toggle**: A prominent, centered 224dp circular push button displaying the toggle state.
4. **Listening Status & Audio Activity Meter**: Status text ("Ready to listen" / "Listening…") centered above an 11-bar animated audio equalizer meter.
5. **Volume Control**: Label "Hearing volume" centered above a horizontal control cluster: a 56dp "−" button, a large bold percentage read-out ("75%"), and a 56dp "+" button.
6. **Audio Configuration Card**: A full-width 12dp rounded card containing three grouped rows: Microphone Selector row, Audio Output Selector row, and Automatic Speech Enhancement status row.

## Visual Structure
```
+-------------------------------------------------------+
| Shrobon                                           (o) |  <-- Header (Title + Settings Icon)
|                                                       |
| [•] Phone speaker                                     |  <-- Device Status Line
|                                                       |
|                    /-------------\                    |
|                   /  HEARING      \                   |
|                  |   ASSISTANCE    |                  |  <-- 224dp Hero Toggle Button
|                  |       ON        |                  |      (Circular container)
|                   \               /                   |
|                    \-------------/                    |
|                                                       |
|                      Listening…                       |  <-- Status Text
|                   |||||||||||||||                     |  <-- 11-Bar Animated Activity Meter
|                                                       |
|                    Hearing volume                     |
|                 [ − ]    75%    [ + ]                 |  <-- Volume Stepper Cluster
|                                                       |
| +---------------------------------------------------+ |
| | Microphone                           Automatic  v | |  <-- Card Row 1: Microphone Selector
| |---------------------------------------------------| |
| | Audio output                     Wired Headset  v | |  <-- Card Row 2: Output Selector
| |---------------------------------------------------| |
| | Automatic Speech Enhancement           [✓] On     | |  <-- Card Row 3: DSP Status Indicator
| +---------------------------------------------------+ |
+-------------------------------------------------------+
```

## Header
* **Title**: "Shrobon" (left-aligned, `headlineMedium` 24sp SemiBold, color `onBackground`).
* **Settings Action**: Right-aligned `IconButton` (min 48dp touch target) containing `Icons.Default.Settings` (tinted `onSurfaceVariant`).
* **Height**: Standard 56dp min height. No background fill or shadow.

## Primary Action
* **Hero Hearing Assistance Control**:
  * **Location**: Horizontally centered, directly below the device status line.
  * **Size**: Exactly `224.dp` diameter circle (`CircleShape`).
  * **Inactive Appearance (Hearing OFF)**: Surface color `surfaceVariant` (`#E2E9E2`), content color `onSurfaceVariant` (`#404943`). Displays top text "HEARING ASSISTANCE" (`titleLarge` 20sp) and bottom state "OFF" (`headlineMedium` 24sp Bold).
  * **Active Appearance (Hearing ON)**: Surface color `primaryContainer` (`#C7F3DE`), content color `onPrimaryContainer` (`#002115`). Animated with 200ms tween. Displays top text "HEARING ASSISTANCE" and bottom state "ON" (`headlineMedium` 24sp Bold).
  * **Semantics / Accessibility**: Merged toggleable role `Role.Switch`, content description "HEARING ASSISTANCE", state description "ON" or "OFF".

## Components

### 1. Device Status Bar
* **Position**: Top of body content, below header.
* **Width**: Full width.
* **Height**: ~24dp.
* **Elements**:
  * Leading 10dp square box with 4dp rounded corners (`shapes.extraSmall`), filled with `primary` color (`#006B4D`).
  * Spacing: 8dp horizontal.
  * Text: `titleSmall` (14sp Medium), color `onSurfaceVariant`. Content reflects routed output (e.g. "System-selected route", "Wired headphones", "Bluetooth audio").

### 2. Audio Activity Meter
* **Position**: Centered horizontally directly below Listening Status text.
* **Width**: 58% of screen width (`fillMaxWidth(0.58f)`).
* **Height**: Exactly `36.dp`.
* **Drawing**: Canvas rendering 11 vertical rounded bars (`CornerRadius(barWidth / 2f)`).
* **Bar Metrics**:
  * Bar width: `min(6.dp, availableWidth / 11)`.
  * Gap between bars: `6.dp`.
  * Inactive state: Bars remain at minimum resting height (4dp to ~8dp), color `outline` (`#707973`).
  * Active state: Bar heights bounce dynamically using a bell-curve profile (`0.4f` to `1.0f` scalar) driven by normalized microphone dB level `((dB + 62) / 50)^0.55`, color `primary` (`#006B4D`). Spring animation (`DampingRatioNoBouncy`, `StiffnessHigh`).

### 3. Volume Control Cluster
* **Position**: Centered below Audio Activity Meter.
* **Width**: Full width column.
* **Height**: ~80dp.
* **Elements**:
  * Label: "Hearing volume" (`labelLarge` 14sp SemiBold, color `onSurfaceVariant`).
  * Button Row:
    * Decrease Button: 56dp x 56dp `IconButton`, displays Unicode minus "−" (`headlineMedium` 24sp), disabled when volume = 0.
    * Value Display: Exactly 88dp fixed width text container, "75%" (`headlineMedium` 24sp SemiBold, centered, color `onBackground`).
    * Increase Button: 56dp x 56dp `IconButton`, displays `Icons.Default.Add` (24dp), disabled when volume reaches max safety ceiling (100% standard, up to 200% with booster).

### 4. Audio Configuration Summary Card
* **Position**: Bottom section of Home screen.
* **Width**: Full width.
* **Height**: ~220dp total.
* **Container**: `ShrobonCard` (12dp corner radius, white surface, 1dp subtle border).
* **Internal Rows**:
  * **Microphone Selector Row**: Min 72dp height, clickable (`Role.Button`). Left: "Microphone" (`labelMedium` 12sp) over active mic name ("Automatic", "Phone microphone", etc., `bodyLarge` 16sp). Right: Down arrow chevron (`KeyboardArrowDown`).
  * **ShrobonDivider**: 1dp outlineVariant line (alpha 0.6).
  * **Audio Output Selector Row**: Min 72dp height, clickable (`Role.Button`). Left: "Audio output" (`labelMedium` 12sp) over active output device name. Right: `ShrobonBatteryIndicator` (if Bluetooth device reports battery) OR down arrow chevron (`KeyboardArrowDown`).
  * **ShrobonDivider**: 1dp outlineVariant line.
  * **Speech Enhancement Row**: Min 72dp height, non-clickable informative row. Left: "Automatic Speech Enhancement" (`bodyLarge` 16sp). Right: Green check icon (`Icons.Default.Check`) + "On" text (`labelLarge` 14sp SemiBold, color `primary`).

## Cards / Containers
* **Audio Configuration Summary Card**: Single full-width card enclosing 3 rows, separated by 2 hairline dividers. Background `surface` (`#FFFFFF`), border 1dp `outlineVariant` (60% alpha), padding inside rows `16dp` horizontal x `16dp` vertical.

## Buttons
* **Settings Gear Button**: Icon-only, 48dp touch target, top-right header.
* **Hero Hearing Button**: 224dp circular toggle button.
* **Volume Minus ("−")**: 56dp square touch target, disabled when volume ≤ 0.
* **Volume Plus ("+")**: 56dp square touch target, disabled when volume ≥ maximum allowed gain.
* **Microphone Row**: Full-width clickable row button (min 72dp height).
* **Audio Output Row**: Full-width clickable row button (min 72dp height).

## Controls
* Master Hearing Toggle (224dp switch).
* Volume Stepper Buttons (+ / − with 5% increments).
* Modal Dialog Triggers on device rows.

## Text Content (Exact Strings)
* Screen Title: `"Shrobon"`
* Header Settings Icon Description: `"Settings"`
* Hero Control Label: `"HEARING ASSISTANCE"`
* Hero Control States: `"ON"`, `"OFF"`, `"STARTING"`, `"PAUSED"`
* Status Texts: `"Ready to listen"`, `"Listening…"`, `"Preparing the live hearing loop…"`, `"Hearing Assistance stopped — audio device disconnected."`, `"Connect wired, USB, or Bluetooth headphones or a hearing device to use Hearing Assistance."`, `"Feedback detected. Move the phone farther away or lower the hearing volume."`, `"Microphone access is required for hearing assistance"`
* Volume: `"Hearing volume"`, `"%1$d%%"` (e.g. `"75%"`)
* Card Labels: `"Microphone"`, `"Audio output"`, `"Automatic Speech Enhancement"`, `"On"`, `"Off"`

## Hierarchy
1. **First Visual Anchor**: 224dp Hero Hearing Toggle Circle (dominant center mass).
2. **Second Visual Anchor**: Master volume percentage read-out ("75%") and volume buttons.
3. **Third Visual Anchor**: Audio Configuration Card at the bottom.
4. **Fourth Visual Anchor**: 11-bar dynamic audio meter and status text.

## Color Usage
* **Primary Emerald (`#006B4D`)**: Used for the active hero button background container (`#C7F3DE`), the live audio meter bars, the device status dot, and the "On" checkmark indicator.
* **Neutral Grey (`#404943` / `#707973`)**: Used for inactive hero button, inactive meter bars, chevrons, labels.
* **Error Crimson (`#BA1A1A`)**: Used for error notices (e.g. "This microphone/output combination is not supported...").

## Spacing / Density
Feels **balanced, spacious, and deliberate**. Elements have ample breathing room (24dp vertical gaps). The screen is not crowded, ensuring elderly or visually impaired users can easily distinguish tap targets without accidental mis-clicks.

## States
* **Hearing OFF**: Hero circle is grey `#E2E9E2` with text "OFF". Status text reads "Ready to listen". Meter bars rest at 4dp height in outline grey.
* **Hearing STARTING**: Hero text reads "STARTING". Status text reads "Preparing the live hearing loop…".
* **Hearing ACTIVE**: Hero circle is mint-tinted `#C7F3DE` with text "ON". Status text reads "Listening…". Audio meter bars actively bounce with voice input.
* **Hearing PAUSED (Media / Call / Thermal)**: Hero text reads "PAUSED". Status text updates to specific cause (e.g. "Paused while another app uses audio", "Paused during a call", "Paused while the phone cools down").
* **Device Disconnected / No Headphones**: Hero toggle resets to OFF. Status text shows crimson/warning label: "Connect wired, USB, or Bluetooth headphones or a hearing device to use Hearing Assistance."
* **Microphone Permission Denied**: Status text shows "Microphone access is required for hearing assistance".
* **Acoustic Feedback Detected**: Status text turns to alert message: "Feedback detected. Move the phone farther away or lower the hearing volume."

## What Currently Looks Basic
* **Hero Button Simplicity**: The 224dp central hero button is a flat single-color circle containing two plain stacked text labels. It lacks depth, icon integration, pulse animations, or tactile elevation.
* **Activity Meter Realism**: The 11-bar Canvas meter is simple geometric bars without frequency spectrum distribution or fluid gradients.
* **Volume Controls**: The volume stepper uses simple plain text "−" and standard material "+" icons rather than an intuitive radial dial or tactile slider.
* **Device Summary Rows**: Resembles standard preference list rows inside a card rather than modern device status widgets.

## Distinctive Existing Elements Worth Preserving
* **224dp Extra-Large Central Button**: Unambiguous, accessible hero control suitable for older adults.
* **Custom 11-Bar Animated Audio Meter**: Direct visual feedback that microphone audio is processing offline without recording.
* **Direct Battery Percentage Inside Device Row**: Custom Canvas pill battery indicator showing live Bluetooth earbud charge.

---

# SCREEN 2: Settings Screen (`SettingsScreen`)

## Purpose
Configuration center for audio DSP parameters, device selection, accessibility preferences, background runtime guidance, diagnostic logs, and application reset.

## Entry Point
Tapping the Settings gear icon in the top-right header of the Home screen.

## Overall Layout
A single-column vertical scroll list (`LazyColumn`) with `16dp` horizontal margins, `8dp` top padding, and `32dp` bottom clearance. From top to bottom:
1. **Header**: Back arrow icon button beside "Settings" title.
2. **"Hearing" Section Card**: Volume stepper row, Left/Right balance stepper row, Automatic Speech Enhancement toggle row.
3. **"Audio" Section Card**: Microphone picker row, Audio output picker row, Volume Booster toggle row, (Conditional) Booster Level stepper row.
4. **"Accessibility" Section Card**: Theme picker row, Text Size picker row, High Contrast toggle row, Haptic Feedback toggle row, Language picker row.
5. **"Behavior" Section Card**: Start when audio device connects toggle row, Background & battery guidance row.
6. **"Advanced" Section Card**: Enable Advanced Settings toggle row, (Conditional) Left volume stepper row, Right volume stepper row, Extended Gain toggle row.
7. **"About" Section Card**: Licenses row, Privacy row, Diagnostic logs row (copies logs to clipboard), Reset All Settings row (red destructive text).
8. **Footer**: 2 centered disclaimers ("Processing happens locally on your phone.", "Made by Mahmud Darwish, Made in 🇧🇩 Bangladesh").

## Visual Structure
```
+-------------------------------------------------------+
| [<-] Settings                                         |  <-- Header (Back button + Title)
|                                                       |
| HEARING                                               |  <-- Section Title (Emerald 14sp)
| +---------------------------------------------------+ |
| | Hearing volume                          75%   - + | |  <-- Card 1: Hearing Settings
| |---------------------------------------------------| |
| | Left/Right balance                 Centered   - + | |
| |---------------------------------------------------| |
| | Automatic Speech Enhancement             [ ===O ] | |
| +---------------------------------------------------+ |
|                                                       |
| AUDIO                                                 |  <-- Section Title
| +---------------------------------------------------+ |
| | Microphone                      Automatic       > | |  <-- Card 2: Audio Devices & Boost
| |---------------------------------------------------| |
| | Audio output                    Wired Headset   > | |
| |---------------------------------------------------| |
| | Volume Booster                           [ O=== ] | |
| +---------------------------------------------------+ |
|                                                       |
| ACCESSIBILITY                                         |  <-- Section Title
| +---------------------------------------------------+ |
| | Theme                              System       > | |  <-- Card 3: Theme, Font, Lang
| |---------------------------------------------------| |
| | Text Size                          Normal       > | |
| |---------------------------------------------------| |
| | High Contrast                            [ O=== ] | |
| |---------------------------------------------------| |
| | Haptic Feedback                          [ O=== ] | |
| |---------------------------------------------------| |
| | Language                       System default   > | |
| +---------------------------------------------------+ |
|                                                       |
| BEHAVIOR                                              |  <-- Section Title
| +---------------------------------------------------+ |
| | Start when audio device connects         [ O=== ] | |  <-- Card 4: Auto-start & Battery
| |---------------------------------------------------| |
| | Background and battery guidance      Not reviewed > |
| +---------------------------------------------------+ |
|                                                       |
| ADVANCED                                              |  <-- Section Title
| +---------------------------------------------------+ |
| | Enable Advanced Settings                 [ O=== ] | |  <-- Card 5: Advanced (Collapsible)
| +---------------------------------------------------+ |
|                                                       |
| ABOUT                                                 |  <-- Section Title
| +---------------------------------------------------+ |
| | Licenses                                        > | |  <-- Card 6: About & Reset
| |---------------------------------------------------| |
| | Privacy                                         > | |
| |---------------------------------------------------| |
| | Diagnostic logs               Copy local technical| |
| |---------------------------------------------------| |
| | Reset All Settings (Red text)                   > | |
| +---------------------------------------------------+ |
|                                                       |
|        Processing happens locally on your phone.      |  <-- Footer text 1
|      Made by Mahmud Darwish, Made in 🇧🇩 Bangladesh    |  <-- Footer text 2
+-------------------------------------------------------+
```

## Header
* **Back Button**: 48dp touch target with `Icons.AutoMirrored.Filled.ArrowBack`.
* **Title**: "Settings" (`headlineSmall` 20sp SemiBold, color `onBackground`).
* **Height**: 56dp.

## Components & Sections

### Section Structure (`ShrobonSection`)
Every settings group is wrapped in `ShrobonSection`, which renders:
* Section Title: 14sp SemiBold (`titleSmall`), colored `primary` (`#006B4D`), padded `4dp` horizontally.
* Spacing: `8dp` vertical gap.
* Section Card (`ShrobonCard`): 12dp rounded surface containing preference rows separated by `ShrobonDivider`.

### Group 1: Hearing
1. **Hearing Volume Row** (`ShrobonStepperRow`):
   * Title: "Hearing volume" (`bodyLarge` 16sp).
   * Value: "75%" (`titleMedium` 16sp).
   * Stepper: Text buttons "−" and "+" (48dp touch target) adjusting volume in 5% increments.
2. **Left/Right Balance Row** (`ShrobonStepperRow`):
   * Title: "Left/Right balance".
   * Value: "Centered", "10% left", or "20% right" (`balanceLabel`).
   * Stepper: "−" shifts 10% left (to -100%), "+" shifts 10% right (to +100%).
3. **Automatic Speech Enhancement Row** (`ShrobonToggleRow`):
   * Title: "Automatic Speech Enhancement".
   * Summary: "Reduces background noise offline, then applies speech-focused equalization" (`bodyMedium` 14sp, `onSurfaceVariant`).
   * Control: Material 3 `Switch` on the right.

### Group 2: Audio
1. **Microphone Picker Row** (`ShrobonPreferenceRow`):
   * Title: "Microphone".
   * Summary: Selected mic name (e.g. "Automatic", "Phone microphone").
   * Trailing: Right chevron arrow (`ArrowForward`). Opens `AudioDevicePickerDialog`.
2. **Audio Output Picker Row** (`ShrobonPreferenceRow`):
   * Title: "Audio output".
   * Summary: Selected output name.
   * Trailing: Battery Indicator (if Bluetooth connected) OR right chevron arrow.
3. **Volume Booster Toggle Row** (`ShrobonToggleRow`):
   * Title: "Volume Booster".
   * Summary: "Adds conservative gain before the always-on safety limiter".
   * Control: `Switch`. Toggling ON opens the `BoosterPreviewDialog` safety modal.
4. **Booster Level Row** (*Conditional - visible only when Booster is enabled*):
   * Title: "Booster level".
   * Value: "1 / 3" (or up to "5 / 5" if Extended Gain is active).
   * Stepper: "−" and "+" buttons.

### Group 3: Accessibility
1. **Theme Row** (`ShrobonPreferenceRow`): Summary shows "System", "Light", or "Dark".
2. **Text Size Row** (`ShrobonPreferenceRow`): Summary shows "Normal", "Large", or "Extra Large".
3. **High Contrast Row** (`ShrobonToggleRow`): Switch toggling high contrast theme.
4. **Haptic Feedback Row** (`ShrobonToggleRow`): Switch toggling haptic vibrations on tap.
5. **Language Row** (`ShrobonPreferenceRow`): Summary shows e.g. "🇺🇸 English", "🇧🇩 বাংলা", "🇮🇳 हिन्दी", "🇨🇳 简体中文", etc.

### Group 4: Behavior
1. **Start when audio device connects Row** (`ShrobonToggleRow`): Switch enabling automatic background start upon headphone insertion.
2. **Background and battery guidance Row** (`ShrobonPreferenceRow`): Summary shows "Reviewed" or "Not reviewed". Opens `GuidanceDialog`.

### Group 5: Advanced
1. **Enable Advanced Settings Row** (`ShrobonToggleRow`): Switch revealing channel volumes and extended gain.
2. **Left Volume Row** (*Conditional*): Independent 0–100% left channel stepper.
3. **Right Volume Row** (*Conditional*): Independent 0–100% right channel stepper.
4. **Extended Gain Row** (*Conditional*): Switch unlocking booster levels 4 and 5. Toggling ON triggers `ExtendedGainWarningDialog`.

### Group 6: About
1. **Licenses Row** (`ShrobonPreferenceRow`): Navigates to `LicensesScreen`.
2. **Privacy Row** (`ShrobonPreferenceRow`): Navigates to `PrivacyScreen`.
3. **Diagnostic Logs Row** (`ShrobonPreferenceRow`): Copies anonymized local memory logs to Android system clipboard and displays Toast: `"Diagnostic logs copied"`.
4. **Reset All Settings Row** (`ShrobonPreferenceRow`): Red text (`colorScheme.error`). Opens `ResetConfirmationDialog`.

### Footer Content
* Center-aligned text block:
  * `"Processing happens locally on your phone."` (`bodyMedium` 14sp, `onSurfaceVariant`).
  * `"Made by Mahmud Darwish, Made in 🇧🇩 Bangladesh"` (`bodyMedium` 14sp, `onSurfaceVariant`).

## Cards / Containers
6 distinct full-width `ShrobonCard` surfaces grouped under colored section headers.

## Controls
* Switches on all toggle rows.
* Stepper buttons on volume, balance, and booster rows.
* Modal dialog triggers on selection rows.

## Spacing / Density
**High density, highly structured**. Spacing between sections is 24dp; rows within cards are separated by 1dp dividers with min 68dp touch targets.

## What Currently Looks Basic
* **Repetitive List Rows**: Every single configuration is an identical list row with a switch or a chevron. There is no visual variety (no visual sliders, no segmented pill selectors, no radio tiles).
* **Section Headers**: Plain text headers ("HEARING", "AUDIO") with no icons.
* **Stepper UX**: Stepper buttons require repeated taps to change numbers; no long-press drag slider exists.

## Distinctive Existing Elements
* **Clean Grouped Card Architecture**: Settings are neatly categorized into discrete 12dp rounded cards rather than an endless ungrouped list.
* **Safety Gating on Volume Booster & Extended Gain**: Prevent accidental hearing damage by requiring explicit modal dialog preview confirmation.

---

# SCREEN 3: Open Source Licenses Screen (`LicensesScreen`)

## Purpose
Displays open-source legal attributions and lists all third-party libraries integrated into Shrobon.

## Entry Point
Tapping "Licenses" in the About section of `SettingsScreen`.

## Overall Layout
Single-column vertically scrolling page wrapped in `InformationScreen`.
1. **Header**: Back arrow icon button beside "Licenses" title.
2. **Intro Paragraph**: General open-source statement.
3. **Component List Paragraph**: Interpunct-separated list of libraries.
4. **License Notice Paragraph**: Apache 2.0 / MIT legal disclaimer.

## Visual Structure
```
+-------------------------------------------------------+
| [<-] Licenses                                         |  <-- Header
|                                                       |
| Shrobon uses open-source Android libraries.           |  <-- Intro (bodyLarge 16sp)
|                                                       |
| AndroidX · Jetpack Compose · Material 3 ·             |  <-- Component list (bodyLarge 16sp)
| Navigation Compose · Preferences DataStore ·          |
| Oboe · DeepFilterNet3 · Tract                         |
|                                                       |
| These components are provided under their respective  |  <-- Notice (bodyMedium 14sp)
| open-source licenses. Full notices are included in    |
| the project license files.                            |
+-------------------------------------------------------+
```

## Header
* Back button (`Icons.AutoMirrored.Filled.ArrowBack`) + Title "Licenses" (`headlineSmall` 20sp SemiBold).

## Text Content (Exact Strings)
* Title: `"Licenses"`
* Intro: `"Shrobon uses open-source Android libraries."`
* Components: `"AndroidX · Jetpack Compose · Material 3 · Navigation Compose · Preferences DataStore · Oboe · DeepFilterNet3 · Tract"`
* Notice: `"These components are provided under their respective open-source licenses. Full notices are included in the project license files."`

## Spacing & Density
**Sparse / Minimalist**. Raw text paragraphs with 24dp vertical spacing.

## What Currently Looks Basic
* Plain text dump without individual cards, expandable license terms, repository links, or version tags for each library.

---

# SCREEN 4: Privacy Policy Screen (`PrivacyScreen`)

## Purpose
Informs the user about Shrobon's offline privacy commitment, confirming zero microphone recording, zero telemetry, and zero network upload.

## Entry Point
Tapping "Privacy" in the About section of `SettingsScreen`.

## Overall Layout
Single-column vertically scrolling page wrapped in `InformationScreen`.
1. **Header**: Back arrow icon button beside "Privacy" title.
2. **Prominent Guarantee Banner Text**: Green bold statement confirming local processing.
3. **Privacy Policy Body**: Detailed paragraph explaining data handling.

## Visual Structure
```
+-------------------------------------------------------+
| [<-] Privacy                                          |  <-- Header
|                                                       |
| Processing happens locally on your phone.             |  <-- Green SemiBold (titleMedium 16sp)
|                                                       |
| Shrobon does not record or upload microphone audio.   |  <-- Body paragraph (bodyLarge 16sp)
| It includes no analytics or telemetry, and its        |
| hearing processing is designed to work offline.       |
+-------------------------------------------------------+
```

## Text Content (Exact Strings)
* Title: `"Privacy"`
* Highlight: `"Processing happens locally on your phone."` (Color: `primary` `#006B4D`, `titleMedium` 16sp SemiBold).
* Details: `"Shrobon does not record or upload microphone audio. It includes no analytics or telemetry, and its hearing processing is designed to work offline."` (`bodyLarge` 16sp).

## Spacing & Density
**Sparse / Extremely Plain**. Just two text blocks on a white surface.

## What Currently Looks Basic
* Looks like an unstyled raw placeholder rather than an official privacy pledge or verified security badge.

---

# 3. DIALOGS, SHEETS & OVERLAYS

All dialogs are built using Material 3 `AlertDialog` with `16dp` rounded corners (`shapes.large`), `surface` background, and `primary` action buttons.

---

### 1. Audio Device Picker Dialog (`AudioDevicePickerDialog`)
* **Trigger**: Tapping Microphone or Audio Output selector rows on Home or Settings.
* **Title**: "Microphone" or "Audio output".
* **Content**: Vertically scrolling list (`LazyColumn`) of selectable options:
  * First item: "Automatic" (system route).
  * Subsequent items: Enumerated hardware options (e.g. "Phone microphone", "Wired headset microphone", "USB microphone", "Bluetooth audio", "Hearing device"). Each row displays a radio button, device label, and optional Bluetooth battery percentage pill.
* **Dismiss Button**: Text button "Cancel".

---

### 2. Bluetooth Latency Warning Dialog (`BluetoothLatencyDialog`)
* **Trigger**: Automatic on Home screen when an active Bluetooth output device is connected and its warning key has not yet been acknowledged.
* **Title**: "Bluetooth audio delay" (`R.string.bluetooth_delay_title`).
* **Body**: "Your current audio device may have noticeable delay. Hearing enhancement will still work." (`R.string.bluetooth_delay_message`).
* **Action Button**: Text button "Got it" (`R.string.got_it`).

---

### 3. Selection Dialogs: Theme / Text Size / Language (`SelectionDialog`)
* **Trigger**: Tapping Theme, Text Size, or Language rows in Settings Accessibility card.
* **Title**: "Theme", "Text Size", or "Language".
* **Content**: List of radio button rows (`heightIn(min = 56.dp)`):
  * **Theme Options**: System, Light, Dark.
  * **Text Size Options**: Normal, Large, Extra Large.
  * **Language Options**: System default, 🇺🇸 English, 🇧🇩 বাংলা, 🇮🇳 हिन्दी, 🇨🇳 简体中文, 🇮🇹 Italiano, 🇪🇸 Español, 🇸🇦 العربية, 🇹🇷 Türkçe.
* **Dismiss Button**: "Cancel".

---

### 4. Volume Booster Preview & Safety Modal (`BoosterPreviewDialog`)
* **Trigger**: Toggling "Volume Booster" ON in Settings.
* **Title**: "Preview Volume Booster".
* **Body Elements**:
  1. Sample Sentence: `"This is a preview of your hearing volume."`
  2. Booster Level Stepper: Filled tonal icon buttons "−" and "+" surrounding the active level label (`"1 / 3"`).
  3. "Play preview" Button: Full-width button triggering offline Text-to-Speech playback through headphones at the requested booster gain.
  4. Error notice if headphones disconnected: `"Connect wired, USB, or Bluetooth headphones or a hearing device to use Hearing Assistance."` (red text).
* **Confirm Button**: `"Enable booster"` (enabled only when headphones are plugged in).
* **Dismiss Button**: `"Cancel"`.

---

### 5. Extended Gain Safety Warning Dialog (`ExtendedGainWarningDialog`)
* **Trigger**: Toggling "Extended Gain" ON in Advanced Settings.
* **Title**: "Extended Gain".
* **Body**: `"Higher volume can damage your hearing and may damage headphones or speakers. Use the lowest level that allows you to hear comfortably."`
* **Confirm Button**: Filled button `"I Understand"`.
* **Dismiss Button**: Text button `"Cancel"`.

---

### 6. Background Battery Guidance Dialog (`GuidanceDialog`)
* **Trigger**: Tapping "Background and battery guidance" in Settings Behavior card.
* **Title**: "Background and battery guidance".
* **Body**:
  * Explanation text: `"Android may restrict long-running hearing assistance in the background. Review the system battery settings if Shrobon stops unexpectedly. Shrobon will never bypass Android safety controls."`
  * Toggle Row: "I Understand" switch.
* **Confirm Button**: Text button `"Done"`.

---

### 7. Reset Confirmation Dialog (`ResetConfirmationDialog`)
* **Trigger**: Tapping red "Reset All Settings" row in Settings About card.
* **Title**: "Reset All Settings".
* **Body**: `"Reset every Shrobon preference to its default value? This cannot be undone."`
* **Confirm Button**: Red text button `"Reset"` (`colorScheme.error`).
* **Dismiss Button**: Text button `"Cancel"`.

---

### 8. System Foreground Notification Overlay (`HearingService`)
* **Trigger**: Active when Hearing Assistance service is running in the background.
* **Channel**: "Hearing assistance" (Importance: LOW, silent).
* **Icon**: `R.drawable.ic_hearing_notification`.
* **Title**: `"Shrobon — Hearing Assistance ON"` or `"Shrobon — Hearing Assistance Paused"`.
* **Body**: `"Processing happens locally on your phone."` (or `"Feedback detected..."` if acoustic feedback occurs).
* **Actions**: Interactive notification action button: `"Pause"` or `"Resume"`. Tapping body opens `MainActivity`.

---

# 4. NAVIGATION MAP & ROUTING ARCHITECTURE

```
[ App Launch ]
      │
      ▼
┌──────────────┐
│  HomeScreen  │ ("home")
└──────┬───────┘
       │
       ├─────────────────────────┬───────────────────────────┐
       │ (Tap Gear Icon)         │ (Tap Mic Row)             │ (Tap Output Row)
       ▼                         ▼                           ▼
┌──────────────────┐    ┌─────────────────────┐    ┌─────────────────────┐
│  SettingsScreen  │    │ AudioDevicePicker   │    │ AudioDevicePicker   │
│  ("settings")    │    │ [Microphone Modal]  │    │ [Output Modal]      │
└────────┬─────────┘    └─────────────────────┘    └─────────────────────┘
         │
         ├────────────────────────────────────────┬────────────────────────────────────────┐
         │ (Tap "Licenses")                       │ (Tap "Privacy")                        │ (Tap Setting / Safety rows)
         ▼                                        ▼                                        ▼
┌──────────────────┐                     ┌──────────────────┐                     ┌────────────────────────────────┐
│  LicensesScreen  │                     │  PrivacyScreen   │                     │ Modal Dialogs:                 │
│  ("licenses")    │                     │  ("privacy")     │                     │ • SelectionDialog (Theme/Size) │
└──────────────────┘                     └──────────────────┘                     │ • SelectionDialog (Language)   │
                                                                                  │ • BoosterPreviewDialog         │
                                                                                  │ • ExtendedGainWarningDialog    │
                                                                                  │ • GuidanceDialog               │
                                                                                  │ • ResetConfirmationDialog      │
                                                                                  └────────────────────────────────┘
```

---

# 5. REUSABLE COMPONENT INVENTORY

### 1. `ShrobonScreenHeader`
* **File**: `com.shrobon.ui.components.ShrobonHeader.kt`
* **Visuals**: Full-width 56dp row. Left-aligned title (`headlineMedium` 24sp on Home, `headlineSmall` 20sp when back button is present). Optional left `IconButton` with back arrow; optional right `actions` slot.
* **Usage**: `HomeScreen`, `SettingsScreen`, `LicensesScreen`, `PrivacyScreen`.

### 2. `ShrobonCard`
* **File**: `com.shrobon.ui.components.ShrobonCards.kt`
* **Visuals**: Material 3 `Surface` with `12dp` rounded corners (`shapes.medium`), `surface` white color, `1dp` tonal elevation, and 1dp subtle outline (`outlineVariant.copy(alpha = 0.6f)`).
* **Usage**: Encloses all grouped rows in `HomeScreen` and all sections in `SettingsScreen`.

### 3. `ShrobonSection`
* **File**: `com.shrobon.ui.components.ShrobonCards.kt`
* **Visuals**: Pairs a 14sp SemiBold uppercase/title label in `primary` emerald color with an enclosed `ShrobonCard` beneath it (8dp vertical gap).
* **Usage**: Standard wrapper for all 6 categories in `SettingsScreen`.

### 4. `ShrobonPreferenceRow`
* **File**: `com.shrobon.ui.components.ShrobonPreferenceRow.kt`
* **Visuals**: Clickable list row (min 68dp height, 16dp horizontal padding) with primary title (`bodyLarge` 16sp), optional subtitle (`bodyMedium` 14sp), and trailing right chevron arrow (`Icons.AutoMirrored.Filled.ArrowForward`) or custom composable slot.
* **Usage**: Used for pickers, dialog triggers, and external page links across `SettingsScreen`.

### 5. `ShrobonToggleRow`
* **File**: `com.shrobon.ui.components.ShrobonPreferenceRow.kt`
* **Visuals**: Toggleable list row (min 68dp height) with title, optional summary, and right-aligned Material 3 `Switch`.
* **Usage**: Used for all boolean preferences (Speech Enhancement, Booster, High Contrast, Haptics, Auto-start, Advanced Mode, Extended Gain).

### 6. `ShrobonStepperRow`
* **File**: `com.shrobon.ui.components.ShrobonPreferenceRow.kt`
* **Visuals**: Two-line list row: Top title, Bottom row with "−" TextButton (min 48dp), centered value string (`titleMedium`), and "+" TextButton (min 48dp).
* **Usage**: Hearing volume, Left/Right balance, Left/Right channel volume, and Booster level in `SettingsScreen`.

### 7. `ShrobonDivider`
* **File**: `com.shrobon.ui.components.ShrobonPreferenceRow.kt`
* **Visuals**: Hairline `HorizontalDivider` tinted with `outlineVariant.copy(alpha = 0.6f)`.
* **Usage**: Row separator inside all `ShrobonCard` containers.

### 8. `ShrobonBatteryIndicator`
* **File**: `com.shrobon.ui.components.ShrobonBatteryIndicator.kt`
* **Visuals**: Custom 52dp x 26dp Canvas element drawing a pill battery with 1.5dp rounded border, terminal tip, mint fill level, and 9sp bold percentage overlay.
* **Usage**: Audio output rows in `HomeScreen`, `SettingsScreen`, and `AudioDevicePickerDialog`.

---

# 6. DESIGN TOKEN SUMMARY

| Token Name | Current Value / Implementation | Primary Semantic Role in UI |
| :--- | :--- | :--- |
| **`PrimaryLight`** | `#006B4D` (Emerald Green) | Active toggle states, audio meter, section headers, checkmarks |
| **`PrimaryContainerLight`** | `#C7F3DE` (Pale Mint) | Background fill for 224dp Hero Toggle when Hearing is active |
| **`BackgroundLight`** | `#F7F9F7` (Clean Off-White) | App canvas background |
| **`SurfaceLight`** | `#FFFFFF` (Pure White) | Card and dialog surface |
| **`SurfaceVariantLight`** | `#E2E9E2` (Soft Slate-Grey) | Background fill for 224dp Hero Toggle when Hearing is OFF |
| **`OnBackgroundLight`** | `#181C1A` (Near Black Charcoal) | Screen titles, prominent headers, volume text |
| **`OnSurfaceVariantLight`**| `#404943` (Mid Grey) | Secondary text, summaries, chevron icons, inactive meter bars |
| **`OutlineVariantLight`** | `#C0C9C2` (60% Alpha: `0x99C0C9C2`) | Hairline borders for cards and horizontal row dividers |
| **`ErrorLight`** | `#BA1A1A` (Crimson Red) | Reset all settings text, error banners, missing headphone alerts |
| **`Card Shape`** | `RoundedCornerShape(12.dp)` | Standard card container corner radius |
| **`Hero Button Shape`** | `CircleShape` (`50%` / 224dp) | Circular hearing assistance hero push button |
| **`Dialog Shape`** | `RoundedCornerShape(16.dp)` | Material 3 Alert Dialog container |
| **`Screen Padding`** | `16.dp` horizontal / `24.dp` vertical | Screen margins and inter-card gaps |
| **`Min Touch Target`** | `48.dp` | Enforced touch target minimum for all interactive elements |
| **`Card Row Min Height`**| `68.dp` to `72.dp` | Standard vertical height of clickable preference & selector rows |

---

# 7. SCREEN SUMMARY TABLE

| Screen Name | Main Purpose | Main Visual Components | Visual Density | Current Visual Character |
| :--- | :--- | :--- | :--- | :--- |
| **`HomeScreen`** | Master hearing toggle, volume adjustment, live audio meter, device routing status | 56dp Header, Device status dot, 224dp Circular Hero Button, 11-bar Canvas Audio Meter, 3-button Volume Stepper cluster, 3-row Audio Configuration Card | Medium | Clean, spacious, clinical; dominated by the large central circle |
| **`SettingsScreen`** | Full DSP parameter tuning, hardware pickers, accessibility scaling, behavior & safety settings | 56dp Header, 6 grouped `ShrobonCard` sections with 15+ preference/toggle/stepper rows, 2-line footer | High | Highly functional, repetitive, standard Android preference layout |
| **`LicensesScreen`** | Third-party open source attribution notices | 56dp Header, 3 plain body text blocks | Low / Sparse | Minimalist, unstyled plain text document |
| **`PrivacyScreen`** | Offline privacy policy and zero-recording guarantee | 56dp Header, 1 green bold title, 1 descriptive paragraph | Low / Sparse | Very plain, lacks official badge/pledge styling |

---

# 8. FINAL DESIGN OBSERVATIONS & CRITICAL AUDIT

## Current UI Character
Shrobon presents as a **clean, sober, clinical, and native Android utility**. It strictly adheres to Material 3 design patterns, featuring 12dp rounded cards, standard switches, and a calm emerald-tinted color scheme that feels medically appropriate for an assistive hearing tool. Visual density is well balanced on the Home screen with generous touch targets (48dp–72dp), but becomes dense and repetitive on the Settings screen. The visual hierarchy on the Home screen is clear, led immediately by the 224dp central hero button, though the visual design across child screens relies heavily on generic list rows. Overall, the app feels highly functional and reliable, but visually plain and under-designed.

---

## TOP 10 VISUAL WEAKNESSES

1. **Overly Plain 224dp Hero Button**: The central hearing toggle is a flat two-tone circle containing plain centered text ("HEARING ASSISTANCE / ON"), lacking subtle gradients, icon integration, depth, or animated pulse rings.
2. **Repetitive Settings List Pattern**: Settings consists of 15+ visually identical stacked rows; complex parameters like Left/Right balance, Left/Right volume, and theme selection have no dedicated visual widgets (e.g. balance sliders, channel meters, visual theme tiles).
3. **Clunky Stepper-Only Volume Controls**: Both on Home and Settings, volume is controlled solely via small "+" and "−" tap buttons rather than an intuitive continuous arc/radial dial, slider, or touch-draggable track.
4. **Basic Equalizer / Activity Meter**: The 11 vertical Canvas bars provide basic visual feedback but look like rudimentary blocks rather than a smooth, refined audio waveform or clinical spectrum analyzer.
5. **Lack of Section Iconography**: Settings section titles ("HEARING", "AUDIO", "ACCESSIBILITY", "BEHAVIOR", "ADVANCED", "ABOUT") are plain colored text without leading category icons to assist visual scanning.
6. **Unstyled Legal / Privacy Screens**: `LicensesScreen` and `PrivacyScreen` are raw text dumps without card framing, expandable component accordions, or visual verification badges.
7. **No Device Visual Distinction**: Wired headphones, USB audio, and Bluetooth earbuds all appear as identical text labels in a dropdown rather than displaying distinct device illustrations or connection icons.
8. **Static Device Status Indicator**: The top status indicator on the Home screen is merely a small 10dp square with text; it does not feel like an integrated system status pill or dynamic connection pill.
9. **Binary Typography Scale**: Font styling relies almost exclusively on system default `SansSerif` in Regular (400) and SemiBold (600), creating an uninspired, purely default-Android aesthetic.
10. **Lack of Micro-Interactions & Transitions**: Screen transitions and state activations are abrupt cuts without smooth fluid micro-animations (e.g., soundwave ripple on toggle activation, smooth card expansions).

---

## TOP 5 ELEMENTS WORTH PRESERVING

1. **224dp Extra-Large Hero Touch Target**: The oversized circular toggle button is exceptionally accessible for elderly users and individuals with motor control challenges.
2. **Restrained Clinical Emerald Palette**: The emerald `#006B4D` and pale mint `#C7F3DE` palette looks calm, professional, and trustworthy, avoiding generic blue tech tropes and harsh dark modes.
3. **Grouped Card Sectioning Architecture**: Enclosing related settings within discrete 12dp rounded cards (`ShrobonCard`) creates clear mental groupings and prevents visual chaos.
4. **Live Battery Indicator Inside Audio Device Rows**: The custom-drawn Canvas pill battery indicator provides immediate, accessible device telemetry directly on the dashboard.
5. **Proactive Safety Gating Overlays**: The mandatory preview audio verification and confirmation dialogs for high volume booster levels and extended gain protect user hearing without obstructing access.
