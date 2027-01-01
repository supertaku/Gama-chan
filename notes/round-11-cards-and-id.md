# Round 11: the bank cards and Gama-chan's ID

Made on 1 January 2027, after 0.5.0. What was agreed is in round 11 of [DECISIONS.md](../DECISIONS.md), and how the
pictures are made is in [art/cards/README.md](../art/cards/README.md).

## The bank cards

- GCash, GoTyme, MariBank, Maya and UnionBank each have five pictures: the stacked card and the wide card, each also
  longer for large letters, and the leather of the purse. All purses share one rim and one stitch.
- `ui/CardArt.kt` knows which bank has pictures and draws them. The screens ask `purseLook(account).art`: with it they
  show the picture, without it what they showed before. To add a bank, see the README.
- Pictures are read away from the screen's own thread and kept in memory, 48 MB at most. Until one is read, its card has
  a plain colour that is dark enough for white text.
- On a card that is a picture, the app no longer draws its own chip, seam and edge.
- A balance that is too long for its place gets smaller and stays on one line (`FittedBalance`).
- The pictures go from `art/cards/export` straight into the app (`res.directories` in `app/build.gradle.kts`).

## Gama-chan's ID

- It opens from Settings, in his own card at the bottom. `mascot/IdCard.kt` is the page and `mascot/Together.kt` counts.
- Everything on it is counted from the records each time. Nothing new is saved, so the database and backups are the same.
- **Bills paid:** each due date paid by an entry or marked as already paid, and each payment of a card. Skipped ones are
  not in it. A bill that is deleted later keeps what was paid.
- **Money that came in:** pay and other money received, the same as in Statistics. Not loans, refunds, transfers, or what
  an account started with.
- **Loans and installments finished:** each time a loan of the owner is paid back in full, and each installment with
  nothing left to pay.
- **Goals reached:** goals with all they need, and goals the owner finished.
- To use it elsewhere: `Book.together(today)` gives all the totals, and `IdCard(together, size)` draws only the card.

## What was tried

- On the emulator, in light, in dark and with letters 1.5 times as large: the purses, the stacked cards, an account's own
  page and the ID, with a long account name and a balance of ₱1,234,567,890.
- Bringing a card to the front, opening it, sliding it away, a credit card's page, and amounts hidden with the eye.
- `art/cards/check.py`: size of each file, clear corners, and white text at 4.5 to 1 or more where the app writes.

Not tried: a real phone, letters larger than 1.5 times, a screen reader, a tablet or a phone on its side, and how smoothly
it scrolls on a slow phone. The lint check was skipped, as before.

The three tests in `BlankPreviewTest` need the files of Android 10, 12 and 13, about 435 MB. Robolectric downloads them by
itself the first time all tests are run on a computer, also with `--offline`.
