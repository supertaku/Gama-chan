# Building round 8 (version 0.3.0)

The order for building what `DECISIONS.md` settles under Round 8. The numbers in brackets are the decisions there. Started 31 December 2026, on the branch `round-8`.

| # | Task | Decisions | Needs | Model |
|---|---|---|---|---|
| 0 | Bring `SPEC.md` up to date | all | - | Opus, planning session |
| 1 | Saved data and money rules: database version 4 with a migration and its test, backups included. Any payday, budgets by payday, bills with a last payment, pay later, goals by payday, closed accounts, deleted categories, names that can change | 1, 3, 4, 5, 6, 9, 10, 14, 17, 20, 23 | 0 | Bring `SPEC.md` up to date | all | - | Opus, planning session |
| 2 | Adding entries: the signs, how many payments, the simpler forms, "Is this one of your bills?" in the full form | 15, 18, 22, 23 | 1 | Sonnet |
| 3 | Plan: the calendar, the totals, and one sheet for bills, goals, people and installments; pay and goals on one sheet; budgets for each period | 2, 3, 5, 6, 7, 8, 17, 20, 21, 22 | 1, 2 | Opus |
| 4 | Accounts: a page for each, Fix balance, Close, starting balances, bank colours | 11, 14, 16, 23 | 1 | Opus |
| 5 | Settings and categories: delete with a choice, names, no Light or Dark row, reminders advice | 9, 10, 18, 23 | 1 | Sonnet |
| 6 | The widget's typing bar | 13, 23 | 2 | Opus |
| 7 | A sound for every button | 12 | 2 to 6 | Sonnet |
| 8 | Onboarding | 19 | 1 to 7 | Opus |
| 9 | Review of everything, one build, all tests, and every flow of `round-8-flows.md` tried on the emulator, also as an update over 0.2.0 with data in it | all | 1 to 8 | Opus |
| 10 | Research the best guides on UI and UX, check every screen and button against them to the smallest detail, and list all that is found, each with a suggestion | - | 9 | Opus |
| 11 | Build what the owner picks from that list, and test it | - | 10 | Sonnet builds, Opus for the look |
| 12 | Push to main and update the APK, to 0.3.0 | - | 11 | only once the owner says it is final (31 December 2026: "do not push yet after the review list") |

One session at a time in the project folder, one commit for each task, no build before task 9, as in `PROGRESS.md`.

Said while building, 31 December 2026: a plus is always money coming in and a minus always money going out; and the sounds of icons and the sounds of buttons each get their own switch in Settings, in place of the one switch.

## The look

Professional and premium, on every new or changed screen. A screen is finished only when all of this is true, seen on the emulator next to the screens the app has now:

- It is consistent with the present app, down to spaces, corners and text sizes, in light and in dark.
- It uses only what the look already has: the colours of `SPEC.md` section 5, Figtree, the floating cards, the purse with its rim, stitching and clasp. No new style for one screen.
- One thing stands out: one amount, one main button. The rest is quieter.
- Bank colours are the only strong ones beside the green. They stay deep, and white text on them is easy to read (at least 4.5 to 1).
- Icons are of one family and one line weight, each with its word.
- Movement is short and says what changed. Nothing jumps, flickers or loads late.
- Long names, large amounts, large text and a small phone do not break it.
- Empty screens are designed too, not left blank.

## To look out for

- The owner's data on the phone is version 3. Nothing in it may be lost: budgets stay monthly, a goal with one planned date keeps its amount, bills that repeat weekly keep working, hidden categories stay hidden.
- Card debt is taken off safe to spend once. The totals in Upcoming change, the engine does not.
- The bank colours still have to be checked against each bank's own logo. Only BDO, BPI and UnionBank were read from a logo file.
- The sounds were measured, not heard. The owner judges them by ear.
