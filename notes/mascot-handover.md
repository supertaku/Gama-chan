# Mascot hand-over (Gama-chan, Blender clips)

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
- All are 512 x 512, transparent, with the same camera, floor line and centre, so they can be swapped in place. Names already fit Android's rules for `res/raw`.
- Speed: up to 20 pictures a second; loops use 10 a second, and 20 during a blink. Each picture carries its own time, so just play the file.
- Playing them without a library: `ImageDecoder.decodeDrawable` gives an `AnimatedImageDrawable` (Android 9 and newer; the app starts at 10). Set `repeatCount = 0` for "once" and `REPEAT_INFINITE` for "loops" yourself. Use `registerAnimationCallback` / `onAnimationEnd` to go back to `idle`. Call `ImageDecoder` off the main thread.
- Clips that play once start and end in the resting pose of their size, and `idle` and `quiet` also start there, so any of them can follow any other. After a size change, continue with the clips of the new size.
- **`sleeping` is the one exception:** he is already asleep in its first picture. Fade into it over about 0.2 seconds. To wake him, play `welcome_back`, which starts awake, dozes off, then wakes.
- `SPEC.md` section 4 still says "Drawn in code"; the owner chose ready-made clips instead. I did not touch `SPEC.md` or `DECISIONS.md`.

| Clip | Plays | Length | Slim / normal / round kB |
|---|---|---|---|
| `idle` | loops | 4.0 s | 338 / 365 / 402 |
| `look_around` | once | 2.2 s | 316 / 339 / 361 |
| `entry_logged` | once | 2.1 s | 353 / 381 / 403 |
| `poked` | once | 1.5 s | 235 / 253 / 269 |
| `comfortable` | once | 1.9 s | 302 / 326 / 344 |
| `careful` | once | 2.7 s | 428 / 457 / 496 |
| `big_purchase` | once | 2.0 s | 289 / 311 / 334 |
| `bill_due` | once | 2.5 s | 270 / 311 / 299 |
| `payday` | once | 3.2 s | 565 / 603 / 644 |
| `money_back` | once | 2.1 s | 350 / 377 / 400 |
| `welcome_back` | once | 3.0 s | 390 / 421 / 446 |
| `quiet` | loops | 6.0 s | 470 / 506 / 541 |
| `goal_reached` | once | 2.2 s | 368 / 396 / 422 |
| `coin_count` | once | 2.2 s | 369 / 397 / 421 |
| `sleeping` | loops | 4.0 s | 261 / 279 / 303 |
| `rounder_slim_to_normal` | once | 1.8 s | 310 |
| `rounder_normal_to_round` | once | 1.8 s | 343 |
| `slimmer_round_to_normal` | once | 1.8 s | 320 |
| `slimmer_normal_to_slim` | once | 1.8 s | 299 |
Total: 18.9 MB
