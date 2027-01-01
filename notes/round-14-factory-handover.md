# Round 14, part 2: building the money factory

For the computer that builds it. Written 2 January 2027, after version 0.8.0. **Nothing of the factory is in the app yet.**
There is a working drawing that the owner approved, and the rules below.

Read in this order: [PROGRESS.md](../PROGRESS.md) ("Start on a new computer"), round 14 of [DECISIONS.md](../DECISIONS.md)
(numbers 8 to 15 are the factory), then this. What part 1 changed is in
[round-14-typing-notices-statistics.md](round-14-typing-notices-statistics.md).

## The drawing

Open [design/round-14-part-2.html](../design/round-14-part-2.html) in a browser. It works: tap the parts, drag sideways, and
use the buttons beside the phone for every moment (first setup, a bill is due, you buy something, payday, simulation, money
runs short, many accounts and budgets, help topics, dark). It is the source for places, sizes, colours and words.

**The owner approved this drawing on 2 January 2027 ("Build as drawn").** Build it without asking again about the layout, and
measure the app against it, down to the spaces. Only what is under "Still to ask" is open. Ask those one at a time, each
with a recommendation.

## What it is

One page, "How your money flows". It takes the place of both pages of Help (`Form.Guide` and `Form.MoneyMap`). It opens from
a small icon at the top of Plan and from Settings > Help. The picture in the welcome (`MoneyMap` in `guide/MoneyMap.kt`, used by
`setup/StartScreen.kt`) stays.

Places in the drawing, in dp, in a world of 640 x 606. The phone shows 412 of it and starts in the middle (114 from the left).

| Part | Place | Says |
|---|---|---|
| Doors: Calendar, Statistics | x 130 and 442, y 30, 64 x 50 | open those pages |
| Salary | x 250, y 24, 140 x 58 | the usual salary and the next payday |
| Belt for the salary | y 104, from x 52 to 588 | it falls into the account for the salary |
| Accounts | middles at x 52, 186, 320, 454, 588; lid y 122, 108 x 40; glass y 164, 108 x 86 | name, full balance, Kept on the left and Free on the right |
| Left half, "Set aside first" | x 0 to 311, y 260 to 606 | pale amber ground |
| Right half, "Yours to spend" | x 325 to 640, y 260 to 606 | pale green ground |
| Kept belt | y 286, then down at x 298 to y 526 | branches to the cushion, jars and both boxes |
| Free belt | y 268, then down at x 430 | to safe to spend |
| Cushion | x 8, y 314, 92 x 52 | what is kept for surprises |
| Goal jars | middles at x 180 and 246, lid y 299, jar y 309 to 384, 60 wide | name and amount |
| Bills | x 156, y 404, 116 x 64 | the sum, and the next day or "Due today" |
| Installments and loans | x 156, y 486, 116 x 84 | each with its own sum and day |
| Collectors (trucks) | x 50, y 412 and 500, 84 x 53; 20 to the right when here | the next day they collect; the lamp is on when here |
| Belt for unused money | y 356, from safe to spend at x 344 to the jars | used only on payday, after a yes |
| Safe to spend | x 344, y 316, 168 x 70 | the amount |
| Scanners | middles at x 361, 426, 491, y 414, 62 x 66; belts go through them from y 400 to 530 | name, amount, and "left", "over" or "spent" |
| Spent trays | under each scanner, y 524, 58 x 42 | what was spent |
| More budgets, or add one | x 548, y 414, 80 x 66 | "2 more", or "+ Budget" |
| Gama-chan, his bubble and up to three buttons | under it, always in view | see below |

The salary account is in the middle. With more accounts or budgets than fit, the rest are in one part ("3 more", "2 more")
at the right edge. When a bill is due, the picture slides to the left edge to show the collector, and back to the middle after.

## Rules

- **Kept and Free have to add up.** All Free together is exactly safe to spend (`Book.safeNow`), and Kept and Free of one
  account are its balance. `Held.kt` (`held`, `heldIn`, `freeIn`) knows what is set aside in an account, but not what is only
  due before payday. Those dues (`Book.openDues`, `SafeToSpendParts`) and the cushion have to be given to an account. My
  suggestion, **not agreed yet**: first the account that the bill or goal names (`placeOf` in `PaySplit.kt`), then the salary account,
  then the others with the most money. Accounts that are not for spending are all Kept. Test that it adds up for many cases,
  also when money is short, which has Free at zero.
- **Collectors** wait until the due date. On that day the lamp lights and Gama-chan asks. Coins move only after "Mark as paid",
  which saves through the same code as Mark as paid in Plan (`PaidSheet.kt`), with Undo. Never a second way to save.
- **Scanners** show a budget as the app counts it (`Book.budgets`). Amber from 80% used, the same as Gama-chan's notices, and red when
  over. The word changes too, so that it is never only a colour. Coins always pass: nothing is blocked. Random has no limit and says
  what was spent. A coin passes when something is bought, and the account it leaves is the one of the entry. In the drawing
  the account is made up. A scanner opens its budget.
- **Payday** is confirmed here through the same code as the payday card (`PaySheet.kt`, `savePay`). What was left is then
  offered to Savings. Nothing is ever moved by itself.
- **Gama-chan guides the setup** by talking: pay day, usual pay, accounts, monthly bills, a goal. Parts not set up yet are
  faint and without amounts, and come alive with the answer. It can be left at any question and goes on there later. What is
  already in the records is not asked again. Typing an amount or a name opens the forms that exist.
- **The simulation** plays one full month from today in about 30 seconds, with Pause, Faster and Stop. "Simulation" and the day
  are shown all the time. It works on a copy in memory and **saves nothing**: test that the database is the same before and after.
  It uses `Book.expectedPay` (asked for if unknown), the real dues, and budgets or `usualDailySpending`. `Book.trying` and
  `engine/BalanceAhead.kt` are close to what it needs. With too few days of records, say that it is a guess from the budgets. When
  a bill cannot be paid it stops, and says which one, on what day and how much is missing.
- **The "?"** lists the topics of the old Help (`GuideScreen.kt`, `guide.xml`). Keep the money tips. Correct words that name
  buttons or pages that are gone.
- The eye hides every amount here too, and a screen reader gets each part as one button with its name and amounts.
- Simple English, touch areas of at least 48dp, light, dark and text at 150%. With animations turned off on the phone nothing
  moves and the result shows at once. Animations stop when the page is not in view.

## Still to ask

1. Which account keeps the money for what is due (the suggestion under Rules).
2. Which three budgets show first. Suggestion: the ones with the most of their budget used, and Random always third.
3. Goals when there are more than two. Suggestion: Savings first, then the goal with the nearest date, and "2 more" on the second
   jar, which opens the list of goals.

## Order of work

1. Get answers to "Still to ask".
2. The rules, without a screen: `factory/Factory.kt` (what each part holds) and `factory/Simulation.kt`, with tests.
3. The page with plain shapes in Compose, as in the drawing. Draw on one `Canvas`, with invisible buttons over the parts. Coins
   use `coinPicture()` from `ui/CardArt.kt`.
4. Due, payday, guided setup, simulation, the "?" list. Then take out the old Help pages and what only they used.
5. Blender art in place of the plain shapes, in the same places and sizes.
6. Try it on a phone or emulator, all tests, then the release.

## Blender art

Blender 5.2, as in [art/cards/README.md](../art/cards/README.md) and [art/mascot/README.md](../art/mascot/README.md). Follow how
those work: the scripts are the source, no `.blend` is kept, and the app takes the files straight from `export/`. Make
`art/factory/` in the same way, with a README and a check, and add its export folder where `app/build.gradle.kts` has the others.

- One camera and one soft light from the upper left for all parts, seen from the front and a little from above, with the
  depth going up to the right as in the drawing.
- **No words, numbers or amounts in the pictures.** The app writes them, so leave flat plain places for them.
- Each part is a picture of its own with a clear background: pay machine, container (its back, its glass and its lid apart,
  so that the app can draw the level between them), collector truck with the lamp off and on, belt as a short piece that repeats, jar,
  box for bills and loans, cushion box, scanner (its screen plain and dark), tray, and the two doors. Safe to spend uses the leather, rim and clasp there already are.
- Kept is amber and Free is green, drawn by the app. Parts need to look right on the light and the dark page.
- Render at three times the size in dp. Keep all of it together under about 3 MB as WebP.
- Show the owner one finished container before making the rest.

## Tests

`./gradlew test assembleDebug`. With Java 17 the app tests have to run as Android 13, because Android 16 needs Java 21. Look at the
number that ran: at 0.8.0 there are 771 app tests. Far fewer means that classes were skipped without a failure.

## Release

What 0.7.0 and 0.8.0 did: raise `versionCode` and `versionName` in `app/build.gradle.kts`, `assembleRelease`, and a GitHub
release with one file, `Gama-chan-v<version>-arm64.apk`, with the same kind of text as the last one and its SHA-256.

**The signing key is not in git, and must never be.** `keystore.properties` and the key file it names have to be copied from
the first computer by the owner, privately. Without them the build is unsigned, and an APK signed with another key cannot be
installed over the app: the owner would have to remove it and lose the records. Without the key, push the code and stop
before the release. Check before publishing that the new APK has the same certificate as the last one
(`apksigner verify --print-certs`).
