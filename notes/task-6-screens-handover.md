# Task 6 hand-over (for task 7: log bar, and task 8: bills and paydays)

Commit `1969451` on `main`, pushed. 196 tests (133 engine, 63 app). No new libraries.

## Task 7 (log bar, confirm card, category guess)

- The log bar replaces the "+ Add entry" button: `floatingActionButton` in `Tabs`, in `GamachanApp.kt`.
- `entry/EntryDraft.kt` is the form as typed. `toEvent(accounts)` turns a card expense into `CardPurchase` and a
  transfer to a card into `CardPayment`. A parsed line can become an `EntryDraft`; a null account or category means
  the owner still has to choose.
- To open the form filled in: `AppViewModel.open(Form.Entry(draft))`. Saving goes through `AppViewModel.save()`,
  which ignores a second tap. Add any new form to the sealed `Form`.
- Past notes and their categories: `AppViewModel.book` -> `Book.entries` (`Entry.note`, `transaction.event`).
  `Event.named()` in `history/EntryText.kt` lists the accounts and categories of any event.
- Amounts: `parseCentavos` (no `30k` or `P250` yet).

## Task 8 (bills, paydays, reminders)

- `store.add` and `store.edit` refuse a date after today. A planned item is not a transaction, so it needs its own
  table and only calls `store.add` once confirmed.
- `store.edit` needs the note: it replaces the old one.
- The database is version 2. A change needs version 3, a `Migration` in `GamachanDatabase.open`, and a case in
  `MigrationTest` (it builds the old database from `app/schemas`; `room-testing` is not used).
- A card's due day is set on the Accounts tab (`AccountRow.dueDay`).

## Screens and tests

- Screens read `store.book`: accounts, entries and balances read in one go, sent again after every change.
- UI tests: helpers in `TestApp.kt`; use `@Config(qualifiers = "w411dp-h891dp")`, or lists show only a row or two.

## Choices made here (change if the planning session disagrees)

- Plus or minus only on income, expenses, refunds, card charges, given-up loans and corrections. Loans, paluwagan
  and opening balances show no sign, like transfers.
- An overpaid card shows "Paid ahead P__".
- Close or Back on a form drops what was typed without asking.
- An entry whose category is one of the app's own (fees, interest) is view and delete only.

## Task 10 (utang and paluwagan)

- `EntryScreen` labels an opening balance "What was owed" only for a card. Use `kind.isDebt`, so "I owe" reads right.
- A paluwagan opening balance below zero is view and delete only: the amount field takes no minus.
