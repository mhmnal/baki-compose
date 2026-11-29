# Baki Design Law

**Canon version:** 0.76.0 · **Updated:** 2026-11-30

This is the only visual canon. It supersedes earlier design notes, migration logs and review packs.
If a surface is not defined here, it is not a design rule yet.

Baki is an **auditable field ledger**. Every number should look like it can be checked.

## Four materials

Every visible surface is one of these, or plain page.

### Cover — the physical board

One per top-level money screen: Today, Spend, Shifts.

- deep pine face `#0B331E`, warm paper ink `#F6F0E4`
- one 26 dp cut at the bottom-right
- 6 dp lime `#DFF56A` board edge visible at the right and bottom
- one debossed cream starburst seal, top-right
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
- 5 dp offset pine shadow at 18%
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
- readouts only
- top-level `/` label uses Plex Mono; secondary labels are sentence-case sans
- may contain an inline text trigger, never a primary button or form

Ruled instrument: only the phone Month in Ink and desktop Running Net use the ledger grid.

### Action — capture and control

Forms, sheets, buttons, chips, tabs, filters, FABs, confirmations.

- Material 3 Expressive
- 24 dp+ shapes
- 48 dp minimum touch target
- no notches, receipt rules or paper stamps
- one filled primary action per view
- secondary actions are tonal or text
- coral/rust is for destructive or attention states, not a second primary
- primary actions sit outside Paper and beside or outside Instruments

Input should feel easy. Records should feel exact.

## Navigation

- Phone: five-destination floating dock.
- Desktop/tablet: plain rail; no numbering.
- Section labels use `PhoneSectionLabel` / `DeskLabel`: Plex Mono, uppercase, `/`, one line.
- Day/month headers are open rows, not cards.
- More navigation is an open row with a 4 dp square stamp.

## Type

- Display: Archivo variable, tabular figures.
- Body and UI: Archivo variable.
- Labels and metadata: IBM Plex Mono, uppercase, tracked.
- No platform `Monospace`, no Roboto or system sans in the visual system.
- Hero numerals remain the current Archivo width/weight composition.
- Archivo Expanded is reserved for future display experiments; not body.

Receipt grammar: `/ SECTION`, `01`, `■`, `RM … OUT`, `RM … NET`.

## Colour

### Light

| Role | Token |
|---|---|
| page | `surface` `#FFFCF5` |
| paper | `surface` `#FFFCF5` |
| instrument low | `surfaceContainerLow` `#FAF5EC` |
| instrument high | `surfaceContainerHigh` `#EFE6D9` |
| second tint | `surfaceContainerHighest` `#E8DED1` |
| ink | `onSurface` `#1B1712` |
| pine | `primary` `#0B331E` |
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
| instrument low | `surfaceContainerLow` `#1C1713` |
| instrument high | `surfaceContainerHigh` `#2A231D` |
| second tint | `surfaceContainerHighest` `#352B23` |
| ink | `onSurface` `#F2ECE4` |
| mint | `primary` `#A7E8BD` |
| rust | `secondaryContainer` `#7A2D18` |

The cover stays `#0B331E` with `#F6F0E4` ink in both themes.

### Accent rules

Lime is reserved for:

- the board edge
- a closed/settled stamp
- positive month movement
- the selected/current document stamp

Mint is for primary actions and selected controls. Coral/rust is for attention, destructive actions and warnings.

Do not put more than one high-energy accent in the same frame. The board edge does not count as a second accent inside the board.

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
- Today’s bottom inset is measured dock + 128 dp, clearing the 96 dp FAB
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
