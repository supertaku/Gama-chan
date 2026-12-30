# Task 4 fixes hand-over (for task 5, Room database)

## New things to store

- New event `Event.RunningInstallment(card, category, amountLeft, monthsLeft, firstMonth: YearMonth, endedOn: LocalDate?)`.
  `firstMonth` is required. Postings: card debt against `SystemAccounts.OPENING_BALANCE` (no expense).
- `Event.InstallmentPurchase` has a new last field, `endedOn: LocalDate?` (`firstMonth` is still optional).
- Both implement `Event.Installment` (`total`, `months`, `endedOn`). For the running kind, `total` and `months`
  are only other names for `amountLeft` and `monthsLeft`: store them once.
- Marking an installment as ended is `Ledger.edit` with `endedOn` set. Clearing it undoes that.
- `endedOn` cannot be before the transaction's date. `Transaction` checks this, also when an edit moves the date.

## Loading from storage

- Do not rebuild the `Ledger` by calling `add` in id order. It now checks every loan change, and an edited history
  can be valid as a whole and still fail partway (a payment with a lower id than the loan it pays).
  The ledger needs a bulk load that keeps ids and skips that check. It does not exist yet.
- Never reuse a deleted id (`lastId` must survive a restart).

## Behaviour the app must handle

- `add`, `edit` and now `delete` can throw `IllegalArgumentException` with a message to show:
  "That is more than is left on this loan" or "That would take a loan below zero. Fix the later payment first."
- A running installment must not also be in the card's opening balance. The engine cannot check this, so ask
  about running installments when a card has an opening balance.

## Rules I interpreted

- A running installment's first month is the first month still unpaid. If its due day passed before setup, that
  share is overdue and taken off (a new purchase in the same spot moves a month later instead). The setup screen
  should ask "first month not yet paid".
- A future end date changes safe to spend only from that day, but the monthly view moves at once. Best to allow
  only today or earlier.
