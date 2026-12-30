# Task 8 hand-over (for task 9: cards and installments)

Committed on `main`, not pushed. **Nothing was compiled or tested**: this machine had no Java or Android SDK.
Treat every file in this task as unchecked until the first build. No new libraries. Database version 3.

`app/schemas/.../3.json` is missing. Room writes it on the first build; commit it then.

## What is where

- `data/`: tables `planned`, `settled` (a paid or skipped due date), `paydays` (moved and confirmed ones) and
  `splits` (Sweldo Day), with `ADD_PLANS` in `GamachanDatabase.kt`. `Store` has the calls that save them.
  `Book` now also holds `settings` and `plans`.
- `engine/Payday.kt`: new `Paydays.between(from, to)` and `dateOf(scheduled)`.
- `plan/`: the rules (`Dues.kt`, `Upcoming.kt`, `Offers.kt`, `Drafts.kt`) and the screens (`PlanScreen.kt`,
  `PlanForms.kt`). `Book.budget(today)` is the engine's `Budget`, ready for Home in task 11.
- `remind/`: `Reminding.kt` (what and when), `Reminders.kt` (alarm, notification, the two receivers).
- `Form` has five new kinds: `Bill`, `Sweldo`, `Split`, `Planned`, `PayDate`.
- `log/`: a card can carry `confirms` (the bill or payday the owner picked). "cash out" is a withdrawal and a
  down payment is never a card payment.

## Choices made here

- A card payment is a planned item the owner adds, with the card it pays. It does not appear by itself from
  the card's due day.
- Paying saves an ordinary entry. Deleting that entry, by Undo or from History, makes the bill or payday
  wait again.
- "Skip this one time" covers a bill paid outside the app.
- The log bar only offers to confirm; nothing is picked until the owner taps it.
- Irregular pay dates are kept in the existing pay schedule setting.
- Sweldo Day is a saved note of the plan. It moves no money. "Spending" is what is left.
- Upcoming has a fourth list, "Later", so that every planned item can be reached.
- Reminders: around 9 in the morning, the day before, the day and the day after (paydays: the day and the day
  after). One notification a day, names only, never amounts. Inexact alarm, so no extra permission.

## Known limits

- Changing a confirmed entry's type in History keeps its link to the bill or payday.
- "Change the date" on the pay screen leaves that screen; an amount already typed there is lost.
- If notifications are turned on after a reminder's time has passed that day, that day's is not repeated.

## Open questions for the owner

1. Should "Savings" on Sweldo Day feed a savings goal? Recommended: yes, in task 11.
2. Should reminders show amounts? Recommended: no, as now, so they are safe on a locked screen.
3. Should a card's payment show in Upcoming by itself once the card has a due day? Recommended: yes, in task 9.

## For task 9

- If card dues should appear by themselves, add them in `Book.upcoming` and `Book.reminding`. Do not add them
  to `Book.budget`: the engine already takes card debt off. An owner-added card payment must not show twice.
- A new event type that can pay a planned item must be added to `Store.requirePays` and `PlannedRow.event`.
- `EntryFields(fixedType = true)` hides the type chips.

## Check in the first build

1. Compile, then all tests. New: `plan/PlanTest`, `plan/PlanFlowTest`, `remind/RemindingTest`, additions to
   `MigrationTest`, `LineReaderTest` and `PaydayTest`.
2. `MigrationTest`'s version 2 case is what proves the migration SQL matches Room.
3. Commit `3.json`.

## Check on the emulator and the phone

- Update over an installed version 2 app keeps the data.
- Add, edit and delete a bill and a card payment. Pay one early: today's date. Tap Save twice: one entry.
- Confirm a payday: the split appears. Close it, then Undo: the income goes and the payday waits again.
- "sweldo 15000" and "bayad kuryente 500" offer the match and save nothing extra unless tapped.
- Turn on notifications from the Plan tab. With a bill due tomorrow, a reminder shows.
- Swipe the app away, set the clock to the next reminder day: it still shows.
- Restart the phone without opening the app: it still shows. On the POCO, try with Autostart off and on.
- Date pickers: a future due date can be picked. Light and dark, large font.
