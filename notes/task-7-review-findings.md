# Task 7 review (commit 8494b1b): passed

258 tests pass on a fresh run, the app builds, no internet permission. 60 tricky lines and 200,000 random ones: no crash and
no future date. Emulator: one entry, a suggested account, two entries at once, utang set aside, balance right (1,000 - 80 - 90 - 13 = 817).

## For task 7b

| Typed | Now | Wanted |
|---|---|---|
| `refund shopee 500` | expense | refund |
| `pay visa 500`, `payment visa 500` | purchase on the card | card payment, like "paid" |
| `withdraw 2000 bdo` | expense from BDO | transfer from BDO; To is the cash account if there is only one, else ask |
| `cash in 500 gcash from bdo`, `cash-in gcash 500` | expense; "cash" is taken as the Cash account | transfer into GCash; From as typed, else ask |
| `gastos 90 merienda` | "gastos" stays in the note | spent, note "merienda" |
| `250php lunch` | no amount | 250 |
| `milk tea 120` | no category | Food (starter words) |

- When a utang line is sent with other entries, saving the others empties the bar and the utang line is lost. Keep it in the bar.
- With only one account that fits, the card still asks for it. Suggest it.
- Left as it is on purpose: "bayad lunch 150 visa" is a card payment (agreed rule). Tapping the highlighted "bayad" turns it into spending.
- Left as it is: "dec 31" typed on Dec 30 means last year. The card shows the year.
