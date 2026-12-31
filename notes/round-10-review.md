# Round 10: what to change after 0.4.0

Started 1 January 2027. The owner's revisions, each checked against the code. Nothing here is built. What is still open is
discussed one at a time, in the order below. Once agreed, an item goes into `DECISIONS.md` and is marked here.

## Clear already

| # | Topic | What the app does now | What changes |
|---|---|---|---|
| 1 | Widget size | It asks for 2 × 2 boxes | It asks for 1 × 1, and can still be made larger. One already on the home screen keeps its size until it is resized, or removed and added again |
| 3 | Backup password | Always hidden | An eye in each password box, for making a backup and for restoring one. Hidden again each time the page opens |
| 4 | A typed line with + | After what it was, it offers categories and budgets, then accounts | Money in offers only accounts, as the last term. A category or budget that is typed anyway is still understood, as for a refund. − lines and transfers stay as they are |
| 7 | New installment | "Credit card or pay later" or "Straight to the store or person" | Credit card, Debit card, Pay later, In person. Debit card offers banks and e-wallets, without cash. In person offers cash too. Debit card and In person both work like a bill that ends |
| 8 | Mark as ready | "Keep it in" can be changed there | The account is only shown. It is changed with the edit icon. "Move it from" stays. A bill without an account still asks for one |
| 9 | "The amount changes" | "For electricity or water. Type your best guess, …" | "Type your best guess, and the real amount when the bill comes." |
| 10 | Start of a goal | A whole calendar | A list of the coming paydays only. Without a payday, adding a goal says to set the payday first, with a button that opens it |
| 12 | Loan from before | "From before I used the app", with a note | "I lent before I used this app" or "I borrowed before I used this app", by what was picked. No note |
| 13 | Cards | Drawn by the app | Later, on another laptop. The brief is `art/cards/README.md`: stacked, grid, and inside an account |
| 14 | Transfer from an account | Titled "New entry", with Expense, Income, Transfer and Loan, and From to choose | Titled "Transfer", with amount, To, fee, date and note. It always comes from the account that was open. Transfer in the form behind + keeps From, as no account is open there |

## To discuss, in order

| # | Topic | The question | Suggested | Agreed |
|---|---|---|---|---|
| 6 | Spending more than safe to spend | What happens when the money is already spent in real life. A plain block leaves no way to record it, so the records stay wrong | Stop and ask. "I already bought it" saves it, "Update my balance" opens the balance first | **Changed by the owner:** the records have to be updated to match what was spent before it can be saved |
| 5 | "Already counted" without a balance typed before | Today it needs a balance correction to exist. Without one, a bill paid from an account with ₱0 cannot be recorded | "Already paid" for the closest due date, both while adding the bill and later on its own sheet. Nothing is taken from the account (see below) | **Yes, and it does not count as spending** |
| 11 | Words on a goal | "0 of 18 left" reads as if none are left | "0 of 18 paydays" | **Yes, "0 of 18 paydays"** |
| 2 | Opening screen with the lock on | Android's own fingerprint box always covers part of the screen, so it cannot be only the three things while it reads a finger | The screen first, and the box only after a tap on the fingerprint icon | **Yes, after a tap**. Drawn in `design/opening-screen.html` and approved |

## How 6 works, from the owner's answer

1. An expense is more than safe to spend. It is not saved yet, and the app says by how much it is over.
2. It asks what is really in the account it was paid from, now that it is bought. For a card, what is owed now. The box
   starts empty, so that the owner looks it up.
3. Save records the expense and that balance together, and the account ends at the amount typed. One Undo takes both back.
4. There is no way to save it without that balance. Closing keeps what was typed and saves nothing.

It never gets stuck, even when the money really was for a bill: safe to spend stays at ₱0, and Home says how much to get
ready. Over a locked phone the widget shows no amounts, so this step is done in the app after unlocking.

## How 5 works, from what the owner explained

The case: a bill is only being set up, its account is empty, and the closest due date was paid in advance.

- **While adding a bill:** a switch under the due date, "Already paid", with the date it is about. The bill then starts with
  the date after it.
- **Later:** "Already paid" on the sheet of the bill, beside Mark as ready, Skip and Edit. Always there, also with ₱0 in
  the account, as it needs no money.
- **What it does:** closes that one date, takes nothing from any account, and shows it as paid in Calendar, with Undo and
  "Not paid yet". Reminders for that date stop.
- **Several months ahead:** once a date is closed, the bill moves on to the next one, which can be marked the same way. The
  switch while adding a bill is only about the closest date.
- **Paid in advance from an account in the app:** the ordinary "Mark as paid", which can be done before the due date already.
- **Skip stays** for a date with nothing to pay. It works almost the same inside, but says that it is not counted.
- For bills, and for installments paid by debit card or in person, where it counts as one payment made.
- It is not spending (agreed), as the money left before the balance was typed. Loans and installments from before the
  app work that way too.
- To build: a settled date has to say whether it was paid or skipped, so the database needs a new column. When a balance
  correction already counted the payment, that has to be sorted out as "Already counted" does now.

## How 11 works

- In the list: the mark of the bank it is kept in, its name, what is saved, "₱20,000 to go, of ₱20,000", "0 of 18 paydays"
  and the bar. The amount each payday, the dates and the account name are only on its own sheet.
- It counts up. The total is worked out again when a payday is skipped or another amount is set aside.
- No such line without a target amount, as for Savings, or without a plan for paydays.

## Found while checking

- **6 changes round 9.** Decision 20 says that budgets never come to more than safe to spend. That limit goes away. The
  line that says by how much they are over can stay.
- **6 needs exceptions.** Bills, installments and goals are taken off safe to spend already, and money from an account that
  is not for spending was never in it. Neither should be stopped.
- **5 has a fault today.** With "Already counted" switched on, the red line "BDO has only ₱0" stays, although Save works
  (`Shortage.kt` does not look at that switch).
- **5 and 6 meet.** Both are about something paid before it was typed in, so they should use the same words.
