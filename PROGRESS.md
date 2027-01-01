# Gama-chan: where we are and what is next

Written 31 December 2026, for continuing on another computer. Update it only when work moves again or the owner asks.

Read this first, then only the parts of [SPEC.md](SPEC.md) that a task names. Agreed choices are in [DECISIONS.md](DECISIONS.md). Notes from the finished tasks are in [notes/](notes/). They were written at the time, so "not pushed" or "not merged" in them is out of date.

## Start on a new computer

1. Get the code: `git clone https://github.com/supertaku/Gama-chan.git`. If the project is already there, run `git status` first. If it lists changed files, ask Claude about them before `git pull`.
2. Open the folder in Android Studio once. It installs what is missing (Android SDK 37) and writes `local.properties`.
3. Check that everything works. The first run needs internet to download the libraries:

   `.\gradlew.bat test assembleDebug`

   If it says Java is missing, point `JAVA_HOME` to the `jbr` folder inside Android Studio's own folder. After the first run, add `--offline`. Do not use `testDebugUnitTest` alone: it skips the money engine tests.
4. Before the first commit there, set `git config user.email` to the GitHub "noreply" address used in `git log`, so that no private email ends up in the public repository.
5. Blender 5.2 is needed only to change the mascot's clips or the bank cards. See `art/mascot/README.md` and `art/cards/README.md`.
6. Start Claude in the project folder and send:

   > Read PROGRESS.md. This is the planning and review session. Tell me where we are, then line up the next task.

**Not on GitHub:** old Claude chats and Claude's saved memory (what matters from them is in this file), the Tarsi and Zero screenshots (only on the computer where the research was done), and test data on the emulator.

## Done

| # | Task | Commit | Reviewed |
|---|---|---|---|
| 1 | Project setup, theme, four tabs | `88223db` | tests only |
| 2 | Money engine | `cf5486f` | yes |
| 3 | Payday, safe to spend, usual spending | `05c47cd` | yes |
| 4 | Review of 2 and 3, and the fixes | `cdc3ef5` | yes |
| 5 | Database and first-run setup | `0b7d841` | yes |
| 6 | Accounts, entry form, History | `1969451` | yes |
| 7 | Log anything bar, confirm card, category guess | `8494b1b` | yes |
| 7b | Log bar extras | `13cb330` | yes, lighter review |
| 8 | Bills, paydays, reminders, splitting pay | `da389ab`, fixes `ad93353` | read in full; built and tested in R |
| L | The new look, floating bar, moving icons | `31b385f`, `4fdb95c` | read; built and tested in R |
| 9 | Cards and installments | `3426479`, fix after it | read, money parts closely; built and tested in R |
| 10 | Loans, both ways; paluwagan removed | `3d0ad79`, fixes after it | read, money parts closely; built and tested in R |
| 11 | Home, budgets, goals, categories, settings | `6ffec5d` | read, money parts closely; built and tested in R |
| 12 | Gama-chan in the app | `86396a0` | read, rules and saved data closely; built and tested in R |
| 13 | Statistics, calendar, balance ahead, coin count, missed days | `29ce8c5` | read, sums and saved data closely; built and tested in R |
| 14 | Lock, hidden amounts, backup, export, widget | `45b6c39` | read, backup, restore and lock line by line; built and tested in R |
| 15 | Receipt reader | `c9be1b7` | read, amounts, permissions and photo deletion closely; built and tested in R |
| M | Mascot and his animations | `b3fdf59` | files checked; the owner approved his look and all 17 animations |
| R | First build, all tests, review and polish | `eaf3185` and the one after it | on the emulator, beside the drawing |

All tests of 0.1.0 passed (164 money engine, 537 app) and the app builds. The app has no internet permission. The database is version 3. What changed and what to know is in [notes/review-polish-handover.md](notes/review-polish-handover.md).

Covered by tests but not tried by hand yet: Undo of an edit or of several entries, the app lock, a restart, and split pay. The app with a screen reader has not been tried at all. Do these in task 16.

## Next

0. **Next: the money factory** (round 14, part 2 of [DECISIONS.md](DECISIONS.md)). The drawing [design/round-14-part-2.html](design/round-14-part-2.html) is approved, and it is not built yet. Everything needed is in [notes/round-14-factory-handover.md](notes/round-14-factory-handover.md).
0. **Version 0.8.0** has part 1 of round 14: typing step by step with `-`, `+` or Transfer, None called Random, Gama-chan who tells what he notices, and a new Statistics. What to know is in [notes/round-14-typing-notices-statistics.md](notes/round-14-typing-notices-statistics.md). The database is version 7.
0. **Version 0.7.0** has round 13 of [DECISIONS.md](DECISIONS.md): a livelier Gama-chan, leather, coin and jar made in Blender, the type of an account that can be changed, and a simple page for a receipt that cannot be read. What to know, and what was not tried, is in [notes/round-13-livelier-gama.md](notes/round-13-livelier-gama.md). The database is still version 6.
0. **Version 0.6.1** makes a minus always money out and a plus always money in, to the budget, goal or account that is named, or else to safe to spend. Money of a goal can be transferred to an account or another goal, and everything to pay says which account pays it. What is in no budget is in one called None, which can have a limit (round 12, points 6 to 8, of [DECISIONS.md](DECISIONS.md)).
0. **Version 0.6.0** has rounds 11 and 12 of [DECISIONS.md](DECISIONS.md): the bank cards, the ID that hangs from a strap, net worth without what others owe, and a new welcome and Help. What to know, and what was not tried, is in [notes/round-12-help-and-welcome.md](notes/round-12-help-and-welcome.md). The database is still version 6.
0. **The bank cards and Gama-chan's ID** (round 11 of [DECISIONS.md](DECISIONS.md)) are built, after 0.5.0. All 923 tests pass (164 money engine, 759 app), and it was tried on the emulator. What to know, and what was not tried, is in [notes/round-11-cards-and-id.md](notes/round-11-cards-and-id.md).
0. **Version 0.5.0** has round 10 of [DECISIONS.md](DECISIONS.md), without the bank cards. What was built and tried, and what was not, is in [notes/round-10-build.md](notes/round-10-build.md). The database is version 6.
0. **Version 0.4.0** has round 9 of [DECISIONS.md](DECISIONS.md): the calendar as a main page, one way to look at money (pay, less bills, installments, loans and goals, is safe to spend, and budgets are parts of that), an account for the salary and for every bill, installment and goal, pay that is split over them, money marked as ready, goals and installments in the setup, five words in one entry line, a widget that is Gama-chan himself, and account cards that stack. The database is version 5. The app was tried on the emulator, also as an update over the data of 0.3.0. Not tried by hand: a receipt photo, restoring a backup file, the sounds, and a screen reader. The lint check was skipped, as before.
0. **Version 0.3.0** has round 8 and all 20 improvements in [notes/round-8-improvements.md](notes/round-8-improvements.md). The owner called it final on 31 December 2026. All tests pass (164 money engine, 630 app), and it was tried on the emulator, also as an update over 0.2.0. Not tried by hand: a receipt photo, a backup file and restoring it, a reminder arriving, the sounds, and a screen reader.
0. **Version 0.2.0** has round 7 of [DECISIONS.md](DECISIONS.md): the guide, Gama-chan in English, light and dark by shaking, sounds, bank logos, payday coins. It also moves on to a new day by itself when it was left open. All 725 tests passed, and it was tried on the emulator as an update over 0.1.1. Its sounds have not been listened to there. 0.1.1 only fixed a crash of 0.1.0.
1. **Task 16** on the owner's phone.
2. **New versions of the APK.** Raise `versionCode` and `versionName`, build `assembleRelease`, try it over the old one, then make a GitHub release and point the About link of the repository at the new file. The signing key is in a private folder of the owner, outside the project; `keystore.properties` in the project folder names it and is never committed. The lint check of a release was skipped, because the lint tool is not downloaded. The mapping of Compose names for crash reports was left out of 0.7.0 for the same reason: add `-x` for `produceReleaseComposeMapping`, `reportReleaseComposeMappingErrors` and `mergeReleaseComposeMapping`.

**Settled:** the receipt library does try to hand usage figures to Google Play services. The app refuses it, and the reader works without.

**Tests as Android 16** need Java 21, as in Android Studio. On the computer of this build, with Java 17, they ran as Android 13, and by hand on Android 14. Ask the owner before downloading Java.

**To look at after two weeks of real use:** a weekly grocery run can count as "Aray ko poo!", because "the usual" is all daily spending together. Balance ahead adds the whole pay on payday, so it looks too high afterwards if part of it always goes to savings.

## How we work

- One planning and review session on Opus 5.6. Every build task is a fresh session with a short brief that names only the spec sections and notes it needs, on the model named in the table in `SPEC.md` section 7: Opus for look and feel, Sonnet for the rest.
- One build session at a time in the project folder. While it works, the planning session only reads.
- One task, one commit. A build session never edits `SPEC.md` or `DECISIONS.md`; it reports open questions.
- A build session's report is not proof. Until the one build at the end, the planning session can only read the code, and a task counts as written, not done. After each task a quick check, looking closely only at money and saved data (9, 10, 14). One full review of everything on Opus before the build.
- Pushing to GitHub needs the owner's yes each time.
- The repository is public: no personal details, machine paths or real amounts in any commit.
- Each build session leaves a short hand-over note in `notes/`.
- With the owner: simple words, short replies, no unexplained jargon. Decisions are asked together as numbered questions, each with a recommended answer.
- Do not ask again about anything in `DECISIONS.md` or the rules in `SPEC.md`. They are settled.

## Points for the coming tasks

These came out of the reviews and are not all in the spec.

**Task 8: bills, paydays, reminders, splitting pay**
- Planned items need their own table: database version 3, with a migration and a migration test. Never delete the owner's data to change the layout.
- Store changed paydays and paydays that were confirmed. Let the owner add dates for irregular pay.
- Paying a bill early uses today's date. Confirming twice must do nothing.
- Decide what "sweldo 15000" and "bayad kuryente 500" in the log bar should do: offer to confirm the payday or the bill, never do it quietly.
- Build the engine's `Budget` from what is stored (accounts for spending, schedule, cushion, records since, commitments).
- Upcoming follows the drawing: before and after payday, each with a total. A card payment is not in the total.
- Test reminders with the app closed and after a restart. The test phone's system may stop background work.
- Small words to add: "cash out 500 gcash" is a withdrawal. "down payment ... visa" is spending, not a card payment.
- Undo must take back everything a confirmed bill or payday saved, or not be offered.

**Task 9: cards and installments**
- Ask for the first payment month, and for a running installment the first month not yet paid.
- An installment's end date is today or earlier.
- If a running installment was already inside the card's opening balance, lower that balance.
- Show the amount due on cards.
- A card with a due day shows its payment in Upcoming, and in reminders, by itself. Never twice, never in the totals, never in the engine's `Budget`.

**Task 10: loans**
- Remove paluwagan: its account kind, events, saved types, texts, filter and tests, in `engine` and `app`. No device holds any, so nothing needs migrating.
- All text on screen in English: "Loans", not "Utang".
- Ask for the loan before a planned payment, or nothing is taken off safe to spend.
- Confirm a repayment with the real amount through `Ledger.repayment`.
- Use `kind.isDebt` for the opening balance label.
- The log bar knows utang words but not the direction yet. Split lent from borrowed.

**Task 11: budgets, goals, Home**
- Build Home and Plan as in [design/home-and-plan.html](design/home-and-plan.html) (open it in a browser and tap around).
- `safeToSpend` returns only the total. It must also return each part, with a test that they add up. Bills and family are both planned expenses, so split them by category. Check that card debt and installment shares can be shown apart.
- Add category editing, and renaming a person on a loan. Put the settings gear on Home; task 14 fills in lock and backup.

**Task 12: mascot in the app**
- Play the clips from `art/mascot/export`. File names, lengths and how to play them are in `notes/mascot-handover.md`. To see them all, open [art/mascot/review.html](art/mascot/review.html) in a browser. Use the still pictures when animations are turned off on the phone.
- One mascot message on a screen at most. All the rules in `SPEC.md` section 4 stay.

**Task 13: statistics, calendar, balance ahead, coin count, return after a gap**
- A forgotten expense dated before a balance correction counts twice. Offer to lower the correction.

**Task 14: lock, hidden amounts, backup, export, widget**
- One quick-add widget with no amounts.

**Task 15: receipt reader**
- Google's ML Kit, the kind with its reader inside the app (about 4 MB). Its files are downloaded at the first build: ask the owner first, with name and size.
- Google says ML Kit collects usage data. Remove any internet permission it adds, check the built app for it, and test the reader in airplane mode. If it cannot work that way, stop and ask.
- The phone's own camera app takes the photo, so no camera permission. One receipt is one entry. Two possible totals or an unclear date are asked, never guessed.

**Task 16: install on the phone**
- Make a real backup before relying on the app, and restore it once as a trial. Try saving it to a cloud drive too: the app reads the file back at once, which some drives may refuse.
- POCO F9 Pro. Also check the autostart setting, and that amounts are easy to read outdoors.
