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

## Working style

Sonnet 5.6 by default. Opus 5.6 for planning, everything about look and feel, the Blender mascot, and one review of everything before the build.
