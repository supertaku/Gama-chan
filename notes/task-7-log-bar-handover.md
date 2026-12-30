# Task 7 hand-over (for task 8: bills and paydays, and task 10: utang)

Committed on `main`, not pushed. 258 tests (133 engine, 125 app). No new libraries, no database change (still version 2).

## What is where

- `log/LineReader.kt` reads a line (no screen code). `log/Guess.kt` guesses category and account. `log/LogCard.kt`
  turns lines into cards, says what is missing and saves them. `log/LogBar.kt`, `log/ConfirmScreen.kt` are the screens.
- `store.together { }` saves several things in one database transaction, all or none.
- `EntryFields` (in `entry/EntryScreen.kt`) is every field of the form, used by the form and by an open card.
- `FormScreen(unsaved = true)` asks before Close or Back. Account form does not use it.

## Task 8 (bills, paydays, reminders)

- The floating button is gone. `Tabs` in `GamachanApp.kt` has the log bar and the tabs in `bottomBar`; the tabs hide
  while the keyboard is up.
- Income from "sweldo 15000" is an ordinary `Event.Income` in the Salary category. It does not confirm a payday; decide
  whether Sweldo Day should start from it.
- "bayad kuryente 500" is saved as an expense. It does not mark a bill as paid yet.

## Task 10 (utang and paluwagan)

- `Action.UTANG` in `LineReader.kt` covers both directions (lent and borrowed). `readLog` sets those lines aside in
  `LogResult.utang`. Split the words by direction, and make cards for them. Words listed: `UTANG_WORDS` and "utang".
- "paid/bayad" plus a card name stays a card payment, even with "utang" in the line.
- A person's account is not matched by name yet: only cash, bank, e-wallet and cards (`takeAccounts`).

## Choices made here (change if the planning session disagrees)

- A card opens into the form's own fields ("Change"); there is no separate jump to the full form from a card.
- A guessed category is marked "Suggested", like a guessed account.
- Two numbers on a line: the card asks which. "0" reaches the engine, which refuses it.
- A tie, two named accounts on one expense, or two named categories: nothing is picked.
- Tagalog weekday names work too. Month names are English only.
- Discarding the card also empties the bar.
- Back on Home with text in the bar asks first.
- A category named in the line beats past entries and is not marked "Suggested": "grab home 120" is always Home.
- A transfer typed as coming out of a card leaves "From" empty. It is never turned into a card payment.

## Known limits

- "bayad lunch 150 Visa" becomes a card payment (the agreed rule). The owner can change the type on the card.
- "refund" is not an action word, so "refund shopee 500" starts as an expense until the type is changed.
- "pay" and "payment" are not action words, so "pay Visa 500" starts as a purchase on the card (the card screen
  still asks for a category).
- Utang lines sent with other entries are shown as not saved, and leave the bar when the others are saved.
- There is no fee word: "lipat 500 fee 15" asks which number is the amount. The fee is typed on the open card.
