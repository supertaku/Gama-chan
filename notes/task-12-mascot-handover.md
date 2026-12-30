# Task 12 hand-over: Gama-chan in the app

Committed on `main`, not pushed. **Nothing was compiled or tested**, the new tests included: the code was only read
closely. No new libraries or permissions, and no clip was changed. The database is still version 3. Its step from 2 to 3
now also adds `mascotSize`, `mascotSizedOn`, `shortSince` and `jokesMuted` to `settings`. `3.json` is still to be
written by the first build.

## What is where

- `app/build.gradle.kts`: `art/mascot/export` is an assets folder of the app, so there is one copy. It adds about 19 MB.
- `mascot/Size.kt`: his size, one step a day, quiet mode. `Mood.kt`: what he says about the day. `Reaction.kt`: what he
  answers to a save. `Clip.kt`: file names. `Stage.kt`: one clip at a time and what follows it. All plain rules.
- `mascot/Lines.kt` puts them into words from `res/values/mascot.xml`. Everything else he brings is in `strings.xml`.
- `mascot/MascotPicture.kt` plays the clips. `MascotSays.kt`: he and his bubble. `DayMascot.kt`: him on Home and on
  Split your pay.
- `AppViewModel.kt`: `answer` holds the reaction until Home shows it, `noticeMascot` saves his size and the start of a
  short time. `Store.updateMascot` and `Store.muteJokes` do the saving.
- Home has the quiet list ("Pay for these first"). Settings has a Gama-chan card with "Jokes".

## Every line, and when

Checked from top to bottom: the first that fits is said. Without jokes means muted or in quiet mode.

### On Home, about the day

| When | Lines, taking turns |
|---|---|
| A payday is today and not confirmed | "Sweldo Day! I-confirm lang natin pag dumating na." / "Sweldo Day ngayon! Sabihan mo ako pag nandiyan na ang pera." |
| The same, without jokes | "Payday ngayon. I-confirm lang natin pag dumating na ang pera." |
| A payday was 1 to 3 days ago and is not confirmed | "Dumating na ba ang sweldo? I-confirm lang natin sa Plan." / "Nandiyan na ba ang sweldo? Pag oo, i-confirm natin sa Plan." |
| Quiet mode | "Dahan-dahan muna tayo. Nasa listahan ang uunahin natin." / "Isa-isa lang tayo. Unahin natin ang nasa listahan." |
| Safe to spend is below zero | "Dahan-dahan muna. Unahin natin ang bills." / "Medyo kulang muna. Unahin natin ang bills." |
| One payment is past its date | "Lampas na sa due ang Kuryente. Tingnan natin?" / "Hindi pa bayad ang Kuryente. Tingnan natin?" |
| Several are | "May 2 bayarin na lampas na sa due. Tingnan natin?" |
| 2 or more payments due, all of them today | "May 3 bayarin ngayong araw. Tingnan natin?" |
| 2 or more, the last one tomorrow | "May 3 bayarin hanggang bukas. Tingnan natin?" |
| 2 or more within 3 days | "May 3 bayarin hanggang Saturday. Tingnan natin?" / "3 ang bayarin hanggang Saturday. Silipin natin?" |
| Any other day, opening: 100% or more. Not without jokes, or with family, health or debt in the day | "Busog ako!" / "Ang luwag ng bulsa ko!" / "Kampante ako!" |
| Opening: 50 to 99% | "Sakto lang tayo." / "Okay pa tayo." |
| Opening: below 50% | "Dahan-dahan muna." / "Hinay-hinay muna." |
| Then: nothing spent today | "Wala pang gastos today." / "Wala pa tayong gastos today." |
| Then: no more than a usual day | "[amount] pa lang today." / "[amount] pa lang ang gastos today." |
| Then: more than that, or tight | "[amount] na today." / "[amount] na ang gastos today." |
| Last: the next payment, today | "Due ngayon ang Kuryente." |
| Tomorrow | "Kuryente na bukas." / "Bukas na ang Kuryente." |
| Within 6 days | "Kuryente sa Monday." / "Sa Monday na ang Kuryente." |

### After a tap: why he is this size

| When | Lines, taking turns |
|---|---|
| Round | "Bilog ako kasi kasya ang pera natin hanggang [payday], sa usual mong gastos." |
| Normal | "Normal ang laki ko kasi mga 70% ng usual mong gastos ang kaya natin hanggang [payday]." |
| Slim | "Slim muna ako kasi wala pang kalahati ng usual mong gastos ang kaya natin hanggang [payday]." |
| Slim, below zero | "Slim muna ako kasi kulang pa ang pera natin hanggang [payday]." |
| The money calls for a larger size than he has | "Mas maluwag na ang pera natin hanggang [payday], kaya unti-unti akong bibilog. Isang step lang bawat araw." |
| For a smaller one | "Mas masikip ang pera natin hanggang [payday], kaya unti-unti akong liliit. Isang step lang bawat araw." |
| The first 14 days | "Normal muna ang laki ko. Inaaral ko pa ang usual mong gastos: day 5 of 14." |
| No payday ahead | "Ganito muna ang laki ko. Wala pa kasing petsa ang susunod na sweldo." |

### On Home, after a save

| When | Lines, taking turns |
|---|---|
| Money set aside filled a goal | "Buo na ang Laptop! Naipon natin ang [amount]." / "Ang galing natin! Kumpleto na ang Laptop: [amount]." |
| The same, without jokes | "Buo na ang Laptop. Naipon natin ang [amount]." |
| A big Food, Shopping or Fun purchase | "Aray ko poo! [amount] sa Shopping. [amount] a day pa rin tayo hanggang [payday]." |
| The same, without jokes | "[amount] sa Shopping. [amount] a day pa rin tayo hanggang [payday]." |
| A refund, or a loan paid back to the owner | "Kaeru! Bumalik ang [amount]." / "Kaeru! Nakauwi na ang [amount]." |
| Without jokes, or a Family or Health refund | "Noted. Bumalik ang [amount]." |
| One entry that is not an everyday expense | "Noted." / "Okay, nalista ko na." |
| Several entries | "Noted. 3 entries ang nalista ko." |
| One expense, no budget | "Noted. [amount] sa Food." / "Nalista ko na: [amount] sa Food." |
| One expense, with a budget this month | "Noted. [amount] na lang sa Food budget." / "Nalista ko na. [amount] pa ang nasa Food budget." |
| The budget is passed | "Noted. [amount] over na sa Food budget." |

### On Split your pay

| When | Lines, taking turns |
|---|---|
| Pay was just confirmed | "Sweldo Day! Hatiin na natin?" / "Nandito na ang sweldo! Hatiin na natin?" |
| The same, without jokes | "Dumating na ang sweldo. Hatiin na natin?" |

### For task 13, shown nowhere yet

| When | Lines, taking turns |
|---|---|
| Back after missed days | "Welcome back! I-type lang ang balances, tuloy tayo." |
| The coin count is done | "Nabilang na natin ang cash. Salamat!" |

## Choices made here

- **Size** goes by `safe to spend * 100 / (usual daily spending * days to payday)`. With no usual spending, anything
  above zero is round. With no payday ahead he stays as he is. The first 14 days are normal, short or not.
- **Comfortable, fair and tight** use the same limits as his size, though his body can be a day or two behind. SPEC has no
  line for 50 to 99%, so "Sakto lang tayo." was added.
- **"Aray ko poo!"** needs one Expense or card purchase in the Food, Shopping or Fun starting category, renamed or not,
  of at least 3 usual days, with 14 days of records and something left per day. Never for an installment or a planned
  payment. It is the only line on Home with the amount per day, for a few seconds, because SPEC asks for it there.
- **Quiet mode** counts two payday dates after safe to spend was first seen below zero, confirmed or not. It ends as
  soon as safe to spend is not below zero.
- No jokes on a day with family, health or debt in it, but the useful part is said.
- Reactions show on Home only, for 8 seconds or longer if the phone asks for more time. One made on another tab waits
  for Home, the same day only. Undo or another save takes it away. Changing an old entry gives none.
- A clip that plays once is not cut short: the last one asked for waits. After a minute of nothing he falls asleep, not
  in quiet mode. A tap wakes him with `welcome_back`.
- The clip of the day plays when Home is opened or the kind of day changes, not after closing a form.
- With animations off, only stills are shown, and he does not fall asleep.
- The coin that flies to him is in the `entry_logged` clip itself. No second one is drawn over the screen.

## Known limits

- His size is looked at only while the app is open, so after days away he takes one step, not several.
- A size step stays after Undo, until the next day. A wrong entry that lifts safe to spend above zero restarts the count
  for quiet mode.
- The budget in his line is for the month. SPEC's example says "today", but budgets are monthly.
- "Usual" is the usual daily spending of all categories together, so a weekly grocery run can be a big purchase.
- While the app stays open past midnight, he follows the new day at the next change on screen.
- No test covers what the clips look like, or the quiet list on screen.

## Check in the first build

1. It compiles and all tests pass. New: `SizeTest`, `MoodTest`, `ReactionTest`, `LinesTest`, `StageTest`, `ClipTest`,
   `MascotFlowTest`. Added to: `MigrationTest`, `PlanFlowTest`. `ClipTest` fails if the assets folder in the build file
   is not picked up. The flow tests now have a clip running: watch that they still come to rest.
2. `3.json` is written, and the migration test passes against it.
3. On the emulator: the clips are smooth and start and end without a jump; sleeping and waking fade; scrolling him away
   or leaving the app stops him; memory does not grow after many clips.
4. Light and dark, large letters, a narrow phone, animations off. The top of his picture reaches into the space under
   the date: nothing there may look cut off.
5. A screen reader says his line once with "hear why he is this size", and reads an answer aloud once. The "Saved" line
   is read too, so listen for the two together.

## For task 13

- Back after a gap: `Reaction.BackAfterGap`. Coin count: `Reaction.CoinsCounted`. Clips and lines are ready.
- Show them with `MascotSays` and a `MascotPlayer`, as `PaydayMascot` does. At most one on a screen.
- `welcome_back` is also what wakes him after a nap.

## For task 14

- A backup should carry the four new settings, or he starts again as normal with his jokes on.
- If amounts can be hidden, his lines have amounts too: `Lines.kt` writes them all with `formatPesos`.
- The clips are most of the app's size. Smaller ones would need the scripts in `art/mascot`.

## Open questions, with a recommended answer

1. Should a weekly grocery run count as "Aray ko poo!"? Recommended: keep the rule, and look again after two weeks of use.
2. Should SPEC say "this month" in the "Entry logged" example? Recommended: yes, since budgets are monthly.
3. Is "Sakto lang tayo." right for 50 to 99%? Recommended: yes, and add it to the table in SPEC section 4.
4. Should two unconfirmed paydays count towards quiet mode? Recommended: yes. Late pay is when a calm list helps most.
