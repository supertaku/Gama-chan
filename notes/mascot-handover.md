# Mascot hand-over (Gama-chan, Blender clips)

**Made again on 1 January 2027** with 33 animations in 81 clips, 448 pixels wide: see [round 13](round-13-livelier-gama.md).
The list of files at the end is the new one. The state and the approvals below are of the first version.

## State on 2026-12-30
- Done: 49 clips and 49 still pictures, 18.9 MB in all, plus the scripts, in `art/mascot/`. Commit `b3fdf59` on branch `claude/zealous-hugle-20725d`. Not pushed, not merged.
- Nothing is missing from the list of 17 animations.
- Checked by script on every finished file: right length, right loop setting, starts and ends in the same resting picture, loops join, nothing touches the border, no notes or paths inside the files. Looked at by eye in all three sizes on both backgrounds. Every clip was also decoded with a web browser's own WebP reader: same lengths, loop settings and joins. **Not tested on a phone or in the app.**

## What the owner has approved
- **Approved:** his look, in all three sizes ("Yes, animate him"). The owner asked for a flat anime style in place of the first, realistic cloth look, so the style is drawn, not realistic.
- **Approved:** all 17 finished animations, on 2026-12-30 ("They're all good"), after seeing `art/mascot/review.html`. The commit message was written before this and still says they need review; that line is out of date.
- **Open change requests:** none.
- He is close in feel to a well-known anime wallet but not a copy: no arms, no nose holes, a blank stitched label, stitches across the head. Keep it that way, because the repo is public. No reference pictures were saved.

## For task 12
- Files: `art/mascot/export/gama_<clip>_<size>.webp`, size is `slim`, `normal` or `round`. The four size changes are `gama_rounder_slim_to_normal`, `gama_rounder_normal_to_round`, `gama_slimmer_round_to_normal`, `gama_slimmer_normal_to_slim`.
- Each clip has a still with the same name plus `_still.webp`. Show that one when the phone is set to show less movement.
- All are 448 x 448, transparent, with the same camera, floor line and centre, so they can be swapped in place. Names already fit Android's rules for `res/raw`.
- Speed: up to 20 pictures a second; loops use 10 a second, and 20 during a blink. Each picture carries its own time, so just play the file.
- Playing them without a library: `ImageDecoder.decodeDrawable` gives an `AnimatedImageDrawable` (Android 9 and newer; the app starts at 10). Set `repeatCount = 0` for "once" and `REPEAT_INFINITE` for "loops" yourself. Use `registerAnimationCallback` / `onAnimationEnd` to go back to `idle`. Call `ImageDecoder` off the main thread.
- Clips that play once start and end in the resting pose of their size, and `idle` also starts there, so any of them can follow any other. After a size change, continue with the clips of the new size.
- **`quiet` starts in a gentle pose of its own,** and the app fades into and out of it.
- **`sleeping` is another exception:** he is already asleep in its first picture. Fade into it over about 0.2 seconds. To wake him, play `welcome_back`, which starts awake, dozes off, then wakes.
- `SPEC.md` section 4 still says "Drawn in code"; the owner chose ready-made clips instead. I did not touch `SPEC.md` or `DECISIONS.md`.

| Clip | Plays | Length | Slim / normal / round kB, or of its only size |
|---|---|---|---|
| `idle` | loops | 4.0 s | 245 / 348 / 463 |
| `look_around` | once | 2.2 s | 257 / 316 / 393 |
| `entry_logged` | once | 2.1 s | 324 / 386 / 460 |
| `poked` | once | 1.5 s | 218 / 262 / 322 |
| `comfortable` | once | 1.9 s | 276 / 328 / 402 |
| `careful` | once | 2.7 s | 376 / 436 / 561 |
| `big_purchase` | once | 2.0 s | 275 / 341 / 414 |
| `bill_due` | once | 2.5 s | 237 / 296 / 341 |
| `payday` | once | 3.2 s | 511 / 607 / 709 |
| `money_back` | once | 2.1 s | 317 / 373 / 444 |
| `welcome_back` | once | 3.0 s | 362 / 424 / 503 |
| `quiet` | loops | 6.0 s | 417 / 475 / 574 |
| `goal_reached` | once | 2.2 s | 338 / 403 / 496 |
| `coin_count` | once | 2.2 s | 326 / 388 / 462 |
| `sleeping` | loops | 4.0 s | 248 / 282 / 352 |
| `sigh` | once | 2.8 s | 341 |
| `moth` | once | 3.1 s | 374 |
| `one_coin` | once | 2.8 s | 269 |
| `hum` | once | 3.5 s | 562 |
| `stretch` | once | 2.3 s | 373 |
| `bounce` | once | 2.5 s | 549 |
| `jingle` | once | 2.5 s | 559 |
| `strut` | once | 2.7 s | 434 |
| `budget_low` | once | 2.7 s | 237 / 281 / 355 |
| `bill_paid` | once | 2.3 s | 242 / 275 / 334 |
| `loan_done` | once | 3.0 s | 435 / 517 / 627 |
| `dizzy` | once | 2.8 s | 386 / 424 / 525 |
| `squish` | once | 2.4 s | 330 / 399 / 483 |
| `morning` | once | 2.7 s | 306 / 356 / 383 |
| `drowsy` | once | 3.0 s | 338 / 459 / 570 |
| `watch` | once | 4.0 s | 366 / 445 / 553 |
| `rounder_slim_to_normal` | once | 1.8 s | 314 |
| `rounder_normal_to_round` | once | 1.8 s | 379 |
| `slimmer_round_to_normal` | once | 1.8 s | 293 |
| `slimmer_normal_to_slim` | once | 1.8 s | 242 |

Total: 32.4 MB
