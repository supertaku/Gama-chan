"""Prints the hand-over table (file, length, loop, size) for the app task."""
import os
import sys

sys.dont_write_bytecode = True
HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
import clips
import webp

total = 0
print("| Clip | Plays | Length | Slim / normal / round kB, or of its only size |")
print("|---|---|---|---|")
for name in clips.CLIPS:
    if name in clips.RESIZE:
        files = [f"gama_{name}"]
    else:
        files = [f"gama_{name}_{k}" for k in clips.sizes(name)]
    size = []
    for f in files:
        for tail in (".webp", "_still.webp"):
            n = os.path.getsize(os.path.join(HERE, "export", f + tail))
            total += n
            if tail == ".webp":
                size.append(str(round(n / 1000)))
    _, dur, loop, _ = clips.CLIPS[name]
    print(f"| `{name}` | {'loops' if loop else 'once'} | {dur:.1f} s | {' / '.join(size)} |")
print(f"\nTotal: {total / 1e6:.1f} MB")
