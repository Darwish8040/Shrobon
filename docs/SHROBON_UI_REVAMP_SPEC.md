# Shrobon UI Revamp Specification

## Purpose

This document is an implementation-ready redesign brief for the existing Shrobon Android app.

The goal is a full visual and copy revamp while preserving the app's current functionality, safety logic, offline-first behavior, and simple navigation.

The redesign must be especially comfortable for older adults and people with reduced vision, reduced dexterity, or low familiarity with smartphone interfaces.

This is not a request for a trendy redesign. The app should feel calm, clear, trustworthy, native to Android, and purpose-built for hearing assistance.

Use the installed skills during implementation:

- `impeccable`
- `unslop-ui`
- `unslop-text`
- `no-ai-slop`

Do not replace the app with a generic template. Do not introduce unnecessary visual complexity.

---

# 1. Core Design Direction

## Design personality

Shrobon should feel:

- calm
- reassuring
- simple
- accessible
- medically responsible without feeling clinical or sterile
- native to Android
- easy to understand at a glance
- visually distinctive enough to feel like a real product
- restrained rather than decorative

Avoid:

- glassmorphism
- gradients for decoration
- glow effects
- oversized marketing-style typography
- excessive cards
- excessive pills
- decorative badges
- tiny helper text
- dense dashboards
- hidden gestures
- novelty controls
- ambiguous icons without labels
- color-only state communication
- animation that does not communicate state
- generic AI-style copy
- technical wording where plain language is possible

The interface should prioritize confidence over visual spectacle.

---

# 2. Accessibility Requirements

These requirements are mandatory.

## Larger default type

The current app relies heavily on 14sp and 16sp text. Increase the default visual size.

Recommended base sizes:

| Role | New Recommended Size | Weight |
|---|---:|---|
| Main app title | 28sp | SemiBold |
| Child screen title | 24sp | SemiBold |
| Large control value | 30sp to 32sp | SemiBold |
| Section heading | 18sp | SemiBold |
| Primary row title | 18sp | Medium |
| Body text | 17sp to 18sp | Regular |
| Secondary/helper text | 15sp to 16sp | Regular |
| Button label | 17sp to 18sp | SemiBold |
| Small metadata | 14sp minimum | Regular or Medium |

Do not use 11sp or 12sp for important visible information.

The current custom battery percentage should also be increased if space allows.

### Default text-size preference

For new installations, set the default text-size preference to the current `Large` setting, or redefine the normal baseline so it visually matches the existing `Large` option.

Existing users should not have their explicit text-size preference silently overridden if migration would be disruptive.

The app should still support:

- Standard
- Large
- Extra Large

However, Standard itself must remain readable and should no longer feel small.

## Touch targets

Minimum interactive touch target:

- 56dp preferred
- 48dp absolute minimum

Use 60dp to 64dp for major controls such as volume adjustment and primary actions.

## Row heights

Settings rows should generally be:

- 76dp minimum for single-line rows
- 88dp to 104dp for rows with supporting text

Avoid cramped settings.

## Contrast

Text and controls must remain readable in both light and dark themes.

Do not rely only on green, amber, or red to communicate state.

Always pair color with at least one of:

- text
- icon
- shape
- state label

## Motion

Keep animations subtle.

Respect Android reduced-motion or animator-duration settings where possible.

Do not use pulsing animation continuously when Hearing Assistance is off.

When active, motion should be slow and functional, not decorative.

## Language

Use plain words.

Prefer direct labels that explain the action.

Avoid technical DSP vocabulary unless it is in Advanced Settings.

---

# 3. Revised Color System

Keep Shrobon's emerald identity. It is one of the stronger parts of the current design.

The main change is to reduce the green tint on every surface. Green should communicate active state, selection, progress, or brand identity, not become the background of every card.

## Light theme

| Role | Color |
|---|---|
| Background | `#F5F7F5` |
| Surface | `#FFFFFF` |
| Surface secondary | `#EEF2EF` |
| Primary text | `#17201B` |
| Secondary text | `#536059` |
| Primary emerald | `#006B4D` |
| Primary pressed | `#00543D` |
| Primary container | `#D5F3E4` |
| On primary container | `#073B2B` |
| Divider | `#D8DFDA` |
| Border | `#CCD5CF` |
| Warning | `#8A5A00` |
| Warning container | `#FFF0CF` |
| Error | `#B3261E` |
| Error container | `#FDE0DD` |
| Disabled content | `#8D9891` |

## Dark theme

| Role | Color |
|---|---|
| Background | `#0D1210` |
| Surface | `#151B18` |
| Surface secondary | `#1C2420` |
| Primary text | `#F0F4F1` |
| Secondary text | `#B2BDB6` |
| Primary emerald | `#67DBAC` |
| Primary pressed | `#8CE9C3` |
| Primary container | `#113A2D` |
| On primary container | `#B8F5D9` |
| Divider | `#303B35` |
| Border | `#3B4841` |
| Warning | `#F4C66B` |
| Warning container | `#3B2C10` |
| Error | `#FFB4AB` |
| Error container | `#40201D` |
| Disabled content | `#6F7B74` |

## Color usage rules

Use emerald for:

- active Hearing Assistance state
- enabled switches
- selected controls
- confirmed connected status
- progress or live audio activity
- section heading accent where helpful

Do not use emerald for:

- every card background
- every icon
- every divider
- decorative text
- inactive states

Use neutral surfaces for most content.

Use amber for attention states such as:

- selected device unavailable
- Bluetooth delay warning
- configuration needs attention

Use red only for:

- errors
- hearing safety warnings where danger is immediate
- destructive actions

---

# 4. Shape and Surface System

The current 12dp cards are acceptable, but the app uses grouped surfaces too uniformly.

## Recommended shape scale

- 8dp: small buttons and compact containers
- 12dp: standard grouped settings surface
- 16dp: important cards or dialogs
- 24dp: rare, large expressive surfaces only
- CircleShape: hero hearing control and circular icon buttons

## Surface rules

A card must communicate grouping.

Do not put every row inside an individual card.

Prefer:

- one neutral grouped surface per logical section
- clear spacing between sections
- dividers inside large groups
- open layout for major Home controls

Avoid nesting cards.

Avoid strong borders around every surface.

Use either:

- subtle border
- slight tonal difference

not both unless the distinction is necessary.

---

# 5. Typography System

Use the Android system sans-serif font unless there is a strong reason to add another family.

The goal is improved scale, weight hierarchy, and readability rather than branding through a custom typeface.

## Proposed typography

### `headlineMedium`
- 28sp
- 34sp line height
- SemiBold
- Home title

### `headlineSmall`
- 24sp
- 30sp line height
- SemiBold
- Settings and child-page title

### `titleLarge`
- 21sp
- 28sp line height
- SemiBold
- Major status and control title

### `titleMedium`
- 18sp
- 24sp line height
- SemiBold
- Section titles and important values

### `bodyLarge`
- 18sp
- 26sp line height
- Regular
- Setting titles, main body text

### `bodyMedium`
- 16sp
- 23sp line height
- Regular
- Supporting descriptions

### `bodySmall`
- 14sp
- 20sp line height
- Regular
- Non-critical metadata only

### `labelLarge`
- 17sp
- 22sp line height
- SemiBold
- Buttons and state labels

### `labelMedium`
- 15sp
- 20sp line height
- Medium
- Secondary labels

Do not use all caps for long text.

Use sentence case throughout most of the app.

---

# 6. Home Screen Full Redesign

## Main goal

The Home screen should answer four questions immediately:

1. Is hearing assistance on?
2. Is my audio device ready?
3. How loud is it?
4. Where can I change the important settings?

The screen should remain simple enough that an older user can learn it in minutes.

## New visual hierarchy

From top to bottom:

1. Header
2. Device readiness status
3. Main Hearing Assistance control
4. Listening state and audio activity
5. Hearing volume
6. Device controls
7. Speech clarity toggle/status

Do not add more sections than this.

---

## 6.1 Header

### Current problem

The existing header is functional but visually plain.

### New design

Left:

**Shrobon**

28sp SemiBold.

Under the title, optionally show a short 16sp subtitle only if useful:

**Hearing assistance**

Do not show this subtitle if it creates clutter.

Right:

Large 56dp settings icon button.

Use:

- 28dp settings icon
- visible pressed state
- TalkBack label: "Open settings"

Keep the header flat. No card and no shadow.

---

## 6.2 Device readiness status

### Current problem

The screenshot shows a green status dot beside:

> Selected device is unavailable

This is contradictory. Green implies success even though the message describes a problem.

### New design

Use a full-width status row below the header.

Connected example:

**Audio ready**  
Bluetooth hearing device connected

Visuals:

- small green check-circle icon
- primary text 18sp Medium
- secondary text 15sp to 16sp

Unavailable example:

**Audio device unavailable**  
Choose another output device to start hearing assistance.

Visuals:

- amber attention icon
- amber icon or small indicator
- neutral text
- optional trailing button: **Choose**

Do not use a green indicator for an unavailable device.

Do not use a red error unless the app cannot safely continue.

---

## 6.3 Main Hearing Assistance control

Keep the large central control because its size and simplicity are excellent for elderly users.

However, redesign its content.

### Size

- 220dp to 236dp diameter
- maintain at least current 224dp target

### OFF state

Neutral surface.

Inside:

- hearing/ear icon, around 40dp
- large state text: **Hearing is off**
- smaller action text: **Tap to start**

Avoid:

> HEARING ASSISTANCE OFF

The current all-caps wording is more machine-like and less conversational.

### ON state

Emerald container.

Inside:

- ear or sound icon
- large state text: **Hearing is on**
- smaller line: **Tap to stop**

### STARTING state

Use:

**Starting...**

and:

**Preparing audio**

Do not show a spinner and multiple animations simultaneously.

### PAUSED state

Use:

**Hearing paused**

and the reason below the control.

### Visual treatment

Use a subtle 2dp or 3dp outer ring that changes state.

OFF:
- neutral ring

ON:
- emerald ring

PAUSED:
- amber ring

No gradients.

No glow.

No permanent pulsing halo.

When turning on, allow one short scale or ring animation of about 200ms to 300ms.

---

## 6.4 Listening state and audio meter

### Current problem

The current 11-dot/bar meter looks more decorative than informative in the screenshot.

### New design

Keep live audio feedback but simplify it.

Use 7 thicker rounded vertical bars or a restrained waveform.

Width:
- 55% to 65% screen width

Height:
- 32dp to 40dp

When hearing is off:
- show a static low-level neutral meter
- or hide the meter entirely and show only the status text

When hearing is on:
- animate based on actual input level
- use emerald bars
- motion must be smooth and not frantic

Text above:

OFF:
**Ready**

ON:
**Listening**

PAUSED:
**Paused**

Error:
specific message

Do not use an ellipsis unless an operation is actually in progress.

---

## 6.5 Hearing volume

This should be the second strongest control after the main hearing button.

### Current problem

The current minus, percentage, plus layout is clear but visually basic. It also requires repeated taps for large changes.

### New design

Use:

**Hearing volume**

Then a large value:

**145%**

30sp to 32sp SemiBold.

Under the value:

A thick accessible slider.

Recommended:

- track height: 6dp to 8dp
- thumb: at least 28dp visual diameter
- touch target: at least 48dp
- discrete 5% increments
- TalkBack announces the percentage
- support keyboard/accessibility actions

Below or beside the slider:

Large 56dp or 60dp minus and plus buttons.

Keep both the slider and buttons.

This gives older users two interaction methods:

- drag for faster adjustment
- tap for precise adjustment

### Boosted volume

If above 100%, show a small but clear text status:

**Extra volume active**

Do not rely only on color.

If a safety threshold applies, use a visible text label near the control.

Example:

**145% · Extra volume**

The word "Extra volume" is clearer than "Booster" for the primary UI.

---

## 6.6 Audio devices section

### Current problem

The Home screen currently places microphone, output, and speech enhancement in one uniform card. It looks like a generic settings list.

### New design

Add section heading:

**Audio devices**

18sp SemiBold.

Use one neutral grouped surface with two large rows.

### Microphone row

Leading icon:
microphone

Text:

**Microphone**  
Phone microphone

Trailing:
chevron

Height:
80dp minimum

### Output row

Leading icon:
headphones / Bluetooth / hearing device icon based on route

Text:

**Audio output**  
Selected device is unavailable

If unavailable:

- amber secondary text
- amber attention icon

If Bluetooth battery exists:

Show the battery indicator before the chevron.

Make the battery percentage text larger than the current 9sp if possible.

### Device iconography

Use actual device-type icons where available:

- phone microphone
- wired headphones
- Bluetooth audio
- hearing aid/device
- USB audio

This improves scanning without making the UI decorative.

---

## 6.7 Speech enhancement

Rename the Home-screen wording.

Current:

> Automatic Speech Enhancement

Recommended:

**Speech clarity**

Supporting text only on Settings:

**Makes speech clearer and reduces background noise.**

On Home, keep it simple:

**Speech clarity**                              **On**

Use:

- check icon + On text
- or a large accessible switch if it is intended to be directly toggled here

If Home is only showing status, do not make the row look toggleable.

If users frequently change it, allow direct switching.

Do not use both a checkmark and a switch.

---

# 7. Settings Screen Full Redesign

## Main goal

The Settings screen should be easy to scan without feeling like an endless technical control panel.

The user should understand the most common options immediately while advanced technical controls remain available without dominating the page.

## Recommended section order

1. Hearing
2. Accessibility
3. Audio devices
4. App behavior
5. Advanced
6. About

Move Accessibility higher because this app is intended for older adults and users with hearing or vision accessibility needs.

---

## 7.1 Settings header

Use:

Back button, 56dp target.

**Settings**

24sp SemiBold.

No decorative subtitle.

Use 16dp to 20dp horizontal padding.

---

# 8. Settings Section Design

## Section heading style

Current section headings are small green labels.

Increase them to:

- 18sp
- SemiBold
- sentence case
- primary text or emerald accent

Example:

**Hearing**

not:

**HEARING**

Optional small leading icon may be used for major categories:

- Hearing: ear
- Accessibility: accessibility
- Audio devices: headphones
- App behavior: tune or play
- Advanced: sliders
- About: info

Do not put icons on every preference row.

---

# 9. Hearing Section

Use one grouped neutral surface.

## Hearing volume

Replace the stepper-only row.

Title:

**Hearing volume**

Value:
large percentage

Control:
accessible slider

Optional minus and plus buttons at ends.

Do not make the user tap repeatedly for major adjustments.

## Left / right balance

Rename:

**Left / right balance**

Show:

**Centered**

Use a horizontal balance slider.

- center notch
- L on left
- R on right
- clear value for TalkBack
- snap to center when close

Avoid using only plus and minus.

## Speech enhancement

Rename:

**Speech clarity**

Supporting text:

**Makes speech clearer and reduces background noise.**

Control:
switch

This copy is shorter and less technical.

---

# 10. Accessibility Section

This section should be visually easy to find.

## Text size

Title:

**Text size**

Summary:

**Large**

Make this row one of the first items in Accessibility.

Selection options:

- Standard
- Large
- Extra large

Default for new users:
**Large**

In the selection dialog, preview each size visually.

Example:

Standard  
`Example text`

Large  
`Example text`

Extra large  
`Example text`

The previews should actually render at the target size.

## High contrast

Title:

**High contrast**

Supporting text:

**Makes text and controls easier to see.**

Switch.

## Theme

Title:

**Appearance**

Summary:

**Use phone setting**

Options:

- Use phone setting
- Light
- Dark

"Appearance" is more familiar than "Theme" for non-technical users.

## Haptic feedback

Title:

**Vibration feedback**

Supporting text:

**Gently vibrate when important controls are tapped.**

Switch.

## Language

Title:

**Language**

Summary:
selected language in its native form.

Keep flag emojis optional. The language name matters more than the flag.

---

# 11. Audio Devices Section

Rename section:

**Audio devices**

## Microphone

**Microphone**  
Phone microphone

Use microphone icon only if it improves scanning.

## Audio output

**Audio output**  
Bluetooth hearing device

Show:

- device-type icon
- battery if available
- connection state

## Extra volume

Rename:

**Extra volume**

Current technical description:

> Adds conservative gain before the always-on safety limiter

Replace with:

**Allows volume above the normal range.**

Switch.

When enabled, continue to use the existing safety preview flow.

## Extra volume level

Rename:

**Extra volume level**

Instead of a tiny stepper, use three large segmented choices if only levels 1 to 3 are available:

**1   2   3**

Each target should be at least 56dp high.

When extended levels are enabled:

**1   2   3   4   5**

If horizontal space is too tight at large text sizes, use a slider or two-row layout.

---

# 12. App Behavior Section

Rename current Behavior section:

**App behavior**

## Auto-start

Current:

> Start when audio device connects

Replace:

**Start automatically**

Supporting text:

**Turn on hearing assistance when headphones or a hearing device connects.**

Switch.

## Background guidance

Current:

> Background and battery guidance

Replace:

**Keep Shrobon running**

Supporting text:

**Review battery settings if hearing assistance stops in the background.**

Trailing:
chevron

This is clearer for non-technical users.

---

# 13. Advanced Section

Keep Advanced collapsed by default.

Do not make technical controls visually equal to common settings.

## Advanced settings switch

Use:

**Advanced controls**

Supporting text:

**Show separate left and right volume controls and higher boost levels.**

Switch.

When off, hide the rest.

When on, reveal controls with a subtle animated expansion.

## Left volume

Use slider.

## Right volume

Use slider.

## Extended gain

Rename:

**Higher boost levels**

Supporting text:

**Unlock levels 4 and 5. Higher volume can damage hearing.**

Switch.

Keep the existing warning dialog before enabling.

Use amber warning icon and text.

---

# 14. About Section

Keep simple.

## Licenses

**Open-source licenses**

Trailing chevron.

## Privacy

**Privacy**

Summary:

**Audio stays on your phone.**

Trailing chevron.

## Diagnostic logs

Rename:

**Copy diagnostic info**

Supporting text:

**Copies technical information for troubleshooting. Audio is never included.**

Trailing action or button.

The word "logs" is less friendly for non-technical users.

## Reset

Rename:

**Reset settings**

Supporting text:

**Restore Shrobon settings to their defaults.**

Use error-colored text only for the title or trailing action, not the entire row.

Keep confirmation dialog.

---

# 15. Settings Footer Rewrite

Current footer:

> Processing happens locally on your phone.  
> Made by Mahmud Darwish, Made in Bangladesh

Recommended:

**Audio processing stays on your phone.**

**Made in Bangladesh by Mahmud Darwish.**

Center aligned.

Use 15sp to 16sp secondary text.

Do not repeat "Made".

---

# 16. Revised User-Facing Copy

Use the following wording where applicable.

| Current | Recommended |
|---|---|
| HEARING ASSISTANCE OFF | Hearing is off |
| HEARING ASSISTANCE ON | Hearing is on |
| Ready to listen | Ready |
| Listening… | Listening |
| Selected device is unavailable | Audio device unavailable |
| Automatic Speech Enhancement | Speech clarity |
| Reduces background noise offline, then applies speech-focused equalization | Makes speech clearer and reduces background noise. |
| Volume Booster | Extra volume |
| Adds conservative gain before the always-on safety limiter | Allows volume above the normal range. |
| Booster level | Extra volume level |
| Theme | Appearance |
| System | Use phone setting |
| Haptic Feedback | Vibration feedback |
| Start when audio device connects | Start automatically |
| Background and battery guidance | Keep Shrobon running |
| Enable Advanced Settings | Advanced controls |
| Extended Gain | Higher boost levels |
| Diagnostic logs | Copy diagnostic info |
| Reset All Settings | Reset settings |
| Processing happens locally on your phone. | Audio processing stays on your phone. |

Do not use em dashes in user-facing copy.

Do not use "smart", "powerful", "advanced", "intelligent", or similar marketing words unless they communicate a real feature.

---

# 17. Dialog Redesign Rules

All dialogs should use:

- 20sp to 22sp title
- 17sp to 18sp body text
- 56dp minimum button height where buttons are filled
- clear action labels
- no more than two primary actions
- generous line spacing
- icon only when it communicates status or safety

Avoid tiny text-button-only dialogs for important hearing safety decisions.

---

# 18. Audio Device Picker Dialog

Improve scannability.

Each device row should include:

- device-type icon
- device name, 18sp
- secondary connection description, 15sp to 16sp if needed
- battery percentage if available
- radio selection state
- 64dp to 72dp minimum row height

Use:

**Automatic selection**

instead of just:

**Automatic**

if the system chooses the route.

---

# 19. Bluetooth Delay Dialog

Title:

**Bluetooth may have a delay**

Body:

**Some Bluetooth devices add a short audio delay. Hearing assistance will still work.**

Button:

**Got it**

Keep concise.

---

# 20. Extra Volume Safety Dialog

Current concept should remain.

Recommended title:

**Try extra volume safely**

Body:

**Use the lowest volume that lets you hear comfortably. High volume can damage your hearing.**

Keep the preview feature.

Buttons:

**Enable extra volume**

**Cancel**

Make the preview button large and obvious.

---

# 21. Higher Boost Warning

Title:

**Higher volume warning**

Body:

**Levels 4 and 5 are louder than the normal range. High volume can damage your hearing or your audio device. Use the lowest comfortable level.**

Confirm:

**I understand**

Cancel:

**Cancel**

Do not use all caps.

---

# 22. Reset Confirmation

Title:

**Reset settings?**

Body:

**This restores all Shrobon settings to their defaults. This cannot be undone.**

Buttons:

**Reset**

**Cancel**

Use red only for Reset.

---

# 23. Privacy Screen Minor Redesign

The app has only two primary working pages, so do not spend excessive design effort on Privacy and Licenses.

Still improve Privacy enough to feel intentional.

Structure:

Header.

Then a simple icon and statement:

**Your audio stays on your phone**

Supporting text:

**Shrobon does not record or upload microphone audio. It does not use analytics or telemetry, and hearing processing is designed to work offline.**

Use one neutral surface or open layout.

Do not add fake security seals or "verified" badges.

---

# 24. Licenses Screen Minor Redesign

Keep it simple.

Header:

**Open-source licenses**

Intro:

**Shrobon uses open-source software.**

Show each major library as a clean row.

Optional expandable details may show:

- library name
- license type
- repository link if already available in project metadata

Do not create a card for every library if it produces visual clutter.

---

# 25. Home Screen Layout Example

Approximate hierarchy:

```text
Shrobon                                      [Settings]

[!] Audio device unavailable
    Choose another output device to start.          [Choose]


                 ( large 224dp circle )

                    [ear icon]

                  Hearing is off
                   Tap to start


                         Ready

                    | | | | | | |


                    Hearing volume

                         145%
                 Extra volume active

              [ - ]  =====●======  [ + ]


Audio devices

[ microphone icon ]  Microphone
                     Phone microphone             >

---------------------------------------------------

[ headphones icon ]  Audio output
                     Device unavailable           >


Speech clarity                                      On
```

Do not literally render ASCII borders.

This demonstrates hierarchy only.

---

# 26. Settings Screen Layout Example

```text
[Back]  Settings


Hearing

Hearing volume
145%
[ - ] ========●===== [ + ]

--------------------------------

Left / right balance
L  --------●--------  R
Centered

--------------------------------

Speech clarity
Makes speech clearer and reduces background noise.     [Switch]


Accessibility

Text size                                              >
Large

Appearance                                             >
Use phone setting

High contrast
Makes text and controls easier to see.                 [Switch]

Vibration feedback                                    [Switch]

Language                                               >
English


Audio devices

Microphone                                             >
Phone microphone

Audio output                                           >
Audio device unavailable

Extra volume
Allows volume above the normal range.                  [Switch]

Extra volume level
[ 1 ] [ 2 ] [ 3 ]


App behavior

Start automatically
Turn on hearing assistance when an audio device connects. [Switch]

Keep Shrobon running                                   >
Review battery settings if hearing assistance stops.


Advanced

Advanced controls
Show separate channel controls and higher boost levels. [Switch]


About

Open-source licenses                                  >
Privacy                                               >
Audio stays on your phone.

Copy diagnostic info                                  >
Copies technical information for troubleshooting.

Reset settings                                        >


Audio processing stays on your phone.
Made in Bangladesh by Mahmud Darwish.
```

---

# 27. Accessibility Behavior at Large Text Sizes

The redesign must be tested at:

- Standard
- Large
- Extra Large
- Android system font scaling where applicable

At large text sizes:

- rows must grow vertically
- text must wrap
- trailing controls must remain reachable
- no percentage or label may clip
- section headings must not overlap
- dialogs must remain scrollable
- segmented controls must fall back to stacked or slider layouts if needed
- Home primary control must not push critical controls completely off-screen without scrolling

Do not force fixed heights that break at larger text sizes.

---

# 28. TalkBack and Semantics

Every major interactive control must have meaningful semantics.

Examples:

Main hearing control:

- label: "Hearing assistance"
- state: "On" or "Off"
- action: "Double tap to turn on" or "Double tap to turn off"

Volume slider:

- label: "Hearing volume"
- current value: "145 percent"
- increment/decrement actions supported

Audio output:

- label: "Audio output"
- state: "Unavailable" or connected device name

Speech clarity:

- label: "Speech clarity"
- state: "On" or "Off"

Do not make icon content descriptions duplicate adjacent visible text unnecessarily.

---

# 29. Elderly-Friendly Interaction Rules

1. Never require precision tapping.
2. Never hide important actions behind swipe-only gestures.
3. Avoid long press as the only way to access an action.
4. Keep Back behavior predictable.
5. Keep Home to one primary task.
6. Avoid multiple competing accent colors.
7. Use words beside unfamiliar icons.
8. Keep error messages short and actionable.
9. Preserve settings after restart.
10. Avoid sudden loud preview playback.
11. Make safety warnings clear but not frightening.
12. Do not animate large areas continuously.
13. Do not use low-contrast disabled states that appear broken.
14. Make selected devices and current state obvious.
15. Keep critical controls in stable positions.

---

# 30. Anti-Slop Rules

Use `unslop-ui` and `impeccable`, but apply judgment.

Do not turn anti-slop into a new style template.

Reject:

- decorative bento layouts
- marketing-style hero copy
- gradients
- glass
- fake premium effects
- giant shadows
- glowing borders
- nested cards
- excessive chips
- unnecessary icons on every line
- all-caps labels everywhere
- custom illustrations that do not improve usability
- dashboard metrics unrelated to user tasks
- excessive motion
- gratuitous micro-interactions

Keep the visual identity focused on hearing, safety, clarity, and easy operation.

---

# 31. Implementation Priorities

Implement in this order.

## Pass A: Typography and accessibility

- increase default font sizes
- change new-install text-size default to Large if migration rules allow
- verify dynamic scaling
- verify 56dp touch targets
- update row heights
- test clipping

## Pass B: Color and surface cleanup

- retain emerald identity
- neutralize excessive green card tint
- fix unavailable-device status color
- improve dark-mode contrast
- establish warning amber

## Pass C: Home screen

- redesign device status
- redesign main hearing control content
- refine activity meter
- add slider plus step buttons for volume
- redesign device section
- simplify speech clarity wording

## Pass D: Settings

- reorder sections
- increase section and row typography
- replace appropriate steppers with sliders
- create visual balance control
- improve device rows
- simplify copy
- collapse Advanced properly

## Pass E: Dialogs and secondary screens

- enlarge dialog text
- simplify safety copy
- improve device picker
- lightly redesign Privacy and Licenses

## Pass F: Final accessibility audit

Use:

- `impeccable`
- `unslop-ui`
- `unslop-text`
- `no-ai-slop`

Then test:

- light mode
- dark mode
- high contrast
- Standard text
- Large text
- Extra Large text
- TalkBack
- narrow phone width
- large phone width
- landscape where supported

---

# 32. Preserve Existing Functional Behavior

Do not remove or weaken:

- offline audio processing
- hearing assistance service behavior
- safety limiter
- volume booster preview
- extended gain warning
- microphone permission handling
- Bluetooth delay warning
- audio route selection
- battery indicator
- high contrast mode
- haptic preference
- language selection
- background behavior settings
- diagnostics
- reset confirmation

The redesign is primarily visual, structural, and linguistic.

Do not change audio DSP behavior unless separately requested.

---

# 33. Final Acceptance Criteria

The redesign is successful when:

- an older first-time user can identify the main Hearing Assistance control immediately
- the user can tell whether an audio device is ready without interpreting color
- the primary text is visibly larger than the current implementation
- Home remains simple
- Settings are easier to scan despite containing many options
- important controls have at least 48dp touch targets, preferably 56dp
- the app no longer looks like default Material settings screens
- the app does not become decorative or trendy
- green is used intentionally rather than everywhere
- unavailable, warning, active, and error states are visually distinct
- copy is shorter and easier to understand
- advanced technical terminology is kept out of the primary experience
- Large and Extra Large text do not break layouts
- dark mode remains calm and high contrast
- the app builds successfully
- existing tests continue to pass
- safety flows remain intact

---

# 34. Coding-Agent Instruction

Use this specification as the source of truth for the redesign.

Before editing:

1. Inspect the existing Compose implementation.
2. Map each recommendation to the current components.
3. Identify changes that can be centralized in theme/components.
4. Preserve working behavior.
5. Do not modify audio logic unless required for UI state wiring.

Then implement in small reviewable passes.

After each pass:

1. Build the app.
2. Run unit tests.
3. Render or run the affected screens.
4. Compare against this specification.
5. Fix clipping at Large and Extra Large text sizes.
6. Check both light and dark themes.
7. Run the relevant anti-slop/design skill again.

Do not claim completion based only on code changes. Verify the rendered UI.
