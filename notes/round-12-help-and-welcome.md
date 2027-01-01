# Round 12: the hanging ID, Help and the welcome

Made on 1 January 2027, version 0.6.0. What was agreed is in round 12 of [DECISIONS.md](../DECISIONS.md).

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

## What was tried

- All 919 tests (164 money engine, 755 app).
- On the emulator: the welcome from start to end, the empty Home, both pages in Help, a new loan with "+ I lent" tapped on
  and off, the layout change in Accounts both ways, and the forms that Help describes. The welcome in light, and in dark with
  letters 1.5 times as large. Help in light and dark, and with animations off.

Not tried: a real phone, a screen reader, a tablet or a phone on its side, and letters larger than 1.5 times. The lint check
was skipped, as before.
