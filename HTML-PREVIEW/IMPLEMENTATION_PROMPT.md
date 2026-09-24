# Prompt: port the HTML-PREVIEW redesign into the Shrobon Android app

You are working in the Shrobon repository (offline Android hearing-assistance app, package
`com.shrobon`, Kotlin + Jetpack Compose + Material 3). Read `AGENTS.md` first and follow it
strictly: no INTERNET permission, no analytics, no recording, never touch the audio
pipeline/limiter, minimal section-title comments only (e.g. `// Hearing control`), preserve
accessibility, RTL and all 14 locales. This is a UI-only phase.

## Source of truth

The approved design is `HTML-PREVIEW/index.src.html` (readable source; `index.html` is the
generated, asset-embedded build). Open it and treat its CSS variables, sizes and markup as the
spec. Serve it locally (`python -m http.server 8765` inside `HTML-PREVIEW`) to compare visually.
Assets are in `HTML-PREVIEW/assets/`:

- `bg_day.webp`, `bg_night.webp`: 1080x1000 sky stills (lossless, identical to the video end frames)
- `sky_to_night.mp4`, `sky_to_day.mp4`: 1080x1000, 30 fps, 31 frames (~1.03 s), H.264 BT.709 limited range
- `nunito-*.woff2` + `OFL-nunito.txt`: Nunito variable font, SIL OFL 1.1
- `masters/`: originals; do not ship

Relevant app files: `app/src/main/java/com/shrobon/ui/{HomeScreen,SettingsScreen,ShrobonApp,
AdvancedSpeechTuningSection,AudioDeviceUi}.kt`, `ui/components/*`, `ui/theme/{Color,Theme,Type,
Shape,Spacing}.kt`, `res/drawable/bg_day.png|bg_night.png`, all `res/values*/strings.xml`.
Also read `docs/SHROBON_UI_REVAMP_SPEC.md` and `docs/CURRENT_UI_INVENTORY.md` for context.

Work in the order below; build after each step with
`.\gradlew.bat testDebugUnitTest assembleDebug` and fix errors before moving on.

## 1. Theme tokens

Replace the current colour scheme with these (light / dark). Map them into a custom
`ShrobonColors` held in a `CompositionLocal` plus the Material 3 `ColorScheme`:

| token | light | dark |
|---|---|---|
| bg | #FBF6EF | #0E1029 |
| surface | #FFFFFF | #181A3A |
| sunken | #F2ECE3 | #23264C |
| fg | #1C1D3F | #F2EFF8 |
| muted | #55577A | #BAB9D7 |
| border | #E6DFD4 | #2F3262 |
| outline | #8A8BA6 | #8184AE |
| accent | #3D42A6 | #B4B8FF |
| onAccent | #FFFFFF | #15175E |
| accentSoft | #E7E7FA | #2C3070 |
| onAccentSoft | #1F2270 | #E3E4FF |
| coral | #E0643F | #FF9A7A |
| coralInk | #A63E1F | #FFB59C |
| coralSoft | #FFE4D9 | #4A2418 |
| onCoralSoft | #5A1E0B | #FFDBCF |
| warning | #8A5A00 | #F4C66B |
| warningSoft | #FFEFC9 | #3B2C10 |
| onWarning | #2C1B00 | #FFE2A5 |
| error | #B3261E | #FFB4AB |
| errorSoft | #FCE4E1 | #4A1714 |
| headerChip | white @72% | #181A3A @70% |

High contrast overrides (light / dark): bg, surface #FFFFFF / #000000; sunken #EDEDED / #1A1A1A;
fg, muted, border, outline #000000 / #FFFFFF; accent #1A1D80 / #C9CCFF; accentSoft = accent;
onAccentSoft #FFFFFF / #000000; coralInk #7A2410 / #FFC7B5; headerChip = bg. In high contrast
the sky art is hidden entirely.

Shapes: card radius 22dp, small radius 14dp, icon tile 44dp/14dp radius, header chip buttons
52dp/18dp radius, pills fully rounded. Screen horizontal gutter 20dp, vertical gap between
sections 20dp.

## 2. Typography

Bundle Nunito (convert the woff2 files to a variable `res/font/nunito.ttf`, or use the TTF from
the official Nunito repo, and include `OFL-nunito.txt` in licenses/about). Latin/Cyrillic use
Nunito; Bengali, Devanagari, Arabic and CJK fall back to the system font; do not force Nunito on
them. The preview's base sizes (sp, before the user's text-size multiplier):
app title 30/800, tagline 14/700, screen title 25/800, section title 19/700, body 17,
small 14.5, row title 17/700, row value 17/700, row kicker 13.5/700, group title 15/800 in accent,
hearing button title 20/800 + caption 14.5/600, volume number 30/800 tabular in accent.
Respect the existing text-size setting and system font scaling.

## 3. Home screen

Top to bottom (see `homeScreen()` in the source):

- Header: "Shrobon" title; the tagline (`app_tagline`) sits in a rounded pill with `headerChip`
  background so it stays readable over the sky. Right: two 52dp chip buttons: theme toggle
  (sun/moon vectors `ic_theme_sun`/`ic_theme_moon`, moon tinted #F4E3C8 in dark) and settings.
- Sky stage: full-bleed artwork behind the header and the upper half of the hearing button.
  The image width is ~104% of screen width, positioned so the sun/moon sits above the button and
  the hills pass behind its lower half. Above the image, fill with a flat cap colour
  (day #FEE0D1, night #0B112B). The bottom of the art fades to transparent over roughly
  64%→94% of the image height so it blends into `bg` with no hard edge.
- Hearing button: 224dp circle, surface fill, 3dp border (accent 30% over surface), soft shadow.
  Ear icon 52dp, title + caption. States: off (surface), starting (accentSoft + rotating accent
  arc), active (accent fill / onAccent; in dark use accentSoft fill with accent border),
  paused (warningSoft/warning), error (error border). Active state shows three coral ripple
  rings expanding from the button (2.7 s, staggered 0.9 s); disable with reduce motion.
- Status pill ("Ready"/"Listening"/…), then a 7-bar level meter (idle bars grey with heights
  0.45,0.7,0.95,1,0.95,0.7,0.45 profile; active bars coral and animated).
- Hearing volume card: title + large percentage, stepper row: 56dp round −/+ buttons
  (accentSoft) around a slider with a 14dp track and 30dp thumb (surface fill, 4dp accent ring).
- Device card: two rows (microphone, audio output) each with a 44dp icon tile, a small
  kicker label, a bold value and a chevron.
- Speech clarity card: warm (coralSoft) tile, title ONLY, switch.
- Automatic voice preferences card: accentSoft tile, title ONLY, expand chevron (rotates 180°).
- Local processing note with a shield icon, muted, centred.

## 4. Settings screen

Grouped cards with accent group titles and icons (Hearing, Audio, Advanced speech tuning,
Accessibility, App behavior, Advanced, About), rows separated by thin dividers. Row min height
72dp. Switch: 58x34dp, off = sunken track + outline border + outline thumb, on = accent track
with onAccent thumb and a check mark.

Remove ALL descriptive subtext/summary lines:
- toggle rows show the title only (no `*_summary` string rendered),
- the expandable "Advanced speech tuning" row and each tuning slider show label + value only,
- "Privacy" and "Background battery guidance" rows show the title only.
Navigation rows that display the CURRENT VALUE (Language, Text size, Appearance, Microphone,
Audio output) keep that value line. Do not delete the summary strings from `strings.xml` (they
may be used for accessibility descriptions/dialogs); just stop rendering them in these rows.

## 5. Day↔night theme transition (the important part)

When the user taps the theme toggle on Home (not when following system theme on launch):

1. Play `sky_to_night.mp4` (light→dark) or `sky_to_day.mp4` (dark→light) in place of the sky
   still, same size/position/fade mask, muted, no controls. Use Media3 ExoPlayer (add the
   dependency via `gradle/libs.versions.toml`) with a `SurfaceView`/`TextureView` in an
   `AndroidView`, or decode frames yourself; it must run fully offline from `res/raw`.
2. Drive ALL UI colours from the video's playback position, not from a timer. Frame i (0..30)
   has dusk progress `d`:
   `0,0,.009,.021,.039,.061,.088,.121,.157,.198,.24,.287,.336,.385,.437,.489,.541,.594,.645,.694,.743,.788,.83,.867,.901,.931,.956,.975,.988,.997,1`
   (reverse the index for night→day). Surface/background/accent tokens = lerp(light, dark, d)
   in OKLab (or at least sRGB). Text/"on" tokens (fg, muted, onAccent, onAccentSoft,
   onCoralSoft, onWarning, coralInk, error) switch over a narrow window:
   `k = smoothstep(clamp((d-0.38)/0.24, 0, 1))`, so text never sits at low contrast. The status-bar
   icon appearance flips at d ≥ 0.5. The sky cap colour per frame is:
   `#FEE0D1 #FEE0D1 #FEDED0 #FDDACE #FDD5CB #FBD0C8 #F9CAC6 #F3C3C1 #EBBABC #E1B0B7 #D6A6B1 #CA9AAC #BC8EA6 #AE839E #A07898 #916E91 #83638A #765A82 #69507A #5B476F #4E3E66 #42365D #372F54 #2D284A #252243 #1E1E3C #171A36 #131632 #0F142E #0B122B #0B112B`
   While the video plays, disable every other colour animation so nothing runs ahead of it.
3. Handoff without flicker: when playback ends, keep the last video frame visible, make the
   target still (`bg_night`/`bg_day`) visible underneath, and only remove the video after the
   still has actually been drawn (wait ≥2 frames / `onDraw` of the image, ~400 ms safe margin).
   The still images ARE the video end frames, so the swap is invisible; do not re-encode or
   colour-correct them. Tag/handle the video as BT.709 limited range so its colours match the
   stills; verify by screenshotting the last video frame vs the still (should be ~identical).
4. At start, show the video's first frame before hiding the old still (same no-flicker rule).
5. Skip the video and switch instantly when: system reduce-motion/animator scale is 0, high
   contrast is on, the user is not on Home, or the video is not ready. Tapping the toggle again
   mid-transition cancels cleanly to the new target.
6. Persist the theme choice exactly as today (DataStore); only the visual is new.

Replace `res/drawable/bg_day.png`/`bg_night.png` with the new stills (WebP is fine, minSdk 24
supports lossless WebP) and put the videos in `res/raw/`. Check that the APK size increase
(~3 MB) is acceptable and report it.

## 6. Accessibility and localisation checks

- Every interactive element ≥ 48dp, with content descriptions (theme toggle announces the
  current theme, e.g. "Theme: Dark").
- Contrast ≥ 4.5:1 for text in both themes and high contrast; state is never shown by colour alone.
- Test at the largest text size, in Arabic (RTL, mirrored chevrons), Bengali, and Japanese;
  long titles such as "Automatic voice preferences" must wrap cleanly, never clip.
- TalkBack order: header → hearing button → status → volume → devices → cards.

## 7. Verification and report

Run `.\gradlew.bat testDebugUnitTest assembleDebug` and `lintDebug`. Update any UI tests broken
by removed summary text. Install on a device/emulator, capture Home and Settings in light, dark
and high contrast, and record the theme transition to confirm: no flicker at start/end, UI colours
move in lockstep with the sky, total duration ≈1 s. Report exactly which checks ran and their
results; do not claim anything you did not run or measure.
