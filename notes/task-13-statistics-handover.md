# Task 13 hand-over: statistics, calendar, balance ahead, coin count, days away

Committed on `main`, not pushed. **Nothing was compiled or tested**, the new tests included: the code was only read
closely. No new libraries or permissions. The database is still version 3. Its step from 2 to 3 now also adds
`coinsAskedOn` and `gapAnsweredOn` to `settings`. `3.json` is still to be written by the first build.

## What is where

- `statistics/`: the rules and the screen, opened from a button beside the History title. `ui/MonthSwitch.kt`.
- `history/Calendar.kt` (rules) and `CalendarViews.kt` (month calendar and month chart). History has a
  "By day / Calendar" switch under the filters; `HistoryView` keeps what is shown.
- `engine/BalanceAhead.kt`: the sums. `ahead/`: what goes into them (pay, last day, names) and the screen, opened
  from a button under "After payday" in Upcoming.
- `count/`: one screen for both the weekly coin count and typing balances again, and the two Home cards. "Count cash"
  is also a button in Accounts. `Store.count`, `countAsked`, `skipGap`; `Marked` puts the two dates back on Undo.
- `entry/CorrectionOffer.kt`: the switch for a forgotten expense, in the entry, bill and confirm forms.
  `Store.lowerCorrections`; `Lowered` keeps it undoable while pay is being split.
- `Reaction.CoinsCounted` answers a count. `Reaction.BackAfterGap` is what he says on Home while days away are not yet
  answered, in place of his line about the day.

## Choices made

- **Statistics** count an installment's monthly share, as Budgets does, with fees, interest and a loan given up.
  Refunds come off the month they arrive. Untracked spending and corrections are left out.
- **Calendar and month chart** count by the day bought, so an installment shows in full. The screen says so.
- **Balance ahead** keeps the cushion in the line and says so. It holds back card debt and goal money at once, and
  moves later installment shares to payday, as safe to spend will. Expected pay is the last confirmed pay, called a
  guess. It is left out, with the reason on screen, for irregular pay, before the first confirmed pay, and when the
  last one went into an account that is not for spending. With no payday after the next, it stops before the next.
- **Coin count** is offered on Home from a week after records start, and a week after the last count or "Not now". The
  card stays until answered. An empty box is not counted; "0" means empty.
- **Days away** means the last entry is 4 or more days old. Once answered or skipped it is not asked again until
  there is an entry from that day or later and another 4 days pass. No coin card shows at the same time.
- **Retyped balances** cover accounts and cards. What is owed on a card is typed in all, installments included. A
  warning shows while pay or a payment is unconfirmed.
- **Forgotten expense:** the switch is off until turned on. It shows for a new expense or card charge dated on or
  before the first later correction of that account. A correction that comes to nothing is removed. Undo restores it.

## Known limits

- The switch is not offered for income, refunds, transfers, card payments, loans, a running installment or an opening
  balance, nor when an existing entry is moved back before a correction.
- Several confirm cards under one correction each show "from → to" from the figure as it is now, not added up. The
  save adds them up.
- A card paid ahead cannot be retyped, as the boxes take no minus. Loans are not retyped.
- Calendar squares are a little under 48 dp wide on a 360 dp screen.
- History's "Spent in January" and Statistics differ in a month with installments.

## To check in the first build

- Everything compiles and `gradlew test` passes, `MigrationTest` included, and `3.json` has the two new columns.
- Calendar, both charts and the new cards in dark mode, with large letters and on a narrow screen, and with TalkBack.
- Home with a gap: one mascot line, the welcome clip once. After a count from Accounts, Home opens and he answers.
- Type a forgotten expense from the log bar, from the form and by paying a bill, with Undo each time, and once beside
  a payday so that Split your pay comes in between.
- Balance ahead against Upcoming and safe to spend on real-looking data.

## For task 14

- **A backup must include** every table as before, and in `settings` also `scheduleSince`, `mascotSize`,
  `mascotSizedOn`, `shortSince`, `jokesMuted`, `coinsAskedOn` and `gapAnsweredOn`. Nothing else of this task is
  stored: statistics, calendar and balance ahead are worked out each time.
- **Hiding amounts must cover** Statistics; the calendar squares, their spoken words and the picked day; the month
  chart's total, highest and spoken days; Balance ahead, its spoken description included; "Recorded" and the
  difference under the count and retype boxes (and what is typed); the forgotten-expense switch text; and the
  mascot's lines that name an amount.
