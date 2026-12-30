# UI review: what to adopt for Gama-chan

30 December 2026. Goes with `home-and-plan-drawing.html` in this folder.
**Status: approved by the owner on 30 December 2026, with the calendar, balance graph and usual-entry buttons from "Later". `SPEC.md` section 3 is what counts now.**

How it was checked: Tarsi and Zero store screenshots, the Zero website, and pages from Monzo, YNAB,
Duolingo, Mobbin and 11:FS were opened. Nobody used the Tarsi or Zero apps themselves. Todoist, Daylio,
Finch, Gentler Streak, Things, Cashew, Material Design and PocketGuard come from search summaries only (PocketGuard's own
page is blocked in this region).

## Already in our plan, and the research agrees

| Idea | Seen in |
|---|---|
| One "log anything" bar on every tab, checked before saving | Zero |
| Safe to spend first, worked out from bills before payday | PocketGuard, Monzo |
| Bills due shown on Home | Tarsi, Zero |
| Plan as Budgets, Upcoming, Goals, Debts | Zero |
| Sweldo Day: help while the money is still there | 11:FS article on payday design |
| A pet that never punishes | Finch |

## New, worth adopting

| # | Idea | From | Task |
|---|---|---|---|
| 1 | Tap safe to spend to see the sum, line by line | Our own answer to "how did it get this number?" | 11 |
| 2 | The frog's one line tells the day ("P226 pa lang today. Kuryente na bukas.") instead of repeating the big number | Zero's Home sentence | 11 |
| 3 | Upcoming split into "Before payday" and "After payday", each with a total | Zero's "Next 7 days" total, changed to fit payday | 8 builds the list, 11 the look |
| 4 | Budgets lead with what is left, and say "over" in words | Zero | 11 |
| 5 | "Saved. Undo" for a few seconds after saving | Material Design | small addition to 8 |
| 6 | Words the bar understood are highlighted; tap one to make it plain text again | Todoist | after 7 is reviewed, small |
| 7 | Settings gear at the top right of Home | Tarsi, Zero | 11, filled in by 14 |

Notes for the build:
- Idea 1 needs a small engine change. `safeToSpend` works out every part (money, commitments, principal,
  cards, set aside, goal plans, cushion) but returns only the total. It should return the parts too, with
  a test that they add up to the total. Bills and family support are both planned expenses, so split
  them by category. Other lines when they are not zero: utang repayments, paluwagan, installment shares
  due, planned goal amounts. `cardsDue` may give card debt and installment shares as one figure: check.
- Idea 3: a card payment after payday is already held back in safe to spend, so label it that way
  and leave it out of the After payday total. Otherwise it is counted twice.
- Idea 5: deleting keeps its question. Undo is for saving only.

## Later, only if missed after two paydays

- Month calendar in History (Zero, Tarsi)
- Balance curve with its lowest point (Zero)
- Big icon buttons for the most usual entries (Daylio)
- Choosing the order of things on Home (Monzo, Cashew)

## Skip

| Idea | Why |
|---|---|
| Net worth as the big number on Home (Zero) | Hides money already promised to bills |
| Quick action grid, donut and many cards on Home (Tarsi) | "Too much at once" is Tarsi's most common complaint |
| Bright bank-coloured account cards (Tarsi, Zero) | Colour stops meaning anything; hard to read |
| Streaks and reminders that get more worried (Duolingo) | Guilt. Mobbin: missing one day hardly affects a habit. `DECISIONS.md` still lists streaks under Later, so the owner is being asked whether to drop them |
| "I miss you" messages (Finch) | One reviewer felt they were serving the app |
| Asking questions in the bar (Zero) | Needs an AI model; search and Statistics cover it |

## States the drawing covers

- **Usual day:** everything shown.
- **Short:** "P2,000 short until Jan 15", no per-day amount, "lasts until" hidden, calm frog line.
- **First two weeks:** "lasts until" hidden, with a quiet line saying which day of 14 it is (new wording).

## Sample numbers (all agree)

Today Thursday 7 January 2027, payday Friday 15 January, 8 days.
14,000 - 5,000 bills - 2,000 family - 1,500 card - 1,000 goals - 500 cushion = 4,000, or 500 a day.
Usual spending 400 a day, so it lasts 10 days: 17 January. Upcoming before payday: 7,000 (bills and family).
After payday: 7,500 (500 + 1,000 + 6,000), without the 1,500 card payment that is already held back.
Short state: money 8,000, so 2,000 short.

## Sources

- Tarsi: https://apps.apple.com/ph/app/tarsi-budget-tracker/id6760278399
- Zero: https://zero-app-nine.vercel.app/ and https://apps.apple.com/us/app/zero-finance-tracker/id6818018555
- Monzo: https://monzo.com/blog/the-new-and-improved-home-screen
- 11:FS: https://www.11fs.com/article/the-payday-playbook-designing-around-the-moment-money-lands
- Mobbin: https://mobbin.com/blog/streaks-are-about-losing-a-study-of-859-streak-designs
- Duolingo: https://blog.duolingo.com/widget-feature
- Todoist: https://www.todoist.com/help/articles/use-quick-add-in-todoist-va4Lhpzz
- Material Design: https://m2.material.io/design/communication/confirmation-acknowledgement.html
- Finch: https://slate.com/technology/2026/09/finch-app-self-care-wellness-review.html
- Gentler Streak: https://developer.apple.com/news/?id=3m0ht22s
- Daylio: https://en.wikipedia.org/wiki/Daylio
- PocketGuard: https://www.thepennyhoarder.com/budgeting/pocketguard-review/
- Cashew: https://github.com/jameskokoska/Cashew
