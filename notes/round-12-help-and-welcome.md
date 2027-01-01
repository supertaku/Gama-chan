# Round 12: the hanging ID, Help and the welcome

Made on 1 January 2027, versions 0.6.0 and 0.6.1. What was agreed is in round 12 of [DECISIONS.md](../DECISIONS.md).

## The ID

- `mascot/CardSwing.kt` is the movement, in plain maths with tests. `mascot/CardStrap.kt` draws the strap, the ring and the
  shadow. `mascot/HangingCard.kt` moves the card, and `mascot/IdCard.kt` has what is written on it.
- It comes to rest after some seconds, and then nothing is drawn. With animations off on the phone it hangs still, and a
  tap turns it over at once.

## Accounts

- "+ I lent" is there only when somebody owes the owner, without an amount: the total shows it once it is added. What the owner owes is always taken off.
- `accounts/ChangingLayout.kt` glides the cards between the two layouts.

## Help

- `guide/GuideScreen.kt` has the 13 steps, and their words are in `values/guide.xml`. The names of buttons in them have to
  stay the same as in the app. "Go to" uses the app's own words, so those follow by themselves.
- The step that was opened last is kept in `Preferences.guideStep`, which a backup does not carry.
- `guide/MoneyMap.kt` is the picture. Its amounts are made up and add up to the pay, and every stream is as wide as its
  amount. `MoneyMap(reached = n)` shows it only up to part n, for the welcome.

## The welcome

- `setup/StartScreen.kt`. Nothing is saved until its last page. `Store.finishSetup` then starts the app with no accounts, a
  Savings goal, and paydays on the 15th and the last working day until the owner says otherwise.
- `Settings.setupStep` is now only whether Home offers the steps. Someone who stopped halfway in the old setup gets that card.
- Without an account, the +, a new bill, installment, loan or goal, and a payday open the form for the first account and say
  why (`AppViewModel.needsAccount`). The widget opens the app for it.
- The payday can be saved before there is an account.

## Version 0.6.1

- **The sign.** `log/LineReader.kt`: a minus is money out and a plus is money in, whatever the other words say. After a plus
  the name of a goal is looked for, and a category of spending is only a word.
- **Nothing is guessed from what was bought.** `guessCategory` only orders what is offered, and finds the kind of money that
  came in. Spending without a category is saved with `NO_BUDGET`.
- **None** is a budget without a category (`BudgetRow.categoryId == NO_BUDGET`), so the database did not change. Without a
  limit it is not saved at all: `Budgets.none` has what was spent. Only what was bought counts in it. The category for it was
  called Random, and gets its new name the next time it is used.
- **Goal money** is moved by `Store.transferFromGoal`, to an account or to another goal. Nothing is paid straight from a goal.
- **Who pays.** Bills, installments, cards and loans say which account pays them.
- **Shaking** copies the screen with `PixelCopy` (`ui/theme/ThemeChange.kt`). Before, it was drawn a second time, and the owner's
  phone closed the app in the welcome. That was never seen on the emulator, so only a phone can show that it is gone.

## What was tried in 0.6.0

- All 919 tests (164 money engine, 755 app).
- On the emulator: the welcome from start to end, the empty Home, both pages in Help, a new loan with "+ I lent" tapped on
  and off, the layout change in Accounts both ways, and the forms that Help describes. The welcome in light, and in dark with
  letters 1.5 times as large. Help in light and dark, and with animations off.

Not tried: a real phone, a screen reader, a tablet or a phone on its side, and letters larger than 1.5 times. The lint check
was skipped, as before.

In 0.6.1: all tests, and on the emulator only the screens that changed.
