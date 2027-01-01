# Round 14, part 1: typing step by step, a Gama-chan who notices, and Statistics

Made on 2 January 2027, version 0.8.0. What was agreed is in round 14 of [DECISIONS.md](../DECISIONS.md), and the
approved drawing is `design/round-14-part-1.html`. The money factory is part 2 and is not in here.

## Typing

- `log/LineReader.kt` reads only lines that start with `-`, `+` or Transfer. The number right after the start is the amount.
- `log/Guide.kt` decides what comes next (`Book.guide`) and what is missing when the arrow is tapped (`Book.asking`).
  `log/LogBar.kt` shows both in the same line over the text.
- Spaces after the cursor do not count as words, or what comes next would not be offered.
- A usual entry is typed as a line (`Book.lineFor`), and only offered when that line reads back as the same entry.
- The screen with the tabs is gone. `entry/EntryScreen.kt` is for changing a saved entry, and for loans and the like from Plan.

## None is now Random

Database version 7 only renames (`NAME_RANDOM` in `data/Migrations.kt`). Backups of older versions go through the same step.

## What he notices

`mascot/Notices.kt` has the rules, each with a key and the days it rests after being said. `settings/Preferences.kt` keeps the
day each was last said. `mascot/Lines.kt` and `mascot.xml` have the words.

## Statistics

- `Book.statistics` has all numbers; `StatisticsCharts.kt` draws the line and the pairs of bars.
- An installment is in the line of each of its months, on the day of the month it was bought.
- Green and purple for money in and out can be told apart with every kind of colour blindness, in light and dark.

## Tests

As Android 13, because Android 16 needs Java 21. Check that all classes really ran: with a wrong setting Robolectric skips
them without a failure.
