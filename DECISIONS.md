# Gama-chan decisions

Short record of what is agreed. Background: [findings](research/findings.md), [expert review](research/expert-review.md).

## Round 1 (agreed 30 December 2026)

1. **Audience:** private app for the owner's phone. The frog pouch is our own original drawing. A public release would need a new name.
2. **Build order:** small correct core first, used for two paydays, then "later" features one at a time. Not a full Tarsi copy up front.
3. **Main number:** Home leads with *safe to spend until payday*, not net worth.
4. **Local:** no internet permission, Android automatic backup off, owner-saved locked backup file.
5. **No AI models.** Word-counting for category guesses is allowed. A receipt text reader (ML Kit) that works only on the phone is also allowed.
6. **Stack:** Kotlin with Jetpack Compose, Android only.
7. **Must support:** paydays on the 15th and the last working day of the month, credit cards, installments, loans (utang) and family support. Paluwagan was dropped in round 5.
8. **Colour:** deep pine #0B5C43 on warm paper #F6F8F5, silver clasp details.

### Version 1

- Log expense, income, transfer; one-line typed entry with a confirm card
- Accounts: cash, bank, e-wallet, credit card
- About 8 budgets
- Bills, paydays, reminders
- Credit cards, installments, utang both ways
- Savings goals
- One statistics screen
- App lock, hidden amounts, backup, CSV/JSON export

### Later

Photos, subcategories, tags, bill splitting, long forecast, "can I afford it?", outfits, recap, typed-in investments, more widgets, statements.

### Removed

Streaks, live prices, multiple currencies, multiple profiles, tax/invoice/warranty/shopping tools, Coach lessons, separate notes, automatic savings interest, all cloud features.

## Round 2 (agreed 30 December 2026)

1. **Frog size** shows whether money lasts until payday, not the balance. Never sick or starving; tap for the reason.
2. **Voice:** short, warm Taglish, mutable. No jokes about debt, padala or medical costs. "Aray ko poo!" is said only when one Food, Shopping or Fun entry is at least 3x the usual, never when he is poked.
3. **Installments:** monthly share in the budget, full unpaid amount under debt.
4. **Periods:** budgets reset monthly; safe to spend runs payday to payday. Weekend payday moves to the Friday before.
5. **Tabs:** Home, Accounts, Plan, History, with a "Log anything" bar on all of them.
6. **Categories:** Food, Transport, Bills, Home, Family, Health, Shopping, Fun. Editable.
7. **Missed days:** retype balances; the difference becomes "untracked spending".
8. **Extra ideas in version 1:** Sweldo Day, "Lasts until", weekly coin count.
9. **Android 10 and newer.** Test phone: POCO F9 Pro, HyperOS 3 on Android 16, 6.59 inch, 1156 x 2510.

## Round 3 (agreed 30 December 2026, after building the money engine)

1. **Late payday:** if pay is due or late and not confirmed, the money must last until the payday after it.
2. **Usual spending** looks at the 28 days ending yesterday.
3. **Installments already running at setup:** enter what is left and the months left. Not a new purchase.
4. **Installments that end early:** the owner marks them as ended. The app never guesses.
5. **Loans:** an edit or delete that would take a loan below zero is refused.
6. **Account not typed:** suggest the one usually used for that item, to confirm or change. With no past entries, ask.
7. **Widget:** one quick-add button that shows no amounts is enough.
8. **Receipt reader:** built after the backup task and before the app goes on the phone.
9. **Mascot:** made and animated in Blender, alongside the other tasks.

## Round 4 (agreed 30 December 2026, after looking at Tarsi, Zero and other apps)

1. **Home and Plan** are built as drawn in [design/home-and-plan.html](design/home-and-plan.html): settings gear on Home, Plan in four sections, tap safe to spend to see the sum, Upcoming split by payday, budgets show what is left first.
2. **The frog's line** talks about the day instead of repeating the per-day amount.
3. **Log bar:** highlighted words, buttons for usual entries, and "Saved. Undo".
4. **Also in version 1:** a month calendar in History, and a balance graph up to the payday after next.
5. **Not in Gama-chan:** streaks, guilt reminders, net worth as the big number, many cards or charts on Home.

## Round 5 (agreed 30 December 2026, the new look)

1. **New look approved,** as drawn in [design/new-look/Main.dc.html](design/new-look/Main.dc.html) and described in `SPEC.md` section 5. It replaces the plain look, the paper colour and "few cards" from before. What each screen holds stays as agreed in round 4.
2. **Bottom bar:** a floating rectangle with round corners that can be dragged slightly and springs back.
3. **Text:** the log bar has no hint. All other text stays until the owner says to remove it.
4. **One build at the end:** the remaining tasks are written first, then built and tested together on the emulator.
5. **Card bills** appear in Upcoming by themselves once the card has a due day.
6. **Font:** Figtree, stored inside the app.
7. **Icons** move a little when tapped.
8. **No paluwagan.** The owner does not need it. Loans (utang), both ways, stay.
9. **English on every screen,** except Gama-chan's own lines, which stay Taglish. "Loans" for utang, "Salary" for sweldo, "Split your pay" for Sweldo Day. Typed Tagalog words are still understood.
10. **Savings** in Split your pay can go to a goal. **History** shows a total for each day, and **Accounts** a bar of what is owned and owed.
11. **One task at a time,** not several side by side.
12. **No Undo for account changes,** since an account can be edited again. **Reminders show no amounts.**

## Round 6 (agreed 31 December 2026, before the first build)

1. **The + button** goes in the middle of the bottom bar, slightly bigger, solid and raised. The log bar stays out of sight until it is tapped. Approved as drawn in [design/new-look/Main.dc.html](design/new-look/Main.dc.html).
2. **The review is also the polish,** on Opus, from features to looks. See the app on the emulator first. It should feel professional, premium and modern.
3. **Widget and notifications** get the same quality, with animations from Gama-chan.
4. **Receipt reader:** its internet permission and usage sender are taken out. A screenshot of money received is read as an expense for now.
5. **Pushing to `main` and putting the APK on GitHub** come last, after everything else.
6. **The app matches the drawing exactly,** down to spaces and small details. Gama-chan sits on the safe to spend card.

## Round 7 (asked for 31 December 2026, after trying 0.1.0 on the phone)

1. **Guide.** First there is only Gama-chan, somewhat bigger, who greets with three short lines. Then he shrinks into his place while the first page comes in. A page follows for each thing: his size, logging in one line, safe to spend, Plan, the widget, reminders, shaking for dark mode. Each page has a small demo that plays inside the app, so it follows light or dark. It opens once by itself, also after an update, and from Settings at any time. The widget page can put the widget on the home screen.
2. **Language:** English for now, on every screen and for Gama-chan, who keeps only "Aray ko po!". This replaces his Taglish of the earlier rounds. A setting for Tagalog, English and Japanese was built and taken out again before any release; the translated words are kept in [notes/languages](notes/languages/), unused.
3. **Shaking the phone** switches between light and dark, and Settings has the choice too. The new look spreads fast from the upper right, and its last part slowly, so that it is seen.
4. **Icon sounds,** each like its icon's movement and coming from its side of the screen. Deep and warm, not thin. Settings has one on and off switch only. Loudness follows the phone's ringtone volume. Our own icons stay; from Jiggicons only sounds are used, where they fit. They come with the library and are never copied into this repository, which its terms do not allow.
5. **Bank logos** pressed into the upper right corner of an account's card, found by the account's name. The names of the banks and e-wallets are in `BankMark.kt`. An account of another kind, and Philtrust for want of a good picture, shows its initials. The logos belong to the banks: look at this again before the app goes to the Play Store.
6. **The + bar** shows an example: `+ 200 Jollibee Food`. The sign stands beside the amount and is about the last thing named: `+` adds to that spending or account, `−` takes away from it. All that was understood before still is, and what is missing is asked for on the card.
7. **Also:** small vibrations, Gama-chan on empty screens, coins falling into a purse on payday, a smaller and quicker app. Not chosen: charts to touch, a monthly recap.

## Round 8 (agreed 31 December 2026, after trying 0.2.0)

Nothing is open. How it was discussed is in [notes/round-8-review.md](notes/round-8-review.md), and every flow with all of this in place is in [notes/round-8-flows.md](notes/round-8-flows.md).

1. **Paydays:** the owner taps any days of the month from 1 to 31, or "last working day". This replaces "15th and last working day" and "monthly". Weekly pay and no fixed days stay. It also opens from the payday card in Upcoming. A payday on a weekend still moves to the Friday before, one payday can still be moved by hand, and Upcoming shows only the closest one.
2. **Calendar in Upcoming:** a month calendar always sits at the top. Bills, card payments, loan repayments and goal dates are dots in their colour, in every month they fall in; the closest payday, and only that one, is a gold day. A tapped day lists what is due then, a second tap goes back to all that is due before payday. The payday card, After payday and Later stay under it. History keeps its own calendar for past spending, with the same look.
3. **Budgets:** each one is set for "each month" or "each payday". A payday budget runs from one payday to the day before the next, by date, even if the pay is late or not confirmed. Nothing carries over. The Budgets screen has a card for each period with its own total. While an amount is typed, a line says what it comes to in a month. Budgets already there stay monthly, and switching never changes the amount. With no fixed days for pay, "each payday" needs a pay date first. This changes "budgets reset monthly" of round 2.
4. **Repeating bills:** once, every payday, every month or every year. "Every week" is no longer offered; one already saved keeps working. A bill can have a number of payments, off by default: it then shows "3 of 12 paid" and stops by itself after the last. A new amount counts only for payments not yet made. Memberships and subscriptions are bills, with no section of their own.
5. **Installments:** "Pay later" is a kind of account beside credit card (SPayLater, GGives, Home Credit), with a due day and what is owed. All installments, on cards and pay later, are in one card at the top of Plan, Loans: monthly amount, next due date, "4 of 12 paid". Adding one asks what it is, what it was bought with, the amount each month, the number of payments, how many are already paid, and the next payment; the app works out the total. The price is optional and only shows what the fees come to. With some already paid, only the rest is debt and nothing is new spending. Upcoming has one payment for each account, confirmed with one tap. Budgets and safe to spend count shares as before.
6. **Goals:** an amount for each payday, in place of one amount with one date. Adding one asks the name, how much is needed and, if wanted, when. With a date the app works out the amount; changing the amount moves the date. It shows by itself on the closest payday, in the calendar and in Next due on Home, and the payday reminder names it, still with no amount. Splitting the pay has every goal filled in, and one Save sets them all aside. Safe to spend takes it off once the pay is in. A missed one stays on Home until done or skipped; then what is left is spread over the paydays to come, or the goal ends later. The money stays in the account the pay went into.
7. **A tapped goal, person or installment** opens a sheet from below, like the one that checks an entry: the amount, a progress bar, the latest movements, one main button and two icons with a word under each. Goal: "Set aside" with the amount, then Take back and Edit. Owes me: "Ana paid me", then Lend more and Edit. I owe: "Pay Ben", with the planned repayment filled in, then Borrow more and Edit. Finishing, removing, giving up, renaming and planning a repayment are inside Edit. "Paid for them with my card" becomes Lend more with the card picked. "Move it to another account" goes away: a transfer already asks about the goal. No icon stands without a word.
8. **Only the amount:** one small sheet, with a large amount and Save, for collecting, repaying, lending or borrowing more, paying a bill, confirming pay and setting money aside. The amount is filled in where it is known: what is left or planned, the bill, the last pay, the goal. The account and the day are one small line, such as "Into BDO, today", filled in with the account the loan came from, the one saved with the bill, or the one pay usually goes into; a tap on either changes it. There is no pencil to the full form (see 21): a note or interest is added by tapping the saved entry.
9. **Categories can be deleted,** the starting ones too. "Hide" stays beside it, for one that may be used again. Records are never deleted with a category. When something uses it, the app says what (entries, bills, a budget) and the owner decides where it goes: Random or another category. Nothing is picked beforehand. What was moved shows only the category it is in now, never the old one, so the question says that it cannot be taken apart again. The budget of the deleted category is removed, not added to another. Random is made when it is first needed.
10. **Names can be edited** wherever the app shows one: accounts, categories (Random too), bills, goals, people, installments, and those that are fixed now: "Salary" on a payday, "Fees", "Interest" and "Untracked spending". A new name shows everywhere at once. Titles of screens and buttons stay as they are.
11. **Account cards take the colour of their bank,** deepened so that white text is easy to read, with the bank's second colour as the stitching. The silver rim and the pressed logo stay. Cash is a leather brown, and a bank the app does not know keeps one of the four colours of before. Credit cards and pay later have the colour on their small icon. As drawn: BDO #0B2972 with #FFB20C, BPI #8F0E14 with #DCB91C, UnionBank #A84F00 with #FFC48A, GCash #0A56B0 with #9CCBFF. The colours of the other banks were taken from their own app icons or logos, and every one was measured to be dark enough for white text.
12. **A sound for every button,** grouped by what it does, from the free Jiggicons that come with the library. Choose: Bookmark. Switch: Toggle left, higher for on and lower for off. Open: Door. Close or cancel: Door, lower. The month of the calendar: Calendar. Bill paid: Receipt. Money set aside or collected: Money. Delete: Eraser. Goal reached: Trophy. Loan paid off: Handshake. App unlocked: Lock. Saving an entry keeps our coin, and tabs and icons keep theirs. Each sound leans to the side where the button really is on the screen, in place of a side fixed for each sound. The most frequent are the quietest; typing and scrolling stay silent. Settings has two switches, one for the sounds of icons and one for the sounds of buttons, so the owner decides what is heard. The paid set is not used: its terms do not allow it in a public repository.
13. **Typing from the widget:** a tap brings up only a small typing bar over the home screen, never the whole app, as Android has no text field inside a widget. What is typed turns into the same small card to check, with Save, and then the home screen is back with a short "Saved". A tap outside closes it, and asks first when something was typed. With the app lock on it saves without unlocking, and shows only what was typed and the names of accounts and categories: no balance, no budget, no older entry. The full form and a receipt picture open the app, which asks to unlock as ever. The widget keeps its look and Gama-chan.
14. **A page for each account:** a tap on one shows its card with the balance and what came in and went out this month, three icons with a word under each (Transfer, Fix balance, Edit), and its entries by day. Fix balance asks only what is really there and saves the difference as a correction. Credit cards and pay later show what is owed and the due date, with Pay in place of Transfer. Inside Edit, an account without entries can be deleted. One with entries can be closed: the owner chooses which account the money left goes to, it is no longer offered or listed, its entries keep its name, and it can be opened again from the bottom of Accounts. A card that is still owed on cannot be closed.
15. **Plus is money in, minus is money out,** whatever the order of the words. No sign is needed for spending: `200 Jollibee Food` is the example in the bar now, and `− 200 Jollibee Food` is the same. `+ 500 GCash` is money received, and `+ 200 Jollibee Food` is money that came back. Words such as "salary", "paid" or "withdraw" still say more than a sign. The card to check says "You spent", "You received" or "You got back" in large text above the amount, and a tap changes it. This replaces the rule for the signs in number 6 of round 7.
16. **Starting balances** are not listed in Today or History, which show only what the owner did. Each is the last line on its account's own page, "Started with" and the amount, and a tap corrects it. A loan from before the app is the last line on that person's sheet in the same way. Balance corrections stay in History, as fixing a balance is something the owner did. No balance, total or backup changes. An empty Today invites to add the first entry.
17. **The totals in Upcoming** are the sum of all that is listed under them, card and pay later payments included, and "Already held back, not in this total" goes away. Goals are listed on the payday itself, so under After payday. There, one small line says how much of the total is already set aside: the card debt that safe to spend has taken off by now. Safe to spend itself does not change, so nothing is taken off twice.
18. **Forms ask only what they are for.** New entry: Expense, Income, Transfer, Loan in one row, with the amount first. Loan there shows the people there are loans with, and a tap opens that person's sheet; someone new gets the New loan form. New loan: "I lent" or "I borrowed", then who, the amount and the account. Lent from a credit card is what "Paid for them with my card" was, and the switch "From before I used the app" makes it a loan that was already running, with no money leaving an account. Refund is a switch inside Income, "Money back for something I bought". New bill is only a bill: card and pay later payments show in Upcoming by themselves, and a repayment is planned from the person's sheet. The Reminders card shows in Upcoming only while reminders are off; the advice for Xiaomi, Redmi and POCO moves to Settings, only on those phones.
19. **Onboarding is setting up the real app,** in one flow in place of the form and the separate tour. Gama-chan greets with one line, then "Set up" or "Restore a backup". Six steps: accounts, payday, bills, budget, first entry, extras (the widget, reminders, and shaking for dark mode). Each starts with a demo of a few seconds, which "Show me" plays again, and then the real form takes its place. The tab where the thing lives lights up in the tab bar. The bills step says in one line that goals, loans and installments are in Plan too. All can be skipped but one account, which every entry needs. What is typed is saved at once; whoever leaves halfway finds a small "Finish setting up" card on Home. It opens from Settings at any time and shows what is there already, to add to or change. An update never opens it by itself. Nothing explains the size of Gama-chan. This replaces number 1 of round 7.
20. **Pay and goals on one sheet.** Confirming pay shows the amount, the account and the day, then every open goal with its amount filled in, which can be changed or set to zero this one time, then what is safe to spend after it, and one Save. Pay that is typed in the bar shows the goals on its card in the same way. With no goals there is only the pay. "Split your pay" goes away: what was typed for Bills and Family changed nothing. Family money given every payday is a bill that repeats every payday. The amount a goal needs can be left empty, for savings without an end. This replaces the split page of number 6 above and number 10 of round 5.
21. **A tapped bill** opens the same sheet as a goal or a person: its name and due date, the amount, the account and the day, its last payments, and "3 of 12 paid" when it has a last one. "Mark as paid" is the main button, one tap when nothing changed. The amount, account and day have a dashed line and can be tapped to change, for this payment only. Two icons: Skip, for this one payment, and Edit. **Edit always changes the bill, goal or person itself, never the payment.** Card and pay later bills open the same sheet, where Edit opens the card and there is no Skip.
22. **How many payments?** is asked on the card to check, and in the full form, whenever something is bought with a credit card or pay later: 1, 3, 6, 12 or another number. On a credit card 1 is picked already; on pay later the owner picks. With more than 1 it asks what is paid each month, and shows the total and the fees. "New installment" under Loans opens this same form, so there is one form with two doors. One that was already running has the switch "From before I used the app" and asks how many are paid. A tapped installment shows what is left, "1 of 3 paid", and the next bill of its card or pay later with what is in it. Its main button pays that whole bill, the same one as in Upcoming. Its icons are Pay off, for paying all that is left early, and Edit.
23. **Small fixes from the check of every flow** ([notes/round-8-flows.md](notes/round-8-flows.md)): the "Saved" line of the widget has Undo, and with the app lock on, "Is this one of your bills?" waits for the app. The full form asks that question too, so that a bill is not counted twice. "Add a bill" in Upcoming opens New bill at once, and a payday is moved from the payday card. With no fixed paydays, the goals are offered each time pay is recorded. "Count cash" and "Update balances" are called "Fix balance" as well. Closing an account moves its bills and goals to the account that gets the money. When a category the app relies on is deleted, such as Salary, the app uses the one its records went to. "Fees", "Interest" and "Untracked spending" are renamed in Categories and cannot be deleted.
24. **The look stays professional and premium,** and consistent with the app as it is now, which the owner likes. Every new or changed screen is made from the parts the app already has (cards, purse, sheets, icons, movement, Figtree, the colours of `SPEC.md` section 5), as good as the screens beside it or better. No finished drawings are approved first: the app itself is the reference, and new screens are compared with it on the emulator, in light and dark. The drawings shown in the chat settle what is on a screen and in what order.

### The 20 improvements (agreed 31 December 2026, after the owner saw the list)

The owner picked all 20 of [notes/round-8-improvements.md](notes/round-8-improvements.md). These change something written above:

1. **Pay into an account for savings** (20): the pay sheet says that safe to spend only grows by what is moved, and offers to move some to an account for spending. It is saved with the pay as a transfer, and one Undo takes both back.
2. **A day adds up in one way** on Home, in the list and in the calendar of History: money in and spending side by side, as "+₱18,000 · −₱165". A balance correction is neither. On an account's page it has a line of its own.
3. **The last used account** is picked when the full form opens, and on a new bill the account of the last bill. Typing in the bar still never does this.
4. **Gold days** in Upcoming (2): the closest payday, and any payday whose pay is not confirmed yet.
5. **A page is left with an X.** "Close" is only for an account that is no longer used.
6. **Adding to a list** is a small + beside its heading. The wide button is there only while the list is empty.
7. **An error** takes the form to its field and marks it, as well as saying why above Save.
8. **Settings:** money, reminders, backup, look and sound, privacy, help, Gama-chan. The two sound switches are on a page of their own.
9. **People** have their initial, blue when they owe the owner and pink when the owner owes them.

## Round 9 (agreed 31 December 2026, after using 0.3.0)

The goal of the round, in the owner's words: enter the fixed costs, enter the income, and what is left is safe to spend. Budgets share that one container.

1. **How the money works:** confirmed pay, less bills, installments, goals and the cushion, is safe to spend. Budgets are slices of it that keep spending in check. Money without a budget is normal and needs no label. Pay that has not come yet is outside of it.
2. **Home stays as it is.** Only the opened safe to spend card says more: what is left in each budget, and what has no budget. When budgets come to more than safe to spend, one quiet line says so.
3. **Tabs:** Home, Calendar, +, Plan, Accounts. Calendar takes the place of History and has two views. *Calendar* shows what happened and what is ahead: spending and money in, paid bills marked as paid, bills to come, card and pay later payments, installments, loan repayments, goals from the day they start, and every payday with the usual pay marked as expected. *Transactions* is the list of History, with search, filters and Statistics. What Upcoming held besides bills (the payday card, balance ahead, the reminders card) moves to Calendar.
4. **Plan** has Bills, Goals, Loans and Budgets, and each is the place where that thing is set up. Bills replaces Upcoming and lists every bill with its amount, its next due date, and whether the money is set aside and where.
5. **Usual pay:** the amount a payday normally brings. The calendar shows it as expected. It never counts in safe to spend until the pay is confirmed.
6. **Goals have a start,** by default the next payday whose pay is not in yet. Nothing is asked for and nothing leaves safe to spend before it. The amount for each payday is the same before and after saving, the number of paydays left is shown, and with a fixed amount so is the month it is reached.
7. **Setting money aside for a bill:** an amount in an account, for one due date, without paying. Safe to spend takes off a bill due before payday already, so money set aside for it is never taken off a second time. For a later bill it is held from then on. Money kept in an account that is not for spending is no longer taken off the accounts that are. When the money really moves to another account, the transfer is saved in the same step and one Undo takes both back.
8. **The payday sheet** lists the goals and the bills to set aside for, filled in, with one Save. All of it stays in the account the pay goes into.
9. **Budgets:** pick a category, name what it is for ("Dates" in Fun; left empty it has the name of the category), then type the limit. A category can have several. Statistics still counts the category. The bar starts full and goes down as money is spent, and is full again in the next period. Over is red and said in words. "Each payday" is picked for a new one. Bills and installments never count in a budget, so the Bills category is not offered. Setting one says what is already spent in that period.
10. **Typing:** the last category or budget named in a line is the one it goes to. When only the category is typed and more than one budget fits, the app asks which. What was recorded before counts in the oldest budget of its category.
11. **Reminders** say where the money for a bill is, or that none is set aside yet. The one of payday names the bills to set aside for as well. Still no amounts.
12. **Taking back:** a paid bill stays in the calendar with "Not paid yet", and confirmed pay has "Pay didn't arrive". Skipping, and deleting an entry, a bill or a goal, have Undo. Finishing a goal has none, as it can be opened again, and deleting a category keeps its warning.
13. **Installments need no card.** "New installment" is always there in Plan, Loans. One paid straight to a store or a person is paid from cash, a bank or an e-wallet, and behaves like a bill that stops after its last payment. For one on a card or pay later, that account can be added from the same form.
14. **The code** is put in better order in the same round, in steps that change nothing the owner sees.
15. **The first run** acts each thing out with sample data that can be followed, says what is in safe to spend and what is not, and has a way back. A demo plays until the owner goes on.
16. **A line has five terms:** sign, amount, where it went or came from, budget, account. The last two are offered while they are typed. This takes the place of the last sentence but one of 10 where a budget is named.
17. **A clear line is saved at once,** with what was saved said back and an Undo that can be swiped away. The card to check comes only when something has to be asked: the amount, the account, a new person, two budgets that fit, a bill or payday it may be, or an account that is short. Without a budget it is normal spending. The same in the widget, where with the app lock on only names are offered.
18. **Not enough money** in the account an entry takes from is said by name, with how much is missing. It is not saved: cash, a bank or an e-wallet never goes below zero. Another account can be picked, or the balance fixed when it is out of date. Cards and loans still show what is owed.
19. **Budgets for certain days** have a first and a last day, and are gone after it. The spending stays on record.
20. **Budgets never come to more than safe to spend.** What is left in all of them is compared, and one that asks for more is not saved. When safe to spend drops later they stay as they are, and Home says by how much they are over.
21. **Bills that change,** such as electricity, are an estimate until the real amount is typed, for that one date.
22. **Savings** is a goal without an end that every new owner starts with. The first run asks what to save each payday.
23. **Unused money** goes to Savings on payday: what was still safe to spend is filled in on the payday sheet, and can be lowered. It is only marked as saved, in the account it is in. It never leaves the new pay short.
24. **The payday sheet** also lists what cards and loans need from the pay, with nothing to type, as safe to spend leaves it out already.
25. **The widget is only Gama-chan,** in place of the button with words.
26. **The page of an account** has what is in it now and what was recorded with it today. The rest is in Transactions, one tap away with that account picked.
27. **Budgets stand apart in Plan,** last and after a thin line, as they only divide what the other three leave.
28. **Accounts can be shown two ways,** switched beside the title and remembered on the phone. *Side by side* is the grid of purses; one that is dragged gives a little and springs back. *Stacked* shows them as bank cards in the colours of their bank, each with its name and balance showing. The front one is slid away in any direction to go to the back, one behind is tapped to bring it to the front, and the front one is tapped to open it.
29. **Safe to spend is never below zero** and nothing says "short". When the money does not cover what is due before payday it is ₱0, and Home lists what is due, how much to get ready, and when payday is. Bills and goals typed in before there is any money change nothing in net worth.
30. **The order of the first run:** salary, accounts (they may be empty), then bills, goals and installments, each with its account.
31. **Every bill, installment and goal has an account** it is paid from or kept in, Savings too. It cannot be saved without one, and the first run does not go on without one. One that lost its account, or is from before this, is named on Home with a button to pick one. A bill paid by card has the card. This takes the place of the last sentence of 8.
32. **The payday sheet splits the pay over the accounts:** what a bill, an installment, a loan payment or a goal needs goes to the account it is paid from or kept in. One Save records the pay and every transfer, in both accounts and in Transactions. A transfer that is not made yet is switched off, and what it was for stays not ready.
33. **Ready** is what a payment is once its money is set aside. The owner always marks it, even when the account looks full enough, as that shows when two payments need the same money. It can only be marked with money that is in the account and not kept for something else. Loan payments can be marked too.
34. **Reminders** also come 3 days before for what is not ready, and say when the account does not have enough, still with no amounts.
35. **Spending money that is kept** for something in that account is warned of first.
36. **A loan** takes only the payment due before payday off safe to spend. What is borrowed adds to the account it goes into.
37. **Transfer fees stay out of the payday sheet.** The owner adds them to the transfer by hand, and checks the real balances each payday.
38. **Home lists only what has to be paid.** Goals are not among the dues there, as many rows are too much at once. From the day before payday one row and one notification say that the salary is to be split, without naming what for.
39. **The salary has its own account,** set with the payday and changed in My paydays. The payday sheet says it and no longer asks. The first run asks for it together with the payday, and it becomes the first of the accounts, never asked for while adding accounts. Someone from before this is asked once, on the next payday.

## Round 10 (agreed 1 January 2027, after using 0.4.0)

The whole list is in `notes/round-10-review.md`. All of it is in 0.5.0, except the bank cards made in Blender, which come later.

1. **Budgets can be set at any time,** also with nothing safe to spend or for more than there is. This takes the place of round 9, number 20.
2. **An expense of more than safe to spend is not saved until the records are up to date.** The app asks what is really in the account now that it is bought, and saves the expense and that balance together. Bills, installments, goals and accounts that are not for spending are left out of this.
3. **"Already paid" closes the closest due date of a bill that was paid in advance,** while adding the bill or later on the bill itself, also when its account is empty. It takes nothing from any account, does not count as spending, shows as paid in Calendar, and can be taken back. The next date can be marked the same way. Skip stays for a date with nothing to pay.
4. **A goal in the list says less:** the mark of its bank in place of the star, what is saved, what is to go of the target, and "0 of 18 paydays", which counts up. The amount each payday, the dates and the account are on its own sheet.
5. **With the lock on, the app opens on a screen of three things:** "Gama-chan" in the middle with himself in place of the first "a", and a fingerprint icon below. Android's own box comes only after a tap on the icon, which asks for the PIN or pattern on a phone without a fingerprint. With the lock off the app opens on Home.

## Round 11 (1 January 2027): bank cards and Gama-chan's ID

1. **GCash, GoTyme, MariBank, Maya and UnionBank have cards of their own,** made in Blender: the stacked card, the purse of the grid, and the wide card on the account's page. They are drawn by the scripts in `art/cards`. No picture of a real card is used, and there are no numbers, names, dates, or Visa and Mastercard logos. Every other bank keeps its plain leather.
2. **Gama-chan has an ID card,** opened from Settings. He is in its window, and below are the totals of everything recorded: money that came in, bills paid, loans and installments finished, paydays, goals reached and entries. They are counted from the records each time and saved nowhere. The eye on Home hides the money here too.

## Round 12 (1 January 2027): the hanging ID, Help and the welcome

1. **The ID hangs from a strap:** it drops in and swings, can be pulled and thrown, and a tap turns it over.
2. **Net worth leaves out what others owe the owner.** "+ I lent" stands beside its name, crossed out and without an amount. A tap adds it, and another takes it out. It starts crossed out each time the app is opened.
3. **Changing the layout in Accounts** glides: each card moves to its new place.
4. **Help has two parts** in place of the demos: how to set up Gama-chan, which also gives advice on money, and the picture of how money goes through the app.
5. **The welcome asks for nothing.** Gama-chan greets, tells how money is handled with that picture, shows the widget and the reminders, and points to Help. The demos with "Show me" and the seven steps are gone, and so is the one of shaking for dark mode, which is still in Settings.
6. **A minus is always money out and a plus is always money in,** in every amount, every text and every typed line. The sign wins over the other words. A minus takes from a budget. A plus goes to a goal, to an account, or else to safe to spend, and never to a budget: "Food" in "+ 200 Jollibee Food" is only a word. Money onto a credit card takes off what is owed, as a card holds none.
   Goals and accounts are offered after a plus, and budgets only after a minus.
   A goal keeps it in its own account, unless another one is typed. With nothing named it goes into an account for spending, guessed or asked, and is safe to spend. "+ 500 Raffle Savings" goes to the Savings goal.
   The button for a new entry is called "the add button", never "the +". Days in Calendar show what was spent with a minus. Money that only moves, or is set aside, has no sign.
7. **Goal money is used by a transfer,** to an account or to another goal. Nothing is paid straight from a goal. Bills, installments, cards and repayments say which account pays them, so it is clear where to transfer to.
8. **"No budget" is now a budget called None.** It is always in the list, and a limit can be set on it. What was bought is only a word, so nothing is guessed from it: "- 500 Genshin" goes to None, and only "- 200 Jollibee Food" to Food.

## Round 13 (1 January 2027): a livelier Gama-chan, and real leather

1. **His size shows how he feels.** Slim he is thin, wrinkled and gloomy, round he is fat, shiny and full of energy. This takes the place of the old rule that he looks healthy in every size. It is funny, not sad, and in quiet mode he stays gentle.
2. **He has 33 animations in place of 17.** Each size has its own things to do by himself. He also answers a paid bill, a finished loan and a budget that is nearly used up, and being poked many times or held. All of his clips stay under about 35 MB.
3. **Made in Blender as well:** the leather, silver rim and clasp of safe to spend, the payday card with gold stitches, the gold coin, and a glass jar that fills up on the page of a goal. Every purse without a bank card of its own has real leather too. Lists, the calendar, buttons and small icons stay flat.
4. **The type of an account can be changed** in Edit. Money stays money and a card stays a card once there are entries, as those depend on it.
5. **A receipt that cannot be read** opens a simple page: Gama-chan says he could not read it, and there is one box to type in, as in the typing bar, with "+ Add another entry". The tabs for income, transfer and loan are not there.

## Round 14 (agreed 2 January 2027): typing step by step, a Gama-chan who notices, and the money factory

Everything but the Blender art is built first. Part 1 is numbers 1 to 6, and part 2 is the factory.

1. **None is called Random,** everywhere and for old entries too. This changes the name in round 12, number 8.
2. **A line starts with `-`, `+` or Transfer, and nothing else.** With nothing typed these three are offered first, then the usual entries. Lines without a sign, and words such as "paid", "lent" and "withdraw" as the first one, are no longer read. This takes the place of round 8, number 15.
3. **A hint over the bar says what is next.** After `-`: amount, what it is, budget (or Random), account. After `+`: amount, what it is, goal (or safe to spend), account. After Transfer: amount, from, to. The arrow saves as soon as the needed parts are there. When something is missing the bar stays as it is, and Gama-chan says what to add.
4. **No account picked:** the one usually used for that item, said back with Undo. Only when that is not known is it asked, in the bar.
5. **The screen with the tabs goes away,** and so does the button for the full form. A saved entry is still changed on a page of its own, without the tabs. Loans are added only in Plan. What is no typing mistake is still asked: a bill it may be, and not enough money.
6. **Gama-chan tells what he notices** in the records, by plain rules on the phone and with no AI model: yesterday, habits, budgets at 50%, 80% and over, goals, loans, bills that changed. Pay and bills that need attention come first. A tap on his bubble shows the next thing. He does not say the same thing two days in a row, does not joke about family, health or debt, and the eye hides amounts here too.
7. **Statistics** starts with one large chart, this month against last month. Below it: categories with their change and their entries after a tap, what is in Random, where money came from, and six months of money in and out.
8. **The money factory** is one page, "How your money flows", in place of both pages of Help. It opens from Plan and from Help. The welcome keeps its example picture.
9. **It is a little bigger than the screen.** The main parts show without dragging, and accounts that still do not fit are grouped.
10. **Each container shows the full balance,** split into Kept and Free. A belt goes from Free to safe to spend.
11. **Collectors** wait from the due date and take the coins only after "Mark as paid". What is left is offered to Savings on payday, never moved by itself.
12. **The simulation** plays one full month of the owner's own setup, always says that it is one, changes no records, and stops where money runs short.
13. **The factory has two halves** (drawing approved on 2 January 2027, `design/round-14-part-2.html`). Salary is at the top in the middle with the accounts below it. Left is "Set aside first": goals above, then bills, then installments and loans in one box with their own amounts, and the collectors at the left edge. Right is "Yours to spend": safe to spend, and below it a belt for each budget.
14. **Each budget has a scanner** that shows what is left. It turns amber from 80% used and red when it is over, always with the word "left" or "over". Coins still pass, because the app records spending and does not stop it. Random only counts, as it has no limit.
15. **Unused money** goes up a belt to the Savings jar if the owner says so on payday. If not, it stays in safe to spend.

## Working style

Sonnet 5.6 by default. Opus 5.6 for planning, everything about look and feel, the Blender mascot, and one review of everything before the build.
