# Review and polish: hand-over

31 December 2026. The first build, every test, and the app beside the drawing on an emulator (Android 14, 1156 x 2508).

## What changed

- **As drawn.** Every drawn screen was laid over [design/new-look/Main.dc.html](../design/new-look/Main.dc.html) and its lines measured. What was off by more than about 1dp was moved. Gama-chan sits on the safe to spend card. Whole amounts have no ".00". Accounts, History and the check sheet have the drawn layout.
- **The + button** (`AddButton.kt`, `Tabs.kt`): glides to the left end of the log bar while the bar unfolds, and back on save.
- **On save** (`ui/Coin.kt`): a coin flies out of the + to Gama-chan, he answers, then the number counts down and the new row lights up. Only from Home, and only with animations on.
- **Check sheet** (`ui/Sheet.kt`, `log/ConfirmScreen.kt`): category and account by one tap. The button on it opens all fields.
- **Reminders** (`remind/Reminders.kt`): Gama-chan moves and says a word. One bill is the title, several are counted and listed. No amounts.
- **Widget** (`widget/QuickAddWidget.kt`): Gama-chan breathes and blinks on it. Three heights; Android takes the nearest size that fits, so each width needs each height in the map.
- **Launcher icon:** Gama-chan himself on mint, and a one-colour shape for themed icons.

## On the screens but not in the drawing

The eye button on Home, three icons at the top of History, the full form button above the log bar, the change button and "Suggested" on the check sheet, Count your cash, and Balance ahead. They are agreed features, so they stay.

## Good to know

- Compose drops the line height of a single line, so large amounts are placed by their baseline (`Modifier.oneLine`).
- The mascot files for the widget, reminders and icon are copied from `art/mascot/export` at build time (`MascotResources` in `app/build.gradle.kts`).
- Android's file provider cannot find files in tests on Windows. `ReceiptControllerTest` stands in for it there.

## The receipt reader and privacy

Tried in airplane mode with a made-up receipt: shop, date, total and category were read. Google's library twice tried to hand usage figures to Google Play services and was refused both times (`KeptToItself`), and its own sender has nothing to send with. The built app asks for notifications, restart and fingerprint only.
