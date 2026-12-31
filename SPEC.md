# Gama-chan version 1 spec

Private Android budget tracker. Kotlin, Jetpack Compose, Room, Android 10+ (API 29). No internet permission, no accounts, no AI models except a receipt text reader that works only on the phone. Agreed choices are in [DECISIONS.md](DECISIONS.md).

## 1. Money engine

A plain Kotlin module with no Android code, fully unit tested.

- Money is a `Long` in centavos. Never use decimals.
- Every transaction has two or more **postings** that add up to zero. A posting moves an amount on one ledger account.
- Ledger account kinds: cash, bank, e-wallet, credit card, person owes me, I owe person, income category, expense category, correction, opening balance.
- **Net worth** = everything owned minus everything owed.
- **Invariant, tested after every operation:** change in net worth = income - expenses +/- corrections + opening balances.
- Editing or deleting a transaction replaces or removes all of its postings together.
- A loan never goes below zero on any day. An edit or delete that would cause it is refused, with a message to fix the later payment first.

| Event | Effect |
|---|---|
| Expense from cash, bank or e-wallet | Account down, category up |
| Transfer | One account down, the other up; spending 0 |
| Transfer or cash-in fee | Separate expense |
| Card purchase | Card debt up, category up, on purchase date |
| Card payment | Bank down, card debt down; spending 0 |
| Card interest or fee | Card debt up, expense up |
| Installment purchase | Full debt and full expense today; the budget view spreads it monthly |
| Installment already running at setup | Card debt up by what is left, as an opening balance; not new spending. The months left count in the budget view. It is never also part of the card's own opening balance |
| Installment ended early (cancelled or paid off) | The owner marks the date; never guessed. No postings. All remaining shares are due on that date and count in that month's budget view. A refund is its own entry |
| Refund | Reduces the original category; returns to the account or lowers card debt |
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

**Payday:** 15th and last working day of the month by default; monthly, weekly and irregular also supported. In a month without that date, use its last day. Saturday or Sunday moves to the Friday before; holidays are not known. The user can edit any single payday. A payday counts only once the user confirms the money arrived. If it is due or late and not confirmed, the money must last until the payday after it.

**Safe to spend** =

- total of accounts marked "for spending"
- minus bills, family support and debt repayments that are overdue or due before next payday
- minus card debt from normal purchases, in full, right away
- minus installment shares overdue or due before next payday
- minus money set aside in goals, plus any goal amount planned before next payday
- minus a cushion (default P500)

Not counted: income not yet received, and money people owe me. Count each commitment once; a bill already charged to a card is only card debt, and planned repayments never take off more than is still owed, plus any planned interest.

Per day = safe to spend / days from today up to the day before payday. If negative, show "P___ short until the 15th", never a negative daily amount.

> 14,000 - 5,000 bills - 2,000 family - 1,500 card - 1,000 goals - 500 cushion = 4,000. Eight days left: 500 a day.

**Usual daily spending** = last 28 days of flexible spending, ending yesterday, leaving out the single highest day, divided by the days left (27, or fewer when there are under 28 days of records). Days with no spending count. Flexible means not a bill, family support, debt, installment or goal.

**"Lasts until"** = today + safe to spend / usual daily spending. Hidden until there are 14 days of records.

## 3. Screens

| Tab | Content, top to bottom |
|---|---|
| Home | Date and settings gear, frog and one line, safe to spend with per-day amount, "lasts until", next 3 dues, today's entries |
| Accounts | Net worth, then cash, bank, e-wallet, cards. Cards show amount due first, not credit left |
| Plan | Four sections, one shown at a time: Budgets, Upcoming, Goals, Loans |
| History | Search, filters, entries by day or as a month calendar; Statistics opens from here |

What Home and Plan hold: [design/home-and-plan.html](design/home-and-plan.html). How every screen looks and moves: section 5 and [design/new-look/Main.dc.html](design/new-look/Main.dc.html), which wins where the two differ. The amounts in both are made up.

**Home.** The frog's line talks about the day (spent today, what is due next) and never repeats the per-day amount.

- Tap safe to spend to see how it was worked out: money for spending, then each amount taken off, then the result. Lines that are zero are hidden. The lines always add up to the number.
- Short: "P2,000 short until Jan 15", with no per-day amount and no "lasts until".
- First 14 days: "Learning your usual pace: day 5 of 14" in place of "lasts until".
- The gear opens Settings: payday, cushion, jokes, lock and backup.

**Budgets** show what is left first, and say "over" in words as well as in brick.

**Upcoming** is split into Before payday, Payday and After payday (up to the day before the payday after). Before payday and After payday each show a total. A card payment is marked "already held back" and left out of the total, because safe to spend has already taken it off. A card with a due day shows its next payment by itself; one the owner added by hand for that card takes its place, so it never shows twice.

**Balance ahead.** Opens from Upcoming: a line of the money for spending from today to the day before the payday after next, from planned items and usual daily spending, with its lowest day marked. Always called a guess. Hidden until there are 14 days of records. Pay is guessed to be like the last confirmed one, and left out when that is not known. The cushion stays in the line. Both are said on the screen.

- First run asks only for account balances and payday. Everything else is offered later.
- No screen shows more than one mascot message.
- A plus or minus sign always accompanies colour for money in and out.

**Language.** English, on every screen and for Gama-chan, except his "Aray ko po!". His Taglish lines in section 4 show the tone; what he says now is in `mascot.xml`. Tagalog words typed in the log bar are still understood.

**Log anything bar.** Rules only, then always a card to confirm.

- Amounts: `250`, `1,250.50`, `P250`, `30k`, `1.5k`. "80 coffee" and "coffee 80" both work. "7-eleven 85" is 85.
- Dates: today, yesterday, kahapon, kanina, weekday names, "Sep 5".
- Actions: spent; salary/sweldo/received; transfer/lipat; paid/bayad; lent/pahiram; borrowed/umutang.
- Accounts match by the longest name first, so "MariBank Credit" never becomes "MariBank".
- Several entries: one per line or separated by `;`.
- Account not mentioned: suggest the one usually used for that item, otherwise require a choice. Never silently use the last one.
- Category guess: count words from past confirmed entries; fall back to a small starter list.
- Words it understood are highlighted while typing. Each can be tapped to make it plain text again.
- Usual entries: with the bar open and empty, up to 4 buttons for what is logged most often. A tap opens the filled confirm card. They are never shown on Home itself.
- After saving: "Saved. Undo" for a few seconds. Deleting still asks first.

**Receipt reader.** Take a photo; the text is read on the phone and fills in the entry form. Always confirmed before saving. The photo is not kept. Two possible totals or an unclear date are asked, never guessed.

**Split your pay.** After confirming pay: bills, family, savings, spending. Remembers the last split. The savings can be set aside for a goal.

**Weekly coin count.** Type the cash you hold. A difference becomes a visible correction. Offered quietly at most once a week.

**After missed days.** When the last entry is 4 or more days old: one screen to retype balances, then continue. No backfilling and no guilt. An expense typed later that a correction already counted can be taken out of it, with a switch that starts off.

**Statistics** counts an installment's monthly share, with fees and interest, as Budgets does. The calendar in History counts it in full on the day bought. Each says so.

## 4. Gama-chan

Original art: round dark green cloth pouch, ringed eyes, silver clasp mouth, small feet, blank stitched label. Flat anime style with bold outlines. He is made in Blender and shown as ready-made clips and still pictures, for each of the three sizes.

**Size** = safe to spend / (usual daily spending x days to payday). 100% or more: round. 50-99%: normal. Below 50%: slim. Normal shape for the first 14 days. At most one size step a day. Tap for the reason.

**Mood** is separate and reacts to logging and checking, never to being poor.

**Quiet mode:** if safe to spend stays below zero for two paydays, no jokes. Show a calm list: food, shelter, utilities, medicine, work transport.

| Moment | Example line |
|---|---|
| One Food, Shopping or Fun entry at least 3x the usual | "Aray ko poo! P2,400 sa Shopping. P310 a day pa rin tayo hanggang 15." |
| Comfortable | "Busog ako! P226 pa lang today. Kuryente na bukas." |
| In between, 50-99% | "Sakto lang tayo. P226 pa lang today." |
| Tight | "Dahan-dahan muna. P226 na today, kuryente na bukas." |
| Short | "Dahan-dahan muna. Unahin natin ang bills." |
| Bill due soon | "May 3 bills bago mag-Friday. Tingnan natin?" |
| Payday | "Sweldo Day! Hatiin na natin?" |
| Loan repaid or refund | "Kaeru! Bumalik ang P1,000." |
| Back after a gap | "Welcome back! I-type lang ang balances, tuloy tayo." |
| Entry logged | "Noted. P180 na lang sa Food budget." (the month's budget) |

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
- **Accounts** are small purses in deep colours: #2F7345, #2B5C8A, #8A3B46, #9A5420. Gold is decoration only.
- **Bottom bar.** The four tabs sit in a floating rounded rectangle, 16dp from the sides and the bottom, 70dp high, corners of 24dp. The highlight slides to the open tab.
- **The + button** sits in the middle of the bar, between Accounts and Plan: 60dp, solid main colour, corners of 21dp, 18dp above the bar with a ring in the page colour. Nothing else of the log bar shows while it is not in use. A tap glides the + to the left end of the log bar, just above the tabs, while the bar unfolds in about half a second, the keyboard opens and the tabs slide together. There the + is a soft ×, which closes it, as do back and a tap beside it. The bar holds the field, the camera and the arrow, which turns solid once there is something to check. On save everything glides back and the coin flies out of the +. The full form stays reachable from the open bar.
- **Rubber band.** The tab bar can be dragged a little and springs back. Moved by `(1 - 1 / (0.55 * drag / limit + 1)) * limit`, with a limit of 26dp sideways and 22dp up or down. The + goes along with it, and the open log bar follows at 30%. It starts after 6dp, so a tap still changes tabs and a drag never does.
- **Motion.** Cards rise in one after another, bars grow, amounts count up. On save a coin flies to the frog, then the number ticks down. Nothing waits for an animation, and with animations turned off on the phone there are none.
- **Icons** make one short move, under half a second, and only as the answer to a tap. None loops.
- **Widget and notifications** look as finished as the app, with Gama-chan in them. He moves where Android can play it smoothly; elsewhere a good still picture. Notifications show no amounts, and the widget none either.
- **Words.** The log bar shows no hint, only a name for screen readers. All other text stays as it is: the owner says when something should go.

Test phone: POCO F9 Pro (6.59 inch, 1156 x 2510, HyperOS 3 on Android 16). Keep the + and tabs in thumb reach. HyperOS may stop background work, so task 8 must test reminders with the app closed and after a restart, and explain the autostart setting if it is needed.

## 6. Safety

- Fingerprint or phone PIN lock, off until turned on. Asks at start and after 30 seconds away. If the phone has no screen lock, the app opens and says so.
- Hide-amounts button on Home. What is typed in a form stays visible.
- Blank preview in recent apps. On Android 10 to 12 this also blocks screenshots.
- Android automatic backup off.
- Backup: one file encrypted with a password, saved where the user chooses. Reminder when older than 7 days. Restore checks the file before replacing anything, and can turn the app lock on but never off. A forgotten password cannot be recovered; say so.
- Export CSV and JSON.
- Never ask for card numbers, PINs or CVVs.
- Quick-add widget shows no amounts.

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

Before task 1: Android Studio installed and its first-run setup finished.
