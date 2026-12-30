# Task 4 review of tasks 2 and 3

Reviewed `cf5486f` and `05c47cd` against SPEC.md sections 1 and 2. No engine code was changed.
The owner agreed to the proposals in items 1 to 3 on 2026-12-30 (in project memory).

## What holds up

- Every row of the events table has a test, and the invariant is checked after each change in those tests.
- Next payday matched a plain search on 26,316 days (36 monthly schedules, 2 years).
- The card part matched a separate model on 20,000 random histories of purchases, installments and payments.
  That model assumes installments run to the end, so it says nothing about item 2.

## Fix before task 5 (they change what gets stored, or which changes are allowed)

1. **Installments already running when the app is set up.** There is no way to enter them properly.
   - In the card's opening balance, all of it is taken off at once. Example: 20,000 in the bank, 8,000 left on an
     installment (8 months). Safe to spend (cushion 0) is 12,000. It should be 19,000, as only 1,000 is due.
   - As an `InstallmentPurchase` it gives 19,000, but records 8,000 of new spending that did not happen now.
   - Proposed: an opening entry with amount left, months left, first month and category. It posts against
     `OPENING_BALANCE`. Its monthly shares count in budgets and in card dues like any installment.
2. **Installments that end early** (cancelled and refunded, or paid off early and closed by the bank).
   The engine keeps expecting the old shares, so they hide new purchases on that card.
   - Example: 12,000 over 12 months, then a 12,000 refund or payment, then a 1,500 purchase. 1,500 is owed, 0 is
     taken off. With the refund, the monthly view (new purchase included) is -9,500, 1,000, 1,000... and should be
     1,500, 0, 0.
   - If the bank keeps billing and holds the extra as credit, today's result is right. So the app must be told.
   - Proposed: an optional "ended on" date on the installment. From that date no share is "not due yet", and the
     remaining shares count in that month. The refund stays a normal refund. Worked through by hand: both
     examples and the monthly view come out right. Do not guess the ending from amounts.
3. **Loans can go below zero through an edit or a delete.** `requireWithinLoan` only checks Repay, Collect and
   GiveUpLoan being saved.
   - Examples: delete a 500 Lend after collecting it: "owes me" is -500. Shrink a Borrow from 1,000 to 800
     after repaying 1,000: "I owe" is -200, and the extra 200 is not recorded as interest.
   - Proposed: refuse any edit or delete that takes a loan below zero on any day, with a message to change the
     later payment first. Check the loan's running balance, not event types: `CardPurchaseForSomeone`, opening
     balances and corrections move loans too.
4. **A planned repayment ignores part payments** (bug, no decision needed). Owe 1,000 with a planned 1,000
   repayment, pay 400 early: safe to spend still takes off 1,000, though 600 is owed.
   - Fix: cap planned principal at what is still owed to that lender, across all of that lender's plans together.
     Keep planned interest.
5. **Speed** (small). `leftOnLoan` checks every later date of every transaction: 785 ms on this laptop for one
   backdated repayment with 6,000 later entries. Look only at that loan's own dates.

## Accepted as built

- Task 2: income event; transfer fee as a line inside the transfer; installments on credit card accounts only (add a
  buy-now-pay-later app as a card); refusing payments past what is left; stored principal and interest split.
- Task 3: all "Rules I interpreted" in the task 3 note.
- A refund on a later day does not undo the purchase in usual spending. Example: 100 a day usual becomes 253 after a
  returned 3,000 purchase. It errs on the careful side and clears within 28 days.

## For later briefs

- **Task 5:** rebuild the `Ledger` from saved transactions with their ids, without re-checking loans in id order. Never
  reuse a deleted id. Ask about running installments when a card has an opening balance.
- **Task 6:** no future dates on real entries; make them planned items. Today a future expense lowers the account
  balance but not safe to spend. Also, a correction stores the difference, so logging a forgotten expense dated before
  it counts that money twice. Offer to lower the correction instead.
- **Task 8:** paying a bill early must use today's date; `confirm` defaults to the due date. Nothing stops a second
  confirm.
- **Task 9:** ask for the first payment month. With none given, the first share is due on the first due day on or after
  the purchase.
- **Task 10:** confirming a planned repayment larger than what is left throws. Use `Ledger.repayment` with the real
  amount instead.

## After the fixes (commit `cdc3ef5`, checked by the review session)

All examples above now give the right result. Three more points for later briefs:

- **Task 9:** let the owner pick only today or earlier as an installment's end date. Lower the card's opening balance
  if a running installment added later was already part of it.
- **Task 10:** a planned repayment to someone with no recorded loan takes nothing off safe to spend. Ask for the loan
  first.
- **Task 11 or 13:** refunding an installment also cancels other flexible spending that day in usual spending. Small;
  accepted for now.

## Spec

SPEC.md sections 1 and 2 and DECISIONS.md now carry these rules. The edits are uncommitted on `main` and go into the
same commit as the fixes.
