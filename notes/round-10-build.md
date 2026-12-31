# Round 10 as built (version 0.5.0)

1 January 2027. What was agreed is in `DECISIONS.md` and `round-10-review.md`. Everything there is built except 13, the bank cards.

## Where to find it

| What | Where |
|---|---|
| Spending more than safe to spend | `count/Overspending.kt` decides, `count/OverspendingSheet.kt` asks. `AppViewModel` opens it when `Form.saveChecked` refuses with `BalanceFirst` |
| Already paid | `plan/Settled.kt`, `data/StorePlans.kt`. Database version 6: `settled.paidAmount` is what was paid, and empty for a skipped date |
| Opening screen | `lock/LockScreen.kt`, by `design/opening-screen.html` |
| Paid by credit card, debit card, pay later, in person | `plan/InstallmentForm.kt`, `entry/InstallmentFields.kt` |
| Start of a goal, and the goal in the list | `goals/GoalForms.kt`, `goals/GoalsSection.kt` |
| Transfer from an account | `entry/EntryScreen.kt` |

## Good to know

- An expense is compared with safe to spend as it was before it. Bills, installments, goals, transfers, accounts not for spending and later edits never ask for a balance.
- Already paid makes no entry, so it lowers no balance and no correction. A backup of 0.4.0 can still be restored.
- A new day in a list of paydays is the first one that still counts, not today.
- **One fault from before was found and fixed.** Opened from the installer and then from the widget, the app was there twice, one on top of the other. What the widget handed on went to the hidden one and was lost, a photo to take as well. `MainActivity` is `singleTop` now, with a test.

## Tested

- All 914 tests pass (money engine and app together), as Android 13, because the tests as Android 16 need Java 21. The tests of the database move from version 5 to 6, and restore a backup of 0.4.0.
- By hand on the emulator (Android 14): the update over 0.4.0 with its data, and each change of the list, in light. The opening screen, the sheets of bills and the balance step also in dark and with text at 1.5 times. The opening screen was measured against its drawing and is within 1 dp.
- Not tried: a real fingerprint, as the emulator used a PIN; a receipt photo; a restore of a real backup file by hand; the sounds; a screen reader. The lint check of the release was skipped, as before, because its tool is not downloaded.

The widget on a home screen keeps its old size after the update, until it is resized or added again.
