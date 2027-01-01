# Gama-chan, the mascot

An original frog coin pouch in a flat cartoon style. He is made by the scripts
here, inside Blender. There is no saved Blender file: the scripts are the source.

To watch every animation, open `review.html` in a browser.

## What you need

- **Blender 5.2** (made with 5.2.1 LTS). Nothing else: Python and the WebP
  support come inside Blender. No add-ons, models or textures were downloaded.
- A graphics card that can run Blender's EEVEE renderer.

## What is here

| In git | What it does |
|---|---|
| `model.py` | His shape, colours, the camera, and one `pose()` for every part |
| `clips.py` | The 33 animations, their lengths, which ones loop, and which belong to one size |
| `webp.py` | Saves animated WebP: shared palette, no loss, no hidden notes |
| `make.py` | Previews, the palette, and the finished files |
| `check.py` | Reads the finished files back and looks for mistakes |
| `review.py` | Builds `review.html`, the page that plays every clip |
| `handover.py` | Prints the table of lengths and sizes |
| `stills.py`, `sheet.py` | Pictures of him on the light and dark backgrounds |
| `palette.json` | The shared colours. Keep it, so that new clips match old ones |
| `export/` | The finished files: 81 clips and one `_still` picture for each |

Left out of git, because the scripts make them again: `work/` (previews, loose
frames, test pages), `__pycache__/` and any `.blend` file.

## Change a clip and render it again

Run these from the project folder. On Windows, in PowerShell, first point to Blender:

    $blender = "C:\Program Files\Blender Foundation\Blender 5.2\blender.exe"

1. Change the motion in `clips.py` (each animation is one function).
2. Look at it as a row of small pictures. The numbers are the picture size, the
   body size, then the clip names. Add `:0.2-1.0` to see only that part, in seconds.

       & $blender -b --factory-startup -P art/mascot/make.py -- preview art/mascot/work/look.png 160 normal poked idle

3. Render it. Give a clip name for all its sizes, or one file name for one size.

       & $blender -b --factory-startup -P art/mascot/make.py -- render poked gama_idle_round

4. Check everything, and build the page again.

       & $blender -b --factory-startup -P art/mascot/check.py
       & $blender -b --factory-startup -P art/mascot/review.py

To render all of it, use `-- render` with no names (about an hour and a half on a laptop).
Or start it three times at once, each with a third of the names.
If it stops halfway, `-- render missing` does only the files that are not there.
To change only a still picture, edit its time in `CLIPS` at the end of `clips.py`,
then run `-- stills poked` with the clip name.

**On another computer:** a different graphics card can draw a few edge pixels
differently. `check.py` allows for a few that cannot be seen. If it still says that a new clip does not
start or end at rest, render all clips once on that computer so that they match again.

**After a colour change in `model.py`:** run `make.py -- palette`, then render all.

## Rules for the art

- Colours come from section 5 of `SPEC.md`. No writing anywhere, and plain coins.
- He has no arms or hands, and he is not a copy of an existing character.
- His size shows how he feels. Slim he is thin, wrinkled and gloomy, in a funny way: he sighs, and a moth flies out. Normal
  he is calm and curious. Round he is fat, full of coins and full of energy. He is never really sick, and never cries.
- In quiet mode he is calm and gentle in every size, and never gloomy.
- All clips together stay under about 35 MB. He is made 448 pixels wide for that.
- Every clip that does not loop starts and ends in the resting pose of its size.
