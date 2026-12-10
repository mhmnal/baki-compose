# Baki Design Law

**Canon version:** 0.128.4 · **Updated:** 2026-12-10

## M3E canon (current)

Baki now uses Material 3 Expressive as its visual language.

- One flat expressive surface per money screen; no Braun board, cut corner, lime edge, seal, ticks or glow.
- Large 28 dp instrument cards; 20 dp receipt/group corners.
- Sans typography throughout. No Plex Mono UI labels.
- Dynamic Color is the default visual palette; Hero uses `primaryContainer`, support surfaces use tonally related `surfaceContainer*` steps.
- No dashed receipt rules, notches or paper borders.
- Rounded 8 dp accounting bars.
- Actions use scheme primary/onPrimary; no fixed Braun yellow.
- Keep generous M3E spacing, expressive motion, accessible 48 dp controls.
- High contrast remains an accessibility override, not a separate design language.

The sections below are historical Braun notes retained for provenance; where they conflict with this M3E canon, this section wins.

This is the only visual canon. It supersedes earlier design notes, migration logs and review packs.
If a surface is not defined here, it is not a design rule yet.

Baki is an **auditable field ledger**. Every number should look like it can be checked.

## Four materials

Every visible surface is one of these, or plain page.

### Cover — the physical board

One per top-level money screen: Today, Spend, Shifts.

- Botanical Prism obsidian-pine face `#07110B`, warm paper ink `#F6F0E4`
- Android API 33+: live AGSL prism ribbon (`TODAY`, `SPEND`, `SHIFTS` distinct geometries) ramping obsidian pine → deep forest → emerald → Baki lime `#DFF56A` → warm cream core `#FFF6DC`, with a calm legibility pocket behind the numeral and a subtle pocket behind the top-right seal
- Desktop / fallback: soft multi-stop radial glow matching the same three `BloomKind` placements and palette
- one 26 dp cut at the bottom-right
- 6 dp lime `#DFF56A` board edge visible at the right and bottom
- one debossed cream starburst seal (`SoftBurst`), top-right
- no border, no blur, no shadow, no discs
- only the primary number and the seal inside
- no date, caption or secondary metric inside
- labels and captions sit outside the board
- the lime edge is a **brand exception**, not a state signal

The board is the only hard offset in the system. Paper keeps its soft offset.

### Paper — money records

Day ledger, Spend history, Shifts history, monthly statement, Week Close.

- `surface` fill, bordered by a 1 px rule at 55%
- 2–4 dp corners with shallow side notches
- 5 dp offset shadow: pine at 18% in light mode, true black at 52% in dark mode
- dashed 1 px rules between entries
- Plex Mono metadata and `/` receipt headers
- at most one lime stamp per receipt
- entrance: 280 ms fade / 12 dp rise
- receipt lines: 220 ms, 45 ms stagger, maximum 8 delayed lines

Paper is for **reading a record**. Never put an action button, form or navigation control on it.

### Instrument — analysis and secondary readouts

Charts, heatmaps, food fund, shift pay, route, data health, envelopes.

- 16 dp radius
- flat tinted surface: `surfaceContainerLow` / `surfaceContainerHigh`
- no border, no shadow, no receipt lines
- flat 6 dp accounting `LinearProgressIndicator` bars (never wavy)
- readouts only
- top-level `/` label uses Plex Mono; secondary labels are sentence-case sans
- may contain an inline text trigger, never a primary button or form

Ruled instrument: only active Month in Ink (phone) and Running Net (desktop) use the ledger grid; both carry right-aligned Y-axis RM ticks and translucent area fills, and sparse `CHART PENDING` omits the grid. HoursHeatmap uses a visual 5-swatch scale bar. RouteMap dark-tints OSM tiles in dark mode.

### Action — capture and control

Forms, sheets, buttons, chips, tabs, filters, FABs, confirmations.

- Material 3 Expressive
- 24 dp+ shapes
- 48 dp minimum touch target
- no notches, receipt rules or paper stamps
- one filled primary action per content block; the global quick-add FAB is chrome, not a second content primary
- secondary actions are tonal or text
- coral/rust is for destructive or attention states, not a second content primary
- filters share one shape family; selection is fill and icon, never a circle-versus-rectangle change
- primary actions sit outside Paper and beside or outside Instruments

Input should feel easy. Records should feel exact.

## Navigation

- Phone: five-destination floating dock; active tab uses a calm rounded pill indicator (`CircleShape`, `primaryContainer`). `SoftBurst` is reserved strictly for the Brand Mark (Desktop rail / wide rail) and Cover Board seal.
- Desktop/tablet: plain rail with `SoftBurst` brand mark and subtle keyboard shortcut footer (`Ctrl+1–8 · Ctrl+R sync`); no numbering.
- Section labels use `PhoneSectionLabel` / `DeskLabel`: Plex Mono, uppercase, `/`, one line.
- Day/month headers are open rows, not cards.
- More navigation uses the `Money | Work | App` tabs directly above content (no decorative hero banner).

## Type

- Display: Archivo variable, tight negative tracking and tabular figures (`tnum`) baked into `bakiTypography()`.
- Body and UI: Archivo variable.
- Labels and metadata: IBM Plex Mono (Regular, Medium, SemiBold mapped to Bold), uppercase, tracked.
- No platform `Monospace`, no Roboto or system sans in the visual system.
- Hero numerals remain the current Archivo width/weight composition.
- `archivo_expanded_800.ttf` removed (unused).

Receipt grammar: `/ SECTION`, `01`, `■`, `RM … OUT`, `RM … NET`.

## Colour

### Light

| Role | Token |
|---|---|
| page | `surface` `#FFFCF5` |
| paper | `surface` `#FFFCF5` |
| instrument low | `surfaceContainerLow` `#F7F0E4` |
| instrument high | `surfaceContainerHigh` `#EFE6D9` |
| second tint | `surfaceContainerHighest` `#E8DED1` |
| ink | `onSurface` `#1B1712` |
| pine | `primary` (deep pine) |
| cover ink | `#F6F0E4` |
| lime | `#DFF56A` |
| mint | `primaryContainer` `#CBEAD5` |
| coral | `secondaryContainer` `#FBD9CF` |

`background` is `#F4EFE6`; the app paints pages on `surface #FFFCF5`, not `background`.

### Dark

| Role | Token |
|---|---|
| page | `surface` `#161210` |
| paper | `surface` `#161210` |
| instrument low | `surfaceContainerLow` `#211B16` |
| instrument high | `surfaceContainerHigh` `#2A231D` |
| second tint | `surfaceContainerHighest` `#352B23` |
| ink | `onSurface` `#F2ECE4` |
| mint | `primary` `#A7E8BD` |
| rust | `secondaryContainer` `#7A2D18` |

The cover stays deep pine (`BakiBoard`) with `#F6F0E4` ink in both themes.

### Accent rules

Lime is reserved for:

- the board edge
- a closed/settled stamp
- positive month movement
- the selected/current document stamp

Mint is for primary actions and selected controls. Coral/rust is for attention, destructive actions and warnings.

A frame may carry one action accent and one state accent. Do not add a third high-energy hue. The board edge is brand, not a third accent.

## Shape and elevation

```text
board cut            26 dp bottom-right
board edge           6 dp
receipt corner       2–4 dp
action radius        24 dp+
instrument radius    16 dp
paper border         1 px at 55%
paper shadow         5 dp offset, pine at 18%
instrument shadow    none
cover shadow         none
```

A surface may have either a border plus offset shadow, or soft tinted elevation. Never both.

## Motion

- Cover: 6 dp board edge emerges over 360 ms; seal presses at 180 ms.
- Paper: 280 ms fade / 12 dp rise.
- Receipt lines: 220 ms, 45 ms stagger, maximum 8 delayed lines.
- Delete: 170 ms fade / collapse before the ledger commit.
- Stamp press: once when label or tone changes.
- Actions: Material defaults.
- Reduced motion snaps all of the above; never removes contrast.
- No loops, parallax, marquees, scroll hijacking or hover-only discovery.

## Content behaviour

- records enter through the staggered receipt line
- a deleted record fades and collapses before the delete commits
- deletion commits once; leaving the screen mid-exit still commits
- undo appears after the exit
- stamps press once when state changes
- no animation delays reading or blocks input

## Long ledger density

- short days keep the generous receipt row
- more than six lines in a day/date group switches to compact receipts
- compact rows: 48 dp minimum, 28 dp stamp, body-medium title, label-small metadata
- compact never engages above 1.3× font scale
- Today’s bottom inset clears the floating navigation dock and quick-add FAB
- no record hides behind the floating action at the end of the page

## Desktop

Desktop is a read-only companion: editorial, open and calm.

- open masthead and tables, not cover boards
- one dominant paper document per record view
- analysis column stays flat and subordinate
- no duplicate running-net total beside the statement total
- table rows: 120 ms hover tint and 1 px pine focus ring
- validated at 1080 and 1440 px

Do not copy phone-only chrome to desktop: no cut board, floating dock, FAB stack or full-width pill CTAs.

## Instrument plates

All Summary information sections use one plate:

- 16 dp flat `surfaceContainerLow`
- header: sentence-case sans title left, Plex Mono trailing metric right
- no decorative dot
- no nested card
- one visualisation per plate
- inline triggers allowed (`Manage`, category taps); no primary actions
- applies to Where it went, Calendar, Net by hour, Funds and Cash truth

## Action tab in the dock

- 48 dp action tab, 16 dp rounded, filled primary
- pine in light, mint in dark; cream/on-colour plus
- the sixth slot of the bottom dock on phones; never floats over a record
- seated in a solid 6 dp machined recessed socket (`surfaceContainerHighest` light / `surfaceContainerLowest` dark) with a 1 px rim — never transparent `BlendMode.Clear` cutting through scrolling text
- the action tab has no drop shadow; the recessed socket and rim carry the depth
- the dock carries a crisp 1 px hairline border (`outlineVariant` at 45%) and no drop shadow
- shown on every tab; absent in read-only mode, during a live shift, or while a sheet is open
- opens the action slip above the dock
- no 96 dp expressive FAB

## Action slip

The quick-action menu is a slip, not a stack of cards:

- 16 dp rounded `primaryContainer` surface, max 300 dp wide
- `/ QUICK ENTRY` header in Plex Mono, dashed rules between rows
- Plex Mono labels; rows 52 dp; press squish and a right-to-left stagger (70/35/0 ms)
- blooms from the tab's bottom-right corner over a 28% scrim
- paper typography only, never the paper material

## Open blanks

Bills and Weekly Statement empty states are open ruled blanks, not cards:

- one outline stamp: `NO BILLS`, `NO STATEMENTS`, `NO RECORDS`, `NO MATCHES`, `NO SHIFTS`
- one title and one hint
- a dashed rule below
- the action stays outside the blank
- no background card

## Document hierarchy on Stats

- Monthly Statement is the primary paper document.
- Week Close is secondary paper: 88% width, aligned left, same rules.
- Week Close actions follow the narrower paper.
- Sparse Month in Ink collapses to a short ruled placeholder with `CHART PENDING`; it does not reserve the full chart height.
- The full ruled grid appears only once the chart is active.

## Shifts page

- all-time board at the top; no weekly count in its caption
- the week paper carries its own shift/hours/km scope line
- one open all-time summary line follows the last paper; no card
- no duplicate all-time metric inside the board

## Sheets

- sheet actions live in the pinned `BakiSheet` footer
- only the form body scrolls; Save/Delete/confirm never leave the viewport
- the footer lifts with the keyboard via `imePadding`
- footer actions keep the same primary/secondary hierarchy as the page
- a long form must not push its confirm action below the fold

## Bottom chrome

- the snackbar sits above the measured dock, not under it
- dock labels keep one line and cap their effective size at 1.8× type
- the action tab is 48 dp at every type size, inset 14 dp from the dock's right edge
- the cut corner stays with the cover board; the dock is flat and carries no shadow
- the end-of-list inset guarantees the last record clears the dock
- the menu opens above the dock; it never covers a record while closed
- the moat is chrome and swallows taps

## XL behaviour

- Data Health count stacks below its label at ≥1.3× type
- More Hero stacks stamp + section label above the title at ≥1.3× type
- receipt headers (week, spend day) stack their total under the title at ≥1.3× type
- month statement and Week Close headers stay single-line at standard type; at ≥1.3× they may wrap
  and the total moves below rather than sharing the line
- no paper header wraps to a second line at standard type
- no dock label ellipsizes at 1.8×

## Weekly audit

- `Review week` opens a full audit page, not the close sheet
- paper summary at the top: week range, open/closed stamp, recorded net, received, variance
- audit instruments below: Shifts, Statement, Payouts, Running cost
- actions sit outside the paper: Close week / Review close and Done
- Close week drops to the existing quick-close sheet
- desktop has a dedicated read-only Audit spread: week record paper left, audit instruments right

## Money scopes

Four labels, four jobs:

- **Recorded / cash net** — ledger entries plus shift gross, minus recorded spending; no accrual.
- **Operating net** — shift gross minus running cost, cover and monthly fixed-cost apportionment.
- **Settlement** — received cash vs statement weekly or recorded gross.
- **Payout** — recorded gross vs payouts received.

Today's target progress uses **operating net**. Desktop, exports, week close and Weekly Audit use
the same `operatingMetrics` definition. Do not reintroduce a no-overhead display path.

## Signature palette

One fixed signature identity with light, dark, and high-contrast variants:

- **Oat & Pine** (light) / **Roast & Pine** (dark) — `#DFF56A` lime board edge, Botanical Prism obsidian-pine cover (`#07110B`).

Dynamic/wallpaper colour and alternate editions (`Bone & Ink`, `Clay & Olive`, `Slate & Brass`) are removed so every surface, shader ramp, and receipt is tuned to one cohesive identity. Error/destructive remains a shared red family.

## Desktop type

- every desktop screen uses `desktopTypography`
- body/label sizes raised for desk distance, not phone parity
- paper/instrument composition unchanged
- 1080 and 1440 are the reference widths

## Portable backup health

- `lastBackupAt` is an export timestamp, not proof that the portable file still exists
- Data Health checks Downloads for a Baki backup file
- if the file is missing, the report says so instead of calling the backup recent
- no automatic portable backup is implied

## Motion, reduced motion & shader canon (Wave 3/4)

- **Single motion registry:** `BakiMotion` (`Motion.kt`) owns canonical durations (`TabFadeMs`, `GaugeMs`, `CollapseMs`, `ReceiptRiseMs`, `CoverEdgeMs`, `HoverMs`) and `bakiPressSquish` (`0.97×` press scale).
- **Reduced motion (`LocalReducedMotion`):** honours both user preference and Android `ANIMATOR_DURATION_SCALE == 0f`. Disables tab slides/fades, press squish, gauge sweeps, snackbar entrance, and shader idle drift.
- **Calm sheet fills:** amount `CentsField`s inside `BakiSheet` use `primaryContainer` when focused and `surfaceContainerHigh` when unfocused.
- **Hairline borders over drop shadows:** floating rails, menus, and tooltips prefer `1.dp` `outlineVariant` borders over heavy drop shadows.
- **AGSL cover bloom:** uses the 0.96.0 Botanical Prism shader (`numCentre = (0.0, 0.02)`, `0.44 * asp` keepout) and never wraps inner composables in `.graphicsLayer`.
- **Desktop Ledger:** interleaves shifts (at operating net) and entries chronologically with `All / Entries / Shifts` filter so `RUNNING` reflects true net cash flow.

## Decision test

Before adding a surface:

1. Is this a record, an interpretation or an action?
2. Does it have exactly one material tier?
3. Does it compete with the document beside it?
4. Would removing the styling make it harder to audit?
5. Does it work in dark mode, large type, reduced motion and TalkBack?

If the answer is unclear, it is not ready.

## Document status

- **Canon:** this file.
- **Historical, not canon:** `DESIGN.md`, `MD3_MIGRATION.md`, `NEXT.md`, `DESIGN_AUDIT_0.70.md`, `visual-review/`, `baki-design-review-069/`, `design-drafts/`.
- **Reference, not canon:** `design-reference/M3E_STUDY.md`.
- **Current release/handoff:** `STATUS.md`.
