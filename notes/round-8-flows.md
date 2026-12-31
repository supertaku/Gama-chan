# Every flow in the app, with round 8 in place

Made 31 December 2026 by reading the code of 0.2.0 together with round 8 in `DECISIONS.md`. Nothing here is built yet, so nothing here has been tried on a phone. Each flow is checked three ways: simple by itself, fits the other features, makes sense in the app as a whole.

- **OK:** nothing left to settle.
- **Fix n:** a small gap between two decisions, settled under "Small fixes" (number 23 in `DECISIONS.md`).
- Three questions came up for the owner. All are answered, below under "Decided".

## Adding what happened

| What the owner wants | Steps | Result |
|---|---|---|
| Add spending | + , type `200 Jollibee GCash`, check, Save | OK |
| Add spending from the home screen | Widget, type, check, Save | Fix 1 |
| Add money received | + , type `+ 500 GCash`, check, Save | OK |
| Money back for something bought | + , type `+ 200 Jollibee Food`, or Income with its switch | OK |
| Move money between accounts | + , type it, or Transfer on the account's page | OK |
| Add from a receipt | + , camera, check, Save | OK |
| Add with the full form | + , form icon, type of entry, amount, category, account, Save | Fix 2 |
| Buy with a card or pay later, in full or in parts | + , type it, pick how many payments, Save | OK |
| Change or delete an entry | Tap it in Today, History or its account's page | OK |
| Undo | Undo on the line that shows after saving | OK |

## Payday

| What the owner wants | Steps | Result |
|---|---|---|
| Set paydays | Payday card in Upcoming, or Settings, tap the days | OK |
| Move one payday | Payday card, change this one | Fix 3 |
| Confirm pay | Payday row on Home or in Upcoming, amount and goals filled in, Save | OK |
| Pay that is late | The same row stays until it is confirmed | OK |
| No fixed days | Add a pay date when it is known | Fix 4 |

## Plan

| What the owner wants | Steps | Result |
|---|---|---|
| See what is due | Plan, Upcoming, the calendar on top | OK |
| Add a bill or membership | Upcoming, Add a bill | Fix 3 |
| Pay, skip or change a bill | Tap it on Home or in Upcoming, then Mark as paid, Skip or Edit | OK |
| Pay a card or pay later bill | Tap it on Home or in Upcoming, or Pay on its page | OK |
| Set or change a budget | Plan, Budgets, tap a category, amount, each month or each payday | OK |
| Start a goal | Plan, Goals, name, how much, when | Fix 4 |
| Set aside for a goal | With the pay, or tap the goal, Set aside | OK |
| Take back from a goal, finish or remove it | Tap the goal, Take back or Edit | OK |
| Lend or borrow | Plan, Loans, New loan, "I lent" or "I borrowed" | OK |
| Collect or repay | Tap the person, one button, amount, Save | OK |
| Add an installment | Plan, Loans, New installment, the same form | OK |
| Look at one installment | Tap it under Loans, then pay the bill, Pay off or Edit | OK |

## Accounts

| What the owner wants | Steps | Result |
|---|---|---|
| Add an account, card or pay later | Accounts, Add | OK |
| See what happened in one | Tap it | OK |
| Make a balance right | Tap it, Fix balance | Fix 5 |
| Rename | Tap it, Edit | OK |
| Remove | Tap it, Edit, Delete or Close | Fix 6 |

## Looking back

| What the owner wants | Steps | Result |
|---|---|---|
| Find an entry | History, search or filter | OK |
| See the spending of a day | History, calendar | OK |
| See where the money went | History, statistics | OK |
| See how the balance goes until payday | Upcoming, Balance ahead | OK |

## Setting up and Settings

| What the owner wants | Steps | Result |
|---|---|---|
| First start | Six steps on the owner's own data, or restore a backup | OK |
| See how something works again | Settings, the same six steps | OK |
| Rename, hide or delete a category | Settings, Categories, tap it | Fix 7 |
| Dark mode | Shake | OK |
| Sounds, jokes, hidden amounts, app lock | One switch each | OK |
| Back up, restore, export | Settings, one row each | OK |

## Decided

1. **Splitting the pay (agreed: one sheet).** It asks for Bills, Family and Savings. The app knows the bills already, and what is typed for Bills and Family changes nothing: it only fills in the same boxes next time (`startSplit` in `plan/Drafts.kt`). Suggested: no split page. Confirming the pay lists the goals, filled in, on the same sheet, with one Save.
2. **A tapped bill (agreed: the same sheet).** Goals, people and installments open a sheet with a main button and two icons. A bill was left out, and the pencil of decision 8 could mean the payment or the bill. Suggested: the same sheet, with Mark as paid, Skip and Edit.
3. **Installments have two doors (agreed: one form, reached from both).** The same purchase could be added as spending and again under Loans. And an installment has no payment of its own, as the card or SPayLater sends one bill for all of them, so its sheet has no clear main button. Suggested: one form, reached from both places.

## Small fixes

1. **Widget:** the "Saved" line has Undo. With the app lock on, "Is this your electricity bill?" is not asked there, as it would show a bill; Home asks it the next time the app is open.
2. **Full form:** it asks "Is this one of these?" too, as the typing bar does. Today only the typing bar asks, so a bill paid through the full form stays unpaid and is counted twice.
3. **Add in Upcoming** opens New bill at once, with no menu before it. Moving a payday is on the payday card.
4. **No fixed paydays:** the goals are offered each time pay is recorded, and a goal without a payday ahead asks only the amount to set aside.
5. **One name for one thing:** "Count cash", "Update balances" and "Fix balance" all correct a balance. All say "Fix balance".
6. **Closing an account** that a bill, a goal or the pay uses: they go to the account that gets the money left, and the question says so.
7. **Categories the app itself uses,** such as Salary, Bills and Family: when one is deleted, the app uses the one its records went to. "Fees", "Interest" and "Untracked spending" are listed in Categories, where they can be renamed but not deleted.
