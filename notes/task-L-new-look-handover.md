# Task L hand-over: the new look

30 December 2026. Every screen that exists now uses the look of SPEC.md section 5, in light and dark.
**Nothing was compiled and no test was run.** It waits for the one build at the end.

## Where things are

| What | Where |
|---|---|
| Colours, corners, letters | `ui/theme/Color.kt`, `Theme.kt`, `Type.kt` (the font is one value, `AppFont`) |
| Colours Material has no slot for, category and purse colours | `ui/theme/Look.kt` |
| Easings, and whether motion is on | `ui/theme/Motion.kt` (`LocalMotion`) |
| Tab bar | `TabBar.kt`; the shell around it is `Tabs` in `GamachanApp.kt` |
| Rubber band | `ui/RubberBand.kt` |
| Moving icons | `ui/LiveIcon.kt` |

## Shared pieces, all in `ui/`

- `FloatingCard` with `CardHeading(title, total)`. Inside, use `ItemRow` with a `CategoryTile` or `DateTile`.
- `CategoryLook.of(name)` gives a category's colour and icon. Any name but the eight gets the neutral one.
- `Purse` with `purseColor(account.id)`; `SectionSwitch`; `PillChip`, `Choice`, `CategoryChoice`, `FieldLabel`.
- `CountingAmount` counts up when a tab is opened and slides when the amount changes.
- `GrowBar` is for budgets and goals. **Nothing uses it yet.**
- `Modifier.rise(turn)` is the entrance of a card. It plays only when `LocalEntrance` is true, which
  `GamachanApp` sets for the first frame of a tab or Plan section. `popIn(turn)` is for chips.
- A tab's screen takes `bottom` and leaves that much free after its last row, for the floating bars.
- `FormScreen` puts its content on one card. Pass `carded = false` when the screen brings its own.
- Tests: use `TestApp.press(tag)` for something in a tab, because a finger could hit the bars instead.

## Choices made

- Money out is in the text colour with a real minus. Red is only for overdue, over and missing.
- Tab names stop growing at 1.3 times the normal letter size. Four would not fit otherwise.
- The bar stretches very slightly when pulled sideways, as in the drawing. Section 5 does not mention it.
- Icons move once, under half a second, only as the answer to a tap. Tab icons play when their tab is
  picked, "+" turns while it is held, and the send arrow jumps when there is something to send. The owner
  asked for these on 30 December 2026.
- `ic_plan.xml` stays for the reminder notification. The other tab icons are drawn in `LiveIcon.kt`.
- An amount field accepts a typed or pasted "₱".
- The drawing's January chart, day totals in History and Owned/Owed bar are left out: they are new text.

## First build: look here first

- `Modifier.dropShadow`, `Font(variationSettings)` and `CompositingStrategy.ModulateAlpha`: newer APIs.
- `LiveIcon` is both a class and a composable. Kotlin allows it; rename one if it is unclear.
- `TabBarTest` drives a drag in two parts. If it fails, check the test before the bar.
- The peso sign is not in Figtree, so the phone's own font draws it. Compare its weight and height with the
  digits, above all in net worth and on the confirm card.

## On the phone

- Drag the tab bar, let go, and catch it again on its way back. A tap must still change tabs.
- Open the keyboard from the log bar: tabs go, the bar sits on the keyboard, nothing jumps.
- Scroll Accounts, Plan and History to the end: the last row must clear the bars.
- Largest letters, long account names and amounts in the millions, in light and dark.
- Turn animations off in the phone's settings: everything must show its final state at once.
- TalkBack: tabs say "tab" and "selected", and net worth is read once, as the exact amount.
- Whether the icon movement still feels right after a day of use.
