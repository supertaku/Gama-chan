# Task 2 hand-over (for task 3 and the task 4 review)

Commit `cf5486f` on `main`, pushed to GitHub with the owner's approval. 38 engine tests and 5 app tests passed
with `.\gradlew.bat test assembleDebug` (run offline).

**HANDOFF.md was left unchanged on purpose.** The owner said during task 2 not to update it every time.
So it still names task 2 as next, and its `testDebugUnitTest` command skips the engine tests.

## For task 3 (storage)

- `:app` does not depend on `:engine` yet.
- `Ledger` cannot yet be rebuilt from saved transactions (ids are assigned by `add`).
- Postings are derived from each transaction's event. `SystemAccounts` uses ids -1 to -5.
- `PlannedItem` is a plain class; the ledger does not keep a list of them or stop a double confirm.

## For task 4 (review): choices the spec does not settle

- Added an income event (no row in the table, but the invariant needs it).
- A transfer fee is a separate expense line inside the transfer, paid by the sending account.
- Installments: credit card accounts only; first month defaults to the purchase month.
- Collecting, giving up or repaying principal beyond what is left on a loan is refused.
- A repayment stores principal and interest; `Ledger.repayment` works out the split when it is entered.
- A balance correction stores the difference, not the real balance, so later back-dated entries do not change it.

## Known gaps

- Deleting or shrinking a `Lend` or `Borrow` after it was collected or repaid is not checked: "owes me" can
  go below zero (or "I owe" above), and stored principal/interest splits are not recalculated.
- Refunding an installment purchase puts the whole refund in the refund's month, while the monthly shares
  carry on unchanged.
- `engine/build.gradle.kts` excludes `kotlin-scripting-compiler-embeddable` (only for .kts files) so the build
  did not need a new download.
