# Gama-chan: research findings

Collected 30 December 2026. Everything here comes from public pages; nobody opened the Tarsi or Zero apps themselves, so behaviour that no page or screenshot shows is not covered.

Screenshots are in [reference/](reference/). They belong to their owners and are for private design reference only. None of them should ship in the app.

## 1. Tarsi

By Bryl Kezter Lim. Launched 17 March 2026, first built in a weekend on a React Native template. iOS 4.5 stars from 501 ratings (PH store); Android 4.4 stars, 5K+ downloads.

### Navigation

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

### Full feature list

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

### What its users complain about

From 151 App Store reviews collected, of which the 80 critical or detailed ones were read (long ones cut short), plus three on Google Play:

1. **Too much at once.** "Overwhelming", "bombarded with lots of info", steep learning curve on Android after two months of trying.
2. **AI gets it wrong.** Wrong category even when stated, money added to a goal instead of taken from cash, two similar account names confused.
3. **Paywall changed.** One-time price became a subscription, and people lost access to their own debt records.
4. **Lost data.** Deleting and reinstalling the app wiped everything.
5. **Balances drift.** Wallet amounts changing after an entry; credit card liabilities showing zero.
6. **Wrong account chosen.** The app defaulted to the last account used.

### What they ask for

- Recurring entries where the amount changes each time, and recurring transfers.
- Refunds that reduce the original expense.
- Goals linked to a real account.
- "Money left after paying my cards" shown clearly.
- Card purchases made for someone else, including installments.
- Note suggestions from past entries.
- Accounts left out of net worth.

## 2. Zero (Bryl Lim's newer app)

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

## 3. Other apps worth borrowing from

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

## 4. Gama-chan

- Naruto's toad-shaped wallet, "Froggy" in the English TV version. First seen in manga chapter 150 and anime episode 86.
- Naruto treats it like a pet: happy when fat and full of money, emaciated after Jiraiya spends it all.
- Look: dark green cloth body, round black eyes with a white ring, silver kiss-lock clasp as the mouth, small dangling feet, white stitched label on the belly reading "Naruto's Wallet".
- Two clear states in the anime: a round full pouch held in both hands, and a limp flat one dangling from two fingers.
- Japanese "kaeru" means both "frog" and "to return", so a frog in the wallet is a charm for money to come back.
- Greens sampled from the anime frame: about #308448 in light, #00543C in shadow.

The name and design belong to the Naruto rights holders. This does not matter for a private app on your own phone. It does for a public release.

## 5. Kotlin or React Native

| | Kotlin + Jetpack Compose | React Native |
|---|---|---|
| Installed size, same test app | 3.9 MB | 33.8 MB |
| Home-screen widgets | Built in (Glance) | Needs native code or an add-on |
| Reading payment notifications | Built in | Needs native code |
| Reminders, app lock, backup files | Direct access | Through add-ons |
| iPhone later | Needs separate work | Mostly shared |
| Seeing changes while building | Slower | Faster |

The size figures are from Software Mansion's benchmark. It tested Kotlin Multiplatform, not Android-only Kotlin, so treat them as a close guide.

This computer currently has Node 26 but no Java, Android SDK or adb. Kotlin needs Android Studio.

## 6. Platform facts

- **Google Play personal accounts** need at least 12 testers for 14 days before release (as described by Bryl Lim).
- **Installing outside Google Play:** developer verification started in four countries on 30 September 2026, with global expansion planned for 2027. Google describes a free hobby account covering up to 20 devices, and installing by USB still works.
- **Reading notifications:** Play's spyware policy lists stealing information from other apps' notifications as a violation. A clearly explained, optional, on-device feature may be acceptable, but approval is not certain.
- **Receipt text scanning:** Google's ML Kit works on the phone and adds roughly 4 MB. It is a small ready-made model, not an AI chat model.

## 7. Colour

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

## Sources

- Tarsi: [site](https://www.tarsi.cloud/), [features](https://www.tarsi.cloud/features), [pricing](https://www.tarsi.cloud/pricing), [cloud](https://www.tarsi.cloud/cloud), [guide](https://www.tarsi.cloud/guide), [App Store PH](https://apps.apple.com/ph/app/tarsi-budget-tracker/id6760278399), [Google Play](https://play.google.com/store/apps/details?id=com.tarsi.app), [FintechNewsPH](https://fintechnewsph.com/tarsi-offline-finance-app-philippines/), [Tap & Swipe](https://tap-and-swipe.com/episodes/bryl-lim-tarsi), [App Builders PH](https://www.appbuildersph.com/apps/tarsi-budget-tracker)
- Zero: [site](https://zero-app-nine.vercel.app/), [App Store](https://apps.apple.com/us/app/zero-finance-tracker/id6818018555)
- Others: [Cashew](https://github.com/jameskokoska/Cashew), [Cashew FAQ](https://cashewapp.web.app/faq.html), [Ivy Wallet](https://github.com/Ivy-Apps/ivy-wallet)
- Search summaries only, page not opened: [Slate on Finch](https://slate.com/technology/2026/09/finch-app-self-care-wellness-review.html), [Experian](https://www.experian.com/blogs/ask-experian/best-budgeting-apps), [NerdWallet](https://www.nerdwallet.com/finance/learn/best-budget-apps), [Pocket Clear on Money Manager](https://pocketclear.app/blog/best-money-manager-alternative.html), [Android developer verification](https://support.google.com/android-developer-console/answer/16561738), [ML Kit](https://developers.google.com/ml-kit/vision/text-recognition/android)
- Gama-chan: [Narutopedia](https://naruto.fandom.com/wiki/Gama-chan)
- Kotlin and React Native: [Software Mansion benchmark](https://swmansion.com/blog/we-built-the-same-app-in-kmp-and-react-native-here-s-what-we-found)
- Play policy: [Spyware](https://support.google.com/googleplay/android-developer/answer/14745000)
