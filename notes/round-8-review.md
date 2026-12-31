# Round 8: what to change after 0.2.0

Started 31 December 2026. The owner's revisions, and an independent review of the rest of the app (marked **review**). Each is discussed with the owner one at a time, in this order. Nothing here is built. Once agreed, an item goes into `DECISIONS.md` and is marked here.

## Clear already, no discussion needed

- **Light or dark row in Settings:** remove it. Shaking and its own switch stay. With the row gone, an app that was shaken once would never follow the phone's look again (`turnTheme` in `MainActivity.kt` only saves Light or Dark), so when a shake ends on the look the phone has, it goes back to following the phone.
- **"Every week" for bills:** no longer offered. One that is already saved keeps working.
- **Onboarding:** nothing about Gama-chan growing or getting slim.

## To discuss, in order

| # | Topic | What the app does now | Suggested | Agreed |
|---|---|---|---|---|
| 1 | Setting paydays | Four fixed choices, only in Settings. Two days other than the 15th and the last cannot be set, though the engine can already do it | Tap any days of the month, plus "last working day". Also opens from the payday card in Upcoming | **Yes** |
| 2 | Calendar | Only in History, for past spending. Days ahead cannot be tapped | One month calendar at the top of Upcoming with bills, the next payday and goal dates | **Yes, always on top** |
| 3 | Budget period | Each month only | Each budget is either per month or per payday | **Yes, per budget** |
| 4 | Repeating bills and memberships | Once, week, month, year. No end | Once, payday, month, year, and an optional last payment | **Yes** |
| 5 | Installments and pay later | Only on a credit card account, hidden behind a switch in the full form | A "pay later" kind for SPayLater and the like, and all installments in one card under Loans | **Yes** |
| 6 | Goals | One planned amount with one date. It does not repeat, is not in Home's Next due and has no reminder | An amount each payday, worked out from the target date, shown on Home and in reminders | **Yes, each payday** |
| 7 | Goal and loan menus | Up to five or six lines of green text in a dialog | One main button, two icons with a word under them, the rest in Edit | **Yes, as drawn** |
| 8 | Only the money | "Record money collected" opens 13 choices before the amount. The same form is used to repay, borrow more and lend more. Paying a bill and confirming pay also ask again for what is saved | One small sheet for all of them: the amount and Save, with the account filled in as a small line | **Yes, amount only** |
| 9 | Deleting a category | Can only be hidden | Delete, with a choice, always made by the owner, of where its records go. They show only the category they are in now | **Yes, and Hide stays beside it** |
| 10 | Colours of account cards | Four colours in turn, so BDO can be green | Deep versions of each bank's own colour, its second colour as the stitching | **Yes, as drawn** |
| 11 | Sounds | 18 sounds, on tabs and icons. Buttons in forms, choices and switches are silent. The side is fixed for each sound | A sound for every button, in families, from the free Jiggicons, coming from where the button is | **Yes, these** |
| 12 | Widget | Opens the whole app with the log bar ready | A small typing bar over the home screen. Android has no text field inside a widget. It saves without unlocking and shows no balance or record | **Yes, no unlocking** |
| 13 | **review** Tapping an account | Opens a form with its name. Its entries are not there, and an account cannot be deleted | A page with the balance and its entries, with editing behind an icon. One with entries is closed, not deleted | **Yes, as drawn** |
| 14 | **review** The + sign in the log bar | "+ 200 Jollibee" is spending, while everywhere else + is money in (agreed in round 7) | No sign or − for spending, + for money in, whatever the order of the words | **Yes, money in** |
| 15 | **review** Opening balances | Listed in Today and History like something that happened | Out of Today and History, and only in the account's own page | **Yes, only there** |
| 16 | **review** Before payday total | Says ₱0 above a card payment of −₱8,000, "already held back, not in this total" | Count it in the total and drop the note | **Yes, count them** |
| 17 | **review** Forms that repeat themselves | New bill offers card payment and loan repayment, which have places of their own. New entry has 5 types and then 8 loan choices. Add a loan has 5. The reminder card with its phone advice stays in Upcoming for good | Only what the form is for. The reminder card only while reminders are off | **Yes, simplify them** |
| 18 | Onboarding | A form for accounts and payday, and a separate tour of 7 pages. They do not lead into each other | One flow in which the owner sets up the real thing, each step with a short demo first. Last, because it teaches all of the above | **Yes, these six steps** |

## After the last decision, before building

Go through every flow the owner can take in the app, from start to finish, with all the decisions above in place (asked for by the owner). For each: is it simple by itself, does it fit the other features, and does it make sense in the app as a whole. Bring anything still confusing to the owner one at a time, and change the decisions where needed. Only then plan the building. The overview is in [round-8-flows.md](round-8-flows.md): three more things for the owner to decide, and seven small fixes.

## Research

- **Paydays:** the Labor Code asks for pay at least twice a month, no more than 16 days apart. The days themselves are the employer's choice, so 5 and 20 or 10 and 25 are as valid as 15 and 30.
- **Budgets by payday:** Goodbudget and Pocketclear offer twice a month. A known weakness: rent falls in one half and makes the other look too rich, so it helps to choose for each budget.
- **Calendar of bills:** Rocket Money opens its recurring page on a calendar, with the list under it.
- **SPayLater:** due on the 5th or 15th, over 3, 6 or 12 months, with a processing fee and monthly interest. So what is paid each month is more than price divided by months.
- **Icons without words:** Nielsen Norman Group advises a label beside almost every icon. Icon with a short word, not icon alone.
- **Onboarding:** Nielsen Norman Group and Apple both say people learn by doing, and forget tours. Always allow skipping.
- **Sounds:** Material and Microsoft advise few sounds and some silence. If every button has one, the frequent ones should be the quietest.
- **Sounds that fit, from Jiggicons:** its 80 free icons are the ones in the library the app already uses, so nothing new is needed. Measured, not heard: choose = `bookmark-1` (40 ms), switch = `toggle-left-1` (two clicks, 510 ms), open = `door-1` (120 ms), close = the same, lower, delete = `eraser-1` (260 ms), bill paid = `receipt-1` (290 ms), money set aside or collected = `money-1` (270 ms), turning the calendar = `calendar-1` (160 ms), goal reached = `trophy-1` (290 ms), loan paid off = `handshake-1` (320 ms), app lock = `lock-1` (310 ms). Save keeps our coin, and tabs and icons keep theirs. The paid set may not be in a public repository, and this one is public. The clicks of the website itself are not part of the free icons.
