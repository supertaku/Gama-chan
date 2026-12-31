# Round 8: UI/UX review, for the owner to pick from

Made 31 December 2026, after trying version 0.3.0 on the emulator with made-up data. Checked against Nielsen's ten heuristics, Android's accessibility guide (touch areas of 48dp, text contrast of 4.5:1) and WCAG 2.2. **The owner picked all 20, and all 20 are built** (what was decided along the way is in [DECISIONS.md](../DECISIONS.md)). Nothing is pushed until the owner says it is final.

## Can confuse

1. **Pay into a savings account.** Safe to spend does not move, and nothing says why. *Say so on the pay sheet, and offer to move some to an account for spending.*
2. **Reminders** are switched on only at the very bottom of Upcoming, while the setup says "All of this is in Settings too". *Put them in Settings.*
3. **One day, two totals.** After pay, Home's Today says +₱17,835 and History says "Spent ₱165". *Show spending in both, and money in on its own.*
4. **"Went out" on an account's page** leaves out a balance correction that is listed right under it. *Count it, or show it as its own line.*
5. **Take back from a goal** offers ₱300 when the goal has ₱1,300. The rest is in another account. *List each account with its part.*
6. **"Close"** leaves a screen, and "Close this account" ends an account. *An X or a back arrow to leave, on every screen.*

## More steps than needed

7. **Add a bill** is under the whole list in Upcoming. *A small + beside the heading, as well for goals, budgets and loans.*
8. **New bill and full form** start with no account. *Pick the last used one.*
9. **An error** shows only above Save. *Go to the field and mark it too.*
10. **Settings is long.** *Reminders and backup higher, sounds in one row that opens.*

## Wording

11. **Balance ahead** has the most text in the app, and centavos in a guess. *Whole pesos, three short lines, labels on the chart itself.*
12. **Closing an account** lists "₱6,850" without saying what it is. *"₱6,850 left in it", and "Move it to".*
13. "What is really in it now?" *"How much is in it now?"*
14. "Already counted on Jan 7?" has a long explanation. *One line.*
15. **"Your first entry"** also says "first" to someone who has entries. *"Add an entry".*

## Look

16. **People** have a heart or a bus, like a category. *Their initial, in their color.*
17. **The calendar's legend** leaves "Goal" alone on a second line. *Shorter names, on one line.*
18. **A payday due today** is not gold in the calendar. *Gold until it is confirmed.*
19. **An installment on SPayLater's own page** says "SPayLater" again. *Leave it out there.*
20. **"Your first entry" in the setup** looks empty beside the other steps. *Gama-chan and an example.*

## Good as it is

Contrast (all text 5.5:1 or more), large text at 1.5 times, dark mode, hidden amounts, Undo after every save, questions before anything is lost, the pay sheet, the bill, goal and installment sheets, and the widget.

## Not tried by hand

A photo of a receipt, making and restoring a backup file, a reminder arriving, how the sounds sound, and a screen reader. All but the last two have tests.

## Seen once

`LogFlowTest.typingPutsTheUsualEntriesAway` failed once in a full run and passed in every run after it. The cause was not found. Typing and sending with no pause worked 8 out of 8 times on the emulator.
