> **HISTORICAL — NOT CANON.** This document is retained as design history. The current canon is [DESIGN_LAW.md](DESIGN_LAW.md).

# Design: PWA vs Compose

Decisions taken: port the PWA Today in full, keep the 5-tab bar + floating FAB, do the native
interaction pass, **no collapsing top bar** (the header stays as it is).

## Today, ported

- Date pill: "Today / 5 November" (was the ISO date)
- Hero: small `RM` baseline + 58sp number, letterspaced caps caption below
- Week strip: weekday-free day numbers, bar + amount, today highlighted
- Cover line: "Cover paid until HH:MM — starting before then adds no RM 7.50" (only while paid)
- Shift card: `SHIFT NET · AFTER CAR COST`, band pill, RM/hr, meta, `+ Add shift / ▶ Live / All →`
- Quick presets: category chips on Today, tapping opens the sheet with that category chosen
- Entry rows: icon tile + note + category
- `see all →` into Spending

## Native interaction

- **BakiSheet** — our own sheet component instead of Material's: it lives in the app's composition
  (not a separate window), springs in with `spring(dampingRatio=.78, stiffness=420)`, slides out on
  a 200ms tween, has 28dp top corners that square off as you drag it, and dismisses by dragging the
  handle (the body scrolls, so the two gestures never fight)
- **Animated hero** — the number eases to its new value with a spring
- **Pull to refresh** — sync by pulling Today
- **Predictive back** — `enableOnBackInvokedCallback`, back closes a sheet, then returns to Today
- Long-press a row to edit; delete lives inside the editor with an Undo snackbar
- **Swipe right to edit, swipe left to delete** on every list (Today, Spending, Shifts), with a
  coloured action background and an Undo snackbar; the row always springs back
- **Expressive tab transitions** — M3 emphasised curve `cubic-bezier(.05,.7,.1,1)`, 260ms,
  content rises a few pixels as it fades in
- Pull-to-refresh has no spinner overlay: the header dot already reports sync state

## Deliberately different

- Navigation stays a standard 5-tab bar with a floating FAB (not the PWA's pill-with-docked-plus)
- Top bar stays static — no scroll-collapse
- Dialogs for destructive confirmations, BakiSheet for input
- Not done: a true shared-element morph from row to sheet. BakiSheet makes it possible later
  (same composition), but it needs `SharedTransitionLayout` plus matching keys on every row


## Liquid glass — Haze, integrated and building

**I was wrong that SDK 37 could not be installed.** `sdkmanager` fails here ("Failed to download
any source lists") because its own networking is broken, but `curl` reaches `dl.google.com` fine
and the canary repository (`repository2-3.xml`) lists `platforms;android-37.0`. Installed by hand:

```
curl -O https://dl.google.com/android/repository/platform-37.0_r02.zip
unzip -> $ANDROID_HOME/platforms/android-37     # verified: Android 17, API 37
```

With that, the full stack builds:

| | |
|---|---|
| Kotlin | 2.2.10 -> **2.4.21** (Haze 2.1.0 ships 2.4 metadata) |
| Compose MP | 1.10.3 -> **1.12.2** |
| compileSdk | 36 -> **37** (+ `android.suppressUnsupportedCompileSdk=37`) |
| Haze | `dev.chrisbanes.haze:haze:2.1.0` + `haze-glass:2.1.0` |

All **26 tests still pass** on the upgraded toolchain, and the APK builds, installs and runs.

### Current state of the effect

`GlassSurface` calls `hazeGlass(input = HazeInput.Sources(hazeState), style = GlassStyle.regular)`
and the content carries `hazeSource(hazeState)`. It renders, but **the refraction is not visible** —
with no tint floor the bar reads as plain transparent, and with one it reads as a flat surface. So
the effect is not sampling what it should yet.

`glassMode` therefore defaults to **auto = Material** (no Haze cost). More -> Liquid glass -> **On**
forces the Haze path so it can be iterated on.

### Next steps for the glass, if wanted

1. Compare against Haze's own sample (`sample/shared`) — same Compose/Haze versions, to see whether
   the effect works at all on this device or whether our node placement is wrong.
2. Try `HazeInput.Content` instead of `Sources`, and `GlassStyle.clear` vs `regular`.
3. Watch `HazeState` after capture: if it holds no sources, the `hazeSource` node is not being
   picked up (most likely cause).

## GPS distance

`DistanceTracker` (Android `LocationManager`, no Play Services):
- radio wakes on movement: `minTime 4s`, `minDistance 25m`
- a fix is used only if accuracy <= 40m and implied speed <= 150 km/h
- movement under 8m is ignored, so standing still adds nothing
- distance is written into `live.json`; the UI polls it every 4s; ending the shift uses the
  measured km when it is >= 0.3 km, otherwise falls back to hours x average speed

CPU cost is a few haversines per minute — negligible. The cost, such as it is, is the GPS radio,
and it only runs while a live shift is running.

### Why a shader is not possible here (verified)

- `android.graphics.Paint` has **no** `RenderEffect` (only `PathEffect`) — checked against
  `android-36/android.jar`.
- `RenderEffect.createRuntimeShaderEffect()` exists, but an effect attaches to a **RenderNode**.
- Compose's `GraphicsLayer` never exposes its native node: no `asRenderNode()`, no bridge in the
  public API.
- The only public bridge is `GraphicsLayer.toImageBitmap()` — a full-screen GPU readback
  (~10 MB at 1080x2392) **per frame**. Unusable on a low-end device.

So the refraction is approximated with nested magnification bands + specular + rim light.
A true AGSL pass would mean rendering the backdrop into a native RenderNode outside Compose's
control, or accepting the readback cost.

### Why not a shader

True liquid glass bends *each pixel* by its distance from the edge, with chromatic fringing. That
needs an AGSL `RuntimeShader` sampling the backdrop, running per frame over the bar. On a low-end
GPU that is the one piece of this design that could cost frames, so the layered-lensing approach
was chosen deliberately.

## Shared elements (done)

`SharedTransitionLayout` wraps the app; the tab `AnimatedContent` provides the visibility scope via
a composition local, and `BakiSheet` publishes its own. An entry row carries
`sharedBounds("entry-<id>")`, and the sheet header carries the same key — so editing an entry morphs
the row into the sheet header instead of just sliding a panel up.


## Glass

The nav bar and FAB use **Backdrop** (`io.github.kyant0:backdrop`, Apache-2.0) for the liquid-glass
effect: a lens effect that refracts the content at the rim, vibrancy, a light blur, and a specular
highlight. It is multiplatform (Android + desktop) and renders on the test device — a Nothing Phone 3a
(A059, Nothing OS 5.0, Android 17, 12 GB / 8 cores, Adreno) — where Haze produced only a flat
tint. That is a Haze shader/sampling failure on capable hardware, not a weak-GPU fallback:
Backdrop's AGSL lens renders on the same device at full quality (`DeviceTier` = 2).

Content is captured once with `Modifier.layerBackdrop(backdrop)`; each glass surface samples it.
`GlassTier` still decides: tier 0 falls back to a plain Material surface.


## Routes

Each completed shift can carry its recorded GPS path. Paths live in their own encrypted file
(`routes.json`) and are **never synced** — a movement history is the most sensitive thing the app
holds, and it would bloat every upload.

- Captured by `DistanceTracker` at the same 2 s cadence as the distance maths (the phone charges in
  the car), buffered and written in batches of 20 points / 30 s.
- Filed under the **live shift key** while driving, then renamed onto the id of the shift that is
  stored when the shift ends. No route identity is synced: the server whitelists shift fields, so a
  synced key would silently be stripped on the way back.
- Simplified on shift end (Douglas–Peucker, 4 m) so a three-hour shift stays a few dozen KB.
- Retention: 90 days, swept on app start and on every finalise.
- Drawn read-only from OpenStreetMap raster tiles on a Compose Canvas (`RouteMap`): no gestures, no
  pan/zoom, auto-fit to the day's bounds, A/B markers per shift, own colour per shift.

## Colour packs

Three packs share the same `BakiPalette` contract: **Sage** (the app's identity), **Night** (near-black,
cool blue — glare-free after dark), **Paper** (warm off-white, ink-brown). Chosen in More → Appearance
and stored in `ClientConfig.palette`. The mode selector (Auto/Light/Dark) still applies to Sage; Night
is always dark and Paper always light.

## Typeface

Inter variable (`composeResources/font/inter_variable.ttf`) replaces the system face. `BakiType`
exposes `install(family)`, called once at the top of `App()` before any text composes, so every style
and its numeric variant picks up the family without touching call sites.

## Home-screen widgets

Two RemoteViews widgets, both drawn in the sage palette rather than Monet (the colour is the identity):
`BakiWidget` (kept today) and `BakiLiveWidget` (the shift in progress).

- **The clock ticks without the app**: a `Chronometer` keeps its own time inside the launcher, base
  converted from epoch to `elapsedRealtime`, so no periodic updates are needed.
- **Pause works from the home screen**: the button broadcasts to `WidgetActions`, which attaches the
  same encrypted store (`AppCtx.attach`), flips the pause, and refreshes both widgets.
- **Providers must attach the store themselves** — a widget can be updated in a fresh process with no
  Activity, where `LocalStore` is otherwise uninitialised and every read returns empty.
- Idle state shows a headline ("Start a shift") rather than a stopped clock at 00:00.

## Consistency rules

Enforced by `DesignTokensTest`, which fails the build when a literal slips in.

| Rule | Use | Never |
|---|---|---|
| Type | `BakiType.*` (display 57 · displaySmall 45 · headline 28 · title 22 · body 16 · bodySmall 14 · label 12 · caption/section 11 · nano 9, plus `*Numeric` for figures) | raw `fontSize = N.sp` |
| Spacing | `Space.xxs/xs/s/m/l/ml/xl/xxl` (2/4/8/12/16/20/24/32) | raw dp in `padding`, `Spacer`, `spacedBy` |
| Radii | `Radius.*` | raw `RoundedCornerShape(N.dp)` |
| Icon size | `IconSize.inline/row/bar/hero` (16/20/24/40) | ad-hoc `size()` |
| Control height | `Control.primary/secondary` (48/44) | 50 or 46 |
| Money | `EasedMoney` for heroes (animates) · `rm()` inside sentences and rows (never animates) | `%.2f` for an amount |
| Labels | Section headers and hero captions ALL-CAPS via `BakiType.section`; everything else sentence case | mixed casing |
| Empty states | `EmptyState(title, hint)` — title without a full stop, hint a sentence | bespoke copy |

## Desktop shell

The laptop is not a big phone. `DesktopRoot` replaces the touch UI when `Caps.isDesktop`:

- **A window, not a frame**: 1360x900 default, 960x640 minimum, size/position remembered in Java
  preferences; native menu bar (File: new entry, export CSV, statement, quit — View: colour pack).
- **Navigation rail** (Overview / Entries / Shifts / Year) with hover states and pointer cursors.
- **Overview** is a dashboard: month hero, a fixed seven-day strip, the trend chart, the recent
  entries table, and a right rail with spend-by-category, funds and last-week figures.
- **Entries and Shifts are tables**, not cards: aligned columns, hover rows, click-to-edit,
  right-click for edit/delete.
- **Year** shows twelve months at once — impossible on a phone.
- **Statement** writes a print-ready HTML document and opens the browser (Ctrl+P → PDF), no extra
  dependency.
- Phone-only affordances are absent by capability, not by accident: `Caps` reports no GPS, no routes,
  no widgets and no share sheet, so the desktop never renders them.

### Desktop glass needs Java 21

Kyant's Backdrop ships Java 21 bytecode, so the desktop app must run on 21+ (the phone is unaffected:
it compiles to dex). `createDistributable` bundles the runtime it was built with, so the installed app
needs nothing on the machine; only `./gradlew :composeApp:run` needs `JAVA_HOME` pointing at a 21 JDK.
The floating command bar is the single glass surface: M3 for everything else, refraction where the
phone keeps its nav bar.

## Desktop: neumorphism (v0.13)

The laptop is deliberately a different design language from the phone. Phone keeps Material 3 with a
single liquid-glass nav bar; the desktop is **neumorphic** — one base colour, depth from two soft
shadows only, no borders.

- `Neumorphism.kt` derives everything from the active palette: `base` (canvas), `panel` (lifted),
  `light` (base towards white) and `dark` (base towards ink). All three packs, light and dark.
- `Modifier.raised` draws a blurred dark rrect offset down-right and a light one up-left, then paints
  the panel colour on top; `Modifier.inset` clips the same shadows inside the shape for pressed
  states, fields and the selected nav item.
- Consequence: no dividers in tables, no outlines on inputs, no glass on desktop. The glass library
  stays in the phone build only.
- Depth is the only affordance, so selection and hover must remain visible: selected rows are inset
  wells, hover adds a 5.5% accent wash.

### Desktop component set (v0.11)

`Neumorphism.kt` is the whole desktop design system:

| Piece | Use |
|---|---|
| `Neu` / `neuOf(palette)` | base, panel, light, dark, ink, muted, accent, danger — derived per pack |
| `Modifier.raised` / `inset` | extrusion and carving; blur is always twice the offset |
| `Modifier.groove` | dividers as pressed seams, never drawn lines |
| `NeuPanel` / `NeuWell` | raised and inset surfaces |
| `NeuButton` / `NeuIconButton` | raised, sinks when pressed, accent ring on keyboard focus |
| `NeuSegmented` | inset track, raised thumb, accent label |
| `NeuChip` | raised when available, sunk when chosen |
| `NeuField` | inset well with the label above it (a label inside placeholder disappears once filled) |
| `NeuBar` | inset track with a raised fill; segments for the category bar |
| `NeuMetric` / `NeuEmpty` | right-rail figures, and emptiness carved like everything else |
| `NeuDialog` | centred raised panel on a dim of the material's own shade |

Set `BAKI_VIEW=entries|shifts|year|settings|statement` to open the app in that view — used to
capture the design deterministically during review.

### Doctrine (v0.13)

Neumorphism is the *only* design language on the desktop. The rules that make it read:

1. **One material.** `Neu.panel` equals `Neu.base`; every element is the same colour. A test asserts
   it. Depth is shadow, nothing else. No borders, no glass, no second surface.
2. **Elevation means something.** Raised is reserved for content cards, dialogs, menus, the primary
   action and the selected control. Icon buttons and month chevrons are flat until hovered.
3. **Three tiers only** — `Elevation.low` (buttons, chips, rows), `medium` (cards), `high` (dialogs,
   menus). Blur is 2.2x offset; the shade uses a tighter blur than the highlight so it does not
   smudge the top-left corner.
4. **A toned canvas.** Light packs blend the palette surface with a soft grey-green, because pure
   white makes neumorphism look like paper with smudges. Dark packs keep the palette hue.
5. **One accent, filled.** The active nav segment, primary button, selected chips and the rail logo
   use the palette accent with `onAccent` text; everything else is ink on base.
6. **Floating chrome (v0.15.2).** There is no bar at all — not even a header band. Every control is
   its own object resting on the canvas: the month is a raised capsule with a recessed display, sync
   state is a raised chip, the navigation is an inset track with a raised thumb, and every icon
   button and action is raised. The wordmark is the only flat thing, because it is a brand, not a
   control.
7. **A veil, not a shade.** Modal scrims are a darkened canvas (`Neu.scrim`); the shade colour is
   lighter than the base in light packs and would not dim anything.
8. **Labels above fields.** A placeholder label disappears the moment you type; the label sits on
   the canvas above an inset well.

## Typefaces (v0.14)

Three faces, three jobs — the hardware-panel flavour neumorphism asks for:

| Face | Job | Why |
|---|---|---|
| **Space Grotesk** | display, headline, title | retro-futurist hardware lettering; distinctive `R`/`G`/`2` |
| **JetBrains Mono** | every `*Numeric` style | money and chart labels read like an instrument readout |
| **Inter** | body, labels, captions, sections | screen legibility at 11–16 sp |

Weights follow the research: **body 500**, **labels 600**, **headings 700** — Regular and Thin bleed into
soft backgrounds. Labels and section headers carry **+0.02–0.04 em** tracking so letters stay defined
over shadow gradients (`section` = 0.44 sp at 11 sp). All numerals are tabular.

## Shadow hierarchy (v0.14)

There are exactly three levels, and each has one shadow model:

| Level | What | Shadow |
|---|---|---|
| 0 | canvas | none |
| 1 | cards | **dual emboss** — highlight up-left, shade down-right, both clipped to their half-planes so neither smudges the other corner. The face is one hair above the canvas (blend towards white: 0.10 light / 0.035 dark) so edges read without leaving the material; shadows are tinted — the shade runs to deep olive, the highlight to warm white |
| 2 | recessed wells — chart plots, inputs, progress tracks, scrollbar groove | **inset** — the same pair drawn inside the shape |
| 3 | floating — dialogs, menus, tooltips | **drop shadow only**, downward; a floating layer is above the canvas, not moulded from it |

Data inside a cavity carries **no shadow** (chart bars are flat fills); that is what keeps a dense
dashboard from turning into visual noise.

The header is responsive: one row at ≥ 1180 dp, two rows below, window minimum 1080×700. The
scrollbar is a first-class material object: inset groove, raised draggable thumb.

## Material facts (v0.14, measured)

Probed on the running app, light pack: canvas `#D6DCD1`, card face `#DAE0D6`, ink `#14180F`,
secondary `#60655B`, no dark bleed above the card's lit corner. The same probes are repeatable with
`/tmp/shot/Probe.java` against any screenshot.

## Shadow engine (v0.15)

The material delegates all shadow drawing to **`dev.lennartegb.compose:shadow` 0.1.2** (KMP, served
via JitPack as `shadow-jvm`): CSS-style `boxShadow(blur, spread, offset, colour, shape, clip, inset)`.
`raised` is two box shadows (highlight up-left, shade down-right), `inset` is the same pair drawn
inside the shape, `elevated` is one downward shadow for floating layers. `ShadowEngineTest` fails the
build if hand-rolled blur shaders reappear. Verified by pixel probe: highlight halo `#E2E6DF` above
cards, shade `#CED3CB` below, face `#DAE0D6` over canvas `#D6DCD1`.

## Crisp rules (v0.15.1)

- **No drawn lines.** Separators are spacing (`Space.xs`), never 1 dp rectangles; the scrollbar is a
  thumb only, with no groove, because a groove reads as a hard vertical line at the card edge.
- **Bars are flat data.** Solid accent/danger fills, rounded on the *top* corners only
  (`Radius.bar = 6.dp`), no shadow, no blur — the cavity alone implies the depth. Clip before fill
  (`clip` then `background`) or the rounding never reaches the fill.
- **Bars stand on a baseline.** Each plot has a 1 dp ink-at-12% line under the bars and 16 dp of
  floor padding inside the cavity, so nothing collides with the inner shadow.
- **Shadows stay inside.** Views draw inside `clipToBounds()`, so a card's glow can never escape
  into the window margin below the wordmark.
- **Labels are solid ink.** Chart values, dates and category figures use `neu.ink` at full opacity,
  never the blended secondary.
- **Hairline edges.** Raised faces carry a 1 dp ink-at-5% border so they separate crisply from the
  canvas instead of glowing into it.
- **One instance.** A file lock in `~/.local/share/baki/instance.lock`; a second launch prints
  "Baki is already running" and exits, because stacked windows produce hard overlapping edges.

## Cards drop, they do not bloom (v0.15.4)

A card is one downward shadow (`cardSurface`): no highlight, nothing above the top edge. On a large
face the dual-shadow highlight bloomed into the whitespace under the header and read as a grey
smudge. Small controls (buttons, chips, the segmented thumb) keep the dual emboss, where it reads as
embossing rather than bloom. Probe: canvas is flat `#D6DCD1` above a card, shade `#D3D9CC` below.

## Read-only desk (v0.16)

The line between the clients is now explicit:

| | Phone | Desktop |
|---|---|---|
| Role | capture | understand |
| May | entry, shifts, GPS, routes, widget | read, sort, filter, compare, print, export |
| May not | — | create, edit or delete a record |

`ReadOnlyShellTest` fails the build if `addEntry/updateEntry/deleteEntry/**Shift` or the write dialogs
appear in the desktop shell. The desk keeps **Statement**, **Refresh** (pull), **Settings**
(theme/config) and CSV export.

Destinations: Overview · Entries · Shifts · **Routes** · **Compare** · Year. Comparison logic lives in
common `Compare.kt` (`periodStats`, `compareMonths`, `categoryTotals`) so the phone can reuse it.

Routes are **device-local**: the route store never leaves the phone, so the desktop Routes view shows
what exists on that machine (today: nothing) and an honest empty state.

## Route sync (v0.17)

Routes were device-local on purpose. They can now be reviewed at the desk, **opt-in and sealed**:

- **Off by default.** `Settings → Route traces` on both clients: a toggle and a shared *route key*.
- The phone seals each trace with **AES-GCM**, key = SHA-256 of the shared passphrase, envelope
  `RT1 | ivLen | iv | ciphertext`. Only the two clients know the key.
- `POST /api/routes` stores the opaque blob in `routes.json`, keyed by shift id; `GET
  /api/routes?since=YYYY-MM-DD` returns them. The server never parses a coordinate, and route blobs
  never enter `data.json`, so ledger backups stay free of movement history.
- Upload happens after a normal sync (last 45 days, only shifts that have a route); the desk pulls
  when the Routes tab opens or when **Pull** is pressed.
- Sharing the key is manual: type the same passphrase on both devices. Blank key disables sync.

`RouteCryptoTest` covers round-trip, wrong key, tampering and the envelope; `RouteSyncLiveTest` is an
opt-in end-to-end check against a running server (`BAKI_LIVE_SYNC=1`).

## Signposting pass (v0.17.1)

Reading at a glance is the desktop's only job, so every ambiguous signal got sharpened:

- **Funds**: a shortfall is larger (`subtitleNumeric`), terracotta, and labelled `SHORTFALL`; a surplus
  stays accent.
- **Entries**: category chips (top eight by spend) beside the filter, so scanning a category is one click.
- **Shifts**: the header now carries averages — `avg RM/h`, `avg km` — next to total net.
- **Routes**: the selected drive gets a deeper inset well and a 3 dp accent spine.
- **Compare**: changes carry `↑`/`↓` and keep the direction-aware colour.
- **Year**: idle months drop to 55% opacity; the best month's figure is written in accent.
- **Settings**: the veil is deeper (0.60 light / 0.70 dark) so the modal is unmistakably the focus.

## Shadow library leak (v0.17.2)

The scrim covered only part of the window; the untouched strip was exactly the width of everything
drawn after a shadow. Root cause: `dev.lennartegb.compose:shadow` 0.1.2 leaks a canvas translate on
desktop, so every shadow shifted everything painted after it (the dialog ended up drawn at +303,+14
while its layout stayed at 0,0 — which is why clicks missed).

Fix: each `boxShadow` call now sits inside its own `graphicsLayer()`, so a leaked transform is
confined to that layer. `ShadowEngineTest.everyShadowIsDrawnInItsOwnLayer` fails the build if a bare
`.boxShadow(` appears. Verified by a magenta marker: the dialog's drawn bounds went from
(573,147)-(1709,1015) to the window's own (270,133)-(1709,1015), and the scrim is uniform
`#969B91` on both sides.

## Mist: the soft-UI pack (v0.18)

A fourth palette, taken from the classic soft-UI board: a neutral cool-grey canvas, near-white raised
faces and a blue accent, with **no green tint**.

- `MistLight` surface `#E9EDF2`, canvas derived as `blend(surface, onSurface, 0.06)` → `#DEE2E7`,
  face one hair above it; `onSurface` `#2A3038`; accent `#2E6BD6` (the board's `#5B8DEF` darkened so
  white text clears AA); terracotta `#A8432C`; green `#1F6B4B`.
- `MistDark` is the same recipe at night: `#14171C` canvas, `#8FB0F2` accent.
- `BakiPalette.softUi` switches the material recipe: neutral canvas instead of accent-toned, and
  shadows tinted grey-blue instead of olive. The derived secondary is mixed 0.74 (not 0.66) so it
  clears 4.5:1 on the neutral canvas.
- Available on both clients: Settings → Colour → **Mist**. Contrast and material tests cover both
  variants.

## Critique pass (v0.18.1)

- **A crisp emboss rim.** Cards gain a tight top-left highlight (offset −2 dp, blur 3 dp, so it rises
  1 dp past the edge) — the dual-shadow read without the bloom that used to smear into the header.
- **Secondary text one notch darker.** Canvas secondary mixed 0.72 (sage/paper) / 0.78 (mist); 0.64 in
  dark packs. Section labels, captions, inactive tabs all inherit it.
- **Signed bars.** Losses hang *below* a zero line instead of being drawn upward: −60 no longer looks
  bigger than +39. `SignedBars` is pure and unit-tested; rounding flips with the sign.
- **Trend is now a trajectory.** The old daily bars duplicated "Last 7 Days"; the card plots
  **cumulative net through the month** as a line, ending at `now RM …`.
- **"shortfall" unwrapped** onto its own caption line under Fuel/Wear.
- **Clearer affordance.** Raised controls carry a stronger hairline (ink 10% light / 14% dark) and
  secondary button labels are semibold.

## True neumorphism (v0.19)

The desk now implements the material literally instead of a soft approximation.

| Tier | Distance / blur |
|---|---|
| Card | **9 dp / 16 dp** |
| Control (button, chip, segmented thumb) | **5 dp / 10 dp** |
| Well, input, track | **4 dp / 8 dp, inset** |
| Floating layer (dialog, menu) | one downward drop |

- **Face == canvas.** `Neu.panel` equals `Neu.base` in every pack; a test asserts it. Depth is only
  light and shade.
- **Light source top-left, always.** Highlight up-left, shade down-right, tinted: near-white
  `#F8FBFF` mixed into the canvas, and a blue-grey shade (`#2E3C4C`, or `#070A0E` in dark packs).
  No black-with-alpha anywhere.
- **Dark packs reduce distances by 40%** (`Elevation.distance/blur` scale by 0.6).
- **Selected states are carved:** the active segment and chip are *inset* with the flat accent fill;
  pressed buttons are inset; Refresh, the active tab and bars keep flat solid fills.
- **Room to breathe:** 32 dp gutter and 32 dp between cards (≥ blur + distance = 25 dp), and the
  content pane no longer clips, so a card's emboss is never cut.
- The emboss-rim experiment is gone.

Shadow-clipping ancestors, audited: the content `Box.clipToBounds()` was removed; the only remaining
clip is the **vertical scroll viewport** (inherent to scrolling — a card scrolled to the edge loses
its outer shadow), plus components clipping their own content (`NeuPanel`, wells, dialogs), which is
self-clipping, not an ancestor.

Captured all four packs in both modes (`BAKI_PALETTE`/`BAKI_MODE`): above every card the first
deviation from the canvas is **lighter** (+0.008…+0.011 luminance), never a dark smudge; dark packs
show no deviation at all. Paper and Night are single-mode packs by design — Colour and Appearance are
separate axes, which the Settings explainer now states.

## Shadow room at the scroll edge (v0.19.1)

The first card's 16 dp blur was being cut by the scroll viewport's top edge, which read as a bar
clipping the design. The header was never the cause — it has no bar. Fixes:

- the scroll content carries a 32 dp top inset **inside** the scroll (so it moves with the content),
  giving the 9/16 emboss its full 25 dp of room. v0.19.2: Overview and the right rail were missed by
  the first pass (they use their own `verticalScroll` call); every scroll container is now audited;
- the header's own 5/10 capsules get 16 dp of window padding (their reach is 15 dp);
- an 18 dp gradient from canvas to transparent sits at the viewport edge, so a card scrolled under it
  fades instead of being sliced.

The header stays fixed. If it should scroll away with the page instead, moving `Header` inside the
scrolling `Column` is the only change needed.

## Clipped insets (v0.19.3)

The shadow library's `inset = true` leaked outside rounded corners: a dark crescent plus a bright
seam at every well. The inset tier is therefore drawn locally (the only hand-rolled shadow left):
two blurred strokes, dark from the top-left and light from the bottom-right, **clipped to the
rounded path**, balanced save/restore so no canvas state leaks. Strength is `Elevation.INSET_STRENGTH` (0.72 × the outer tier), one constant; `BAKI_INSET`
overrides it at launch (e.g. `BAKI_INSET=0.55 baki`) so it can be judged live. Outer shadows (cards, controls,
floating layers) still come from the library, inside their own graphics layers.
`ShadowEngineTest` allows blur code only within `inset()` and requires the `clipPath`.

Also: outer shadow order is now **shade first, highlight last**, so the lit corner is never tinted by
the shade — the previous order produced a dark arc at card corners.

## Flat plots (v0.19.6)

The chart plots (Last 7 days, Month trajectory) are **flat trays**: `NeuWell(inset = false)`. The
cavity added no information there and was the only place the corner artifact showed. Every other
well keeps its inset — text fields, the segmented nav track, table hover, pressed controls and the
scrollbar groove.

## Insurance backfill (v0.19.7)

The renewal rule changed, but historical fees were derived under the old start-only rule and are only
recomputed on a write. Audited against the live store: 8 shifts, 4 fees (RM 30.00) recorded, while the
renewal rule wants 6 windows (RM 45.00). Backfilled with `recomputeCover` through the normal merge path
(`InsuranceBackfillLiveTest`, opt-in via `BAKI_BACKFILL=1`), after discovering one needed fee entry was
**tombstoned** from the old rule and therefore rejected by the server.

`pushWithTombs` now undeletes any `grabfee` entry that recompute legitimately re-creates, so a fee can
never be silently dropped by an old tombstone again.

## Instant tabs (v0.19.8)

Tab switches were crossfaded (140 ms in / 90 ms out). A fade composites **two complete pages**, each
with its own emboss, so the incoming shadows ramped from 0 to full alpha while the outgoing ones
faded — the "settling" that read as jank. Neumorphic depth is geometry, not opacity, so it cannot be
faded without looking wrong. Tabs now swap instantly, and `DesktopConsistencyTest` fails the build if
`AnimatedContent`, `Crossfade`, `fadeIn` or `togetherWith` reappears in the shell.

Motion that remains: the animated money counter (numbers only) and hover/selection state changes
(instant). Neither touches shadow geometry.

## Weekly statement import (v0.20)

The Grab statement is the income side of the books; the app is the expense side. `StatementParse` reads
the PDF text (BM or English labels), the phone picks the file, and `PdfText` extracts it with PDFBox
(`pdfbox-android` on the phone, `pdfbox` on the desk).

Parsed: week range, total income, total deductions, weekly payout, transport net, pickup/trip fares,
other income, incentives, tips, daily-insurance count, and a consistency check
(`income + deductions = weekly`).

**Tolls are not in the statement.** Verified against a real 14-page statement: there is no toll line,
Grab folds the reimbursement into the trip fare. So tolls stay an app-side estimate for route
decisions, never a reconciliation figure.

The More screen shows the last statement and compares it with what was logged for that week
(gross income gap, insurance count vs the cover rule).

## Tax pack (v0.21)

Year → **Tax pack** produces the Borang B picture from the records the app already holds:

- income: logged shift earnings + standalone income entries; imported Grab statements shown as a
  cross-check (not added, to avoid double counting);
- expenses by category, each marked deductible or not — fuel, toll, parking, car wash and maintenance
  are vehicle costs (pro-rated by business use), phone, Grab insurance and road tax are full business
  costs, food and “other” are never deducted;
- mileage: business km from shifts, an optional total-km field for the business-use share (blank =
  all business), and the insurance window count;
- net business income, printable HTML (A4) and CSV.

`taxYear()` is pure and tested; `taxPackHtml`/`taxPackCsv` are rendered from it.

## Bills (v0.22)

Recurring commitments tracked by **period**, not due date, so a month can be settled before it starts:

- `Bill` (monthly or annual, amount, category, business flag, optional goal) and `BillPayment` (links a
  period to the ordinary expense entry created when it is paid) live in the store and sync; the server
  whitelists and merges both.
- Paying a bill creates a normal expense dated **the day you paid**, with a note naming the period;
  the payment link marks that period covered. Paying in November for December still records November cash.
- The phone's Bills card shows what is covered this month, lets you mark each bill paid, and has one
  **Settle all for <month>** action that pays every open committed bill for that month. When a month is
  fully covered it offers the next one, and so on (prepay ahead).
- Optional bills (the car loan the family covers) are never due and never in the survival total; they
  appear only when the month's net can absorb them.
- Tax: subscriptions and phone are business costs; rent and car-loan principal are never deductible
  (LHDN allows capital allowance on the vehicle, not the loan principal).

Seeded: Rent 270 monthly (personal), Spotify 17.50 monthly (business), CelcomDigi 100 monthly
(business), Google 100 annual in January (business), Car loan 200 monthly (optional).

## Linking an existing entry (v0.22.1)

Bills can be marked covered by an expense that already exists, without recording new money:
`Bills.linkCandidates()` offers expenses in that period whose **amount matches** or whose **category
matches**, excluding entries already linked to any bill. This is how the November rent (logged as
"Other") and the November Spotify (logged under "Phone") can be attached to their bills instead of
being paid twice.

`Repo.linkBillPayment()` writes only the payment link (amount taken from the entry, paid date from the
entry), so the ledger does not change.

Known gap: bills themselves still have no add/edit screen — the five seeded commitments are fixed
until an editor exists.

## Bills-only sync fix (v0.22.2)

Bills were seeded server-side while the phone still ran a build without the bill model. After updating,
the phone kept showing "0 of 0" even after Sync now: `sync()` decided whether to save the merged store
by comparing only `updatedAt`, entry count, shift count and tombstone count. A merge that changed
**only bills / bill payments / statements / settings** compared equal, so the merged store was thrown
away — the data had arrived and been discarded.

`changed` is now `merged != store`, a full data-class comparison, so any field a future version adds is
saved too. `SyncChangeTest` guards the bills-only case. The Bills card also shows a "No bills loaded yet
· tap Sync now" state instead of inventing a far-future month for the settle button.

## Bill editor and monthly commitments (v0.23)

- **Add / edit / delete** from the Bills card: name, amount, monthly or annual (with renewal month),
  category chosen from the existing categories, a **business** flag for the tax pack, and an
  **optional** flag for leftover goals. Tapping a bill opens it for editing.
- Unlinking a payment is a **soft removal** too (`BillPayment.active = false`): the expense stays in the
  ledger, only the covered mark goes, and the change syncs because the newest row wins the merge. A
  link whose expense was deleted stops counting as covered on its own.
- Deletion is a **soft delete** (`active = false`), because bills have no tombstone on the server; the
  flag syncs and the bill disappears from every list. A bill with payments cannot be deleted.
- The card header now states the month's commitments: `November 2026 · RM 387.50 committed`, the
  average including annuals (`RM 395.83/month`), and `0 of 3 covered`. The desk shows the same two
  figures in its BILLS block.
- `Bills.committed()` counts active, non-optional bills falling due in that month; `averageMonthly()`
  spreads annual bills over twelve months.

## History and category rename (v0.24)

- **Bill payments history**: `Bills.history()` resolves every payment against its bill and expense,
  newest first, and marks broken links (`unlinked`, `expense deleted`) so a covered period with no
  money behind it is visible rather than silent. Reached from **History** on the Bills card.
- **Rename categories**: tapping a category name opens a rename dialog; the id never changes, so
  history keeps pointing at the same category. The id-keyed merge means the new name wins on every
  device. Add and remove (only when unused) behave as before.

## Desk payment log (v0.24.1)

The BILLS block on the desk now lists the five most recent payments (`Bills.history()`), each with bill,
period, amount and paid date; broken links show `unlinked` / `deleted` in the danger colour instead of
being hidden. Read-only, like the rest of the desk.

## Layout revision (v0.25)

Phone:
- quick-add chips and the category filter now use `FlowRow`, so "Car wash" and "Deepseek" are visible
  instead of being clipped at the card edge (both rows were technically scrollable, which is not
  discoverable). Only categories used in the month are offered as filters, and presets are capped at the
  eight most-used, so filters stay two rows instead of five. Presets skip categories already offered as
  one-tap amounts above them; the same chip twice was pure noise.
- the floating **+** is gone; it covered the first entry's amount. Adding lives in the ledger header
  ("+ Add") next to "see all", which is where the list is.
- the sync dot carries its state as text ("synced", "offline", "cached", "syncing", "local") instead of
  being an unexplained coloured dot.

Desk:
- Year lists only months with activity; idle months collapse to one caption ("8 months without
  activity") instead of eight `RM 0.00` rows and a future dash.
- Entries group by day: the date becomes a header with the day's totals, the repeated per-row date is
  gone, and the note column gets the space.
- Bills reads "open now: November 2026" when the month still has unpaid bills, "next open: …" otherwise.

## Inset repair (v0.26)

`NeuWell` painted `background(neu.base)` **after** `inset()`, covering the cavity it had just drawn. Every
inset well — text fields, segmented tracks, chart plots — was therefore flat in practice, even though the
code asked for depth. When `inset` is true the well now clips only; the modifier's own fill and blurred
inner rings do the rest.

- Month stepper rebuilt as one recessed capsule with flat chevrons inside; it used to stack a raised pill,
  two raised icon buttons and an inset label, which read as three separate bubbles.
- The two Overview plots and Compare's side-by-side bars sit in cavities again (`Elevation.inset`), now
  that the material can show them.
- A selected drive row uses an `accentSoft` tint instead of `inset`: selection is a state, not an input,
  and the ring showed as a dark strip along the row's left edge.

## Soft UI 2.0 compliance (v0.27)

The desktop brief is now implemented literally; the desk is not Material and never was, but three
parts of the material did not match the brief:

- **Tokens.** Light canvas `#E0E5EC`, dark `#1E222B`; ink `#1E293B`/`#F8FAFC`; Electric Blue accent
  `#3B82F6`; Emerald `#10B981`; danger red. The brief's `#64748B` secondary is 3.76:1 on `#E0E5EC`
  (below AA), so it is blended 20% toward ink to 4.68:1. The desktop palette picker is gone: one canvas
  and one accent per mode, Appearance still chooses light/dark. The phone keeps its own themes.
- **Shadow engine.** The JitPack `shadow` library is removed. `raised` and `elevated` draw their own
  dual blurred rounded rectangles with Skia `MaskFilter`, dark first and light last, each inside a
  `graphicsLayer`; `cardSurface` delegates to `raised`, and `inset` keeps its clipped inner rings.
- **Overlays.** Dialogs are frosted glass: translucent face, thin white border, no neumorphic double
  shadow, over a scrim. (True backdrop blur would need a backdrop capture; the translucency and border
  are the practical part of the spec.)
- Material chrome is still forbidden by `DesktopConsistencyTest`; `material3.Text`/`Icon` remain only as
  text/glyph primitives.

## Surface depth rules (v0.28)

The desk now follows the extruded/sunken rulebook literally:

- **Extruded:** header bar, Overview sidebar, boundary cards, resting buttons and unselected chips.
- **Sunken:** text inputs and search fields, segmented tracks, active chips/tabs, the month stepper, and
  progress/stacked bars (`NeuBar` is an inset groove; the fill runs inside it).
- **Flat/hybrid:** canvas background, icons inside buttons, and primary CTAs — accent fill with a single
  soft outer drop (`elevated`), not a second neumorphic emboss. Pressed/disabled primaries sink.
- No extruded card inside another: the sidebar used to wrap its content in a raised `NeuPanel`; that
  panel is gone and the sidebar itself is the structural surface.
- The sidebar's scroll now lives in an inner column. Applying `verticalScroll` to the same chain as
  `raised` clipped the first ~70dp of content; separating surface and scroll fixed it.

The rulebook also clarified why the header and rail were raised: they were previously bare canvas.

## Chart bay rules (v0.29)

- Every data-visualisation bay (Last 7 Days, Month Trajectory, Compare bars) uses one inset depth:
  **offset 3dp, blur 4dp** (`Elevation.viz` / `Elevation.vizBlur`). `NeuBar` tracks share it, so no screen
  mixes two chart depths.
- Bay content is padded **16dp on all sides** and clipped by the well's rounded shape, so negative bars
  and edge labels never sit on the inner shadow. Text fields and empty states got the same 16dp inner
  padding because they also hold long text inside a sunken well.
- `ChartBayTest` guards the shared depth and the 16dp padding.

## Selection is depth, not colour (v0.30)

Selected controls are pressed into the surface instead of filled with an accent:

- active tab (segmented thumb), active filter chip, and the selected drive in Routes all use an inset
  with a face darkened by 6% toward the shade, plus bold ink. No accent fill, no accent bar.
- the Routes row keeps a 4dp side margin so its inset ring is not clipped into a dark strip at the card edge.
- primary CTAs remain accent-filled + soft drop (they are actions, not selections); focus rings stay
  Electric Blue.

## Obsidian Slate dark mode (v0.31)

Light mode is unchanged. Dark mode now follows the Obsidian Slate brief exactly:

- canvas `#1E222B`; text `#F1F5F9` / `#94A3B8`; Electric Blue `#3B82F6`, Emerald `#10B981`, red `#EF4444`;
- raised surfaces use `#282D39` at 0.90 (top-left) and `#12151B` at 0.95 (bottom-right), offset 6dp, blur 10dp;
- every sunken surface (inputs, tracks, chart bays, selected rows) uses `#14171D` at 0.90 top-left and
  `#282D39` at 0.70 bottom-right, offset 3dp, blur 5dp, clipped to the rounded shape;
- selected rows are sunken with a 4dp Electric Blue indicator (no flat colour overlay); selected tabs and
  chips are sunken with bold ink;
- primary CTAs are extruded accent keys filled Electric Blue with white text (light mode keeps the hybrid
  accent + single drop).

Theme resolution fix: the desk previously derived dark from the *colour pack*. With a stored `paper`
pack it stayed light even when Appearance was Dark. The desk is palette-independent, so it now resolves
`paletteFor("sage", dark)` from the mode; the phone keeps its own packs.

## Stepper arrow discs (v0.31.1)

Each chevron in the month stepper painted `background(neu.base)` over the inset capsule, so the arrows
read as two separate circular buttons sitting inside the groove. The arrows now paint nothing at rest
(only a soft accent tint on hover), leaving one continuous sunken capsule with the chevrons carved into it.

## Desk polish (v0.32)

- sync status is a flat dot + label on the header, not a raised chip on a raised bar;
- the sidebar has its own scrollbar (the last metric no longer looks chopped at rest) and 16dp bottom
  breathing room; hairline rules separate spending / funds / bills / recent metrics;
- the header-to-content gap tightened from 32dp to 16dp.

## Signed bar scaling (v0.32.1)

The 7-day chart scaled every bar against the full plot height while positioning zero wherever the
positive/negative peaks met, so the negative peak ran past the bottom of the plot and straight through
its day label. Each sign is now scaled into the space it owns above or below zero, and the bar is clamped
to that space. Bars are also narrow (30dp, centred) with rounded data ends and a stronger zero baseline;
the bay stays the tactile surface, bars stay flat data ink (extruding seven bars inside a sunken bay
would fight its inner shadow).

## Trajectory redraw (v0.33)

The month trajectory is a sparkline rather than a bare polyline:

- Catmull-Rom curve (1/6 tension) so a running balance reads smoothly;
- gradient area under the line (accent 34% -> transparent), clipped by the sunken bay;
- quiet low/mid/high grid and a stronger zero line when the balance crosses it;
- a dot per day, an Emerald dot on the peak, and a haloed "now" endpoint;
- taller canvas (168dp) so the curve has room; labels keep 11-01 / now / 11-08.

## No desktop scrollbars (v0.33.1)

The desk is mouse-driven: the wheel and trackpad already scroll, so the drawn scrollbars were noise.
Removed from the sidebar and from Entries, Shifts and Compare. Scroll state and bottom padding remain,
so every item is still reachable; there is simply no persistent track/thumb.

## Statement import friction (v0.34)

- **Share straight into Baki**: the Android activity accepts `ACTION_SEND` and `ACTION_VIEW` for
  `application/pdf`; the bytes land in `SharedStatement`, and the app parses/saves them and shows a Toast.
- **Bulk import**: the picker is multi-select (up to 12 PDFs); each is parsed, valid weeks are saved
  (keyed by week, so re-imports replace), and the card reports imported vs skipped plus "weeks on file".
- WorkManager's Room database is opened reflectively; R8 stripped it in the first release and the app
  crashed at startup. Keep rules for `WorkManager`/`RoomDatabase` are now in `proguard-rules.pro`.
- **Wednesday reminder**: a WorkManager periodic task fires the next Wednesday at 10:00 and posts a
  notification; the device flag `statementReminder` (default on) is exposed as a switch on the statement
  card. Desktop compiles the same contract as a no-op.

## Current state (v0.37.3)

- **Phone**: the pre-minimal glass interface (v0.34.1) is the shipped design. The "less, but better"
  Today screen and its M3/WCAG pass are archived at tag `v0.35.4`; they are not in the build.
- Natural-language quick entry and voice were removed in 0.35.6 (unused); quick-add chips and the full
  Add sheet remain. The parser and its tests stay in the codebase.
- The floating glass **+** was restored above the nav in 0.35.8; it is glass, so it refracts the content
  directly behind it.
- PDF statement import: share/open PDFs, multi-select, Wednesday 10:00 reminder (v0.34/0.35).
- **Desk**: neumorphic Soft UI 2.0 in light and Obsidian Slate in dark, read-only, unchanged since 0.34.

## Durability pass (v0.36.0)

Storage and sync fixes after the feasibility audit:

- The dirty/outbox bit now lives in `ClientConfig.pendingPush` (device-local, encrypted). Every
  `saveLocal` marks it; only a successful push clears it. `sync()` therefore retries after a restart,
  and the retry push carries `store.tomb.ids` so deletions propagate too. The sync 304 path and the
  fresh-data path both go through one `pushAll()`.
- Local writes fsync the temp file, copy the previous file to `.bak`, and verify the rename. A store that
  cannot be decrypted or parsed is quarantined as `store.json.corrupt-<stamp>`; the app tries the local
  `.bak`, then the server, and surfaces the result in Diagnostics instead of opening empty.
- `StoreHealth` exposes load/save errors; Diagnostics shows them.
- Backup rotation only copies an existing store to `.bak` when it still carries the sealed envelope
  (`looksSealed`); a corrupt or empty file can no longer overwrite the last good backup.
- Verified on a side-by-side debug build against an isolated server copy: an entry added offline and a
  deletion made offline both survived an app restart and reached the server after it returned (tombstone
  included); a zeroed store was quarantined and the `.bak` restored, with the reason shown in Diagnostics.
- Verified on the phone debug build: offline add and delete both survived restart and reached the server;
  a zeroed store was quarantined and the backup restored. Release 0.36.0 carried the first pass; 0.36.1
  completes it with the all-tombstones push and the quiet background sync.
- Post-0.36.0 fix: every push path now sends the union of its explicit tombstones and `Store.tomb`, through
  one `pushWithAllTombs`; a successful add/edit can no longer clear the outbox while an older delete is
  still unknown to the server. Background syncs no longer set the header to "syncing" (manual syncs do).
- Still outstanding: server authentication, off-machine backups, and server-side fsync/error propagation.

## Totals correctness (unreleased)

- `dayTotals`, `monthTotals` and `weekTotals` now include `shift.incentive`; they were silently leaving
  incentive pay out of every day/month total.
- `Shift.reimbursedTolls` makes a toll a pass-through: it stays recorded in the shift and the ledger, but
  it is excluded from cash and operating costs.
- `dayOperating` / `monthOperating` are the canonical operating aggregates from `shiftMetrics`; they never
  include linked `fee-<shiftId>` cash entries, so insurance can't be counted twice. Shipped in 0.36.2.
- Today shows a secondary “Operating · after running costs” line so the recorded total and the operating
  total are no longer confused. The desktop overview is labelled “recorded, not operating”.
- Tests: incentive income, reimbursed tolls, fee-entry non-double-count, hours/rate.

## Hero pair and list cleanup (v0.36.3)

- Today's recorded net is still the hero; operating net/rate sits beside its label, on two lines,
  so the tall money figure never gets squeezed into a column.
- Spending/Shifts use human dates; repeated swipe/hold copy was removed; Shifts keeps one hint.
- A one-day month gets one "only day" card instead of identical best/worst cards.
- Desktop labels its recorded per-hour and operating last-week figures explicitly.
- The preview harness clears live.json so frames cannot inherit a stale live shift.

## Statement history and permission state (v0.36.4)

- Every imported week is listed behind View all weeks, with income/deductions, insurance reconciliation,
  logged gap and imported time.
- The Wednesday reminder shows a blocked-notification warning with Open settings / Check again.
- Share/VIEW accepts application/octet-stream as well as application/pdf, then sniffs %PDF within the first
  KiB; a renamed non-PDF is rejected.

## Logged-at timestamps (unreleased)

- `Entry.loggedAt` is set once when an entry is created and preserved through edits. `updated` remains
  the sync/edit timestamp.
- Today sorts by loggedAt (fallback updated for pre-field rows); Spending sorts by date, then loggedAt.
- Rows show "logged HH:mm"; old rows have no time and are not backfilled with invented values.
- 176 tests; preview checked in dark/light.

## Logged-at timestamps and entry confirmation (v0.36.5)

- Entries carry an immutable `loggedAt`; Today sorts by it, Spending by date then it. Old rows stay
  blank instead of inventing a time.
- Successful adds show a one-shot lime check in the snackbar; Undo remains intact.
- 176 tests; phone 0.36.5 / code 99.

## Fuel odometer prompt (unreleased)

- After a fuel entry is saved without an odometer, a skippable dialog asks for the dashboard reading.
- Quick-add fuel and the full Add sheet both route through it; the expense is already saved, so dismissing
  the prompt can never lose it.
- The last known reading is shown as a hint; a new reading must be positive and strictly higher.
- Skip keeps the entry and asks again on the next fill. Adding it updates the same entry (loggedAt intact).

## Payment QR wallet (unreleased)

- Phone-only personal receive QR wallet in More: import up to 3 images, label them, show full-screen.
- QR images and the index are sealed in device-local storage and never synced to the server.
- Full-screen viewer keeps the screen awake but does not change brightness; dark system-bar icons are
  forced while the white QR is open and restored on close.
- Dynamic launcher shortcut “My QR” opens More.
- Static codes only: if a bank/TNG code rotates, re-import it. No payment confirmation or balance access.

## Payment QR wallet (v0.36.6)

- Phone-only Receive QR card at the top of More: import up to 3 personal receive images, label, show
  full-screen. Images/index are sealed locally, never synced. Auto brightness is deliberately not used.
- Viewer keeps the screen awake and restores system-bar icon mode on close.
- Dynamic launcher shortcut “My QR” opens More.

## Snackbar/deletion fix (v0.36.7)

- One swipe invokes one row action; entry deletion is additionally de-duplicated by id.
- Undo is a compact label; the snackbar host sits above the floating + rather than under it.
- 178 tests; phone 0.36.7 / code 101.

## Live trace (unreleased)

- Live header uses a 52×18dp Canvas route: a curved line, moving dashes, and a travelling head dot.
  No scaling rings or Lottie. Paused freezes it; reduced-motion/system animation scale still applies.
- The live card enters with a one-shot M3 spring (MutableTransitionState, fade + scale + small rise).
- The trace only exists while a live shift is on screen; it is not in the seeded preview because preview has no live state.

## Maintenance odometer (unreleased)

- Maintenance entries now show the odometer field, labelled "Odometer at service".
- Service rows render the reading ("41,250 km") alongside the date and logged time.
- Fuel keeps its existing field and prompt; no schema change (Entry.odo already existed).

## Find server on Wi-Fi (unreleased)

- More → Sync has a one-tap "Find server on this Wi-Fi" action.
- Android checks it is on Wi-Fi/Ethernet, probes the local /24 on the server's UDP responder (43872),
  then writes the returned http/plainPort address, saves it and syncs.
- Tested on the real phone: found 192.168.1.32:8787 and synced. No server or manifest changes.
- Same-LAN only; it does not work over mobile data or a VPN and currently scans one /24 per interface.

## Date-aware Today actions (unreleased)

- Today no longer creates shifts: Add shift lives in the Shifts tab (top button + empty state).
- A shift card on Today shows Live only when the selected day is today and no live shift exists;
  past-day cards have no actions, and the redundant All→Spending shortcut is gone.
- A 30s ticker rolls `day`/`month` to the new today at midnight only if the user was already on today.
- Quick Add keeps four recurring amounts + a More chip; the category grid only appears when Quick Add is empty.
- The duplicate + Add text link and the long cover-paid explanation are removed.

## 0.36.8 release

- Phone only (desktop intentionally deferred to 0.36.9).
- Find server on Wi-Fi; live-shift Canvas route trace + spring entrance; maintenance odometer field;
  date-aware Today actions; Add shift in Shifts; midnight rollover; Quick Add collapse.
- 178 tests; phone 0.36.8 / code 102.

## 0.36.9 QR-only customer mode

- Dedicated QrActivity: only the QR, a label selector and Close; no dashboard, amounts, nav or server UI.
- Its own task, excluded from Recents; Back/Close finishes and removes the task.
- My QR shortcut targets QrActivity directly; old MainActivity QR intents redirect there.
- More → Receive QR row taps launch the same customer screen.
- No app lock or privacy cover (not requested); discreet amounts deferred until the whole ledger can be masked.
- Desktop remains deferred; cash-net model moves to 0.37.0.

## Cash truth (0.37.0 Gate 1)

- `CashTruth` distinguishes recorded net, operating net, cash received/spent/net, unpaid shift payouts,
  prepaid bills, and the latest statement anchor.
- A shift before the latest statement's covered day is settled; after it, only recorded payouts count
  as cash, and the remainder is explicit unpaid. No statement = no anchor, shown explicitly.
- Summary has a CASH TRUTH card; the old AWAITING PAYOUT card is removed to avoid contradictory totals.
- Bill prepayments count as cash on the entry date and are surfaced as paid ahead, never deducted twice.
- Transfers are still not an entry type; that remains an open Gate 1 gap.
- 184 tests (6 cash invariants), preview checked dark/light.

## Gate 2: service and weekly review

- Service card in More shows the last Maintenance entry with its odometer and a user-set next-service
  km/date. No service interval is guessed; targets can be cleared.
- Settings gained nextServiceKm/nextServiceOn; merge preserves them (and now also gpsCorrection/budgets).
- Summary has a Monday-Sunday weekly review: days, hours, net, RM/hr, fuel/km, best day, and shifts below
  the user's hourly floor.
- 188 tests, previews checked dark. Gate 2 done; no sign yet.

## Gate 3: privacy, type and touch

- Device-only discreet flag (ClientConfig.discreet), eye toggle in the header. Tap masks/reveals; rm()
  renders bullets while rmRaw() keeps exports/tax raw. Input fields stay editable.
- All primary amount surfaces audited: Today, Spending, Shifts, Summary/Cash/Weekly, More/statements/bills,
  Compare rates, WeekStrip, service, snackbars.
- Type: label/caption/labelStrong/captionStrong 14sp, nano/micro/section 12sp; 48dp eye and Undo hit areas.
- TalkBack custom Edit/Delete actions on swipe rows; eye has a content description.
- 190 tests (privacy + type invariants); phone toggle verified. Desktop and final sign remain.

## 0.37.0 release

- Gate 1 cash truth; Gate 2 service + Mon-Sun weekly review; Gate 3 discreet amounts + type/touch/TalkBack rows; Gate 4 desktop parity.
- Phone 0.37.0 / code 105. Desktop portable tar at dist/baki-desktop-0.37.0-linux-x64.tar.gz
  (release AppImage unavailable offline: ProGuard 7.8.0 not cached).
- Known gap: transfers are still not an Entry type; document this in the release notes.

## Shift yield (0.37.1)

- ShiftMetrics exposes gross/km; Today and Shifts rows show it beside net/hour.
- Shift editor shows gross/km and a red below-target line with the gross needed to clear the RM18 target.
  Warning only; saving is never blocked.
- One yield invariant test. 191 tests; phone 0.37.1 / code 106. Desktop not rebuilt for this phone-only slice.

## Transfers: explicit scope decision

Transfers are intentionally not an Entry type.

- Own-account transfers are not logged: they are neither income nor spending, and Baki's cash number is
  a flow through the tracked ledger, not a bank balance.
- Payments to another person are logged as Other with the reason in the note; that is real cash out.
- Loan repayments received are not earnings; note them rather than classifying them as shift/income.

This closes the former "transfer gap" by scope, not by missing code.

## Live yield and daily food cap (0.37.2 candidate)

- LiveBreakEven exposes gross/km and net/hour after running costs/cover. The live card shows them as
  "so far", coloured against the hourly target.
- Settings gained dailyFoodCapCents; More → Budgets sets it, Today shows one compact food line with
  spent/cap and remaining/over. Food category only.
- Tests: LiveYieldTest + DailyFoodTest; 194 total. Uncommitted at Gate A/B.

## More restructure (0.37.2 candidate)

- More is now a fixed three-way switcher: Money / Shift / App. Tabs stay above the scroll area.
- Money: Bills, Weekly Statement, Vehicle & target, Categories, Budgets.
- Shift: Payment QR, Service, Home Screen.
- App: Sync & routes, Safety, Liquid Glass, Appearance, Diagnostics, Backup, On this device.
- Removed the duplicate standalone Statement card; Weekly Statement already carries the latest details.
- 194 tests; phone Debug checked all tabs and sticky behavior. No sign; phone remains 0.37.1.

## 0.37.2 release

- Live yield; daily food cap; More Money/Shift/App with sticky tabs; bottom gutter.
- Personal route report is intentionally untracked under reports/ (contains GPS traces); not committed.
- 194 tests; phone 0.37.2 / code 107; desktop remains 0.37.0.

## Grab insurance duplicate guard

- The 13 Nov shift carried the correct RM7.50 shift-linked fee but a manual `grabfee` quick-add
  duplicated it. Server tombstone removed `c-mweov39k6810fb`; the auto `fee-s-...` remains.
- quickAdds now excludes `grabfee`, so insurance cannot be added manually from Quick Add again.
- Break note: the saved shift uses worked hours for cover crossing; a break can still expose a separate
  wall-clock boundary bug. That is not what caused this duplicate.
- 195 tests.

## 0.37.3 release

- Quick Add excludes grabfee; insurance remains shift-generated only.
- Server duplicate `c-mweov39k6810fb` tombstoned; 13 Nov auto fee remains RM7.50.
- 195 tests; phone 0.37.3 / code 108. Break/wall-clock cover bug still open separately.

## Reliability gate (0.37.4 candidate)

- Manual Grab insurance is rejected at the entry layer and hidden from manual categories.
- Cover windows use `shiftEndMs()`: start + worked hours + saved break minutes.
- Boundary tests cover a break crossing the 24h renewal, no-break fallback, linked fee creation and the end helper.
- `scripts/preflight.sh` is the mandatory live-data check before ledger/fee/location answers.
- 200 tests. No sign yet; phone remains 0.37.3.

## Paper Ledger phone UI (0.37.4 candidate)

- Paper palette: warm paper/ink/forest light, warm black/cream/brass night.
- Serif display and tabular money on the phone; Inter controls/body; small radii and ruled sections.
- Header uses a stamp-like sync status and a paper rule; Today uses a double rule under the hero.
- Phone previews resolve the stored phone pack; the desk keeps its Sage neumorphic system.
- Liquid-glass nav and + are explicitly protected; no tint/blur/geometry changes.
- 203 tests including Paper light/dark contrast and glass geometry.

## Paper Ledger refinement (0.37.5 candidate)

- Bundled Source Serif 4 (OFL) for display and tabular money; Inter for controls/body.
- M3 typography roles mapped to BakiType so Material controls stop using default type.
- Static low-opacity paper grain tile behind content; no shader, no animation, no overlay on text.
- 13sp section labels with increased tracking; 16dp screen gutters, 12dp block gaps, 16dp panels.
- Adaptive hero sizing and stacked metadata at 360dp / 1.3x font scale.
- The liquid-glass nav and + remain protected and untouched; 360dp nav labels still truncate by explicit choice.
- 205 tests and a 4-viewport × 5-tab visual sweep.

## Paper Sheet v2

- Simple lists render directly on the paper canvas: no card fill, no radius, no shadow.
- Spending/Shifts rows are contiguous; Today rows and More device rows use the same RowCard language.
- Inset 1dp hairlines use `LedgerRule(alpha = 0.16f)`; icon rows align the rule at 46dp.
- WeekStrip, food cap and day selector are continuous sheet strips, not individual cards.
- Bounded paper panels remain only for action-heavy groups: bills, statement import, live shift, cash truth,
  weekly review, settings groups. Modal sheets/dialogs remain contained.
- Swipe-to-edit/delete keeps its original gesture; the paper-colored foreground hides the reveal until a swipe.
- Liquid-glass nav and + remain untouched. 205 tests.

## Paper Sheet controls pass

- In/out metrics are a single ruled row; Quick Add and Spending filters are underlined paper actions.
- Spending budgets use ruled envelope rows with linear ink bars instead of progress rings/cards.
- Summary sparkline uses narrow ledger marks on a baseline, not a gradient curve.
- Categories and Diagnostics add internal 1dp hairlines.
- Snackbar is a flat ruled margin strip on Paper; Undo hit target preserved.
- EmptyState gains top/bottom rules on Paper; Today's empty icon loses its card fill.
- 205 tests. Liquid-glass nav/+ untouched.

## Paper Sheet ordered pass

- Live card is a ruled ticket with one net-so-far hero and text actions; timer/pause/end/payouts unchanged.
- Payout sheet uses a total header and continuous ruled payout rows.
- `BakiSheet` is flat paper on paper themes (4dp corners, no shadow, rules under the handle/footer).
- Entry form: ruled type switch, hero amount field, underlined categories.
- Shift form grouped into WHEN / PAY & DISTANCE / ODOMETER with a ruled estimate block.
- Budget form gains ruled sections and category rows.
- Trend bars, heatmaps and calendar cells use square ink/rule language; sparkline already ledger marks.
- Statement history rows are continuous; bill/profit dialogs use the paper surface.
- Liquid-glass nav/+ untouched. 205 tests.

## Completed-shift ticket

- The latest completed shift on Today is no longer a filled card; it is a ruled ticket with top/bottom hairlines.
- Same metrics, target check, band stamp and Live action preserved.
- The Shifts list rows were already continuous.
- 205 tests; liquid-glass nav/+ untouched.

## Paper Sheet broad pass

- QR customer activity uses Paper light, paper grain, ruled label tabs and a white scan slip.
- Summary cash truth/weekly review/funds/cost panels are ruled sections, not cards.
- More switcher is an underlined tab row; Bills/statement/settings/service/QR panels are flat.
- Shift form pairs stack at narrow width/large type.
- Field outlines are quieter; badges, emoji glyphs and inline empty states cleaned up.
- Widgets intentionally remain a separate platform gate. 205 tests; glass nav/+ untouched.

## Accessibility gate

- All interactive controls use a 48dp minimum; `Control.secondary` was raised from 44dp.
- Key text links, payout rows, category actions, route controls and settings segments were raised to 48dp.
- Field boundaries use full muted ink (>3:1); Paper text pairs are enforced by `ContrastTest`.
- Section labels and empty-state titles expose heading semantics; tabs expose selected state and Tab role.
- Charts expose summary content descriptions.
- `AccessibilityTest` enforces the 48dp control tokens; 207 tests.
- Glass nav/+ geometry remains untouched (selection semantics only).

## 0.37.4 release

- Signed with the existing release key (`f73c832f...`), versionCode 109.
- Installed over 0.37.3; data retained.
- 207 tests; a11y gate: 48dp controls, paper contrast, heading/tab/chart semantics.
- Signed smoke test: Today, Add spending, Shift form, Shifts, More; no fatal/ANR.
- Residual: no tablet max-width container; QR activity must be opened through Payment QR; widgets unchanged.

## Collapsing header

- Large brand header now lives inside each tab's scroll content, not the fixed shell.
- More's header, tabs and sections share one scroll column.
- A compact 56dp glass header fades in only after the large header scrolls 56dp away.
- Uses the same backdrop, glass tier, fallback, privacy action and sync stamp as the nav.
- Scroll state is tracked with `snapshotFlow`; returning to the top hides the compact bar.
- 207 tests; glass nav/+ geometry unchanged.

## 0.37.5 release

- Full header now scrolls inside every tab; compact 56dp liquid-glass header appears after 56dp.
- Compact bar shares the nav backdrop/tier, privacy action and sync stamp.
- Signed with the existing release key, versionCode 110; installed over 0.37.4 with data retained.
- 207 tests. Device check: Today collapse/expand, More and Spending collapse.
- Trade-off: More's tab row scrolls with its header rather than staying pinned.

## Header glass refraction

- Collapsed header is now a full-width, edge-to-edge glass section, not a floating pill.
- Status-bar area is included in the glass.
- Refraction increased on the shared `GlassSurface` (strong tier: 4dp blur, 28/56dp lens; weak: 2dp/16/34) and the selected nav pill.
- Header tint reduced to 0.22 so the effect comes from refraction, not opacity.
- 207 tests; signed nav/+ geometry unchanged.

## 0.37.6 release

- Full-width glass header (status bar included), no floating pill.
- Shared refraction strengthened: strong tier 4dp blur + 28/56dp lens; weak 2dp + 16/34.
- Selected nav pill uses 2dp blur + 20/36dp lens.
- Header tint reduced to 0.22; legibility comes from diffusion/refraction.
- Signed with existing key, versionCode 111; installed over 0.37.5 with data retained.
- 207 tests; collapse and expand verified on the signed package.

## Rolling funds

- Fuel and wear are now lifetime/rolling provisions, carried across months.
- `Fund` exposes lifetime accrued/spent, balance, and selected-month contribution/withdrawal.
- The rolling balance stops at the selected month; future months cannot leak into a past view.
- Summary labels them FUNDS · ROLLING and shows monthly + accrual, − spending and shortfall.
- Desktop uses the same model, including wear spending.
- 210 tests, including future-month boundary coverage.

## 0.37.7 release

- Fuel/wear funds are rolling provisions, as-of the selected month.
- Monthly contribution/withdrawal and shortfall shown under each rolling balance.
- Desktop funds block uses the same model.
- Signed with the existing key, versionCode 112.
- 210 tests. Latest synced snapshot: 12 shifts, 83 entries, 22:15.
- ADB install not completed: `192.168.1.19:37079` refused authentication.

## 0.37.8 fund layout

- Monthly contribution, withdrawal and shortfall are separate lines, so the 360dp row cannot crowd.
- Rolling reserve label clarified.
- 210 tests; signed next.

## 0.37.8 release

- Rolling fuel/wear reserves carried across months, as-of selected month.
- Monthly contribution/withdrawal and shortfall on separate lines for narrow screens.
- Desktop uses the same rolling model.
- 210 tests. Signed versionCode 113; installed on the phone after pairing.
- Latest snapshot: 83 entries, 12 shifts, updated 22:15.

## 0.37.9 Summary statement

- Seven-part Summary: statement cover, month-in-ink chart, week strip, ranked spend, compact calendar, reserve meters, demoted cash truth.
- Month chart has 7D/30D tabs, zero line, target-per-active-day line and best/worst margins.
- Calendar uses compact 30dp cells, future fade and a best-day border.
- Funds show one-month-target reserve meters plus monthly accrual/withdrawal/shortfall.
- Summary/Today vertical rhythm reduced to 8dp; section rules tightened.
- 210 tests; signed versionCode 114 and installed on the phone.

## Phase 1: Day page and receipts

- Tap `day page →` on Today to open a dated paper page.
- Entries list in chronological order with a per-row running balance margin.
- Spending rows also carry a running balance margin.
- Day notes are stored as `Store.dayNotes` with last-writer-wins merge.
- Receipts are compressed JPEGs (base64, <=180k chars) on `Entry.receipt`, synced by the tracker server.
- Receipt picker: Android photo picker; desktop file picker. Receipt thumbnail, preview, replace and remove.
- Server preserves receipts/day notes while remaining backward-compatible with older clients.
- 216 tests; 360dp and 1.3x checked.

## 0.38.0 Phase 1 release

- Day page with running balance margin, shifts, page note and receipt controls.
- Receipts stored as compressed base64 (<=180k chars) on entries and preserved by the tracker server.
- Day notes stored as last-writer-wins `DayNote` map; schema is optional for old stores.
- Spending rows show an entries-running balance margin.
- 216 tests; signed versionCode 115, installed on the phone.
- 360dp and 1.3x day-page checks passed.

## Phase 2: close and reconciliation

- Day page can be closed/reopened; closing is a review stamp, not a lock.
- Day close state is a last-writer-wins map and syncs across devices.
- Statement weeks get a separate reconciliation mark map; Mark reconciled/Reopen never mutates imported data.
- Matched/difference status combines gross gap and insurance count.
- Write actions are disabled visibly in read-only mode.
- 220 tests; signed next.

## 0.38.2 Phase 2 release

- Daily close/reopen seal implemented; close is review-only, edits remain allowed.
- Statement reconciliation marks are separate from imports and can be reopened.
- Server preserves both maps. 220 tests.
- Signed versionCode 117, installed. Day-close and statement mark/reopen tested on-device.
- 360dp day-page close row checked.

## Phase 3: envelopes and reserves

- Envelopes use base allocation + previous-month carry + per-month moves.
- Carry is opt-in and only applies when the previous month had activity.
- Envelope move dialog adjusts the current month without changing the base.
- Reserve targets are explicit RM values, with a one-month default.
- Reserve top-ups/withdrawals are signed virtual transactions with recent history.
- Settings, moves and reserve transactions are preserved server-side.
- 223 tests; signed next.

## 0.38.4 Phase 3 release

- Envelopes: base + opt-in carry + per-month moves, with read-only guards.
- Reserves: explicit targets, virtual top-ups/withdrawals and movement history in a paper dialog.
- Server preserves settings, moves and transactions; old remote snapshots cannot erase local Phase 3 settings.
- 224 tests; signed versionCode 119 installed.
