# Task 7b hand-over (for task 8: bills and paydays, and task 10: utang)

Committed on `main` (`13cb330`), not pushed. 318 tests (133 engine, 185 app). No new libraries, no database
change (still version 2).

## What is where

- `log/LineReader.kt`: `readLine` also returns `marks` (what each word was read as, and where) and `plainWords`.
  It takes `plain: List<Span>`, the words the owner tapped off. Highlight and confirm card both come from it.
- `log/Typed.kt`: the bar's text plus its plain words. `utangLines` is what stays in the bar after a save.
- `log/Usual.kt`: `usualEntries(entries, today)`.
- `store.together { }` now returns a value. `store.takeBack(changes)` is Undo. `EntryDraft.save` and
  `List<LogCard>.save` return `Change`s (new id, or the entry as it was before an edit).
- `Snack` in `AppViewModel.kt` is the "Saved / Undo" message. It is shown from `Tabs` in `GamachanApp.kt`.
- New `Action`s: `REFUND`, `WITHDRAW`, `CASH_IN` (the last two make transfers). `LogCard.toSuggested` marks a
  guessed destination, such as the cash account of a withdrawal.

## Task 8 (bills, paydays, reminders)

- A save that should offer Undo goes through `write(::offerUndo) { ... }` and returns its `Change`s. If
  confirming a payday or a bill saves more than an entry (marks a bill paid, moves a payday), `takeBack` has to
  undo that too, or that save must not offer Undo.
- Opening any form drops the Undo offer (`show` in `AppViewModel.kt`). Keep that.
- A usual entry is built from `toDraft()`, so bill payments saved as ordinary expenses will show up there.

## Task 10 (utang and paluwagan)

- `Action.UTANG` still covers both directions. Once utang lines make cards, `Typed.utangLines`, `keepUtang`
  in `AppViewModel.kt` and the `log_utang*` strings can go.
- `highlights` leaves categories unmarked on utang lines.
- Deleting or editing a loan can be refused by the engine. Undo already shows the refusal.
