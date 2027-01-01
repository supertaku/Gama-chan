"""Builds the page that plays every finished clip, twice.

review.html            plays the files in export/, so keep the two together
work/gama-review.html  the same page with all clips inside it, to send to someone
"""
import base64
import json
import os
import sys

sys.dont_write_bytecode = True
HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
import clips

ROWS = [
    ("Everyday", [("idle", "Resting", "Slow breathing and a blink"),
                  ("look_around", "Looks around", "Glances to each side, clasp jingles"),
                  ("entry_logged", "Entry logged", "Catches a coin, snaps shut, nods"),
                  ("poked", "Poked", "Squishes, bounces back, looks pleased")]),
    ("Money", [("comfortable", "Comfortable", "Happy hop, belly jiggles"),
               ("careful", "Careful", "Clasp stays shut, small calm steps"),
               ("rounder", "Gets rounder", "Puffs up one size, with stars"),
               ("slimmer", "Gets slimmer", "Shivers, slumps and sighs")]),
    ("Moments", [("big_purchase", "Big purchase", "A coin shoots out and he flinches"),
                 ("bill_due", "Bill due", "A blank slip pops out and he peeks at it"),
                 ("payday", "Payday", "Coins rain in, then he spins"),
                 ("money_back", "Money back", "A coin hops back into his mouth"),
                 ("welcome_back", "Welcome back", "Wakes up, stretches, hops"),
                 ("quiet", "Quiet", "Sits still with a gentle look")]),
    ("Extras", [("goal_reached", "Goal reached", "Proud hop, sparkle on the clasp"),
                ("coin_count", "Coin count", "Shakes so the coins jingle, then checks"),
                ("sleeping", "Sleeping", "Asleep, slow breathing"),
                ("morning", "Morning", "Wakes up with the sun"),
                ("drowsy", "Late at night", "Can hardly keep his eyes open")]),
    ("Money, more", [("budget_low", "Budget low", "Looks into himself, worried"),
                     ("bill_paid", "Bill paid", "A deep breath of relief"),
                     ("loan_done", "Loan finished", "Spins and hops, hearts and stars")]),
    ("When touched", [("dizzy", "Dizzy", "After too many pokes"),
                      ("squish", "Squished", "When he is held down"),
                      ("watch", "Watches", "Follows what is being typed below")]),
    ("By himself, slim", [("sigh", "Sighs", "Slumps and lets out a sigh"),
                          ("moth", "A moth", "Opens up, and only a moth comes out"),
                          ("one_coin", "One coin", "Looks at his only coin")]),
    ("By himself, normal", [("hum", "Hums", "Sways, with notes"),
                            ("stretch", "Stretches", "Up, and down again")]),
    ("By himself, round", [("bounce", "Bounces", "He has too much energy"),
                           ("jingle", "Jingles", "Wiggles so the coins ring"),
                           ("strut", "Struts", "Stamps proudly on the spot")]),
]
PAGE = """<!doctype html><html lang="en"><meta charset="utf-8"><title>Gama-chan: all animations</title>
<meta name="viewport" content="width=device-width,initial-scale=1">
<style>
:root{--bg:#F6F8F5;--ink:#0E1512;--soft:#51615A;--line:#D5DDD6;--go:#0B5C43}
body.dark{--bg:#0E1512;--ink:#F6F8F5;--soft:#A3B3AB;--line:#26322D;--go:#6FCF9B}
*{box-sizing:border-box}body{margin:0;background:var(--bg);color:var(--ink);font:16px/1.45 system-ui,"Segoe UI",sans-serif}
header{position:sticky;top:0;z-index:2;background:var(--bg);border-bottom:1px solid var(--line);padding:12px 20px;
display:flex;gap:12px 20px;align-items:center;flex-wrap:wrap}
h1{font-size:20px;margin:0}header p{margin:0;color:var(--soft);flex:1;min-width:220px}
button{font:inherit;color:var(--go);background:none;border:1.5px solid var(--go);border-radius:8px;padding:8px 14px;cursor:pointer}
button:focus-visible{outline:3px solid var(--go);outline-offset:2px}
main{max-width:940px;margin:0 auto;padding:8px 20px 60px}h2{font-size:17px;color:var(--go);margin:32px 0 0}
section{display:grid;grid-template-columns:210px repeat(3,minmax(0,1fr));gap:8px;align-items:center;border-bottom:1px solid var(--line);padding:10px 0}
section h3{margin:0;font-size:17px}section p{margin:2px 0 0;color:var(--soft);font-size:15px}
figure{margin:0;text-align:center;font-size:14px;color:var(--soft)}img{width:100%;max-width:230px;aspect-ratio:1;display:block;margin:auto}
@media(max-width:700px){section{grid-template-columns:repeat(3,minmax(0,1fr))}section>div{grid-column:1/-1}}
</style><header><h1>Gama-chan</h1><p>All %d animations. Tell me the number of anything you want changed.</p>
<button id="b" type="button">Show on dark</button></header><main id="m"></main>
<script>const DATA=__DATA__;
const m=document.getElementById('m'),b=document.getElementById('b');
b.onclick=()=>{const d=document.body.classList.toggle('dark');b.textContent=d?'Show on light':'Show on dark'};
const blob=s=>new Blob([Uint8Array.from(atob(s),c=>c.charCodeAt(0))],{type:'image/webp'});
const plays=new Map();let turn=0;
function play(i){const o=plays.get(i);if(!o)return;if(o.blob){if(i.src)URL.revokeObjectURL(i.src);i.src=URL.createObjectURL(o.blob)}else i.src=o.path+'?'+(++turn);
clearTimeout(o.t);if(!o.loop)o.t=setTimeout(()=>play(i),o.ms+900)}
const seen=new IntersectionObserver(es=>es.forEach(e=>{const o=plays.get(e.target);if(e.isIntersecting)play(e.target);else clearTimeout(o.t)}),{rootMargin:'80px'});
let n=0;for(const[g,rows]of DATA){const h=document.createElement('h2');h.textContent=g;m.append(h);
for(const r of rows){n++;const s=document.createElement('section'),d=document.createElement('div');
const t=document.createElement('h3');t.textContent=n+'. '+r.title;const p=document.createElement('p');p.textContent=r.text;d.append(t,p);s.append(d);
for(const c of r.clips){const f=document.createElement('figure'),i=new Image();i.alt=r.title+', '+c.label;
plays.set(i,{blob:c.data?blob(c.data):null,path:c.path,ms:r.ms,loop:r.loop});f.append(i,c.label);s.append(f);seen.observe(i)}m.append(s)}}
</script></html>"""


def build(inside):
    data = []
    for group, rows in ROWS:
        out = []
        for name, title, text in rows:
            if name == "rounder":
                files = [("rounder_slim_to_normal", "slim to normal"), ("rounder_normal_to_round", "normal to round")]
            elif name == "slimmer":
                files = [("slimmer_round_to_normal", "round to normal"), ("slimmer_normal_to_slim", "normal to slim")]
            else:
                files = [(f"{name}_{k}", k) for k in clips.sizes(name)]
            clip = name if name in clips.CLIPS else files[0][0]
            pics = []
            for f, label in files:
                pic = dict(label=label, path=f"export/gama_{f}.webp")
                if inside:
                    with open(os.path.join(HERE, pic.pop("path")), "rb") as h:
                        pic["data"] = base64.b64encode(h.read()).decode()
                pics.append(pic)
            out.append(dict(title=title, text=text, ms=round(clips.CLIPS[clip][1] * 1000),
                            loop=clips.CLIPS[clip][2], clips=pics))
        data.append((group, out))
    return PAGE.replace("%d animations", "%d animations" % sum(len(r) for _, r in ROWS)).replace("__DATA__", json.dumps(data))


for path, inside in (("review.html", False), (os.path.join("work", "gama-review.html"), True)):
    os.makedirs(os.path.join(HERE, "work"), exist_ok=True)
    with open(os.path.join(HERE, path), "w", encoding="utf-8", newline="\n") as f:
        f.write(build(inside))
print("DONE review pages")
