# Gama-chan handoff

Everything discussed so far, in one file, as of 30 December 2026. It is written for a new Claude session on another computer.

## Start here (for Claude)

**The project.** Gama-chan is a budget tracker for Android, for the owner's own phone. It starts from the features of Tarsi, a Philippine budget app by Bryl Lim, without its AI and cloud parts, then adds its own ideas. The mascot is a frog wallet inspired by Naruto's Gama-chan, who talks to the user. The look is professional and green. Everything stays on the phone.

**Where things stand.**

- Research, two rounds of questions, the decisions and the version 1 spec are done.
- **Task 1 is done** (30 December 2026): project setup, theme and four empty tabs. The next step is task 2, the money engine, in Part 2, section 7.
- Work moved to a second computer because the first one could not install Android Studio. Task 1 was built there.
- The documents are also at https://github.com/supertaku/Gama-chan on `main`: `DECISIONS.md`, `SPEC.md`, `research/findings.md`, `research/expert-review.md`. The repo was public when this was written.

**What to do first.**

1. Confirm with the owner that this is still the plan. Do not redo the research or repeat the questions.
2. Clone the repo, or work from this file alone. Both hold the same decisions.
3. Check that you can build (see "Build and test" below). Ask before installing or downloading tools. Approval given on another computer does not carry over.
4. Set the commit identity for this repo only: name `supertaku`, email `202580136+supertaku@users.noreply.github.com`.
5. Start the next task.

## Build and test

Run from the repo folder, in PowerShell:

```powershell
.\gradlew.bat testDebugUnitTest assembleDebug
```

- Needs JDK 17 or newer and Android platform 37.0. If Java is not found, point `JAVA_HOME` at the `jbr` folder inside Android Studio.
- A fresh clone has no `local.properties`. Android Studio creates it, or write `sdk.dir=` followed by the Android SDK folder.
- Tests run on the computer (Robolectric), so no phone or emulator is needed for them.
- The app file is `app/build/outputs/apk/debug/app-debug.apk`.
- Compose stays at BOM 2026.09.00: newer versions need Android platform 37.1.
- Package name: `com.supertaku.gamachan`. Changing it after real use would make Android treat it as a new app with no data.

Task 1 was checked on an Android 14 emulator set to the POCO's screen size. It has not yet run on the POCO phone itself.

**How the owner likes to work.**

- Token efficient. Use **Sonnet 5.6** by default and **Opus 5.6** only when really needed, which here means task 4, the money engine review.
- One task per fresh session, one commit per task. Read only the spec sections that task lists.
- Simple language, short replies, no finance or coding jargon without an explanation.
- The questions followed the "grilling" skill from https://github.com/mattpocock/skills: numbered questions in rounds, each with a recommended answer, waiting for the reply before acting. Use the same style if a new decision comes up.
- Push only to `supertaku/Gama-chan`, signed in as `supertaku`.

**Do not.**

- Do not add internet permission, cloud features, ads, tracking or AI models.
- Do not copy art, text or exact screens from Tarsi, Zero or Naruto. Draw an original frog pouch. The name must change if the app is ever published.
- Do not commit reference screenshots. The repo ignores `research/reference/`.
- Do not copy code from Cashew or Ivy Wallet. Their GPLv3 licence would then apply to this app.

**If parts of this file disagree,** follow Part 1 (decisions), then Part 2 (spec). Parts 3 and 4 are background.

## Agreed in chat, not repeated in the parts below

**Simple replacements for Tarsi's AI features**

| Tarsi's AI | Ours |
|---|---|
| Chat logging | Type "lunch 250 gcash"; fixed rules fill in a card to confirm |
| Voice | The keyboard's own mic, typing into the same box |
| Auto-category | Counts words in past entries: "Jollibee" becomes Food |
| Coach and insights | Pre-written lines triggered by the user's real numbers |
| Asking questions | Ready-made buttons, such as "Food last month?" |
| Receipt scan | Attach a photo (later). The on-phone text reader is undecided |
| Statement import | CSV import, later. Version 1 only exports |

**Ideas kept for later**

- Sleep-on-it list: park a want for three days and see its cost in days of safe-to-spend.
- Bill alert: "Meralco is P600 above your usual."
- Reading GCash and bank notifications on the phone, optional and off by default.
- Polite message templates for collecting utang; the user sends them.
- Can be done in version 1 as a small touch: the "Kaeru!" line when a loan is repaid or a refund arrives. "Kaeru" means both frog and return.

**Defaults Claude filled in.** They were shown to the owner, who asked for one change (the "Aray ko poo!" rule) and did not object to these, but did not confirm each one either:

- Card purchases lower safe to spend right away. Installments only do so when a payment is due before next payday.
- P500 is always held back as a cushion. Adjustable.
- Money people owe does not count until it is paid.
- If no account is mentioned, suggest the usual one for that item or ask.
- One quick-add widget in version 1, showing no amounts.

**Still open**

- Receipt text reader: decide after version 1.
- Repo visibility: Claude recommended private.

## Reference pictures

The saved screenshots stayed on the first computer. If they are needed for private reference:

- Tarsi: https://www.tarsi.cloud/ and https://www.tarsi.cloud/features
- Zero: https://zero-app-nine.vercel.app/
- Gama-chan, full state: https://naruto.fandom.com/wiki/Gama-chan
- Gama-chan, empty state: image search "naruto gama-chan empty wallet"; he hangs limp from two fingers

Parts 2 to 4 describe the layouts and the wallet in words, so the pictures are optional.

---

# Part 1: Decisions

Short record of what is agreed. Background: Part 3 and Part 4.

### Round 1 (agreed 30 December 2026)

1. **Audience:** private app for the owner's phone. The frog pouch is our own original drawing. A public release would need a new name.
2. **Build order:** small correct core first, used for two paydays, then "later" features one at a time. Not a full Tarsi copy up front.
3. **Main number:** Home leads with *safe to spend until payday*, not net worth.
4. **Local:** no internet permission, Android automatic backup off, owner-saved locked backup file.
5. **No AI models.** Word-counting for category guesses is allowed. The receipt text reader (ML Kit) is undecided.
6. **Stack:** Kotlin with Jetpack Compose, Android only.
7. **Must support:** paydays on the 15th and 30th, credit cards, installments, utang, paluwagan and family support.
8. **Colour:** deep pine #0B5C43 on warm paper #F6F8F5, silver clasp details.

#### Version 1

- Log expense, income, transfer; one-line typed entry with a confirm card
- Accounts: cash, bank, e-wallet, credit card
- About 8 budgets
- Bills, paydays, reminders
- Credit cards, installments, utang both ways
- Savings goals
- One statistics screen
- App lock, hidden amounts, backup, CSV/JSON export

#### Later

Photos, subcategories, tags, bill splitting, long forecast, "can I afford it?", streaks, outfits, recap, typed-in investments, more widgets, statements.

#### Removed

Live prices, multiple currencies, multiple profiles, tax/invoice/warranty/shopping tools, Coach lessons, separate notes, automatic savings interest, all cloud features.

### Round 2 (agreed 30 December 2026)

1. **Frog size** shows whether money lasts until payday, not the balance. Never sick or starving; tap for the reason.
2. **Voice:** short, warm Taglish, mutable. No jokes about debt, padala or medical costs. "Aray ko poo!" is said only when one Food, Shopping or Fun entry is at least 3x the usual, never when he is poked.
3. **Installments:** monthly share in the budget, full unpaid amount under debt.
4. **Periods:** budgets reset monthly; safe to spend runs payday to payday. Weekend payday moves to the Friday before.
5. **Tabs:** Home, Accounts, Plan, History, with a "Log anything" bar on all of them.
6. **Categories:** Food, Transport, Bills, Home, Family, Health, Shopping, Fun. Editable.
7. **Missed days:** retype balances; the difference becomes "untracked spending".
8. **Extra ideas in version 1:** Sweldo Day, "Lasts until", weekly coin count.
9. **Android 10 and newer.** Test phone: POCO F9 Pro, HyperOS 3 on Android 16, 6.59 inch, 1156 x 2510.

### Working style

Sonnet 5.6 by default. Opus 5.6 only for the money engine design and its review.

---

# Part 2: Version 1 spec

Private Android budget tracker. Kotlin, Jetpack Compose, Room, Android 10+ (API 29). No internet permission, no accounts, no AI models. Agreed choices are in Part 1.

### 1. Money engine

A plain Kotlin module with no Android code, fully unit tested.

- Money is a `Long` in centavos. Never use decimals.
- Every transaction has two or more **postings** that add up to zero. A posting moves an amount on one ledger account.
- Ledger account kinds: cash, bank, e-wallet, credit card, person owes me, I owe person, paluwagan, income category, expense category, correction, opening balance.
- **Net worth** = everything owned minus everything owed.
- **Invariant, tested after every operation:** change in net worth = income - expenses +/- corrections + opening balances.
- Editing or deleting a transaction replaces or removes all of its postings together.

| Event | Effect |
|---|---|
| Expense from cash, bank or e-wallet | Account down, category up |
| Transfer | One account down, the other up; spending 0 |
| Transfer or cash-in fee | Separate expense |
| Card purchase | Card debt up, category up, on purchase date |
| Card payment | Bank down, card debt down; spending 0 |
| Card interest or fee | Card debt up, expense up |
| Installment purchase | Full debt and full expense today; the budget view spreads it monthly |
| Refund | Reduces the original category; returns to the account or lowers card debt |
| Borrow | Cash up, "I owe" up; not income |
| Repay | Cash down, "I owe" down; any extra is an interest expense |
| Lend | Cash down, "owes me" up; not spending |
| Collect | Cash up, "owes me" down; not income |
| Give up on a loan | "Owes me" down, expense up |
| Card purchase for someone else | Card debt up, "owes me" up; not my spending |
| Paluwagan contribution or payout | Moves the paluwagan account only; it may go negative (I owe the group) |
| Balance correction | Visible, dated entry. Missing money is "untracked spending"; extra is "correction", not income |
| Opening balance | Not income or spending |
| Planned item | No postings until confirmed |

**Two views, always labelled.** Net worth uses the full installment. Budgets and Statistics use the monthly share. Odd centavos go to the last month.

### 2. Payday and safe to spend

**Payday:** 15th and 30th by default; monthly, weekly and irregular also supported. In a month without that date, use its last day. Saturday or Sunday moves to the Friday before. The user can edit any single payday. A payday counts only once the user confirms the money arrived.

**Safe to spend** =

- total of accounts marked "for spending"
- minus bills, family support, debt repayments and paluwagan contributions that are overdue or due before next payday
- minus card debt from normal purchases, in full, right away
- minus installment shares overdue or due before next payday
- minus money set aside in goals, plus any goal amount planned before next payday
- minus a cushion (default P500)

Not counted: income not yet received, and money people owe me. Count each commitment once; a bill already charged to a card is only card debt.

Per day = safe to spend / days from today up to the day before payday. If negative, show "P___ short until the 15th", never a negative daily amount.

> 14,000 - 5,000 bills - 2,000 family - 1,500 card - 1,000 goals - 500 cushion = 4,000. Eight days left: 500 a day.

**Usual daily spending** = last 28 days of flexible spending, leaving out the single highest day, divided by the days left (27, or fewer when there are under 28 days of records). Days with no spending count. Flexible means not a bill, family support, debt, installment or goal.

**"Lasts until"** = today + safe to spend / usual daily spending. Hidden until there are 14 days of records.

### 3. Screens

| Tab | Content, top to bottom |
|---|---|
| Home | Frog and one line, safe to spend with per-day amount, "lasts until", next 3 dues, today's entries |
| Accounts | Net worth, then cash, bank, e-wallet, cards. Cards show amount due first, not credit left |
| Plan | Budgets, Upcoming, Goals, Utang |
| History | Search, filters, entries by day; Statistics opens from here |

- First run asks only for account balances and payday. Everything else is offered later.
- No screen shows more than one mascot message.
- A plus or minus sign always accompanies colour for money in and out.

**Log anything bar.** Rules only, then always a card to confirm.

- Amounts: `250`, `1,250.50`, `P250`, `30k`, `1.5k`. "80 coffee" and "coffee 80" both work. "7-eleven 85" is 85.
- Dates: today, yesterday, kahapon, kanina, weekday names, "Sep 5".
- Actions: spent; salary/sweldo/received; transfer/lipat; paid/bayad; lent/pahiram; borrowed/umutang.
- Accounts match by the longest name first, so "MariBank Credit" never becomes "MariBank".
- Several entries: one per line or separated by `;`.
- Account not mentioned: suggest the one usually used for that item, otherwise require a choice. Never silently use the last one.
- Category guess: count words from past confirmed entries; fall back to a small starter list.

**Sweldo Day.** After confirming pay: bills, family, savings, spending. Remembers the last split.

**Weekly coin count.** Type the cash you hold. A difference becomes a visible correction.

**After missed days.** One screen to retype balances, then continue. No backfilling and no guilt.

### 4. Gama-chan

Original art: round dark green cloth pouch, ringed eyes, silver clasp mouth, small feet, blank stitched label. Drawn in code so his size can change smoothly.

**Size** = safe to spend / (usual daily spending x days to payday). 100% or more: round. 50-99%: normal. Below 50%: slim. Normal shape for the first 14 days. At most one size step a day. Tap for the reason.

**Mood** is separate and reacts to logging and checking, never to being poor.

**Quiet mode:** if safe to spend stays below zero for two paydays, no jokes. Show a calm list: food, shelter, utilities, medicine, work transport.

| Moment | Example line |
|---|---|
| One Food, Shopping or Fun entry at least 3x the usual | "Aray ko poo! P2,400 sa Shopping. P310 a day pa rin tayo hanggang 15." |
| Comfortable | "Busog ako! P500 a day tayo hanggang 15." |
| Tight | "Dahan-dahan muna. P120 a day hanggang 15." |
| Bill due soon | "May 3 bills bago mag-Friday. Tingnan natin?" |
| Payday | "Sweldo Day! Hatiin na natin?" |
| Loan repaid or refund | "Kaeru! Bumalik ang P1,000." |
| Back after a gap | "Welcome back! I-type lang ang balances, tuloy tayo." |
| Entry logged | "Noted. P180 na lang sa Food budget today." |

"Aray ko poo!" is said only for that one moment, always with the amount and what is left per day. Never when he is poked, for Family, Health, Bills or debt, or in quiet mode. Jokes can be muted.

### 5. Look

Pine #0B5C43, paper #F6F8F5, frog green #2F8449, brick #B3402E for over budget, silver clasp. Dark mode: #6FCF9B on #0E1512. Gold is decoration only. Large plain numbers, few cards, text at least 12sp, touch targets at least 48dp.

Test phone: POCO F9 Pro (6.59 inch, 1156 x 2510, HyperOS 3 on Android 16). Keep the log bar and tabs in thumb reach. HyperOS may stop background work, so task 8 must test reminders with the app closed and after a restart, and explain the autostart setting if it is needed.

### 6. Safety

- Fingerprint or phone PIN lock. Hide-amounts button. Blank preview in recent apps.
- Android automatic backup off.
- Backup: one file encrypted with a password, saved where the user chooses. Reminder when older than 7 days. Restore checks the file before replacing anything. A forgotten password cannot be recovered; say so.
- Export CSV and JSON.
- Never ask for card numbers, PINs or CVVs.
- Quick-add widget shows no amounts.

### 7. Tasks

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
| 8 | Bills, paydays, reminders, Sweldo Day | 2, 3 | Sonnet |
| 9 | Cards and installments | 1, 2, 3 | Sonnet |
| 10 | Utang and paluwagan | 1, 2, 3 | Sonnet |
| 11 | Budgets, goals, Home | 2, 3 | Sonnet |
| 12 | Frog art, sizes and lines | 4, 5 | Sonnet |
| 13 | Statistics, coin count, return after a gap | 1, 3 | Sonnet |
| 14 | Lock, hidden amounts, backup, export, widget | 6 | Sonnet |
| 15 | Install on phone, fix what real use shows | all | Sonnet |

Before task 1: Android Studio installed and its first-run setup finished.

---

# Part 3: Finance expert review

A condensed copy of the report from a separate AI agent asked to think like a personal-finance expert with 40+ years of experience. It is not advice from a real, licensed person. Claims with a link come from pages that agent opened; the rest is its judgement. Where it differs from Part 1 or 2, those win.

### The one job

"Tell me truthfully how much I can still spend until next sweldo, after bills, debts and family are covered."

Its main disagreement with the plan: do not copy all of Tarsi first. That also copies the main complaint about Tarsi, which is too much at once. Build a small, correct core, then add features one at a time.

### Safe to spend

Spendable money, minus everything promised before payday.

> P14,000 in cash, bank and GCash - P5,000 bills - P2,000 padala - P1,500 unpaid card spending - P1,000 savings - P500 cushion = **P4,000**. With 8 days left, that is P500 a day.

### Money rules the app must get right

Master test, checked automatically: **change in net worth = income - expenses, plus or minus visible corrections.** Store money as whole centavos.

1. **Transfer:** not income or expense. BPI -2,000, GCash +2,000, spending 0.
2. **E-wallet fee:** a separate expense. With a P10 fee, BPI -2,010, GCash +2,000, fees 10.
3. **Card purchase:** an expense on the purchase date. Food +1,500, card debt +1,500.
4. **Card payment:** a transfer, not spending. Bank -1,500, card debt -1,500. Interest and annual fees are expenses when charged.
5. **Installment:** record the purchase and debt once; spread only the budget. P24,000 over 12 months is debt +24,000 today and P2,000 of budget each month. Safe to spend subtracts the next 2,000.
6. **Loan received:** not income. Borrow 5,000, repay 6,000: only the extra 1,000 is an expense.
7. **Loan given:** not an expense. Cash -1,000, owed to you +1,000. Giving up on it makes it an expense that day.
8. **Refund:** negative spending in the original category, not income.
9. **Reimbursement:** money you advance is owed to you. Any part that never comes back is your expense.
10. **Split bill:** only your share is spending. Pay 1,200 for three: food 400, owed to you 800.
11. **Balance correction:** a visible, dated entry, never a silent edit.
12. **Opening balance:** not income or spending.
13. **Goals:** setting money aside is not spending, but it lowers safe to spend.
14. **Paluwagan:** contributions are owed to you; the payout is not income.
15. **Planned items:** never change balances until confirmed. Editing or deleting must update both sides.

### What makes the frog fat

Not the balance. "Thin when you are poor" mocks a careful low earner, flatters an overspending high earner, and fattens every payday just before rent.

**Breathing room** = safe to spend / (usual daily flexible spending x days until payday)

- 100% or more: round. 50-99%: normal. Below 50%: slim, but healthy and alert.
- P4,000 left, usual P400 a day, 8 days: 4,000 / 3,200 = 125%, round.
- Neutral shape for the first two weeks, at most one size change a day, and the reason shown on tap.
- Never starving, sick or dead. Mood is separate from size and reacts to care, such as logging.

If safe to spend stays below zero for two paydays, stop jokes and streaks and show a calm priority list.

- Say: "P320 a day gets us to the 30th."
- Do not say: "Milk tea again?" or "You're broke!"
- Never joke about padala, medical costs or debt. Allow muting.

### Missing from Tarsi-style trackers

- **Irregular income:** budget only money already received.
- **Sinking funds** (small monthly set-asides for big known costs): a P12,000 yearly bill is P1,000 a month.
- **13th month plan:** decide the split before it arrives. [Due by December 24](https://www.pna.gov.ph/article/dole-reminds-companies-to-pay-13th-month-pay-to-their-employees).
- **Runway:** "you can cover 19 days of essentials".
- **True cost of debt:** P12,000 at 1.5% add-on for 12 months costs P2,160, really about 32% a year.
- **Family support** as a planned obligation. In one [1,000-person survey](https://mb.com.ph/2026/08/06/independence-as-the-new-legacy-breaking-through-the-financial-dilemma-of-the-filipino-sandwich-generation), 68% of Filipino adults supported family.
- **Weekly balance check,** because records always drift.
- **Easy return after a gap:** retype balances and continue, with no backfilling.

### Evidence on motivation

- [Study of personal trackers](https://my.eng.utah.edu/~cs5540/au16/readings/PersonalInformatics-Epstein2015.pdf): people lapse by forgetting, upkeep, skipping entries and deliberate breaks.
- [Financial shame](https://www.colorado.edu/business/faculty-research/2021/11/03/financial-shame-spirals-how-shame-intensifies-financial-hardship): six studies found shame makes people withdraw from their finances (university summary).
- [Sad virtual pets](https://arxiv.org/pdf/2609.00412): in a 20-student trial, one participant avoided a sad pet and another obeyed only from guilt (preprint).

### Risks

- **Android may copy app data to Google Drive by default,** [up to 25 MB](https://developer.android.com/identity/data/autobackup), unless we turn it off.
- **A backup on the same phone does not survive theft.** Offer an encrypted file saved elsewhere, and test restoring it.
- **Security:** app lock, hidden widget amounts, no preview in recent apps. Never store card numbers, PINs or CVVs.
- **Naruto rights:** Google Play lists [copied or near-identical character art](https://support.google.com/googleplay/android-developer/answer/9888072?hl=en) as a violation.
- **Advice:** stay with arithmetic on the user's own records. Recommend no investments or lenders.
- **Rates go stale:** let the user type fees and rates.

---

# Part 4: Research findings

Collected 30 December 2026. Everything here comes from public pages; nobody opened the Tarsi or Zero apps themselves, so behaviour that no page or screenshot shows is not covered.

Screenshots were saved only on the first computer. They belong to their owners and none of them should ship in the app.

### 1. Tarsi

By Bryl Kezter Lim. Launched 17 March 2026, first built in a weekend on a React Native template. iOS 4.5 stars from 501 ratings (PH store); Android 4.4 stars, 5K+ downloads.

#### Navigation

Four tabs plus a floating add button: **Home, Wallet, Plan, History, +**

| Screen | What is on it |
|---|---|
| Home | Greeting with date, mascot with a speech bubble, editable quick actions, category donut, day/week/month totals, payments due list, then cards for goals, investments, debt, money owed to you, today's entries. Streak flame, notifications and settings at the top |
| Wallet | Net worth with the mascot beside it, All/Assets/Liabilities filter, one insight, daily balance bars, coloured account cards grouped as e-wallets, banks, credit cards, loans |
| Plan | Category budgets, personal goals, debt, money owed to you, planned payments, installments; shortcuts to statements, statistics and Coach |
| History | Entries by day with daily totals, search, calendar, filters |
| Add entry | Expense/income switch, large amount, note, category chips that show budget used, account, built-in calculator |
| Chat | Type or speak several entries at once; replies with a "Logged" card you can cancel |
| Forecast | Balance curve, then a dated list of actual and expected entries |
| Streaks | Flame, last 7 days, next badge, streak restores, outfits, backgrounds |

Style: white cards on light grey, mid-green accent (about #489054), rounded corners, tiny labels.

#### Full feature list

- **Logging:** expense, income, transfer; categories, subcategories, tags; notes; photos; templates; calculator; split one expense over several categories; undo.
- **Accounts:** cash, bank, e-wallet, credit card, loan, investment; PH bank templates; savings interest (with minimum balance); maintaining balance; archive; reorder; multi-currency.
- **Budgets:** monthly by category and subcategory.
- **Planning:** recurring bills and income, planned one-off payments, postpone, auto-deduct, reminders, cashflow forecast.
- **Credit:** statement and due dates, 0% installments, partial payments, amount due for the cycle.
- **People:** debts, money owed to you, bill splitting.
- **Goals:** deposits, withdrawals, interest, archive.
- **Insight:** statistics, net worth trend, spending by category and tag, income/expense statements, daily summary, monthly and yearly "Wrapped" recap, Coach lessons.
- **Small tools:** notes, shopping list, warranty tracker, tax calculator, currency exchange, invoice generator.
- **Motivation:** streaks, badges, outfits, backgrounds, share cards.
- **System:** widgets, light/dark/AMOLED, colour themes, privacy blur, multiple profiles, daily local backup, CSV/JSON export and import.
- **AI:** offline chat (Apple Intelligence on iPhone), voice, receipt scan, cloud chat, statement import.
- **Cloud (ignored for us):** sync, web app, shared accounts, Tarsi ID page, payment requests.

#### What its users complain about

From 151 App Store reviews collected, of which the 80 critical or detailed ones were read (long ones cut short), plus three on Google Play:

1. **Too much at once.** "Overwhelming", "bombarded with lots of info", steep learning curve on Android after two months of trying.
2. **AI gets it wrong.** Wrong category even when stated, money added to a goal instead of taken from cash, two similar account names confused.
3. **Paywall changed.** One-time price became a subscription, and people lost access to their own debt records.
4. **Lost data.** Deleting and reinstalling the app wiped everything.
5. **Balances drift.** Wallet amounts changing after an entry; credit card liabilities showing zero.
6. **Wrong account chosen.** The app defaulted to the last account used.

#### What they ask for

- Recurring entries where the amount changes each time, and recurring transfers.
- Refunds that reduce the original expense.
- Goals linked to a real account.
- "Money left after paying my cards" shown clearly.
- Card purchases made for someone else, including installments.
- Note suggestions from past entries.
- Accounts left out of net worth.

### 2. Zero (Bryl Lim's newer app)

Released 5 October 2026 for iPhone, iPad, Apple Watch and Mac. No Android version found. The "Zero Finance" on Google Play is a different developer's app.

What it does better than Tarsi:

- One **"Log anything, or ask..."** bar on every screen.
- You type "lunch 250 from bpi" and it **shows the filled entry before saving**, including what is left in that budget.
- Home is a sentence: "You spent P1,553 today. Rent (P18,000) is due today."
- **Spare until payday:** what is left after bills and usual spending.
- Forecast shows the lowest point, not only the end.
- Budgets with carryover, a daily allowance, and periods that follow payday.
- Plan is one screen with four tabs: Budgets, Upcoming, Goals, Debts.
- Calendar view of all entries.
- Card installments owed by someone else do not inflate your spending.

### 3. Other apps worth borrowing from

| App | Idea |
|---|---|
| PocketGuard | One number: what is left to spend after bills, goals and essentials |
| YNAB | Give every peso a job before spending it |
| Goodbudget | Envelopes; manual entry is accepted as normal |
| Cashew (open source, GPLv3) | Remembers titles and assigns their category; custom budget periods; confirm the amount when a repeating bill comes due |
| Money Manager (Realbyte) | Double-entry records, so transfers and card payments always balance |
| Ivy Wallet (open source, GPLv3, archived) | A Kotlin and Jetpack Compose tracker, useful to study |
| Finch (self-care, not finance) | A pet that only encourages and never punishes absence |

Cashew and Ivy Wallet are GPLv3. We can learn from them, but copying their code would put our app under the same licence.

### 4. Gama-chan

- Naruto's toad-shaped wallet, "Froggy" in the English TV version. First seen in manga chapter 150 and anime episode 86.
- Naruto treats it like a pet: happy when fat and full of money, emaciated after Jiraiya spends it all.
- Look: dark green cloth body, round black eyes with a white ring, silver kiss-lock clasp as the mouth, small dangling feet, white stitched label on the belly reading "Naruto's Wallet".
- Two clear states in the anime: a round full pouch held in both hands, and a limp flat one dangling from two fingers.
- Japanese "kaeru" means both "frog" and "to return", so a frog in the wallet is a charm for money to come back.
- Greens sampled from the anime frame: about #308448 in light, #00543C in shadow.

The name and design belong to the Naruto rights holders. This does not matter for a private app on your own phone. It does for a public release.

### 5. Kotlin or React Native

| | Kotlin + Jetpack Compose | React Native |
|---|---|---|
| Installed size, same test app | 3.9 MB | 33.8 MB |
| Home-screen widgets | Built in (Glance) | Needs native code or an add-on |
| Reading payment notifications | Built in | Needs native code |
| Reminders, app lock, backup files | Direct access | Through add-ons |
| iPhone later | Needs separate work | Mostly shared |
| Seeing changes while building | Slower | Faster |

The size figures are from Software Mansion's benchmark. It tested Kotlin Multiplatform, not Android-only Kotlin, so treat them as a close guide.

Kotlin needs Android Studio, which includes Java and the Android tools.

### 6. Platform facts

- **Google Play personal accounts** need at least 12 testers for 14 days before release (as described by Bryl Lim).
- **Installing outside Google Play:** developer verification started in four countries on 30 September 2026, with global expansion planned for 2027. Google describes a free hobby account covering up to 20 devices, and installing by USB still works.
- **Reading notifications:** Play's spyware policy lists stealing information from other apps' notifications as a violation. A clearly explained, optional, on-device feature may be acceptable, but approval is not certain.
- **Receipt text scanning:** Google's ML Kit works on the phone and adds roughly 4 MB. It is a small ready-made model, not an AI chat model.

### 7. Colour

Tarsi is already mid-green on white, so ours needs to look different. Proposed direction, taken from the wallet's own shadow tone:

| Use | Colour | Contrast |
|---|---|---|
| Main | Deep pine #0B5C43 | 8.0 with white text |
| Page background | Warm paper #F6F8F5 | 7.5 with pine text |
| Mascot and highlights | #2F8449 | 4.65 with white text |
| Dark mode accent | #6FCF9B on #0E1512 | 9.8 |
| Clasp and coins | Silver and muted gold | Decoration only, gold is too light for text |
| Over budget | Brick #B3402E | 5.3 |

Green should mean "Gama-chan", not "money in", so income needs a plus sign as well as colour.

### Sources

- Tarsi: [site](https://www.tarsi.cloud/), [features](https://www.tarsi.cloud/features), [pricing](https://www.tarsi.cloud/pricing), [cloud](https://www.tarsi.cloud/cloud), [guide](https://www.tarsi.cloud/guide), [App Store PH](https://apps.apple.com/ph/app/tarsi-budget-tracker/id6760278399), [Google Play](https://play.google.com/store/apps/details?id=com.tarsi.app), [FintechNewsPH](https://fintechnewsph.com/tarsi-offline-finance-app-philippines/), [Tap & Swipe](https://tap-and-swipe.com/episodes/bryl-lim-tarsi), [App Builders PH](https://www.appbuildersph.com/apps/tarsi-budget-tracker)
- Zero: [site](https://zero-app-nine.vercel.app/), [App Store](https://apps.apple.com/us/app/zero-finance-tracker/id6818018555)
- Others: [Cashew](https://github.com/jameskokoska/Cashew), [Cashew FAQ](https://cashewapp.web.app/faq.html), [Ivy Wallet](https://github.com/Ivy-Apps/ivy-wallet)
- Search summaries only, page not opened: [Slate on Finch](https://slate.com/technology/2026/09/finch-app-self-care-wellness-review.html), [Experian](https://www.experian.com/blogs/ask-experian/best-budgeting-apps), [NerdWallet](https://www.nerdwallet.com/finance/learn/best-budget-apps), [Pocket Clear on Money Manager](https://pocketclear.app/blog/best-money-manager-alternative.html), [Android developer verification](https://support.google.com/android-developer-console/answer/16561738), [ML Kit](https://developers.google.com/ml-kit/vision/text-recognition/android)
- Gama-chan: [Narutopedia](https://naruto.fandom.com/wiki/Gama-chan)
- Kotlin and React Native: [Software Mansion benchmark](https://swmansion.com/blog/we-built-the-same-app-in-kmp-and-react-native-here-s-what-we-found)
- Play policy: [Spyware](https://support.google.com/googleplay/android-developer/answer/14745000)
