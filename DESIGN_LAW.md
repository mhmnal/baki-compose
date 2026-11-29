# Baki Design Law

Baki is an **auditable field ledger**.

Every number should look like it can be checked.

## Three materials

### Paper — money records

Monthly statement, week close, day ledger, Spend history, Shifts history.

- white paper surface
- 1 px ink rule at 55%
- 4 dp corners, shallow side notches
- 5 dp offset pine shadow at 18%
- dashed rules between entries
- monospace metadata
- at most one lime stamp per receipt
- receipt entrance: 280 ms fade/rise
- receipt lines: 220 ms, 45 ms stagger, cap at 8 delays

Paper is for **reading a record**, never for data entry.

### Instrument — analysis

Charts, heatmaps, trends, comparisons, envelopes.

- warm tinted fill
- 24 dp+ radius
- no border
- no offset shadow
- no receipt lines

An instrument panel may sit near paper, but must not compete with it.

### Action — capture and control

Forms, sheets, buttons, pickers, FABs, settings, confirmations.

- standard Material 3 Expressive
- 48 dp touch targets
- accessible semantics
- no notches, receipt rules or paper stamps

Input should feel easy. Records should feel exact.

## Weight

```text
Paper       100%
Instrument   40%
Action       20%
Never alternate 100 → 90 → 100.
```

If two adjacent surfaces have equal visual weight, one is wrong.

## Type

- Display numbers: Archivo variable, tabular figures.
- Body: normal Baki sans.
- Metadata and receipt headers: monospace, uppercase, tracked.
- Never set body copy in monospace.
- Never use all-caps for paragraphs.
- Receipt grammar: `/ SECTION`, `01`, `■`, `RM … OUT`, `RM … NET`.

## Colour

```text
background     #F4EFE6
paper          #FFFCF5
pine           #0B331E
terracotta     #B8432A
amber          #7A5100
lime           #DFF56A
```

Lime is reserved for one of: positive month movement, closed week, reconciled state,
current/selected document stamp. Never a page background or general button colour.

## Shape and elevation

```text
receipt corner      2–4 dp
action radius       24 dp+
instrument radius   24 dp+
paper border        1 px outline at 55%
paper shadow        5 dp offset, pine at 18%
instrument shadow   none
```

A surface may have **either** a border plus offset shadow, **or** soft tinted elevation.
Never both.

## Motion

- Paper entrance: 280 ms, 12 dp rise, fade.
- Instrument entrance: 220–280 ms fade only.
- Receipt lines: 220 ms, 45 ms stagger, maximum 8 delayed lines.
- Actions: Material defaults.
- All paper/line motion respects `reducedMotion`.
- Motion reveals hierarchy. It must never delay reading or block input.
- No scroll hijacking, marquee information, hover-only discovery or looping decoration.

## Layout rhythm

- Paper documents sit together.
- A deliberate gap separates paper from analysis.
- Analysis follows paper.
- Controls precede the document list they act on.
- Do not sandwich a heavy instrument between two receipts.

## Surface map

| Surface | Material |
|---|---|
| Today day ledger | paper |
| Spend history | paper, one per day |
| Shifts history | paper, one per week |
| Monthly statement | paper |
| Week close | paper |
| Charts, envelopes | instrument |
| Forms, sheets, settings | action |

## Do not

- use paper for forms or buttons
- put notches on every card
- use acid-yellow full backgrounds
- use a pixel font for body text
- use scroll-driven storytelling
- add marquees, hovers or animation that do not communicate state
- introduce a second high-energy accent
- let Material defaults decide Baki's visual identity

## Decision test

Before adding a surface:

1. Is this a record, an interpretation or an action?
2. Does it have a clear material tier?
3. Does it compete with the document beside it?
4. Would removing the styling make it harder to audit?
5. Does it work in dark mode, large font, reduced motion and TalkBack?

If the answer is unclear, it is not ready.

## Validated on 27 Nov 2026

The desktop Overview spread was reviewed at the real 1080 px window width.

Keep:

- paper month statement on the left, dominant
- exactly seven latest entries, open ruled table, no card
- analysis column on the right, visually subordinate
- filters on their own row at narrow widths
- compact ledger table; ellipsis in a crowded category is acceptable
- no duplicate running-net total beside the statement total
- paper document and instruments may differ in height; no forced equal-height cards

Rejected:

- rail index numbers — the plain rail reads better
- more cards around the latest entries
- stretching the paper statement to match the analysis column

This is the reference composition for future desktop work. Do not add chrome to it.

## Desktop completion — Compare, Year, motion

- Compare is an open comparison table: period labels and month steppers are the header, not a card.
- Year is an open annual page: net masthead, metrics, statement actions, wear instrument, month bars.
- Statement actions on Year: one tonal Preview, short Print / CSV / PDF text actions.
- Interactive desktop table rows use a 120 ms hover tint and a 1 px pine focus ring.
- Reduced motion makes these immediate; no looping or page-level motion.

These are the reference structures for desktop analysis pages.

## Four materials — confirmed overhaul

Baki has four materials. Every visible surface must be one of them or plain page.

### Cover
- one per screen at most; Today uses it for the net number
- deep pine field `#0B331E`, warm paper ink `#F6F0E4`
- square corners, no border, no shadow, no decorative discs
- brand material: the same field in light and dark
- only the primary number; never a secondary metric

### Paper
- notched receipt, 2–4 dp radius, 1 px rule, offset shadow
- records only: day, entries, weeks, statements, close
- mono `/` labels, dashed internal rules

### Instrument
- 16 dp radius, flat tinted surface, no border, no shadow
- analysis and secondary information: food fund, shift paid, route, chart, data health
- mono `/` label, square 4 dp icon stamp
- never use a huge rounded M3 card for this tier

### Action
- M3E controls, buttons, chips, tabs and sheets
- 24 dp+ shapes; may be tonal or filled
- forms and destructive/confirming actions never become paper

### Navigation
- section labels use PhoneSectionLabel / DeskLabel: mono, uppercase, `/`, one line
- day/month headers are open rows, not cards
- More navigation is an open row with a 4 dp square stamp
- the rail is plain; no numbering

### Hierarchy rules
- one dominant gesture per screen
- hero numbers are Archivo; labels are mono; body stays sans
- do not add a card merely to group content
- no decorative dot before a section label
- no loops, marquees or scroll effects
- reduced-motion removes animation but never contrast

## Control boundaries

- Paper never contains an action button, form or navigation control. Record content only.
- Month/date navigation sits in an open header above the record.
- Week Close actions sit outside the receipt.
- An Instrument may contain an inline text trigger, but not a primary button or form.
- Primary actions sit outside or beside the instrument as Action controls.
- Secondary labels inside instruments are sentence-case sans, not `/` labels.
- Only top-level section headers use the monospace `/` voice.

## Type system

- One bundled sans: Archivo variable, used for display, headings, body and UI.
- One bundled mono: IBM Plex Mono, used for `/` labels, table heads and audit metadata.
- No platform `Monospace`, no Roboto/system sans in the visual system.
- Hero numerals remain the current Archivo width/weight composition.
- Archivo Expanded is reserved for future display experiments, not body.

## Board cover

- one per top-level money screen: Today, Spend, Shifts
- deep pine face, cut bottom-right corner, 6 dp lime board edge
- no border, no blur shadow, no disc decoration
- debossed cream starburst seal, top-right
- no date, caption or secondary data inside Today's board
- hero number stays in its current position
- board edge is the only hard offset in the system; paper keeps its soft offset

## State stamps

- square, low-radius, 1 px rule, IBM Plex Mono
- one meaning per stamp: OPEN / CLOSED / ALLOCATED / RECONCILED / LIVE / PAUSED
- lime for settled/closed; outline for open; pine for allocated/reconciled
- stamps live on paper and records, never on action buttons
- no pill-shaped status surfaces

## Ruled instruments

- ledger grid only on the two main analysis plates: phone Month in Ink, desktop Running Net
- faint horizontal and vertical rules, 1 px
- one ink line, no gradient area fill
- axis labels stay Plex Mono
- instruments keep their 16 dp shape; the grid is inside, not a border

## Cover motion

- one entrance gesture only: 6 dp board edge emerges over 360 ms, then the seal presses at 180 ms
- no loops, parallax, shimmer or perpetual animation
- reduced motion snaps both to their final state
- the hero number is not part of the entrance; only edge and seal move

## Content behavior

- records enter through the existing staggered receipt line
- a deleted record fades and collapses for 170 ms before the ledger delete commits
- deletion is committed once; navigating away during the exit still commits it
- the undo snackbar appears after the exit, so undo remains truthful
- state stamps press once when their label/tone changes; no loop
- reduced motion removes the exit interval and stamp press

## Long ledger density

- short days keep the generous receipt row
- a day or date group with more than six lines switches to compact receipts
- compact rows: 48 dp minimum, 28 dp stamp, body-medium title, label-small metadata
- compact never engages above 1.3× font scale; readability wins over density
- Today content bottom inset follows the measured dock + 128 dp, clearing the 96 dp FAB
- no record is hidden behind the floating action at the end of the page
