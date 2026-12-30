# Task 9 hand-over: cards and installments

Committed on `main`, not pushed. **Nothing was compiled or tested.** No new libraries, permissions or database
change (still version 3, and `3.json` is still to be written by the first build).

## What is where

- `engine/CardDue.kt`: `nextDueDate`, `Ledger.cardDue` (what a card has to pay by a date), and `sharesLeft`.
  Safe to spend now uses the same function (`dueOnCard`), so the two cannot drift apart.
  `sharesOf` is in `Event.kt`.
- `cards/Cards.kt`: the amount due and owed, a card's installments, its opening balance, and the card payments
  that show by themselves (`cardBills`, `cardReminders`). `cards/CardSection.kt`: what a saved card's screen
  adds under its own fields.
- `entry/`: `EntryType` has `CHARGE` and `RUNNING`. `PICKED` is the four that have type chips.
  `InstallmentFields.kt` has the months, first month, monthly share and end date. An installment purchase is an
  expense on a card with the "Pay in installments" switch.
- `Due.auto` marks a card's own payment in Upcoming. Tapping it opens `cardDraft`, a filled-in card payment.
  It is never in `Book.budget`.
- `Store.lowerOpening` takes a running installment out of the card's opening balance. `Change.removed` lets
  Undo put back an opening balance that came to nothing.
- `EntryDraft.save` now returns a list of `Change`s.

## Choices made here

- The amount due counts up to the next due date, that day included. A card with no due day counts as due on
  the 1st, as safe to spend already did.
- A card's purse says "Due" with "Owed" under it only when the two differ. When they are the same it says
  "Owed", as before.
- "Months left" and "amount left" are the shares whose due date has not passed. A running installment entered
  with a share already late keeps all of them until a due date passes after it was added.
- No first month is picked for the owner. The choices are chips around the month of the entry.
- A fee or interest goes to the app's own "Fees" or "Interest" category.
- Any open card payment added by hand hides the card's own one, however far off its date is. A one-time one
  that is paid or skipped lets the card show by itself again.

## Known limits

- Lowering the opening balance is offered only when the installment is added. Editing or deleting it later
  leaves that balance as it is.
- The log bar, confirm cards and usual entries cannot make installments.
- After its due date passes unpaid, a card shows the next month's date in Upcoming, with what is late included.
  The reminder of the day after still says it was due.
- Finished and ended installments are only in History, not on the card's screen.
- Closing a form opened from a card's screen goes back to Accounts, not to the card.

## Check in the first build

1. Compile, then all tests. New: `engine/CardDueTest`, `cards/CardsTest`, additions to `LedgerTest` and
   `EntryDraftTest`. `LogSaveTest` changed by one line.
2. `EntryDatePicker`: `rememberDatePickerState` with no day picked, for the end date.
3. There is no test that taps through the new screens. Add one if anything looks off.

## Check on the emulator and the phone

- Choose a card in a new expense, turn on installments: the share shows before saving.
- From a card, add a running installment with "Already in the card's opening balance" on, then Undo.
- Mark an installment as ended: no day is picked until one is tapped, and no day after today can be.
- A card with a due day shows in Upcoming; pay it from there and it goes.
- Two purses side by side where one has the extra "Owed" line, with large letters.
- A card screen with unsaved changes asks before opening an installment.

## For task 10

- A new `EntryType` or `Event` needs: the `when`s in `EntryDraft`, `Offers.kt`, `accountLabel`, and `toDraft`.
- A card purchase for someone else is already in the card's amount due, since it is card debt.
- The "Pay in installments" switch is only for the owner's own expense.
