# Bank cards, to be made in Blender

Not made yet. This is the brief for a later session on the laptop that has Blender.

An account is shown in three places. All three should look premium, and the stacked cards look poor now.

- **Stacked:** bank cards one on another (`accounts/CardStack.kt`).
- **Side by side:** a grid of small purses (`ui/Purse.kt`).
- **Inside an account:** the wide one at the top of its own page, above Transfer, Fix balance and Edit (`AccountPurse` in
  `accounts/AccountPage.kt`).

Make all three sets for five banks: **GCash, GoTyme, MariBank, Maya, UnionBank**. Every other bank keeps the look it has
now until there is a picture of its card.

## Before starting

1. Copy the folder `art/cards/reference/` from the first laptop by hand. It is not in git, because the pictures belong
   to the banks and the repository is public.
2. Use the same Blender as the mascot (5.2, see `art/mascot/README.md`). The scripts are the source, and no `.blend`
   file is kept.

## The pictures

They are for the design and colours only. None can be used as it is.

| File | Size | What it shows | Watch out for |
|---|---|---|---|
| `gcash.png` | 351 × 569 | Upright. Deep blue with a large G made of light blue rings | Has to be laid out again as a wide card |
| `gotyme.png` | 1002 × 693 | Upright, seen at an angle. Dark grey, with aqua stripes that get thicker down to a solid aqua foot | Draw it flat, and as a wide card |
| `maribank.png` | 554 × 554 | A photo of an upright card on a leaflet. Orange, with a very large white name and a yellow brush line | Draw it flat, and as a wide card. Leave out the leaflet |
| `maya.png` | 283 × 178 | Wide. Black, with a large dark grey "m" at the lower left and a green name | Very small: draw it again, do not enlarge it |
| `unionbank.png` | 576 × 532 | Wide. Orange and red shapes with a large yellow "UB" | Has a sample number, name and date: leave them out |

## What to leave out

- Card numbers, names of people, dates, "DEBIT", and the Visa and Mastercard logos.
- Any balance or account name. The app writes those itself, as they change.

## Set 1: the stacked card

- **Shape:** 1.586 wide for each 1 of height, as a real card. Render **1320 × 832** pixels, clear outside the card.
- **Corners:** 64 pixels round at that size (18 dp in the app).
- **Straight from the front.** The app moves and tilts the card, so any perspective in the picture would look wrong.
- **Where the app writes, in white.** Keep these parts calm, and dark enough for white text (4.5:1 or more):
  - the **top 23%**, across the whole width: name on the left, balance on the right. It is all that shows of a card
    behind the front one, so each bank must be known from this strip alone;
  - the **bottom 28%**: balance on the left, the mark of the bank on the right.
- **Between them** the bank's own design can be as rich as on the real card. The large name of MariBank and of GoTyme
  goes here.
- **The chip** is part of the render, at the left, halfway down. The one the app draws now goes away for these five.
- **Material:** soft satin plastic with a fine light edge, a real metal chip, and one soft light from the upper left.
  No strong glare over the text, and no shadow outside of the card, as the app adds its own.

With large letters on the phone the card gets taller than 1.586. Let the design run on 25% further at the bottom in a
second render, so that nothing is stretched.

## Set 2: the purse of the grid

- Same bank, same colours and same shapes as its card, so that the two are plainly one account.
- It stays a **purse** and not a small card: Gama-chan is a coin purse. Fine leather with the design of the bank
  pressed or printed into it, a silver rim along the top, and one stitched seam above the balance.
- About 180 dp wide in the app. Its height follows the text, so make it in parts that can grow: the rim, the leather,
  and the seam. Corners are 22 dp.
- The app writes the name and kind at the upper left, the mark of the bank at the upper right, and the balance at the
  bottom left. The same rule for white text holds.

## Set 3: the card inside an account

- It is what the owner sees after tapping an account in either view, so it has the colours, shapes and material of Set 1.
  Opening an account should feel like picking up that same card.
- **Shape:** the full width of the page and at least 156 dp tall, so wider than a real card. Render **1320 × 555** pixels.
  Lay the design out again for this shape. Do not cut or squash the picture of Set 1.
- **Corners:** 78 pixels round at that size (22 dp in the app).
- **Where the app writes, in white:** the name and kind at the upper left, the mark of the bank at the upper right, and
  the balance at the bottom left. Keep the left 60% calm and dark enough for it (4.5:1 or more), and let the design of
  the bank fill the right side.
- **No chip.** The words need that place.
- **It has to grow.** A credit card has one more line under the balance, and large letters make it taller. Make a second
  render that runs on 60% further at the bottom, so that nothing is stretched.
- It is only looked at and never tapped, so it needs no pressed state.

## Colours the app has now

The leather and the stitching of each, from `ui/BankMark.kt`. They are deeper than the real cards so that white text
can be read. Start from the real card and go no lighter than the text allows.

| Bank | Leather | Stitching |
|---|---|---|
| GCash | `#0A56B0` | `#9CCBFF` |
| GoTyme | `#0A5F66` | `#5FF3F7` |
| MariBank | `#A84300` | `#FFC79A` |
| Maya | `#14171A` | `#30F7A1` |
| UnionBank | `#A84F00` | `#FFC48A` |

GoTyme's aqua and MariBank's and UnionBank's orange are too light for white text. Keep the bright colour in the middle
of the card, and make it deeper where the app writes.

## Steps

1. Make **one** bank first, Maya, in all three sets. Put it in the app and look at it beside the others on the emulator, in
   light and dark, and with large letters.
2. Show it to the owner. Go on only when they like it.
3. Make the other four the same way.
4. Save as WebP in `art/cards/export/` and copy to `app/src/main/res/drawable-nodpi/` as `card_<bank>.webp`,
   `purse_<bank>.webp` and `page_<bank>.webp`. Keep each under about 120 KB.
5. Show the picture where there is one, and what the app draws today where there is none.

## A prompt to start with

> Read `art/cards/README.md`, `art/mascot/README.md`, `accounts/CardStack.kt`, `accounts/AccountPage.kt` and
> `ui/Purse.kt`. Look at every picture in `art/cards/reference/`. Make Maya in all three sets with Blender scripts in
> `art/cards/`, following the brief exactly: the stacked card, the purse of the grid, and the card inside the account.
> Show me all three in the app on the emulator before you make any other bank.
