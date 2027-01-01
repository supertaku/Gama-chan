# Round 13: a livelier Gama-chan, and real leather

Made on 1 January 2027, version 0.7.0. What was agreed is in round 13 of [DECISIONS.md](../DECISIONS.md).

## Gama-chan

- **His clips** are made in `art/mascot`, and the list of them is at the end of `clips.py`. `mascot/Clip.kt` has the same
  list, with the sizes that each one is made for. A test checks that every file is there.
- **What he does by himself** is in `mascot/Stage.kt`: after a while of rest he does one of the things of his size, never the
  same one twice in a row, and after a few of them he falls asleep. With jokes muted the moth is left out.
- **Clips that start in another pose** than at rest are only sleeping and quiet. The app fades into and out of those two, and
  out of a clip that is cut short. All others follow one another without a jump.
- **When touched:** `Pokes` in `mascot/DayMascot.kt` counts the pokes. Many in a short time make him dizzy. Holding him
  squeezes him. While an entry is typed on Home he watches it.
- **What he answers** is decided in `mascot/Reaction.kt`. One save is one answer: a finished loan goes before a paid bill, and
  that before an entry.

## Made in Blender

- `ui/CardArt.kt` has the leather of any colour, the sewn line, and the coin. `home/SafeToSpendCard.kt` puts the rim and the
  clasp on it.
- `goals/Jar.kt` is the jar. It is there only for a goal with an amount to reach, says nothing to a screen reader, and is
  full only when all of the money is there.

## Type of an account

`kindsFor` in `accounts/Closing.kt` says what an account can become, and `Store.changeAccount` refuses anything else. A card
with entries cannot become money, as its purchases are debt and its payments are transfers.

## A receipt that cannot be read

`log/TypeScreen.kt` has one box for each entry. It offers names and marks words as the typing bar does, with the same code.
Save reads all boxes together as the lines of one text. What is clear is saved at once, and anything else is asked on the
usual card. What was being typed in the bar on Home is left as it is.

## Tried, and not tried

- All tests of the parts that changed pass, and every clip was checked by `check.py`. The other tests were not run again.
- Tried by hand on the emulator, in light, dark and with large letters: Home, the payday card, a goal, Edit of an account, a
  receipt that cannot be read with two entries, poking and holding him. The release version was opened too.
- Not tried by hand: the app on a real phone, the update over 0.6.1 with real records, the widget and icon, a finished loan,
  a paid bill, quiet mode, the morning and late at night, and a screen reader. The app grew from 41 to 55 MB, for the clips.
