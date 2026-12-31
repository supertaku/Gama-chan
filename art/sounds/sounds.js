// Gama-chan's own icon sounds: each copies what its icon does, low and soft. render(name, context) plays one
// into an audio context. The files in app/src/main/res/raw are made from this, 22,050 Hz, one channel.
// The other sounds come from the Jiggicons library.
let ac, out;
const tone=(t,f,d,g,type='sine',to=f)=>{f*=.5;to*=.5;d*=1.25;const o=ac.createOscillator(),a=ac.createGain();o.type=type;o.frequency.setValueAtTime(f,t);o.frequency.exponentialRampToValueAtTime(to,t+d);a.gain.setValueAtTime(.0001,t);a.gain.exponentialRampToValueAtTime(g,t+.004);a.gain.exponentialRampToValueAtTime(.0001,t+d);o.connect(a).connect(out);o.start(t);o.stop(t+d+.02)};
const warm=new Float32Array(1024).map((_,i)=>Math.tanh(1.8*(i/511.5-1)));
let buf;const hiss=(t,d,f,g,q=1.2,to=f)=>{f*=.42;to*=.42;d*=1.2;if(!buf){buf=ac.createBuffer(1,ac.sampleRate,ac.sampleRate);const b=buf.getChannelData(0);for(let i=0;i<b.length;i++)b[i]=Math.random()*2-1}const s=ac.createBufferSource(),b=ac.createBiquadFilter(),a=ac.createGain();s.buffer=buf;b.type='bandpass';b.Q.value=q;b.frequency.setValueAtTime(f,t);b.frequency.exponentialRampToValueAtTime(to,t+d);a.gain.setValueAtTime(.0001,t);a.gain.exponentialRampToValueAtTime(g,t+Math.min(.006,d/3));a.gain.exponentialRampToValueAtTime(.0001,t+d);s.connect(b).connect(a).connect(out);s.start(t,Math.random()*.5,d+.02)};
const knock=(t,f,g)=>{tone(t,f,.07,g,'sine',f*.72);hiss(t,.018,f*4,g*.5)};
const click=(t,f,g)=>{hiss(t,.016,f,g,2.5);tone(t,f*.6,.03,g*.25,'triangle')};
const coin=(t,g)=>{[2093,3140,4720].forEach((f,i)=>tone(t,f,.34-i*.08,g/(i+1.4)))};
const S={
home:['Home','The house hops: a deep double knock on a wooden door',-.8,t=>{knock(t,330,.5);knock(t+.085,415,.4)}],
accounts:['Accounts','The wallet opens: leather, then the clasp',-.4,t=>{hiss(t,.09,900,.3,.8,1700);click(t+.1,3200,.5)}],
plus:['Add (+)','The purse pops open: a round, low pop upward',0,t=>{tone(t,380,.1,.45,'sine',860);click(t,2600,.3)}],
plan:['Plan','Three ticks are written: three pencil strokes',.4,t=>[0,.075,.15].forEach((d,i)=>hiss(t+d,.045,2600+i*500,.32,1.6,4200+i*500))],
history:['History','The clock turns back: tick, tock',.8,t=>{click(t,3000,.55);click(t+.13,2100,.5)}],
eye:['Hide amounts','The eye blinks: a muffled drop',.45,t=>tone(t,620,.12,.36,'sine',290)],
settings:['Settings','Two knobs slide: two low notches',.85,t=>{click(t,1900,.45);click(t+.07,2500,.45)}],
purse:['Safe to spend','The two clasp balls part: a metal snap, then cloth',0,t=>{click(t,3600,.55);tone(t,1480,.11,.12);hiss(t+.05,.16,700,.22,.7,1500)}],
search:['Search','The glass leans in: a low, smooth glide',-.4,t=>tone(t,1180,.18,.2,'sine',1760)],
calendar:['Calendar','A page lifts: a paper flick',-.1,t=>hiss(t,.13,1500,.42,.7,5200)],
stats:['Statistics','Three bars jump: three rising plucks',.2,t=>[523,659,784].forEach((f,i)=>tone(t+i*.065,f,.16,.27,'triangle'))],
form:['Full form','The pencil writes: a short scribble',.4,t=>[0,.05,.1,.15].forEach((d,i)=>hiss(t+d,.04,i%2?3000:4100,.24,2))],
camera:['Receipt camera','The lens closes: a quiet shutter',.7,t=>{click(t,2300,.55);hiss(t+.03,.05,1300,.3);click(t+.09,1700,.45)}],
send:['Check entry','The arrow jumps up: a light swoosh',.8,t=>hiss(t,.16,700,.36,1.1,3600)],
save:['Saved','A coin drops into Gama-chan: a heavy clink, then a deep gulp',-.35,t=>{coin(t,.26);tone(t+.2,240,.12,.4,'sine',150)}],
gama:['Tap Gama-chan','A low, friendly croak',-.6,t=>[0,.05,.1].forEach((d,i)=>tone(t+d,170+i*22,.05,.4,'triangle',215+i*22))],
theme:['Light or dark by shaking','Two notes: up for light, down for dark',0,t=>{tone(t,523,.22,.24);tone(t+.1,784,.32,.22)}]};

const OURS = ['accounts', 'plus', 'plan', 'history', 'settings', 'purse', 'search', 'stats', 'camera', 'save', 'gama', 'theme'];
function render(name, context) {
  ac = context; buf = null;
  const w = ac.createWaveShaper(), lp = ac.createBiquadFilter(), ls = ac.createBiquadFilter(), m = ac.createGain();
  w.curve = warm; lp.type = 'lowpass'; lp.frequency.value = 2000; lp.Q.value = .5;
  ls.type = 'lowshelf'; ls.frequency.value = 260; ls.gain.value = 7; m.gain.value = .5;
  m.connect(ls).connect(w).connect(lp).connect(ac.destination); out = m;
  tone(.002, 300, .1, name == 'theme' || name == 'search' ? .2 : .42, 'sine', 170);
  S[name][3](.002);
}
