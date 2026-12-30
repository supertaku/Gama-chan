# Task 3 hand-over (for the task 4 review and later tasks)

Commit `05c47cd` on `main`, pushed to GitHub with the owner's approval. 107 tests pass with `.\gradlew.bat test assembleDebug --offline`
(102 engine, 5 app). No task 2 code changed.

## SPEC.md now disagrees with the code (please update it)

Owner's answers on 2026-12-30:

1. Payday due or late and not confirmed: money must last until the payday after it.
2. **Default second payday is the last working day of the month, not the 30th.** SPEC.md still says "15th and 30th".
3. "Last 28 days" ends yesterday; today is not counted.

## Decide in task 4: refunded or prepaid installments

Card amount taken off = max(0, owed today - installment shares due on or after next payday).
A refund or big prepayment does not remove later shares (the task 2 gap), so it can hide new normal purchases.

Example: 12,000 installment, 12,000 refund to the card, then a 1,500 purchase, all on one card. The card takes off 0,
not 1,500, so safe to spend is 1,500 too high if the bank cancels the installment. It is right if the bank keeps
billing and the refund sits as credit.

## Rules I interpreted

- Card with no due day set: due on the 1st. If the first due date is before the purchase, all shares move a month later.
- Weekends move to Friday only for scheduled dates. Edited and irregular dates stay as typed.
- "Last working day" knows weekends only, not holidays. The owner edits that one payday.
- Irregular pay with no date ahead: no number (`NoPayday`).
- Goal money is taken off only if it sits in a "for spending" account.
- A planned commitment counts even if planned from an account not marked for spending.
- Commitments are planned `Expense`, `CardPurchase`, `CardCharge`, `Repay` and `PaluwaganContribution`.
  Other planned events count as 0 (a card payment's debt is already counted).
- Flexible spending includes transfer fees and untracked spending. It leaves out card charges, loan repayment
  interest, installments and given-up loans. A refund lowers its day, not below zero.
- Per day rounds down. Usual daily spending rounds up. "Lasts until" uses the unrounded total.

## For the app and storage tasks

- Set `Budget.recordsSince` (day the owner started recording). Without it, an old-dated entry makes usual spending
  far too low.
- Keep paid commitments listed with `confirmedAs` (at least 28 days), or they count as flexible spending.
  It means paid in full or charged to a card.
- Confirming pay: record the income and add scheduled date -> transaction id to `Paydays.received`.
- `Budget.fixedCategories` must hold the bills, family support and similar categories.
- Rebuilding the `Ledger` from storage must keep transaction ids (both links above use them).
- Remove a goal plan once it becomes set-aside money.
