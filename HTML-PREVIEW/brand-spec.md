# Shrobon source-derived design specification

Authority: current Kotlin implementation in `G:\darwish.cc\Shrobon`, not the historical UI inventory or revamp proposal. This is a preservation task; Android system sans, multiple functional green controls, photographic backgrounds, and Material UI take precedence over the web seed's marketing defaults.

## Six foundation tokens

These are lossless OKLch conversions of the source sRGB colors, expressed using CSS relative-color syntax.

```css
:root {
  --bg: oklch(from #F5F7F5 l c h);
  --surface: oklch(from #FFFFFF l c h);
  --fg: oklch(from #17201B l c h);
  --muted: oklch(from #536059 l c h);
  --border: oklch(from #CCD5CF l c h);
  --accent: oklch(from #006B4D l c h);
  --font-display: 'Roboto', sans-serif;
  --font-body: 'Roboto', sans-serif;
  --font-mono: ui-monospace, 'Cascadia Code', Consolas, monospace;
}
```

Dark counterparts, in the same order: `#0D1210`, `#151B18`, `#F0F4F1`, `#B2BDB6`, `#3B4841`, `#67DBAC`. Source: `ui/theme/Color.kt:5-72`. Additional functional tokens preserve source primary containers, warning and error pairs rather than inventing new colors.

## Observed rules

1. Home alone uses `bg_day.png` / `bg_night.png`, top-centered and cropped across the entire scroll content, with a 280ms crossfade. Other screens have solid backgrounds.
2. Use Android sans-serif throughout, 400/500/600 weights. A fresh installation defaults to Extra large (1.3x), independently of dp spacing. Base headline 28/34sp, control title 24/30sp, body 18/26sp, secondary 16/23sp, value 32/40sp.
3. Preserve the centered 224dp hearing toggle, 3dp ring, 52dp ear asset, seven short activity bars, and 75% initial volume. Do not introduce a bottom navigation or onboarding screen.
4. Cards have a 12dp radius, surface at 82% alpha, outline-variant border at 40%; 20dp screen gutters and 24dp section gaps. Header action surfaces use 78% alpha. No added blur or decorative shadows inside the app.
5. Use immediate-apply radio dialogs, whole-row switches, discrete sliders, and functional green/warning/error states. Keep long copy and large text wrapping, not clipped fixed-height rows.

## Exact implementation references

- `app/src/main/java/com/shrobon/ui/theme/{Color,Theme,Type,Shape,Spacing}.kt`
- `app/src/main/java/com/shrobon/ui/components/{ShrobonCards,ShrobonHeader,ShrobonPreferenceRow,ShrobonBatteryIndicator}.kt`
- `app/src/main/java/com/shrobon/ui/HomeScreen.kt:208-1042`
- `app/src/main/java/com/shrobon/ui/AppLocalization.kt:31-47`
- `app/src/main/java/com/shrobon/data/AppSettings.kt:3-42`

## Web adaptation boundaries

Use the provided web seed's reset, tokens, layout primitives, cards, table and log-list skeletons for the analysis. Adapt the centered-section and list skeletons into actual Android app regions, not a marketing page. Source-specific control CSS is necessary to preserve the app.

Each native screen gets its own self-contained HTML file. A centered Android-size preview on wide displays is a presentation boundary, not an invented desktop app. Mobile uses the available width. Minimal Android status/gesture chrome is illustrative; OEM-specific chrome cannot be determined from the source.

The default preview uses English, the source's Extra large text scale, and the user's system theme. Device choices and permission results are mocks; audio is never captured or played. Settings persist locally. No remote images or fonts are required by delivered pages.

Image bytes can be verified and dimensions measured, but this session cannot visually inspect images. No pixel-perfect claim is made. Native Material control geometry, Android system scale, permission appearance, OEM fonts, hardware behavior, and actual sound quality require device verification.
