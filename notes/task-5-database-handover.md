# Task 5 hand-over (for task 6: accounts, entry form, History)

Commit `0b7d841` on `main`, not pushed. Room 2.8.5, KSP 2.3.16. Code in `app/.../data` and `app/.../setup`.

## Using the database

- `(application as GamachanApplication).store`. Calls block: use `Dispatchers.IO`, and `app.saving` for writes.
- `store.add / edit / delete` run the engine's checks and throw `IllegalArgumentException` with a message to show.
  Building an `Event` can throw the same way (zero amount, wrong account kind).
- `store.ledger()` is a fresh copy for reading balances. Changing it saves nothing.
- The only live `Flow` is `setupFinished`. Add Room `Flow` queries for screens that must update.
- `store.accounts()` returns `AccountRow` (id, kind, name, forSpending, dueDay, neverFlexible), categories included.
  Engine account: `Account(row.id, row.kind)`.

## Not there yet

- No rename, "for spending" change, due day change or delete for accounts. Never change a kind. Never delete an
  account any transaction names: loading would fail (there are no foreign keys).
- `SystemAccounts` (fees, interest, untracked spending, correction, opening balance) have no rows, so History must
  name them itself.
- `addAccount` does not check names. Setup refuses blank and repeated names (ignoring case); do the same.
- No `Budget` is built from stored data yet (`Settings` has schedule, cushion, recordsSince).
- Payday edits and received paydays are not stored (task 8).
- Irregular pay is saved with no dates. Task 8 must let the owner add them; the setup screen says "later".

## Changing the layout

Version 1 is exported in `app/schemas`. A change needs a higher version and a migration. Never a destructive fallback.
Event type names and column meanings in `EventColumns.kt` are stored data.
So are the engine's `AccountKind` names (`accounts.kind`; renaming one breaks loading) and the pay schedule text
(`PayScheduleText.kt`).

## Reuse

`parseCentavos` in `setup/SetupDraft.kt` reads typed amounts without decimals and caps their length. The entry form
needs the same.

## Tests

- Database tests build their own database with `allowMainThreadQueries()`.
- UI tests with `MainActivity` start on setup. Read the store with `runBlocking(Dispatchers.IO)`.
  `GamachanAppTest` shows the tabs alone in a `ComponentActivity`.
