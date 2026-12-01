# Accessibility

Updated 2026-12-02 for **0.91.0**. Two surfaces with different constraints: the desk is a custom
canvas, the phone is Material 3. Accessibility is enforced where tests can prove it and documented
honestly where they cannot.

## Enforced by tests

| Check | Test | Threshold |
|---|---|---|
| Body text on every palette | `ContrastTest.bodyTextIsReadable` | WCAG AA 4.5:1 (onSurface, muted, up, down, warn) |
| Text on the custom canvas | `ContrastTest.canvasTextMeetsTheReadableFloors` | 4.5:1 on the computed canvas tone |
| Non-text UI boundaries | `ContrastTest.nonTextUiMeetsTheThreeToOneFloor` | 3:1 |
| Filled controls / accent text | `ContrastTest.filledControlsStayReadable` | 4.5:1 |
| Control size floors | `AccessibilityTest.interactiveControlFloorsMeet48dp` | 48 dp |
| Action tab visibility rule | `FabScrollTest` | retreat on scroll-down, return on scroll-up/top |
| No Material chrome on the desk | `DesktopConsistencyTest.noMaterialChromeInTheDesktopShell` | source assertion |
| Tab switches are instant | `DesktopConsistencyTest.tabSwitchesAreNotCrossfaded` | source assertion |
| Desk never writes | `ReadOnlyShellTest` | repository assertion |
| Surface depth is native | `ShadowEngineTest` | source assertion (no library, tokens, clipping) |

Run them with `./scripts/test-safe.sh :composeApp:desktopTest`.

## Phone

- **48 dp targets.** `Control.primary` / `Control.secondary` are asserted; the header privacy toggle is
  a 48 dp target around a 40 dp disc; the docked action tab is 48 dp and dock items are 56 dp tall. Bill row
  actions and Spend's repeat chips were 30–40 dp on a real device and are now 48 dp, re-measured with
  `uiautomator dump` on 0.88.1.
- **Ledger rows are operable without gestures.** `RowCard` exposes `Open`, `Edit`, `Delete` and any
  trailing action as custom accessibility actions, plus one spoken description (title, amount, action).
  Today rows and payout rows carry the same pattern. Swipe and long-press remain shortcuts, not the
  only path.
- **Dock semantics.** Each destination is `Role.Tab` with its selected state; labels stay one line.
- **Action tab.** Labelled "Open quick actions" / "Close quick actions"; docked as the dock's sixth
  slot, never over a record. Press squish has no semantics cost; the scrim is labelled
  "Dismiss quick actions".
- **Live seal.** The breathing/stamp animation is decorative; it carries no semantics and is
  disabled entirely by reduced motion.
- **Charts.** Month in Ink has a spoken summary plus a "Select next day" action; the hour heatmap
  describes every block; the route map exposes a summary.
- **Large type.** Previews render a 1.6× frame set to `build/preview/<mode>/phone-xl/`. Receipt
  headers (week, spend day) stack the total under the title at ≥1.3× rather than competing for one
  line.

## Desktop

- Focus is drawn on custom buttons; tab navigation works without the mouse.
- Contrast is computed per palette and tested; `ContrastTest` is the gate for any palette change.
- Charts expose a spoken summary through `semantics` (running net, week bars, trajectory).
- Scrollbars were removed by request; the wheel/trackpad is the only scroll affordance.

## Still open (needs a real device or a decision)

- **TalkBack pass.** The semantics above are source-level; focus order, sheet announcements and the
  swipe-to-dismiss interaction have not been walked on a phone since the 0.8x redesign.
- **Dynamic colour** was removed in 0.86.0 (fixed palette only); no wallpaper-derived contrast to
  clamp.
- **Desk font scaling and reduced motion.** Desktop still uses fixed type sizes and the standard
  motion scheme.
- **Per-point chart values on the desk.** The canvas exposes one summary, not a point-by-point read.

## Known exceptions

- Decorative separators may be below 3:1 because they carry no information.
- Muted text at small sizes on the desk is tested at 4.5:1; placeholders use the same tone.
- The 1.6× preview set covers the five phone tabs at their initial scroll; it cannot prove focus
  order or gesture behaviour.
