# Gama-chan version 1 spec

Private Android budget tracker. Kotlin, Jetpack Compose, Room, Android 10+ (API 29). No internet permission, no accounts, no AI models except a receipt text reader that works only on the phone. Agreed choices are in [DECISIONS.md](DECISIONS.md). Its round 8 has the details of what changed for 0.3.0.

## 1. Money engine

A plain Kotlin module with no Android code, fully unit tested.

- Money is a `Long` in centavos. Never use decimals.
- Every transaction has two or more **postings** that add up to zero. A posting moves an amount on one ledger account.
- Ledger account kinds: cash, bank, e-wallet, credit card, pay later, person owes me, I owe person, income category, expense category, correction, opening balance.
- **Net worth** = everything owned minus everything owed.
- **Invariant, tested after every operation:** change in net worth = income - expenses +/- corrections + opening balances.
- Editing or deleting a transaction replaces or removes all of its postings together.
- A loan never goes below zero on any day. An edit or delete that would cause it is refused, with a message to fix the later payment first.

| Event | Effect |
|---|---|
| Expense from cash, bank or e-wallet | Account down, category up |
| Transfer | One account down, the other up; spending 0 |
| Transfer or cash-in fee | Separate expense |
| Card or pay later purchase | Card debt up, category up, on purchase date |
| Card payment | Bank down, card debt down; spending 0 |
| Card interest or fee | Card debt up, expense up |
| Installment purchase | Full debt and full expense today; the budget view spreads it monthly |
| Installment already running at setup | Card or pay later debt up by what is left, as an opening balance; not new spending. The payments left count in the budget view. It is never also part of the account's own opening balance |
| Installment ended early (cancelled or paid off) | The owner marks the date; never guessed. No postings. All remaining shares are due on that date and count in that month's budget view. A refund is its own entry |
| Refund | Reduces the original category; returns to the account or lowers card debt. Said with the word "refund", never with a plus |
| Borrow | Cash up, "I owe" up; not income |
| Repay | Cash down, "I owe" down; any extra is an interest expense |
| Lend | Cash down, "owes me" up; not spending |
| Collect | Cash up, "owes me" down; not income |
| Give up on a loan | "Owes me" down, expense up |
| Card purchase for someone else | Card debt up, "owes me" up; not my spending |
| Balance correction | Visible, dated entry. Missing money is "untracked spending"; extra is "correction", not income |
| Opening balance | Not income or spending |
| Planned item | No postings until confirmed |

**Two views, always labelled.** Net worth uses the full installment. Budgets and Statistics use the monthly share. Odd centavos go to the last month.

## 2. Payday and safe to spend

**Payday:** any days of the month from 1 to 31, or the last working day; weekly and no fixed days also supported. 15th and last working day to start with. In a month without that date, use its last day. Saturday or Sunday moves to the Friday before; holidays are not known. The user can edit any single payday. A payday counts only once the user confirms the money arrived. If it is due or late and not confirmed, the money must last until the payday after it.

**Safe to spend** =

- total of accounts marked "for spending"
- minus bills, family support and debt repayments that are overdue or due before next payday
- minus card debt from normal purchases, in full, right away
- minus installment shares overdue or due before next payday
- minus money set aside in goals, plus any goal amount whose payday has been confirmed and is not yet set aside or skipped
- minus a cushion (default P500)

Not counted: income not yet received, and money people owe me. Count each commitment once; a bill already charged to a card is only card debt, and planned repayments never take off more than is still owed, plus any planned interest.

Per day = safe to spend / days from today up to the day before payday. It is never below zero: with too little for what is due it is P0, with how much to get ready before payday. The cushion goes first.

> 14,000 - 5,000 bills - 2,000 family - 1,500 card - 1,000 goals - 500 cushion = 4,000. Eight days left: 500 a day.

**Usual daily spending** = last 28 days of flexible spending, ending yesterday, leaving out the single highest day, divided by the days left (27, or fewer when there are under 28 days of records). Days with no spending count. Flexible means not a bill, family support, debt, installment or goal.

**"Lasts until"** = today + safe to spend / usual daily spending. Hidden until there are 14 days of records.

## 3. Screens

| Tab | Content, top to bottom |
|---|---|
| Home | Date and settings gear, frog and one line, safe to spend with per-day amount, "lasts until", next 3 payments due (goals not among them) and, from the day before payday, the salary to split, today's entries |
| Accounts | Net worth, with "+ I lent" crossed out beside it: a tap adds what others owe, and another takes it out. Then cash, bank, e-wallet, cards, pay later. Cards show amount due first, not credit left. A tap opens the account's own page |
| Plan | Four sections, one shown at a time: Bills, Goals, Loans, and apart from them Budgets |
| Calendar | Two views. Calendar: what happened and what is ahead, by day. Transactions: search, filters, entries by day; Statistics opens from here |

What Home and Plan hold: [design/home-and-plan.html](design/home-and-plan.html). How every screen looks and moves: section 5 and [design/new-look/Main.dc.html](design/new-look/Main.dc.html), which wins where the two differ. The amounts in both are made up.

**Home.** The frog's line talks about the day (spent today, what is due next) and never repeats the per-day amount.

- Tap safe to spend to see how it was worked out: money for spending, then each amount taken off, then the result. Lines that are zero are hidden. The lines always add up to the number.
- Too little for what is due: P0 and "Get P2,000 ready before Jan 15", with no per-day amount and no "lasts until". What is due is listed under it.
- First 14 days: "Learning your usual pace: day 5 of 14" in place of "lasts until".
- The gear opens Settings: payday, cushion, categories, sounds, jokes, shaking, setting up again, lock and backup, and Gama-chan's ID card with the totals of all that was recorded.
- Starting balances are never listed in Today or History, only as the last line on the account's or person's own page.

**Budgets** are each for a month, for a payday period, which runs from one payday to the day before the next, by date, or for certain days, after which they are gone. One can be set at any time and for any amount. When all of them come to more than safe to spend, a line says by how much. A card for each period, with its own total. Nothing carries over. They show what is left first, and say "over" in words as well as in brick.

**The Calendar tab** has a month on top: bills, card and pay later payments, repayments and goals as dots, and the closest payday in gold. A tapped day lists what is due then. Under it Before payday, Payday, After payday (up to the day before the payday after) and Later. A total is always the sum of all that is listed under it, cards included; After payday says how much of it is already set aside. A card or pay later account with a due day shows its payment by itself, once.

**Bills** repeat once, every payday, every month or every year. A saved weekly one keeps working. A bill can have a number of payments and stops after the last. One whose amount changes is an estimate until the real amount is typed for that date.

**Already paid.** For a bill, or an installment by debit card or in person, that was paid in advance and not from what the app knows of. It closes the closest due date, also with nothing in the account: a switch while adding a bill, and a button on its sheet. Nothing leaves an account and nothing counts as spending. Calendar shows it as paid, its reminders stop, and "Not paid yet" takes it back. Skip is for a date with nothing to pay.

**Spending more than safe to spend.** Such an expense is not saved until the records are right again: the app asks what is left in the account after buying it, or what is owed on a card, and saves both together. The box starts empty, one Undo takes both back, and closing saves nothing and keeps what was typed. Bills, installments, goals and accounts that are not for spending never ask for it. Over a locked phone the widget hands this on to the app.

**Goals** have an amount for each payday, worked out from what is needed and by when, both optional. What was missed is spread over the paydays to come. A goal starts on one of the coming paydays, picked from a list; without a payday, that is set first. The list shows the mark of its bank, what is saved, what is to go, and "0 of 18 paydays". Each has an account it is kept in. New owners start with one called Savings, without an end. Its money is used by transferring it, like between accounts: to an account, where it is no longer saved, or to another goal. When that goal is kept in another account, the transfer between the two accounts is recorded too.

**Random** is always in Budgets, for all that is bought in no other budget. It has no limit until the owner sets one. What has no budget typed goes there, as in `- 500 Genshin`, and "Random" can be typed too. Bills, installments, loans and corrected balances are not in it.

**Who pays.** Every bill, installment, card and planned repayment says which account pays it, so the owner knows where to transfer money to. Nothing is paid from a goal: its money goes to that account first.

**Sheets.** A tapped bill, goal, person or installment opens a sheet from below: the amount, its progress, the latest movements, one main button and a few icons with a word under each. The amount, account and day can be tapped to change, for this one time. Edit always changes the thing itself, never the payment.

**Confirming pay** is one sheet: the amount and day, the account the salary goes into (set once with the payday), what was unused and goes to Savings, each bill, installment and open goal with its amount filled in, what cards and loans need, and what is safe to spend after it. It then lists the transfers: what goes to each account, and what for. One Save records the pay and every transfer. A transfer not made yet is switched off, and what it was for stays not ready. Fees are not asked here; they are filled in on the transfer itself.

A bill, an installment or a goal cannot be saved without an account. One that lost its account, or is from before this, is named on Home with a button to pick one.

**Ready.** A bill, installment or loan payment is marked ready by the owner once its money is in its account and not kept for something else. Spending what is kept is warned of first. The sheet for it shows the account and asks only where the money comes from.

**Installments** are listed under Loans, and are paid by credit card, debit card, pay later or in person. Only in person can be paid from cash. Anything bought with a card or pay later asks "How many payments?", with 1 picked on a card and none on pay later. More than 1 asks what is paid each month and shows the total and the fees.

**An account's page** has its card, what came in and went out this month, Transfer or Pay, Fix balance, Edit, and its entries. Transfer from there is only that: it comes from this account, and asks neither the kind of entry nor where from. One without entries can be deleted, one with entries closed. Its type can be changed in Edit: cash, bank and e-wallet into each other, credit card and pay later into each other, and into any type while nothing is recorded with it.

**Categories** can be hidden or deleted. When one that is used is deleted, the owner chooses where its records go: Random or another category.

**Widget.** Only Gama-chan, in one box of the home screen, or larger. A tap on him opens a typing bar over the home screen. It saves without unlocking. With the app lock on, the bar offers names and shows no balance, budget, bill or older entry.

**Balance ahead.** Opens from Calendar: a line of the money for spending from today to the day before the payday after next, from planned items and usual daily spending, with its lowest day marked. Always called a guess. Hidden until there are 14 days of records. Pay is guessed to be like the last confirmed one, and left out when that is not known. The cushion stays in the line. Both are said on the screen.

- First run asks for nothing. Gama-chan says who he is, tells how the app handles money with a picture that fills in bit by bit, shows the widget and the reminders, and points to Help. The app then opens with nothing in it. Home offers the steps for setting up until the owner hides them, and everything to record asks for a first account. The salary goes into the first account with money, and Savings into the first that is not for spending.
- Help, in Settings, has two pages. "How to set up Gama-chan" has 13 steps in order: each says first what to tap, then what it is for, what to do, what to remember, and a tip for the owner's money. It opens at the step that was open last. "Where your money goes" is the picture of how money goes through the app, with what each part means under it.
- No screen shows more than one mascot message. On Home, a tap on his bubble shows the next thing he noticed, with dots for how many there are. They come from plain rules over the records: budgets at 50%, 80% and over, yesterday, habits, goals, loans, bills that changed. Pay and bills that need attention come first, and the same thing is not said two days in a row. No jokes about family, health or debt.
- A plus or minus sign always accompanies colour for money in and out.

**Language.** English, on every screen and for Gama-chan, except his "Aray ko po!". His Taglish lines in section 4 show the tone; what he says now is in `mascot.xml`. Tagalog words typed in the log bar are still understood.

**Log anything bar.** Rules only. A clear line is saved at once; what is missing is asked in the bar, which stays open with the text. Only a possible bill, overspending and several entries open a card. A hint over the text says what comes next and which part it is, as in "2 of 4". An entry is sign, amount, what it was, budget, account, such as `- 200 Jollibee Food Cash`. Budgets and accounts are offered while they are typed, and after a `+` only goals and accounts.

- A line starts with `-`, `+` or `Transfer`. Anything else is not read, and the bar says so.
- Amounts: `250`, `1,250.50`, `P250`, `30k`, `1.5k`. A number right after the start is the amount, so "- 85 7-eleven" is 85.
- Dates: today, yesterday, kahapon, kanina, weekday names, "Sep 5".
- Signs: `+` is money in and `−` money out. The sign wins over the other words.
- `+` goes to the goal that is named, set aside in the account it is kept in, or only to an account. A budget is only spent from, so its name after a `+` is a plain word. With none of them it goes into an account for spending, which is guessed or asked, and raises safe to spend. On a credit card it lowers what is owed.
- A refund is `+ 200 Jollibee refund`, and goes back into its budget. Withdrawing, cashing in and paying a card are all `Transfer`. Loans are added in Plan: a line that starts with "lent" or "borrowed" offers New loan.
- Accounts match by the longest name first, so "MariBank Credit" never becomes "MariBank".
- Several entries: one per line or separated by `;`.
- Account not mentioned: the one usually used for that item, said back "as usual" with Undo. When that is not known it is asked in the bar. Never silently the last one. A new bill opens with the last used account picked, in plain sight.
- The category and budget of something bought are never guessed: what was bought is only a word, and without one it is in Random. Past entries and a small starter list only decide which is offered first, and the kind of money that comes in.
- Words it understood are highlighted while typing. Each can be tapped to make it plain text again.
- With the bar open and empty, the three starts come first, then up to 4 usual entries. A tap on one types its whole line. They are never shown on Home itself.
- After saving: what was saved and where, with Undo, for a few seconds. It can be swiped away. Deleting still asks first.

**Receipt reader.** Take a photo; the text is read on the phone and fills in the entry form. Always confirmed before saving. The photo is not kept. Two possible totals or an unclear date are asked, never guessed.

**Weekly coin count.** Type the cash you hold. A difference becomes a visible correction. Offered quietly at most once a week.

**After missed days.** When the last entry is 4 or more days old: one screen to retype balances, then continue. No backfilling and no guilt. An expense typed later that a correction already counted can be taken out of it, with a switch that starts off.

**Statistics** starts with one line of what was spent up to each day, against the month before, and a finger slides along it. Below it: categories with their change from the month before up to the same day, what is in Random, where money came from, and six months of money in beside money out. A month that records do not cover from its first day is not compared with. It counts an installment's monthly share, with fees and interest, as Budgets does. The calendar counts it in full on the day bought. Each says so.

## 4. Gama-chan

Original art: round dark green cloth pouch, ringed eyes, silver clasp mouth, small feet, blank stitched label. Flat anime style with bold outlines. He is made in Blender and shown as ready-made clips and still pictures, for each of the three sizes. His size shows how he feels: slim he is wrinkled and gloomy in a funny way, normal he is calm and curious, round he is full of coins and energy. He is never really sick.

**By himself** he does small things while nothing happens, each size its own, and falls asleep after a few of them. He watches when the add button is opened, gets dizzy from many pokes, can be squeezed, wakes up early in the morning and is drowsy late at night.

**Size** = safe to spend / (usual daily spending x days to payday). 100% or more: round. 50-99%: normal. Below 50%: slim. Normal shape for the first 14 days. At most one size step a day. Tap for the reason.

**Mood** is separate and reacts to logging and checking, never to being poor.

**Quiet mode:** if safe to spend stays below zero for two paydays, no jokes, and he is calm and gentle in every size. Show a calm list: food, shelter, utilities, medicine, work transport.

| Moment | Example line |
|---|---|
| One Food, Shopping or Fun entry at least 3x the usual | "Aray ko poo! P2,400 sa Shopping. P310 a day pa rin tayo hanggang 15." |
| Comfortable | "Busog ako! P226 pa lang today. Kuryente na bukas." |
| In between, 50-99% | "Sakto lang tayo. P226 pa lang today." |
| Tight | "Dahan-dahan muna. P226 na today, kuryente na bukas." |
| Money to get ready | "Bills come first for now. Payday is Jan 15." |
| Bill due soon | "May 3 bills bago mag-Friday. Tingnan natin?" |
| Payday | "Sweldo Day! Hatiin na natin?" |
| Loan repaid or refund | "Kaeru! Bumalik ang P1,000." |
| Back after a gap | "Welcome back! I-type lang ang balances, tuloy tayo." |
| Entry logged | "Noted. P180 na lang sa Food budget." (the budget of its period) |

"Aray ko poo!" is said only for that one moment, always with the amount and what is left per day. Never when he is poked, for Family, Health, Bills or debt, or in quiet mode. Jokes can be muted.

## 5. Look

Simple, rounded and calm, with motion that explains what changed. The drawing in [design/new-look/Main.dc.html](design/new-look/Main.dc.html) is the reference, and the app matches it exactly, down to the spaces: read its styles and markup as text, since the file does not open by itself in a browser.

| | Light | Dark |
|---|---|---|
| Page | #EAF0EA | #0A120F |
| Card | #FFFFFF, soft shadow | #15201B, thin outline |
| Text, softer text | #10201A, #52625A | #E8F0EB, #A9B9B0 |
| Main colour, text on it | #0B5C43, #FFFFFF | #6FCF9B, #00301F |
| Safe to spend card | #0B5C43 | #0E4C39 |
| Tint, line | #D3EADB, #E3EAE4 | #1D3B2E, #24332C |
| Over budget, overdue | #A93A29 | #FFB4A5 |

- **Shape.** Content sits on floating cards with corners of 26dp. Safe to spend is Gama-chan's pouch, with a silver frame and two clasp balls. A tap parts the balls and opens the sum.
- **Letters.** Figtree, with digits of equal width. It has no peso sign, so the phone's own font draws that one. Text at least 12sp, touch targets at least 48dp. Money is written with the peso sign, as "₱1,250", and "−₱80" going out. Centavos show only when there are any.
- **Category colours,** on a pale tile of the same colour: Food #E08A2E, Transport #3B82C4, Bills #7C62C9, Home #8E7454, Family #D8607F, Health #2AA198, Shopping #C2569E, Fun #C99A12. Never the only sign of what something is.
- **Accounts** are small purses in a deep version of their bank's own colour, with the bank's second colour as the stitching. Cash is leather brown. A bank that is not known gets one of #2F7345, #2B5C8A, #8A3B46, #9A5420. White text on them has a contrast of at least 4.5 to 1. Gold is decoration only, and marks the payday in the calendar. Five banks have their card made in Blender instead, stacked, as a purse and on the account's page: see [art/cards/README.md](art/cards/README.md).
- **Bottom bar.** The four tabs sit in a floating rounded rectangle, 16dp from the sides and the bottom, 70dp high, corners of 24dp. The highlight slides to the open tab.
- **The + button** sits in the middle of the bar, between Accounts and Plan: 60dp, solid main colour, corners of 21dp, 18dp above the bar with a ring in the page colour. Nothing else of the log bar shows while it is not in use. A tap glides the + to the left end of the log bar, just above the tabs, while the bar unfolds in about half a second, the keyboard opens and the tabs slide together. There the + is a soft ×, which closes it, as do back and a tap beside it. The bar holds the field, the camera and the arrow, which turns solid once there is something to check. On save everything glides back and the coin flies out of the +. The full form stays reachable from the open bar.
- **Rubber band.** The tab bar can be dragged a little and springs back. Moved by `(1 - 1 / (0.55 * drag / limit + 1)) * limit`, with a limit of 26dp sideways and 22dp up or down. The + goes along with it, and the open log bar follows at 30%. It starts after 6dp, so a tap still changes tabs and a drag never does.
- **Motion.** Cards rise in one after another, bars grow, amounts count up. On save a coin flies to the frog, then the number ticks down. Nothing waits for an animation, and with animations turned off on the phone there are none.
- **Icons** make one short move, under half a second, and only as the answer to a tap. None loops.
- **Sounds.** Every button has one, by what it does, leaning to the side where it is on the screen. The most frequent are the quietest. Typing and scrolling are silent. Settings turns the sounds of icons and the sounds of buttons on and off apart.
- **Widget and notifications** look as finished as the app, with Gama-chan in them. He moves where Android can play it smoothly; elsewhere a good still picture. Notifications show no amounts, and the widget none either.
- **Words.** The log bar shows no hint, only a name for screen readers. All other text stays as it is: the owner says when something should go.

Test phone: POCO F9 Pro (6.59 inch, 1156 x 2510, HyperOS 3 on Android 16). Keep the + and tabs in thumb reach. HyperOS may stop background work, so task 8 must test reminders with the app closed and after a restart, and explain the autostart setting if it is needed.

## 6. Safety

- Fingerprint or phone PIN lock, off until turned on. Asks at start and after 30 seconds away. A locked app shows only its name, with Gama-chan as the first "a", and a fingerprint icon; the phone asks after a tap on it. If the phone has no screen lock, the app opens and says so.
- Hide-amounts button on Home. What is typed in a form stays visible.
- Blank preview in recent apps. On Android 10 to 12 this also blocks screenshots.
- Android automatic backup off.
- Backup: one file encrypted with a password, saved where the user chooses. An eye in each password box shows what was typed. Reminder when older than 7 days. Restore checks the file before replacing anything, and can turn the app lock on but never off. A forgotten password cannot be recovered; say so.
- Export CSV and JSON.
- Never ask for card numbers, PINs or CVVs.
- The widget shows no amounts. Over a locked app its typing bar shows none but the one being typed.

## 7. Tasks

One fresh session and one commit each. Read only the sections listed. Every task ends with passing tests.

| # | Task | Sections | Model |
|---|---|---|---|
| 1 | Project setup, theme, four empty tabs | 3, 5 | Sonnet |
| 2 | Money engine with tests for every row in section 1 | 1 | Sonnet |
| 3 | Payday, safe to spend, usual spending, with tests | 1, 2 | Sonnet |
| 4 | **Review of tasks 2 and 3** | 1, 2 | **Opus** |
| 5 | Room database and first-run setup | 1, 3 | Sonnet |
| 6 | Accounts, entry form, History | 1, 3 | Sonnet |
| 7 | Log anything bar, confirm card, category guess | 3 | Sonnet |
| 7b | Log bar extras: highlighted words, usual entries, Undo, more words | 3 | Sonnet |
| 8 | Bills, paydays, reminders, splitting pay | 2, 3 | Sonnet |
| L | New look on the screens built so far, with the floating bar and motion | 3, 5 | **Opus** |
| 9 | Cards and installments | 1, 2, 3 | Sonnet |
| 10 | Loans, both ways | 1, 2, 3 | Sonnet |
| 11 | Budgets, goals, Home | 2, 3, 5 | **Opus** |
| M | Mascot and all his animations, made in Blender. Runs alongside the other tasks, finished before 12 | 4, 5 | **Opus** |
| 12 | Mascot in the app: his art, sizes and lines | 4, 5 | **Opus** |
| 13 | Statistics, month calendar, balance ahead, coin count, return after a gap | 1, 2, 3 | Sonnet |
| 14 | Lock, hidden amounts, backup, export, widget | 6 | Sonnet |
| 15 | Receipt reader | 3, 6 | Sonnet |
| R | **The one build and all tests, then review and polish of everything,** features and looks, seen on the emulator: the + button, widget and notifications too | all | **Opus** |
| 16 | Install on phone, fix what real use shows | all | Sonnet |
| Z | Push to `main` and put the APK on GitHub. Always the very last step | all | **Opus** |

The tasks of round 8, for 0.3.0, are in [notes/round-8-build.md](notes/round-8-build.md).

Before task 1: Android Studio installed and its first-run setup finished.
