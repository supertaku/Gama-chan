# Task 10 hand-over: loans

Committed on `main`, not pushed. **Nothing was compiled or tested**, the new tests included. No new libraries or
permissions. The database is still version 3: `planned` gained `lenderId` and `interest` in the step from 2 to 3,
and `3.json` is still to be written by the first build.

## What is where

- Paluwagan is gone from `engine` and `app`. The stored codes of everything else are unchanged.
- People are accounts of kind `OWES_ME` or `I_OWE`. `Store.person` finds one by name or adds it.
- `loans/Loans.kt`: what is left, who is known, and the rows of the Loans section. `loans/LoansSection.kt`: the
  section itself, in Plan.
- `entry/`: the loan types are in `EntryType` (`LOAN` is "not said yet" and cannot be saved).
  `LoanFields.kt` has the "What happened" and "Who" fields. `EntryDraft.eventIn` adds a new person and splits a
  repayment through `Ledger.repayment`. `EntryFields` now takes the `Book`.
- Planned repayments: `PlannedRow.lenderId` and `interest`. `Book.openDues` shortens or hides them by what is
  still owed, so Upcoming, reminders and safe to spend all follow.
- Log bar: `LineReader.kt` reads the direction and the person; `LogCard.kt` turns the line into a card. What
  only set loan lines aside is removed.

## Choices made here

- Someone who both lends and borrows is two accounts with one name, shown once in the "Who" chips.
- A person cannot share a name with an account or card. One with nothing recorded (after Undo) is hidden, not
  deleted.
- A loan that was already running is an opening balance, dated the day records started. It can be changed from
  History.
- Anything paid over what is left of a loan is saved as interest, on top of any interest typed.
- A repayment can only be planned for someone already owed.
- In the log bar the direction is left to the owner ("Choose") whenever the words do not settle it: `utang` or
  `hiram` alone, "Ben borrowed 500", "Ben lent me", `ni`, or `si` without `ko`.
- A new name is taken only from after `kay`, `si`, `ni`, `to`, `from`, or right after the loan word. The card
  shows it, marked "New person".
- "Paid" to someone I owe, and "received from" or "Ben paid" from someone who owes me, are offered as a
  repayment or collection, marked "Suggested".

## Known limits

- No interest on money collected. It has to be recorded as income.
- A person cannot be renamed or deleted.
- Someone paid off drops out of the Loans section (History still has the entries), unless a repayment is still
  planned.
- A line naming two saved people picks neither.
- The new-name rule is simple: "lent load 100" offers "Load" as the person. The card shows it before saving.
- Give-up entries whose category is one of the app's own can only be viewed.

## Check in the first build

1. It compiles, and all tests pass. New or rewritten: `loans/LoansTest`, the loan cases in `EntryDraftTest`,
   `LineReaderTest`, `LogCardTest`, `HighlightTest`, `LogFlowTest`, `MigrationTest`, and the engine tests that
   used paluwagan.
2. `3.json` is written with `lenderId` and `interest` in `planned`, and the migration test passes against it.
3. On the emulator: the Loans section empty and full; each "Add a loan" choice; the actions on a person; the
   four type chips plus "Loan" on a narrow screen and with large letters; the three kinds in a new planned item.

## For task 11

- In safe to spend, planned repayments are debt repayments (`Event.Repay`, principal and interest). Use
  `Book.openDues`, which already caps them, for the parts and for Home's next dues.
- Borrowing, lending, repaying and collecting are not budget spending. Interest and a loan given up are
  expenses in their categories.
- `Book.loans(today)` has the totals and the people if Home needs them.
