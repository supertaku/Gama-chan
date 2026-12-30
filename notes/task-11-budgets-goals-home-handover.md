# Task 11 hand-over: Home, budgets, goals, categories, settings

Committed on `main`, not pushed. **Nothing was compiled or tested**, the new tests included: the code was only read
closely. No new libraries or permissions. The database is still version 3. Its step from 2 to 3 now also adds the
tables `budgets`, `goals` and `goal_moves`, and the columns `accounts.hidden`, `accounts.starter` and
`settings.scheduleSince`. `3.json` is still to be written by the first build.

## What is where

- `engine/SafeToSpend.kt`: `safeToSpendParts` gives each part. `safeToSpend` is worked out from it, with the same
  results as before. `CardDue.kt`: `debtOnCard` splits a card into purchases and installment shares.
- `home/Home.kt`: the rules (`Book.home`, the pace, the lines of the sum). `HomeScreen.kt` and `SafeToSpendCard.kt`:
  the screen, and the purse that opens to show the sum.
- `budgets/`: `Budgets.kt` has the rules, `BudgetsSection.kt` the list in Plan and the form.
- `goals/`: `Goals.kt` has the rules, `GoalsSection.kt` the list in Plan, `GoalForms.kt` the two forms.
- `settings/`: payday, cushion and categories, opened from the gear. `Form.under` is where closing a form goes back to.
- `data/Store.kt`: everything that saves. `Undoable` is what Undo takes: an entry, a budget or goal money.
- `loans/PersonScreen.kt` and `Store.renamePerson`. Day totals: `dayTotal` in `history/EntryText.kt`. The Owned and
  Owed bar: `accounts/AccountsScreen.kt`. Shared rows moved to `ui/Actions.kt` and `ui/ItemRow.kt`.

## Choices made here

- Goal money is a list of moves, each tied to an account. It is taken off safe to spend only while it is in an account
  for spending, so money moved to savings is not taken off twice.
- A plan (amount and date) shrinks as money is set aside after it was made. A changed plan starts counting again.
- "Move it to another account" records the transfer, or is told that it is already recorded. A new transfer from an
  account holding goal money asks whether it is that money. Nothing is picked for the owner.
- Changing or removing such an entry takes the goal money along. It is refused if a goal would go below zero.
- Finishing a goal frees its money and keeps its record. It can be opened again.
- Savings in Split your pay go to the goal used last time, if it is still open. Undo takes back pay, split and savings.
- A budget starts fresh each month, and what is over is listed first.
- `accounts.starter` remembers which starting category a row is. Bills, Family and Salary keep their role, icon and
  guesses under another name. **Use `isStarter`, never the name.**
- A hidden category stays on old entries, plans and budgets, and is not offered again. One of each kind has to show.
- A person who lends and borrows is renamed on both sides. The name of an account, or of someone else, is refused.
- A new pay schedule counts from the day it is changed, so old dates are never asked about.
- A day total is income less spending, with fees and interest. Money that only moved gives no total. With a search or
  filter on, it totals what is shown.
- On a card, a payment counts for the oldest debt first. This only decides which line of the sum it is on.

## Known limits

- No Undo for finishing or removing a goal (both ask first), or for changes to categories, people and settings.
- An ordinary transfer or expense out of an account does not lower a goal unless the owner says so, so a goal can hold
  more than the account has. Safe to spend is then too low, never too high.
- An old transfer cannot be tied to a goal from its own form. Use "Move it to another account" with recording off.
- Categories cannot be deleted, merged or given an icon. A new one gets the general icon.
- A budget cannot be looked at for an earlier month.

## Check in the first build

1. It compiles and all tests pass. New: `GoalsTest`, `BudgetsTest`, `SettingsTest`, `HomeTest`, `HomeFlowTest`. Added
   to: `SafeToSpendTest`, `HistoryTest`, `MigrationTest`. `EntryFlowTest` was adjusted for the day total.
2. `3.json` is written, and the migration test passes against it.
3. On the emulator, light and dark, with large letters and with animations off: the purse open, closed, short, and with
   no payday; a long amount on a narrow screen; the bar in Accounts with only one side; each goal action; settings and
   back; a screen reader on safe to spend.

## Open questions, with a recommended answer

1. Should Undo cover finishing a goal and hiding a category? Recommended: no, both can be turned back by hand.
2. Should a new transfer pick the goal by itself when only one fits? Recommended: no, keep asking.

## For the coming tasks

- **Task 12:** `MascotPlace` in `HomeScreen.kt` is an empty space, 112 dp high, because no mascot picture is in the
  app. `Home.safe` and `Home.pace` tell short from fine. Give the joke switch a card of its own in `SettingsScreen`.
- **Task 13:** `Book.budgets(today)` works for any month. `Book.goals()` has what is held in each account, and
  `Home.pace` the learning days. Hidden categories still have to show in statistics.
- **Task 14:** lock and backup get a card of their own in `SettingsScreen`. A backup has to include the three new
  tables and columns. To hide amounts, cover the purse and its sum, Home's rows, the Owned and Owed bar, day totals,
  budgets and goals. Amounts are also spoken by screen readers (`CountingAmount`).
