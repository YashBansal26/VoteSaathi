/* VoteSaathi front end. Talks to the Spring Boot REST API. */
{
const SYM={
kite:'<svg viewBox="0 0 40 40"><path d="M20 3 33 17 20 29 7 17Z" fill="#ff7a1a"/><path d="M20 3V29M7 17H33" stroke="#7a2e00" stroke-width="1.4"/><path d="M20 29q-4 4 0 6t0 4" stroke="#333" fill="none" stroke-width="1.5"/></svg>',
lantern:'<svg viewBox="0 0 40 40"><path d="M14 6h12M20 2v4" stroke="#333" stroke-width="2"/><rect x="11" y="9" width="18" height="24" rx="4" fill="#ffd24a" stroke="#6b4b00" stroke-width="2"/><path d="M20 15c3 4 3 8 0 11-3-3-3-7 0-11Z" fill="#ff5a1a"/><rect x="12" y="33" width="16" height="4" rx="1" fill="#6b4b00"/></svg>',
boat:'<svg viewBox="0 0 40 40"><path d="M20 5v22" stroke="#333" stroke-width="2"/><path d="M21 7 32 25H21Z" fill="#2a8fd6"/><path d="M4 27h32l-5 8H9Z" fill="#7a4a22"/></svg>',
bell:'<svg viewBox="0 0 40 40"><path d="M20 5c-7 0-10 6-10 13v7l-4 5h28l-4-5v-7c0-7-3-13-10-13Z" fill="#d9a400" stroke="#6b5100" stroke-width="1.6"/><circle cx="20" cy="33" r="3.4" fill="#6b5100"/></svg>',
book:'<svg viewBox="0 0 40 40"><path d="M4 9c6-2 11-1 16 3v22c-5-4-10-5-16-3Z" fill="#2f9e6a"/><path d="M36 9c-6-2-11-1-16 3v22c5-4 10-5 16-3Z" fill="#1f7a50"/></svg>',
star:'<svg viewBox="0 0 40 40"><path d="M20 3l5 11 12 1-9 8 3 12-11-6-11 6 3-12-9-8 12-1Z" fill="#7d3cc8"/></svg>',
nota:'<svg viewBox="0 0 40 40"><rect x="5" y="5" width="30" height="30" rx="3" fill="none" stroke="#222" stroke-width="2.5"/><path d="M12 12 28 28M28 12 12 28" stroke="#222" stroke-width="3"/></svg>'};
const COL={kite:'#ff9933',lantern:'#5c6bc0',boat:'#26a69a',bell:'#e0b100',book:'#ab47bc',star:'#ef5350',nota:'#78909c'};
const SYMNAME={kite:'Kite',lantern:'Lantern',boat:'Boat',bell:'Bell',book:'Book',star:'Star',nota:'Cross'};
const LINE=['#ff9933','#5c6bc0','#26a69a','#ef5350','#ab47bc'];
const IC={
shield:'<path d="M12 3 4 6v6c0 5 3.4 8.4 8 9 4.6-.6 8-4 8-9V6Z"/><path d="m9 12 2 2 4-4"/>',
one:'<circle cx="12" cy="8" r="4"/><path d="M4 21c0-4 3.6-7 8-7s8 3 8 7"/>',
lock:'<rect x="5" y="11" width="14" height="10" rx="2"/><path d="M8 11V8a4 4 0 0 1 8 0v3"/>',
print:'<path d="M7 9V3h10v6"/><rect x="3" y="9" width="18" height="8" rx="2"/><path d="M7 14h10v7H7z"/>',
receipt:'<path d="M6 3h12v18l-3-2-3 2-3-2-3 2Z"/><path d="M9 8h6M9 12h6"/>',
chain:'<path d="M10 14a4 4 0 0 0 5.6 0l3-3a4 4 0 0 0-5.6-5.6l-1 1"/><path d="M14 10a4 4 0 0 0-5.6 0l-3 3a4 4 0 0 0 5.6 5.6l1-1"/>',
lang:'<path d="M4 5h9M8.5 3v2M6 5c0 4 3 7 6 8M11 5c0 4-3 7-7 8"/><path d="m13 21 4-9 4 9M14.5 18h5"/>',
chart:'<path d="M4 20V10M10 20V4M16 20v-7M22 20H2"/>',
sun:'<circle cx="12" cy="12" r="4"/><path d="M12 2v2M12 20v2M4.9 4.9l1.4 1.4M17.7 17.7l1.4 1.4M2 12h2M20 12h2M4.9 19.1l1.4-1.4M17.7 6.3l1.4-1.4"/>',
moon:'<path d="M21 13A9 9 0 1 1 11 3a7 7 0 0 0 10 10Z"/>'};
Object.assign(IC,{pin:'<path d="M12 21s-7-6.2-7-11a7 7 0 0 1 14 0c0 4.8-7 11-7 11Z"/><circle cx="12" cy="10" r="2.5"/>',
 people:'<circle cx="9" cy="8" r="3.5"/><path d="M2 20c0-3.5 3-6 7-6s7 2.5 7 6"/><path d="M16 4.5a3.5 3.5 0 0 1 0 7M22 20c0-3-2-5.2-5-5.8"/>',
 audio:'<path d="M4 9v6h4l5 4V5L8 9Z"/><path d="M16.5 8.5a5 5 0 0 1 0 7M19 6a8.5 8.5 0 0 1 0 12"/>',
 doc:'<path d="M14 3H6v18h12V7Z"/><path d="M14 3v4h4M9 13h6M9 17h6"/>'});
const ic=(k,sz)=>`<svg viewBox="0 0 24 24" aria-hidden="true"${sz?` width="${sz}" height="${sz}" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"`:''}>${IC[k]}</svg>`;
const $=s=>document.querySelector(s),V=$('#view');
const esc=v=>String(v??'').replace(/[&<>"']/g,c=>({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c]));
const store={get(k){try{return localStorage.getItem(k)}catch(e){return null}},set(k,v){try{localStorage.setItem(k,v)}catch(e){}}};
const {t,tErr}=I18N;
const loc=()=>I18N.locale;
const fmtT=x=>new Date(x).toLocaleString(loc(),{day:'numeric',month:'short',hour:'2-digit',minute:'2-digit',timeZone:'Asia/Kolkata'});
const fmtD=x=>new Date(x).toLocaleDateString(loc(),{weekday:'short',day:'numeric',month:'short',year:'numeric',timeZone:'Asia/Kolkata'});
const nf=n=>Number(n).toLocaleString(loc());
const pc=(a,b)=>b?Math.round(a/b*1000)/10:0;
function money(n){if(n>=1e7)return'₹'+(n/1e7).toLocaleString(loc(),{maximumFractionDigits:2})+' '+t('crore');if(n>=1e5)return'₹'+(n/1e5).toLocaleString(loc(),{maximumFractionDigits:1})+' '+t('lakh');return'₹'+nf(n)}
function avatar(name,sz=64){let h=0;for(const ch of name)h=(h*31+ch.charCodeAt(0))%360;const ini=name.replace(/^Dr\.\s*/,'').split(/\s+/).map(w=>w[0]).slice(0,2).join('').toUpperCase();
 return`<svg class="avatar" width="${sz}" height="${sz}" viewBox="0 0 64 64" role="img" aria-label="${t('Placeholder photo of {n}',{n:esc(name)})}"><rect width="64" height="64" rx="14" fill="hsl(${h} 45% 42%)"/><circle cx="32" cy="25" r="11" fill="hsl(${h} 55% 78%)"/><path d="M12 60c2-12 10-18 20-18s18 6 20 18Z" fill="hsl(${h} 55% 78%)"/><text x="32" y="15" text-anchor="middle" font-size="9" font-weight="700" fill="#fff" font-family="Hind,sans-serif">${esc(ini)}</text></svg>`}
let officer=null,me=null,vs={step:'login'},toastT,elections=[];
const sel={results:'VS',cands:'VS',candC:null,office:'VS'};
function toast(m){const el=$('#toast');el.textContent=m;el.classList.add('on');clearTimeout(toastT);toastT=setTimeout(()=>el.classList.remove('on'),3400)}
function announce(m){const el=$('#sr');el.textContent='';setTimeout(()=>el.textContent=m,60)}

async function api(path,opt={}){
 const h={'Content-Type':'application/json'};if(officer)h['X-Officer-Token']=officer;if(vs.token)h['X-Voter-Token']=vs.token;
 let r;try{r=await fetch('/api'+path,{method:opt.body!==undefined?'POST':'GET',headers:h,body:opt.body!==undefined?JSON.stringify(opt.body):undefined})}catch(e){throw new Error('Cannot reach the VoteSaathi server.')}
 if(opt.blob){if(!r.ok){const d=await r.json().catch(()=>({}));throw Object.assign(new Error(d.error||'Request failed'),{status:r.status})}return r.blob()}
 const txt=await r.text();let d=null;try{d=txt?JSON.parse(txt):null}catch(e){}
 if(!r.ok)throw Object.assign(new Error(d&&d.error||'Request failed'),{status:r.status});return d}
function download(blob,name){const a=document.createElement('a');a.href=URL.createObjectURL(blob);a.download=name;document.body.append(a);a.click();a.remove();setTimeout(()=>URL.revokeObjectURL(a.href),4000)}
const loadElections=async()=>elections=await api('/elections');
const elName=id=>(elections.find(e=>e.id===id)||{}).name||id;
function beep(){try{const a=new(window.AudioContext||window.webkitAudioContext)(),o=a.createOscillator(),g=a.createGain();o.frequency.value=1250;g.gain.value=.08;o.connect(g).connect(a.destination);o.start();o.stop(a.currentTime+1.2)}catch(e){}}
const showErr=(sel,e)=>{const el=$(sel);if(el){el.textContent=tErr(e.message);announce(el.textContent)}};
const STATUS={OPEN:['open','Poll is open'],UPCOMING:['pend','Upcoming'],CLOSED:['closed','Poll is closed']};
const pill=s=>`<span class="pill ${STATUS[s][0]}"><i class="dot"></i>${t(STATUS[s][1])}</span>`;
function tabs(cur,attr){return`<div class="etabs" role="tablist">${elections.map(e=>`<button type="button" role="tab" class="etab" aria-selected="${e.id===cur}" data-${attr}="${e.id}"><b>${esc(t(e.typeLabel))}</b><span>${esc(e.name)}</span></button>`).join('')}</div>`}
function bindTabs(attr,fn){V.querySelectorAll(`[data-${attr}]`).forEach(b=>b.onclick=()=>fn(b.dataset[attr]))}

/* ---- captcha ---- */
const capHTML=p=>`<div class="captcha"><label for="${p}-cap" style="margin-top:0">${t('Type the characters you see')}</label><div class="capbox"><div class="capimg" id="${p}-img"></div><button type="button" class="iconbtn" id="${p}-ref" aria-label="${t('New captcha')}"><svg viewBox="0 0 24 24" width="20" height="20" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round"><path d="M20 11a8 8 0 1 0-2.3 5.7M20 4v7h-7"/></svg></button></div><input id="${p}-cap" maxlength="5" autocomplete="off" spellcheck="false" placeholder="${t('Captcha')}" aria-describedby="${p}-caphelp"><span class="hint" id="${p}-caphelp">${t('Not case-sensitive. Use the refresh button for a new image.')}</span></div>`;
const caps={};
async function loadCap(p){try{const c=await api('/captcha');caps[p]=c.id;$('#'+p+'-img').innerHTML=c.svg;$('#'+p+'-cap').value=''}catch(e){}}
function bindCap(p){$('#'+p+'-ref').onclick=()=>loadCap(p);return loadCap(p)}
const capVal=p=>({captchaId:caps[p],captcha:$('#'+p+'-cap').value.trim()});
function fieldErr(id,msg){const el=$('#'+id);if(!el)return!msg;el.setAttribute('aria-invalid',msg?'true':'false');let f=$('#'+id+'-err');if(!f){f=document.createElement('span');f.className='ferr';f.id=id+'-err';f.setAttribute('role','alert');(el.closest('.group')||el.closest('.check')||el).after(f);el.setAttribute('aria-describedby',[el.getAttribute('aria-describedby'),f.id].filter(Boolean).join(' '))}f.textContent=msg?t(msg):'';return!msg}
const age=dob=>{const d=new Date(dob),n=new Date();let a=n.getFullYear()-d.getFullYear();if(n<new Date(n.getFullYear(),d.getMonth(),d.getDate()))a--;return a};
const shield=ic('shield',18);

/* ---- home ---- */
const heroArt=`<svg viewBox="0 0 420 380" role="img" aria-label="${t('Ballot being cast into a ballot box')}">
 <defs><linearGradient id="bx" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#5c7cfa"/><stop offset="1" stop-color="#2c4bb7"/></linearGradient><linearGradient id="bt" x1="0" y1="0" x2="1" y2="1"><stop offset="0" stop-color="#9fb2ff"/><stop offset="1" stop-color="#6a84f0"/></linearGradient></defs>
 <ellipse cx="210" cy="344" rx="150" ry="18" fill="#000" opacity=".25"/>
 <path d="M90 170h240v160a14 14 0 0 1-14 14H104a14 14 0 0 1-14-14Z" fill="url(#bx)"/>
 <path d="M70 140h280l-20 30H90Z" fill="url(#bt)"/>
 <rect x="150" y="148" width="120" height="10" rx="5" fill="#0d1440"/>
 <g><rect x="166" y="40" width="88" height="116" rx="6" fill="#fff" transform="rotate(-6 210 98)"/>
 <g transform="rotate(-6 210 98)"><rect x="180" y="58" width="60" height="7" rx="3.5" fill="#dfe3ff"/><rect x="180" y="74" width="44" height="7" rx="3.5" fill="#dfe3ff"/><circle cx="210" cy="112" r="20" fill="#ff9933"/><path d="m199 112 8 8 14-15" stroke="#fff" stroke-width="5" fill="none" stroke-linecap="round" stroke-linejoin="round"/></g></g>
 <rect x="130" y="220" width="160" height="56" rx="12" fill="#ffffff" opacity=".14"/>
 <text x="210" y="256" text-anchor="middle" font-family="Hind,sans-serif" font-weight="700" font-size="24" fill="#fff">VOTE</text>
 <g fill="#ffd28a"><circle cx="64" cy="70" r="5"/><circle cx="350" cy="56" r="4"/><circle cx="372" cy="210" r="6"/><circle cx="46" cy="230" r="4"/></g>
 <g transform="translate(300 250)"><rect width="104" height="70" rx="10" fill="#fff"/><rect x="10" y="12" width="56" height="6" rx="3" fill="#c5cdf5"/><text x="10" y="44" font-family="Hind,monospace" font-weight="700" font-size="15" fill="#3a5bc7">7F3A-91C2</text><circle cx="86" cy="16" r="8" fill="#4caf50"/><path d="m82 16 3 3 5-6" stroke="#fff" stroke-width="2" fill="none"/></g>
</svg>`;
async function renderHome(){
 let s={electors:0,receipts:0,elections:[]};try{s=await api('/stats')}catch(e){}
 const open=s.elections.filter(x=>x.election.status==='OPEN').length,votes=s.elections.reduce((a,x)=>a+x.votesCast,0);
 const F=[['shield','Verified identity','EPIC number, date of birth, a one-time password by SMS or email, and a captcha before any ballot opens.'],['one','One person, one vote','Each EPIC can vote once in each election. The database itself refuses a second vote.'],['lock','Secret ballot','Your choice is stored apart from your identity, so nobody can see who you voted for.'],['people','Know your candidates','Education, assets, liabilities and criminal cases from each candidate\'s affidavit.'],['pin','Find your polling booth','Booth name, address, part number and a map, plus a printable voter slip.'],['audio','Accessible to all','Screen-reader labels, larger text and an audio ballot you can use with the keyboard.']];
 const H=[['Register','Apply online with your details. The election office approves and issues your EPIC number.'],['Sign in','Enter your EPIC, date of birth and captcha, then the OTP sent to your mobile or email.'],['Vote','Choose an open election, press the blue button next to your candidate and check the VVPAT slip.'],['Verify','Keep your receipt code and check it on the bulletin board. Results come after each poll closes.']];
 V.innerHTML=`<section class="hero band"><div class="wrap herog"><div>
  <span class="pill ${open?'open':'closed'}"><i class="dot"></i>${t('{n} elections open now',{n:open})}</span>
  <h1 style="margin-top:14px">${t('Your vote matters')}</h1>
  <p class="lede">${t('Secure, transparent and accessible voting for India, from voter registration to the final count.')}</p>
  <div class="row"><a class="btn light" href="#vote">${t('Vote now')} →</a><a class="btn ghost onhero" href="#booth">${t('Find my booth')}</a></div>
 </div><div class="heroart">${heroArt}</div></div></section>
 <div class="wrap"><div class="stats">
  <div class="stat"><b>${nf(s.electors)}</b><span>${t('Electors on roll')}</span></div>
  <div class="stat"><b>${nf(votes)}</b><span>${t('Votes cast')}</span></div>
  <div class="stat"><b>${nf(s.elections.length)}</b><span>${t('Elections')}</span></div>
  <div class="stat"><b>${nf(s.receipts)}</b><span>${t('Receipts published')}</span></div></div></div>
 <section class="band"><div class="wrap"><div class="sechead"><h2>${t('Elections')}</h2><p class="lede" style="margin-inline:auto">${t('Each election has its own schedule. All times are Indian Standard Time.')}</p></div>
  <div class="egrid">${s.elections.map(({election:e,votesCast})=>`<article class="card ecard"><div class="ehead"><span class="etype">${esc(t(e.typeLabel))}</span>${pill(e.status)}</div><h3>${esc(e.name)}</h3><p class="note">${esc(e.body)}</p>
   <p class="sched">${ic('chart',16)} ${fmtT(e.start)} – ${fmtT(e.end)}</p><p class="note">${t('{n} votes cast',{n:nf(votesCast)})} · ${t('{n} constituencies',{n:e.constituencies})}</p>
   <div class="row">${e.status==='OPEN'?`<a class="btn sm" href="#vote">${t('Vote')}</a>`:''}<a class="btn ghost sm" href="#candidates" data-ce="${e.id}">${t('Candidates')}</a><a class="btn ghost sm" href="#results" data-re="${e.id}">${t('Results')}</a></div></article>`).join('')}</div></div></section>
 <section class="band" style="padding-top:0"><div class="wrap"><div class="sechead"><h2>${t('Why choose VoteSaathi?')}</h2></div>
  <div class="features">${F.map(([k,h,p])=>`<div class="feat"><div class="ic">${ic(k)}</div><h3>${t(h)}</h3><p>${t(p)}</p></div>`).join('')}</div></div></section>
 <section class="band" style="padding-top:0"><div class="wrap"><div class="sechead"><h2>${t('How it works')}</h2></div>
  <div class="how">${H.map(([h,p],i)=>`<div class="step"><div class="n">${i+1}</div><h3>${t(h)}</h3><p>${t(p)}</p></div>`).join('')}</div></div></section>`;
 V.querySelectorAll('[data-ce]').forEach(a=>a.onclick=()=>{sel.cands=a.dataset.ce;sel.candC=null});
 V.querySelectorAll('[data-re]').forEach(a=>a.onclick=()=>{sel.results=a.dataset.re});
}

/* ---- vote ---- */
function steps(on){return'<ol class="steps" aria-label="'+t('Progress')+'">'+['Identify','OTP','Election','Ballot','VVPAT','Receipt'].map((l,i)=>`<li class="${i===on?'on':i<on?'done':''}" ${i===on?'aria-current="step"':''}>${i<on?'✓ ':''}${i+1}. ${t(l)}</li>`).join('')+'</ol>'}
function voterStrip(v){return`<div class="card vstrip"><div><b>${t('Voter')}</b>${esc(v.name)}</div><div><b>${t('EPIC no.')}</b>${esc(v.epicMasked)}</div><div><b>${t('Assembly constituency')}</b>${esc(v.assembly)}</div><div><b>${t('Polling station')}</b>${esc(v.pollingStation)} · ${t('Part {n}',{n:v.partNo})}</div></div>`}
let audio={on:false,sel:-1,cands:[]};
/* ---- voice reader (browser speech synthesis, Hindi and English; nothing leaves the device) ----
   The reading language can differ from the screen language. If Hindi is chosen but the device has no Hindi voice,
   the English text is read instead, because an English voice reading Devanagari says nothing useful. */
const RATES=[[.75,'Slow'],[.95,'Normal'],[1.2,'Fast']];
const VOICE={lang:store.get('vs-voice')||'',rate:[0,1,2].includes(+store.get('vs-rate'))&&store.get('vs-rate')!==null?+store.get('vs-rate'):1};
function voices(){try{return speechSynthesis.getVoices()}catch(e){return[]}}
function findVoice(l){const all=voices(),low=v=>v.lang.toLowerCase().replace('_','-');return l==='hi'?all.find(v=>low(v).startsWith('hi')):(all.find(v=>low(v)==='en-in')||all.find(v=>low(v).startsWith('en')))}
function wantVoice(){return VOICE.lang||I18N.lang}
function noHindiVoice(){return wantVoice()==='hi'&&voices().length>0&&!findVoice('hi')}
function sayLang(){return noHindiVoice()?'en':wantVoice()}
function ts(s,v){return I18N.tIn(sayLang(),s,v)}
function chunks(txt){const out=[];for(const part of String(txt).split(/(?<=[.!?।])\s+|\n+/)){const p=part.trim();if(!p)continue;if(out.length&&(out[out.length-1]+' '+p).length<180)out[out.length-1]+=' '+p;else out.push(p)}return out}
function speak(txt,lang){try{const s=window.speechSynthesis;if(!s)return;s.cancel();const l=lang||sayLang(),v=findVoice(l);
 for(const c of chunks(txt)){const u=new SpeechSynthesisUtterance(c);u.lang=l==='hi'?'hi-IN':'en-IN';if(v)u.voice=v;u.rate=RATES[VOICE.rate][0];s.speak(u)}}catch(e){}}
function hush(){try{speechSynthesis.cancel()}catch(e){}}
try{speechSynthesis.getVoices();speechSynthesis.addEventListener('voiceschanged',()=>{if(current==='vote'&&vs.step==='ballot'&&audio.on)renderVote()})}catch(e){}
function candSpeech(k,i,tr=t){return k.party.code==='NOTA'?tr('Number {i}. None of the above.',{i:i+1}):tr('Number {i}. {n}, {p}, symbol {s}.',{i:i+1,n:k.name,p:tr(k.party.name),s:tr(SYMNAME[k.party.symbol])})}
const candSay=(k,i)=>candSpeech(k,i,ts);
function readBallot(){const c=vs.cons;speak(ts('Audio ballot. {e}. {c}.',{e:vs.election.name,c:c.name})+' '+c.candidates.map(candSay).join(' ')+' '+ts('Press a number to choose, then Enter to vote.'))}
const BALLOT_HELP='Keyboard: number keys or the up and down arrows to hear a candidate, Enter to vote for them, R to repeat the list, H for help, Esc to stop.';
async function renderVote(){
 if(vs.step==='login'){
  let sample=[];try{sample=await api('/demo/voters')}catch(e){}
  V.innerHTML=`<section class="auth band"><div class="wrap">${steps(0)}<div class="grid"><div><h1>${t('Cast your vote from anywhere, counted exactly once')}</h1><p class="lede">${t('Sign in with your EPIC (Voter ID) number and date of birth. We send a one-time password to your registered mobile or email, then show the elections you can vote in.')}</p>
  <div class="demo"><b>${t('Sample voters for this demo:')}</b><div class="chips">${sample.map(v=>`<button type="button" class="chip" data-e="${esc(v.epic)}" data-d="${esc(v.dob)}">${esc(v.epic)}</button>`).join('')}</div></div></div>
  <form class="card authcard" id="f" novalidate><span class="badge">${shield} ${t('Secure sign-in')}</span><h2>${t('Identify yourself')}</h2>
   <label for="epic">${t('EPIC number')}</label><input id="epic" autocomplete="off" placeholder="NVP1024581" maxlength="10" style="text-transform:uppercase" aria-describedby="epic-h"><span class="hint" id="epic-h">${t('3 letters followed by 7 digits')}</span>
   <label for="dob">${t('Date of birth')}</label><input id="dob" type="date">
   ${capHTML('vc')}
   <p class="err" id="e" role="alert"></p><button class="btn" style="width:100%">${t('Send OTP')}</button>
  </form></div></div></section>`;
  bindCap('vc');
  V.querySelectorAll('[data-e]').forEach(b=>b.onclick=()=>{$('#epic').value=b.dataset.e;$('#dob').value=b.dataset.d;fieldErr('epic');fieldErr('dob');$('#vc-cap').focus()});
  $('#epic').oninput=e=>{e.target.value=e.target.value.toUpperCase().replace(/[^A-Z0-9]/g,'')};
  $('#f').onsubmit=async e=>{e.preventDefault();$('#e').textContent='';
   const ok=[fieldErr('epic',/^[A-Z]{3}\d{7}$/.test($('#epic').value)?'':'An EPIC number is 3 letters and 7 digits.'),fieldErr('dob',$('#dob').value?'':'Enter your date of birth.'),fieldErr('vc-cap',$('#vc-cap').value.trim().length===5?'':'Type the 5 captcha characters.')].every(Boolean);
   if(!ok){V.querySelector('[aria-invalid=true]').focus();return}
   try{const r=await api('/auth/otp',{body:{epic:$('#epic').value,dob:$('#dob').value,...capVal('vc')}});vs={step:'otp',otp:r};renderVote()}catch(x){showErr('#e',x);loadCap('vc')}};
 }else if(vs.step==='otp'){
  const o=vs.otp,where=o.channel==='email'?t('Sent by email to {h}.',{h:esc(o.destinationHint)}):o.channel==='sms'?t('Sent by SMS to {h}.',{h:esc(o.destinationHint)}):t('Sent to the mobile number registered with this EPIC, {h}.',{h:esc(o.destinationHint)});
  V.innerHTML=`<section class="auth band"><div class="wrap">${steps(1)}<form class="card authcard" id="f" novalidate><span class="badge">${t('Step 2 of 6')}</span><h2>${t('Enter the one-time password')}</h2><p class="note" style="text-align:center">${where}</p>
  <label for="otp">${t('6-digit OTP')}</label><input id="otp" inputmode="numeric" maxlength="6" autocomplete="one-time-code" style="letter-spacing:.4em;font-size:22px;text-align:center">
  <p class="err" id="e" role="alert"></p><div class="row"><button class="btn" style="flex:1">${t('Verify')}</button><button type="button" class="btn ghost" id="back">${t('Back')}</button></div>
  ${o.demoOtp?`<div class="demo">${t('Demo only: no SMS or email service is set up, so the OTP is shown here:')} <b>${esc(o.demoOtp)}</b></div>`:''}</form></div></section>`;
  $('#otp').focus();$('#otp').oninput=e=>{e.target.value=e.target.value.replace(/\D/g,'')};
  $('#back').onclick=()=>{vs={step:'login'};renderVote()};
  $('#f').onsubmit=async e=>{e.preventDefault();if($('#otp').value.length!==6)return fieldErr('otp','Enter all 6 digits.');fieldErr('otp');
   try{const g=await api('/auth/verify',{body:{sessionId:vs.otp.sessionId,otp:$('#otp').value}});vs={step:g.face==='PENDING'?'face':'choose',token:g.voterToken,voter:g.voter,ballots:g.ballots,faceRequired:g.faceRequired};renderVote()}
   catch(x){if(x.status===410){vs={step:'login'};await renderVote()}showErr('#e',x)}};
 }else if(vs.step==='face'){
  return window.VSX&&VSX.renderFace?VSX.renderFace():(vs.step='choose',renderVote());
 }else if(vs.step==='choose'){
  try{const s=await api('/voter/session');vs.ballots=s.ballots;if(s.face==='PENDING'){vs.step='face';return renderVote()}}catch(x){if(x.status===401){vs={step:'login'};return renderVote()}}
  V.innerHTML=`<section class="band"><div class="wrap">${steps(2)}${voterStrip(vs.voter)}<div class="sec"><h2>${t('Choose an election')}</h2><p class="note">${t('You can vote once in each open election. Your session ends after 15 minutes.')}</p>
  <div class="egrid">${vs.ballots.map(b=>`<article class="card ecard"><div class="ehead"><span class="etype">${esc(t(b.typeLabel))}</span>${b.voted?`<span class="pill open">✓ ${t('Voted')}</span>`:pill(b.status)}</div><h3>${esc(b.electionName)}</h3><p class="note">${esc(b.constituencyNumber)} · ${esc(b.constituencyName)}</p><p class="sched">${fmtT(b.start)} – ${fmtT(b.end)}</p>
   <div class="row">${b.status==='OPEN'&&!b.voted?`<button class="btn" data-go="${b.electionId}">${t('Open ballot')}</button>`:''}<a class="btn ghost sm" href="#candidates" data-ce="${b.electionId}" data-cc="${b.constituencyId}">${t('Know your candidates')}</a></div></article>`).join('')}</div>
  <div class="row"><button class="btn ghost" id="out">${t('Sign out')}</button></div></div></div></section>`;
  V.querySelectorAll('[data-go]').forEach(b=>b.onclick=async()=>{const d=await api('/elections/'+b.dataset.go),opt=vs.ballots.find(x=>x.electionId===b.dataset.go);vs.election=d.election;vs.cons=d.constituencies.find(c=>c.id===opt.constituencyId);vs.step='ballot';vs.choice=undefined;audio={on:store.get('vs-audio')==='1',sel:-1,cands:vs.cons.candidates};if(audio.on&&wantVoice()==='hi')await I18N.ensureHi();renderVote();if(audio.on)readBallot()});
  V.querySelectorAll('[data-ce]').forEach(a=>a.onclick=()=>{sel.cands=a.dataset.ce;sel.candC=a.dataset.cc});
  $('#out').onclick=async()=>{try{await api('/voter/logout',{body:{}})}catch(e){}vs={step:'login'};renderVote()};
 }else if(vs.step==='ballot'||vs.step==='vvpat'){
  const c=vs.cons;
  V.innerHTML=`<section class="band"><div class="wrap">${steps(vs.step==='ballot'?3:4)}${voterStrip(vs.voter)}<div class="sec"><h2>${esc(vs.election.name)}</h2><p class="lede" style="margin:0">${t('Press the blue button next to your choice')}</p><p class="note">${t('Like a real EVM, one press casts your vote immediately. Check the VVPAT slip on the right.')}</p>
  <div class="row" style="margin-top:6px"><button class="btn ghost sm" id="aud" aria-pressed="${audio.on}">${ic('audio',18)} ${t(audio.on?'Audio ballot on':'Audio ballot')}</button><a class="btn ghost sm" href="#candidates" id="kyc">${t('Know your candidates')}</a></div>
  <div class="row voicebar" ${audio.on?'':'hidden'}><button class="btn ghost sm" id="vlang" type="button">${t('Voice: {l}',{l:wantVoice()==='hi'?'हिंदी':'English'})}</button><button class="btn ghost sm" id="vrate" type="button">${t('Speed: {s}',{s:t(RATES[VOICE.rate][1])})}</button><button class="btn ghost sm" id="vagain" type="button">${t('Read again')}</button></div>
  ${audio.on&&noHindiVoice()?`<p class="note warnt">${t('This device has no Hindi voice installed, so the ballot is read in English. Chrome and Edge include Hindi voices.')}</p>`:''}
  <p class="note" id="audhelp" ${audio.on?'':'hidden'}>${t(BALLOT_HELP)}</p>
  <p class="err" id="e" role="alert"></p>
  <div class="booth"><div class="evm" role="group" aria-label="${t('Ballot unit')} · ${esc(c.name)}"><div class="evmtop"><span>${t('Ballot unit')} · ${c.number} ${esc(c.name)}</span><span><i class="lamp ${vs.step==='ballot'?'g':''}"></i>${t('Ready')}</span></div>
  ${c.candidates.map((k,i)=>{const nota=k.party.code==='NOTA';return`<div class="cand ${audio.sel===i?'hl':''}" id="cand-${i}"><span class="sn" aria-hidden="true">${i+1}</span><span class="nm" aria-hidden="true">${nota?'NOTA':esc(k.name)}<small>${esc(t(k.party.name))}</small></span><span class="sym" aria-hidden="true">${SYM[k.party.symbol]||''}</span><i class="lamp ${vs.choice===i?'r':''}" aria-hidden="true"></i><button class="vbtn" data-i="${i}" aria-label="${esc(candSpeech(k,i))} ${t('Press to vote.')}" ${vs.step!=='ballot'?'disabled':''}></button></div>`}).join('')}</div>
  <div class="vvpat" aria-live="polite">VVPAT<div class="glass"><div class="slip" id="slip"></div></div><div class="count" id="cnt"></div></div></div></div></div></section>`;
  V.querySelectorAll('.vbtn').forEach(b=>b.onclick=()=>cast(+b.dataset.i));
  $('#kyc').onclick=()=>{sel.cands=vs.election.id;sel.candC=c.id};
  $('#aud').onclick=async()=>{audio.on=!audio.on;store.set('vs-audio',audio.on?'1':'0');if(audio.on){if(wantVoice()==='hi')await I18N.ensureHi();readBallot()}else hush();renderVote();$('#aud').focus()};
  const vbtn=(id,fn)=>{const b=$(id);if(b)b.onclick=async()=>{await fn();renderVote();$(id).focus()}};
  vbtn('#vlang',async()=>{VOICE.lang=wantVoice()==='hi'?'en':'hi';store.set('vs-voice',VOICE.lang);if(VOICE.lang==='hi')await I18N.ensureHi();speak(ts('Voice: {l}',{l:sayLang()==='hi'?'हिंदी':'English'}))});
  vbtn('#vrate',()=>{VOICE.rate=(VOICE.rate+1)%RATES.length;store.set('vs-rate',VOICE.rate);speak(ts('Speed: {s}',{s:ts(RATES[VOICE.rate][1])}))});
  vbtn('#vagain',()=>readBallot());
 }else if(vs.step==='done'){
  const r=vs.result,left=(vs.ballots||[]).filter(b=>b.status==='OPEN'&&!b.voted&&b.electionId!==r.electionId).length;
  V.innerHTML=`<section class="auth band"><div class="wrap">${steps(6)}<div class="grid"><div><h1>${t('Your vote has been recorded')}</h1><p class="lede">${t('Thank you, {n}. Keep this receipt code. It proves your vote was counted in {c}, without revealing who you voted for.',{n:esc(vs.voter.name.split(' ')[0]),c:esc(r.constituencyName)})}</p>
  <svg width="110" height="110" viewBox="0 0 120 120" role="img" aria-label="${t('Indelible ink mark on finger')}"><rect x="44" y="20" width="32" height="90" rx="16" fill="#e8b98f"/><rect x="50" y="26" width="20" height="20" rx="6" fill="#f6d9c0"/><rect x="57" y="50" width="6" height="22" rx="3" fill="#4b2a7a"/></svg>
  <p class="note">${t('Your digital ink mark: you cannot vote again in this election.')}</p></div>
  <div class="card"><span class="badge">${t('Vote receipt')}</span><p class="note" style="margin:0">${esc(r.electionName)}</p><div class="receipt">${esc(r.receipt)}</div><p class="note">${t('Recorded')} ${fmtT(r.castAt)} · ${esc(r.constituencyName)}</p>
  <div class="row"><button class="btn" id="cp">${t('Copy code')}</button>${left?`<button class="btn" id="more">${t('Vote in another election')}</button>`:''}<a class="btn ghost" href="#verify">${t('Verify it now')}</a><button type="button" class="btn ghost" id="nx">${t('Finish')}</button></div></div></div></div></section>`;
  announce(t('Your vote has been recorded')+'. '+t('Receipt code')+' '+r.receipt.split('').join(' '));
  $('#cp').onclick=()=>navigator.clipboard.writeText(r.receipt).then(()=>toast(t('Copied.')),()=>toast(t('Copy blocked here. Select the code to copy it.')));
  if($('#more'))$('#more').onclick=()=>{vs.step='choose';renderVote()};
  $('#nx').onclick=async()=>{try{await api('/voter/logout',{body:{}})}catch(e){}vs={step:'login'};renderVote()};
 }}
async function cast(i){
 if(vs.step!=='ballot')return;vs.step='casting';
 let r;try{r=await api('/vote',{body:{voterToken:vs.token,electionId:vs.election.id,candidateIndex:i}})}catch(x){vs.step='ballot';showErr('#e',x);if(audio.on)speak(tErr(x.message));if(x.status===401||x.status===409)setTimeout(()=>{vs.step=x.status===401?'login':'choose';renderVote()},2500);return}
 beep();vs.choice=i;vs.step='vvpat';vs.result=r;audio.sel=-1;renderVote();
 const k=vs.cons.candidates[i];if(audio.on)setTimeout(()=>speak(ts('Vote recorded for')+' '+candSay(k,i)),1300);
 const sl=$('#slip');sl.innerHTML=`<b>${r.serial}</b><br>${esc(r.candidate)}<div class="sym">${SYM[r.symbol]||''}</div>${esc(t(r.party))}`;
 requestAnimationFrame(()=>requestAnimationFrame(()=>sl.classList.add('in')));
 let s=7;const tick=()=>{const el=$('#cnt');if(!el)return;if(s>0){el.textContent=t('Slip visible for {s}s',{s});s--;setTimeout(tick,1000)}else{sl.classList.add('out');el.textContent=t('Slip dropped into the sealed box');setTimeout(()=>{if(vs.step==='vvpat'){vs.step='done';const b=(vs.ballots||[]).find(x=>x.electionId===r.electionId);if(b)b.voted=true;renderVote()}},1200)}};tick();
}
document.addEventListener('keydown',e=>{
 if(current!=='vote'||vs.step!=='ballot'||!vs.cons||e.target.matches('input,textarea,select'))return;
 const c=vs.cons.candidates;
 if(e.ctrlKey||e.altKey||e.metaKey)return;
 const pick=i=>{audio.sel=i;V.querySelectorAll('.cand').forEach((r,j)=>r.classList.toggle('hl',j===i));$('#cand-'+i).querySelector('.vbtn').focus();
  announce(candSpeech(c[i],i)+' '+t('Press Enter to vote, or another number.'));if(audio.on)speak(candSay(c[i],i)+' '+ts('Press Enter to vote, or another number.'))};
 if(/^[1-9]$/.test(e.key)){const i=+e.key-1;if(i>=c.length)return;e.preventDefault();pick(i)}
 else if(e.key==='ArrowDown'||e.key==='ArrowUp'){e.preventDefault();const n=c.length,d=e.key==='ArrowDown'?1:n-1;pick(audio.sel<0?(d===1?0:n-1):(audio.sel+d)%n)}
 else if(e.key==='Enter'&&audio.sel>=0){e.preventDefault();cast(audio.sel)}
 else if(e.key==='r'||e.key==='R'){e.preventDefault();readBallot()}
 else if(e.key==='h'||e.key==='H'){e.preventDefault();announce(t(BALLOT_HELP));speak(ts(BALLOT_HELP))}
 else if(e.key==='Escape')hush();
});

/* ---- candidates ---- */
async function renderCandidates(){
 await loadElections();const d=await api('/elections/'+sel.cands);
 if(!sel.candC||!d.constituencies.some(c=>c.id===sel.candC))sel.candC=d.constituencies[0].id;
 const c=d.constituencies.find(x=>x.id===sel.candC),real=c.candidates.filter(k=>k.profile);
 V.innerHTML=`<section class="band"><div class="wrap"><h1>${t('Know your candidates')}</h1><p class="lede">${t('Details each candidate declared in their nomination affidavit: education, assets, liabilities and pending criminal cases. All candidates here are fictional and photos are placeholders.')}</p>
 ${tabs(sel.cands,'ce')}
 <div class="row"><label for="cc" style="margin:0">${t('Constituency')}</label><select id="cc" style="max-width:340px">${d.constituencies.map(x=>`<option value="${esc(x.id)}" ${x.id===c.id?'selected':''}>${x.number} · ${esc(x.name)}</option>`).join('')}</select>${pill(d.election.status)}</div>
 <div class="cgrid sec">${real.map(k=>{const p=k.profile;return`<article class="card cprof"><div class="chead">${avatar(k.name)}<div><h3 style="margin:0">${esc(k.name)}</h3><p class="note" style="margin:0"><span class="sym mini">${SYM[k.party.symbol]}</span> ${esc(t(k.party.name))}</p></div></div>
  <dl class="facts"><div><dt>${t('Age')}</dt><dd>${p.age} · ${t(p.gender==='F'?'Female':'Male')}</dd></div><div><dt>${t('Education')}</dt><dd>${esc(p.education)}</dd></div><div><dt>${t('Profession')}</dt><dd>${esc(p.profession)}</dd></div><div><dt>${t('Total assets')}</dt><dd>${money(p.movableAssets+p.immovableAssets)}</dd></div></dl>
  <p class="${p.criminalCases?'cases warn':'cases ok'}">${p.criminalCases?'⚠ '+t('{n} pending criminal case(s)',{n:p.criminalCases}):'✓ '+t('No criminal cases declared')}</p>
  <details><summary>${t('Full affidavit summary')}</summary><dl class="facts"><div><dt>${t('Movable assets')}</dt><dd>${money(p.movableAssets)}</dd></div><div><dt>${t('Immovable assets')}</dt><dd>${money(p.immovableAssets)}</dd></div><div><dt>${t('Liabilities')}</dt><dd>${money(p.liabilities)}</dd></div><div><dt>${t('Criminal cases')}</dt><dd>${p.criminalCases?esc(p.casesDetail):t('None')}</dd></div></dl></details></article>`}).join('')}</div>
 <div class="sec card"><h2>${t('Compare candidates')}</h2><div class="scroll"><table class="stack"><thead><tr><th>${t('Candidate')}</th><th>${t('Party')}</th><th>${t('Age')}</th><th>${t('Education')}</th><th class="r">${t('Total assets')}</th><th class="r">${t('Liabilities')}</th><th class="r">${t('Criminal cases')}</th></tr></thead>
 <tbody>${real.map(k=>`<tr><td><b>${esc(k.name)}</b></td><td>${esc(t(k.party.name))}</td><td>${k.profile.age}</td><td>${esc(k.profile.education)}</td><td class="r">${money(k.profile.totalAssets)}</td><td class="r">${money(k.profile.liabilities)}</td><td class="r">${k.profile.criminalCases}</td></tr>`).join('')}</tbody></table></div><p class="note">${t('NOTA (None of the above) is also on every ballot.')}</p></div><div class="sec card" id="xsum"></div></div></section>`;
 bindTabs('ce',id=>{sel.cands=id;sel.candC=null;renderCandidates()});
 if(window.VSX&&VSX.candidateSummary)VSX.candidateSummary(sel.cands,c.id);
 $('#cc').onchange=e=>{sel.candC=e.target.value;renderCandidates()};
}

/* ---- booth finder + voter slip ---- */
let leafletP=null;
function loadLeaflet(){if(window.L)return Promise.resolve();if(leafletP)return leafletP;leafletP=new Promise((ok,no)=>{const l=document.createElement('link');l.rel='stylesheet';l.href='https://cdnjs.cloudflare.com/ajax/libs/leaflet/1.9.4/leaflet.min.css';document.head.append(l);const s=document.createElement('script');s.src='https://cdnjs.cloudflare.com/ajax/libs/leaflet/1.9.4/leaflet.min.js';s.onload=ok;s.onerror=no;document.head.append(s)});return leafletP}
async function renderBooth(){
 V.innerHTML=`<section class="auth band"><div class="wrap grid"><div><h1>${t('Find your polling booth')}</h1><p class="lede">${t('Enter your EPIC number to see your polling station, its address and a map, your part and serial number, and the polling dates.')}</p></div>
 <form class="card authcard" id="f" novalidate><span class="badge">${ic('pin',18)} ${t('Know your polling station')}</span><label for="epic">${t('EPIC number')}</label><input id="epic" maxlength="10" autocomplete="off" placeholder="NVP1024581" style="text-transform:uppercase">${capHTML('bc')}<p class="err" id="e" role="alert"></p><button class="btn" style="width:100%">${t('Search')}</button></form></div><div class="wrap" id="bres"></div></section>`;
 bindCap('bc');$('#epic').oninput=e=>{e.target.value=e.target.value.toUpperCase().replace(/[^A-Z0-9]/g,'')};
 $('#f').onsubmit=async e=>{e.preventDefault();$('#e').textContent='';
  if(![fieldErr('epic',/^[A-Z]{3}\d{7}$/.test($('#epic').value)?'':'An EPIC number is 3 letters and 7 digits.'),fieldErr('bc-cap',$('#bc-cap').value.trim().length===5?'':'Type the 5 captcha characters.')].every(Boolean))return;
  let b;try{b=await api('/booth',{body:{epic:$('#epic').value,...capVal('bc')}})}catch(x){showErr('#e',x);loadCap('bc');return}
  loadCap('bc');const osm=`https://www.openstreetmap.org/?mlat=${b.lat}&mlon=${b.lon}#map=17/${b.lat}/${b.lon}`;
  $('#bres').innerHTML=`<div class="grid sec"><div class="card"><h2>${esc(b.station)}</h2><p>${esc(b.address)}</p>
   <dl class="facts"><div><dt>${t('Name')}</dt><dd>${esc(b.name)}</dd></div><div><dt>${t('EPIC number')}</dt><dd>${esc(b.epic)}</dd></div><div><dt>${t('Assembly constituency')}</dt><dd>${esc(b.assembly)}</dd></div><div><dt>${t('Part number')}</dt><dd>${b.partNo}</dd></div><div><dt>${t('Serial number')}</dt><dd>${b.serialNo}</dd></div></dl>
   <h3 class="sec">${t('Polling dates')}</h3><ul class="plain">${b.elections.map(d=>`<li><b>${esc(d.election)}</b> ${pill(d.status)}<br><span class="note">${esc(d.constituency)} · ${fmtT(d.start)} – ${fmtT(d.end)}</span></li>`).join('')}</ul>
   <form class="slip-form" id="sf" novalidate><h3>${ic('doc',18)} ${t('Download voter slip (PDF)')}</h3><p class="note">${t('Confirm your date of birth to download a printable slip with your EPIC, booth and part number.')}</p><div class="row" style="margin-top:4px"><input id="sdob" type="date" aria-label="${t('Date of birth')}" style="flex:1 1 180px"><button class="btn">${t('Download PDF')}</button></div><p class="err" id="se" role="alert"></p></form></div>
   <div class="card mapcard"><div id="map" role="img" aria-label="${t('Map showing {s}',{s:esc(b.station)})}"></div><p class="note" style="margin:10px 0 0">${t('Sample location.')} <a href="${osm}" target="_blank" rel="noopener">${t('Open in OpenStreetMap')}</a></p></div></div>`;
  $('#bres').scrollIntoView({behavior:'smooth'});announce(t('Polling station found: {s}',{s:b.station}));
  $('#sf').onsubmit=async ev=>{ev.preventDefault();$('#se').textContent='';if(!$('#sdob').value)return $('#se').textContent=t('Enter your date of birth.');
   try{download(await api('/voter-slip',{body:{epic:b.epic,dob:$('#sdob').value},blob:true}),'voter-slip-'+b.epic+'.pdf');toast(t('Download started.'))}catch(x){showErr('#se',x)}};
  try{await loadLeaflet();const m=L.map('map',{scrollWheelZoom:false}).setView([b.lat,b.lon],16);L.tileLayer('https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png',{maxZoom:19,attribution:'&copy; OpenStreetMap contributors'}).addTo(m);L.marker([b.lat,b.lon]).addTo(m).bindPopup(esc(b.station)).openPopup()}
  catch(x){$('#map').innerHTML=`<div class="mapfall">${ic('pin',40)}<p>${t('The map could not load. Use the OpenStreetMap link below.')}</p></div>`}};
}

/* ---- register ---- */
const REG_RULES={
 nm:v=>{v=v.trim().replace(/\s+/g,' ');return v.length<3?'Enter your full name.':!/^[\p{L}\p{M}][\p{L}\p{M} .'-]*$/u.test(v)?'Use letters only in your name.':''},
 db:v=>!v?'Enter your date of birth.':age(v)<18?'You must be 18 or older to register.':age(v)>120?'Check your date of birth.':'',
 mb:v=>/^[6-9]\d{9}$/.test(v)?'':'Enter a valid 10-digit mobile number starting with 6 to 9.',
 em:v=>!v.trim()||/^[^@\s]+@[^@\s]+\.[^@\s]+$/.test(v.trim())?'':'Enter a valid email address or leave it empty.',
 ad:v=>v.trim().length<5?'Enter your full address.':'',
 dc:(v,el)=>el.checked?'':'Please tick the declaration.',
 'rg-cap':v=>v.trim().length===5?'':'Type the 5 captcha characters.'};
const ACS=[['NVP','12 · Navapur'],['STE','27 · Sitapura East'],['RGN','41 · Rangnagar North']];
async function renderRegister(){
 V.innerHTML=`<section class="auth band"><div class="wrap grid"><div><h1>${t('New voter registration')}</h1><p class="lede">${t('Any Indian citizen aged 18 or over can apply. The election office reviews the application, and once it is approved you get an EPIC number to vote with.')}</p>
 <div class="card sec"><h3>${t('Check application status')}</h3><form id="sf" class="row" style="margin-top:4px"><input id="sref" placeholder="REG-101" style="flex:1 1 160px;text-transform:uppercase" aria-label="${t('Application reference')}"><button class="btn">${t('Check')}</button></form><p id="sres" style="margin-top:12px" aria-live="polite"></p></div></div>
 <form class="card authcard" id="f" novalidate><span class="badge">${shield} ${t('Secure registration')}</span><h2>${t('Application form')}</h2>
  <label for="nm">${t('Full name')}</label><input id="nm" maxlength="60" autocomplete="name" placeholder="${t('As on your ID proof')}">
  <div class="two"><div><label for="db">${t('Date of birth')}</label><input id="db" type="date"><span class="hint" id="agehint" aria-live="polite"></span></div>
  <div><label for="gd">${t('Gender')}</label><select id="gd"><option value="Female">${t('Female')}</option><option value="Male">${t('Male')}</option><option value="Third gender">${t('Third gender')}</option></select></div></div>
  <label for="mb">${t('Mobile number')}</label><div class="group"><span class="pre">+91</span><input id="mb" type="tel" inputmode="numeric" maxlength="10" placeholder="98765 43210" autocomplete="tel-national"></div>
  <label for="em">${t('Email (optional)')}</label><input id="em" type="email" maxlength="100" autocomplete="email" placeholder="name@example.com"><span class="hint">${t('OTPs go to your mobile, or to this email if SMS is not available.')}</span>
  <label for="cs">${t('Assembly constituency')}</label><select id="cs">${ACS.map(([id,n])=>`<option value="${id}">${n}</option>`).join('')}</select>
  <label for="ad">${t('Address')}</label><textarea id="ad" rows="2" maxlength="160" autocomplete="street-address"></textarea>
  <div id="regphoto"></div>
  <label class="check"><input type="checkbox" id="dc"> ${t('I declare I am an Indian citizen and not registered in any other constituency.')}</label>
  ${capHTML('rg')}
  <p class="err" id="e" role="alert"></p><button class="btn" style="width:100%">${t('Submit application')}</button><p class="note" style="text-align:center">${t('Use made-up details. This is a prototype.')}</p></form></div></section>`;
 bindCap('rg');if(window.VSX&&VSX.bindRegPhoto)VSX.bindRegPhoto();
 $('#mb').oninput=e=>{e.target.value=e.target.value.replace(/\D/g,'')};
 $('#db').oninput=e=>{$('#agehint').textContent=e.target.value?t('Age: {a} years',{a:age(e.target.value)}):''};
 const check=id=>{const el=$('#'+id);return fieldErr(id,REG_RULES[id](el.value,el))};
 Object.keys(REG_RULES).forEach(id=>{const el=$('#'+id);el.addEventListener(id==='dc'?'change':'blur',()=>check(id));el.addEventListener('input',()=>{if(el.getAttribute('aria-invalid')==='true')check(id)})});
 $('#f').onsubmit=async e=>{e.preventDefault();$('#e').textContent='';
  const bad=Object.keys(REG_RULES).filter(id=>!check(id));if(bad.length){$('#'+bad[0]).focus();return}
  try{const r=await api('/registrations',{body:{name:$('#nm').value.trim(),dob:$('#db').value,gender:$('#gd').value,mobile:$('#mb').value,email:$('#em').value.trim(),constituencyId:$('#cs').value,address:$('#ad').value.trim(),declaration:$('#dc').checked,...(window.VSX&&VSX.regPhoto?VSX.regPhoto():{}),...capVal('rg')}});
   $('#f').innerHTML=`<span class="badge">✓ ${t('Submitted')}</span><h2>${t('Application submitted')}</h2><p style="text-align:center">${t('Your reference number is')}</p><div class="receipt" style="text-align:center">${esc(r.ref)}</div><p class="note">${t('The returning officer approves applications from the Election office page. Then check the status here to get your EPIC number.')}</p><div class="row"><button type="button" class="btn" id="again">${t('Submit another')}</button></div>`;
   $('#sref').value=r.ref;$('#again').onclick=renderRegister;toast(t('Application submitted'));announce(t('Application submitted')+' '+r.ref)}catch(x){showErr('#e',x);loadCap('rg')}};
 $('#sf').onsubmit=async e=>{e.preventDefault();const o=$('#sres');try{const a=await api('/registrations/'+encodeURIComponent($('#sref').value.trim().toUpperCase()));
  o.innerHTML=a.status==='APPROVED'?`<span class="pill open">${t('Approved')}</span> ${t('EPIC number')} <b>${esc(a.epic)}</b>. ${t('Sign in on the Vote tab with it and your date of birth.')}`:a.status==='REJECTED'?`<span class="pill closed">${t('Rejected')}</span> ${t('Contact your electoral registration office.')}`:`<span class="pill pend">${t('Pending review')}</span> ${t('The election office has not decided yet.')}`}
  catch(x){o.innerHTML=`<span class="err">${esc(tErr(x.message))}</span>`}};
}

/* ---- verify ---- */
async function renderVerify(){
 const b=await api('/bulletin');
 V.innerHTML=`<section class="auth band"><div class="wrap"><div class="grid"><div><h1>${t('Check that your vote was counted')}</h1><p class="lede">${t('Every vote gets a random receipt code that is published on the public bulletin board below. Anyone can confirm their code is there, but nobody can link a code to a candidate, because choices and receipts are stored separately.')}</p></div>
 <form class="card" id="f" novalidate><label for="rc" style="margin-top:0">${t('Receipt code')}</label><input id="rc" placeholder="XXXX-XXXX-XXXX" maxlength="14" style="text-transform:uppercase;letter-spacing:.08em"><p class="err" id="e" role="alert"></p><button class="btn">${t('Verify')}</button><p id="res" style="margin-top:12px" aria-live="polite"></p></form></div>
 <div class="sec card"><h2>${t('Public bulletin board')}</h2><p class="note">${t('{n} receipts published',{n:nf(b.total)})} · ${Object.entries(b.perElection).map(([n,c])=>`${esc(n)}: ${nf(c)}`).join(' · ')}</p>
 <div class="scroll"><table class="stack"><thead><tr><th>${t('Receipt')}</th><th>${t('Election')}</th><th>${t('Constituency')}</th><th>${t('Time')}</th></tr></thead><tbody>${b.latest.map(r=>`<tr><td><b>${esc(r.code)}</b></td><td>${esc(r.election)}</td><td>${esc(r.constituency)}</td><td>${fmtT(r.castAt)}</td></tr>`).join('')||`<tr><td colspan="4">${t('No votes cast yet.')}</td></tr>`}</tbody></table></div>
 <div class="row"><button class="btn ghost" id="ck">${t('Check audit chain integrity')}</button><span id="ckr" aria-live="polite"></span></div></div>
 <div class="sec card" id="xledger"></div></div></section>`;
 if(window.VSX)VSX.ledger();
 $('#rc').oninput=e=>{let v=e.target.value.toUpperCase().replace(/[^0-9A-F]/g,'').slice(0,12);e.target.value=v.match(/.{1,4}/g)?.join('-')||''};
 $('#f').onsubmit=async e=>{e.preventDefault();$('#e').textContent='';$('#res').innerHTML='';if($('#rc').value.length!==14)return $('#e').textContent=t('A receipt code has 12 characters.');
  try{const r=await api('/receipts/'+encodeURIComponent($('#rc').value));$('#res').innerHTML=`<span class="okt">✓ ${t('Found.')}</span> ${t('Your ballot was recorded in {c} at {t} and is included in the count.',{c:'<b>'+esc(r.election)+' · '+esc(r.constituency)+'</b>',t:fmtT(r.castAt)})}`;if(window.VSX)VSX.receiptBlock($('#rc').value,'#res')}catch(x){showErr('#e',x)}};
 $('#ck').onclick=chainCheck;
}
async function chainCheck(){const el=$('#ckr');el.textContent=t('Checking…');try{const r=await api('/audit/verify');
 el.innerHTML=r.intact?`<span class="okt">✓ ${t('Intact: all {n} log entries link correctly by SHA-256.',{n:r.entries})}</span>`:`<span class="err">${t('Tampering detected at entry {n}.',{n:esc(r.brokenAt)})}</span>`}catch(x){el.textContent=tErr(x.message)}}

/* ---- results ---- */
function donut(rows,total){let acc=0;const segs=rows.filter(r=>r.votes>0).map(r=>{const p=r.votes/total*100,s=`<circle r="15.915" cx="21" cy="21" fill="none" stroke="${COL[r.symbol]}" stroke-width="6" stroke-dasharray="${p} ${100-p}" stroke-dashoffset="${25-acc}"/>`;acc+=p;return s}).join('');
 return`<svg class="donut" viewBox="0 0 42 42" role="img" aria-label="${t('Vote share chart')}: ${rows.map(r=>esc(r.name)+' '+r.votes).join(', ')}"><circle r="15.915" cx="21" cy="21" fill="none" stroke="var(--card2)" stroke-width="6"/>${segs}<text x="21" y="21" text-anchor="middle" font-size="7" font-weight="700" fill="currentColor">${nf(total)}</text><text x="21" y="27" text-anchor="middle" font-size="3.4" fill="currentColor" opacity=".7">${t('votes')}</text></svg>`}
function resultCards(R){
 return`<div class="rgrid">${R.constituencies.map(r=>{
  if(!r.rows)return`<div class="card res"><h3>${r.number} · ${esc(r.name)}</h3><p class="note">${t('Turnout {a} of {b}',{a:nf(r.votesCast),b:nf(r.electors)})} (${pc(r.votesCast,r.electors)}%)</p><span class="track" style="height:12px"><span class="fill" style="width:${pc(r.votesCast,r.electors)}%;background:var(--pri)"></span></span><p class="note" style="margin-top:10px">🔒 ${t('Sealed until the poll closes: {n} candidates incl. NOTA',{n:r.candidates})}</p></div>`;
  const top=[...r.rows].filter(x=>x.partyCode!=='NOTA').sort((a,b)=>b.votes-a.votes),w=top[0],tie=top[1]&&top[1].votes===w.votes;
  return`<div class="card res"><h3>${r.number} · ${esc(r.name)}</h3><div class="rtop">${donut(r.rows,r.votesCast)}<div><p class="note" style="margin:0">${t('Turnout')}</p><b style="font-size:26px">${pc(r.votesCast,r.electors)}%</b><p class="note" style="margin:0">${t('{a} of {b} electors',{a:nf(r.votesCast),b:nf(r.electors)})}</p></div></div>
  ${r.votesCast?(tie?`<div class="winner">${t('Tie between the leading candidates.')}</div>`:`<div class="winner"><span class="sym">${SYM[w.symbol]}</span><span>🏆 ${esc(w.name)} <span class="note">(${esc(t(w.party))})</span><br><span class="note">${t('Wins by {m} votes',{m:nf(w.votes-(top[1]?top[1].votes:0))})}</span></span></div>`):`<p class="note">${t('No votes cast.')}</p>`}
  <div class="bars">${r.rows.map(x=>`<div class="bar"><span class="nm"><i class="sw" style="background:${COL[x.symbol]}"></i>${x.partyCode==='NOTA'?'NOTA':esc(x.name)}</span><span class="num">${nf(x.votes)}</span><span class="num pct">${pc(x.votes,r.votesCast)}%</span><span class="track"><span class="fill" style="width:${pc(x.votes,r.votesCast)}%;background:${COL[x.symbol]}"></span></span></div>`).join('')}</div></div>`}).join('')}</div>`}
function turnoutBars(R){return`<div class="card"><h3>${t('Turnout by constituency')}</h3>${R.constituencies.map(r=>`<div class="tbar"><span>${r.number} · ${esc(r.name)}</span><span class="track"><span class="fill" style="width:${pc(r.votesCast,r.electors)}%;background:linear-gradient(90deg,var(--pri),var(--acc))"></span></span><span class="num">${pc(r.votesCast,r.electors)}%</span></div>`).join('')}</div>`}
async function renderResults(){
 await loadElections();const R=await api('/elections/'+sel.results+'/results'),e=R.election;
 const head=e.status==='CLOSED'?'Election results':e.status==='UPCOMING'?'Polling has not started':'Counting starts when the poll closes';
 const lede=e.status==='CLOSED'?'Final counts for every constituency. NOTA votes are counted and shown, but NOTA cannot win a seat.':e.status==='UPCOMING'?'Polling opens on {d}.':'Vote counts stay sealed on the server until the poll closes. Live turnout is shown below.';
 V.innerHTML=`<section class="band"><div class="wrap"><h1>${t('Results')}</h1>${tabs(sel.results,'re')}
 <div class="sec">${pill(e.status)}<h2 style="margin-top:10px">${esc(e.name)}: ${t(head)}</h2><p class="lede">${t(lede,{d:fmtT(e.start)})}</p></div>
 <div class="kpis"><div class="stat"><b>${nf(R.electors)}</b><span>${t('Electors on roll')}</span></div><div class="stat"><b>${nf(R.votesCast)}</b><span>${t('Votes cast')}</span></div><div class="stat"><b>${pc(R.votesCast,R.electors)}%</b><span>${t('Turnout')}</span></div></div>
 <div class="card sec" id="xsum"></div><div class="sec" id="xfc"></div>
 ${turnoutBars(R)}<div class="sec">${resultCards(R)}</div></div></section>`;
 bindTabs('re',id=>{sel.results=id;renderResults()});
 if(window.VSX){VSX.resultsSummary(e.id);VSX.forecast(e.id,'#xfc')}
}

/* ---- election office ---- */
const ROLE={RETURNING_OFFICER:'Returning officer',PRESIDING_OFFICER:'Presiding officer',OBSERVER:'Observer'};
const can=p=>me&&me.permissions.includes(p);
function hourlyChart(h){
 const S=[h.overall,...h.constituencies],max=Math.max(10,Math.ceil(Math.max(...S.flatMap(s=>s.points.map(p=>p.cumulativePct)))/10)*10),n=h.hours.length;
 const line=(s,i)=>`<polyline fill="none" stroke="${i?LINE[(i-1)%LINE.length]:'var(--ink)'}" stroke-width="${i?2:3}" ${i?'':'stroke-dasharray="6 4"'} vector-effect="non-scaling-stroke" points="${s.points.map((p,j)=>`${j/(n-1)*100},${100-p.cumulativePct/max*100}`).join(' ')}"/>`;
 const vmax=Math.max(1,...h.overall.points.map(p=>p.votes));
 const tbl=`<table class="sr-only"><caption>${t('Hourly turnout')}</caption><thead><tr><th>${t('Hour')}</th><th>${t('Votes')}</th><th>${t('Cumulative turnout')}</th></tr></thead><tbody>${h.overall.points.map(p=>`<tr><td>${p.hour}</td><td>${p.votes}</td><td>${p.cumulativePct}%</td></tr>`).join('')}</tbody></table>`;
 return`<div class="card"><h3>${t('Live turnout tracker')}</h3><p class="note">${t('Cumulative turnout and votes per hour over the last 12 hours (IST). Updates when you refresh.')}</p>
 <div class="legend">${S.map((s,i)=>`<span><i class="sw" style="background:${i?LINE[(i-1)%LINE.length]:'var(--ink)'}"></i>${esc(i?s.name:t('All constituencies'))} <b>${s.points[n-1].cumulativePct}%</b></span>`).join('')}</div>
 <div class="lchart" aria-hidden="true"><div class="yax"><span>${max}%</span><span>${max/2}%</span><span>0%</span></div><svg viewBox="0 0 100 100" preserveAspectRatio="none"><line x1="0" y1="50" x2="100" y2="50" stroke="var(--line)" vector-effect="non-scaling-stroke"/><line x1="0" y1="100" x2="100" y2="100" stroke="var(--line)" vector-effect="non-scaling-stroke"/>${S.map(line).join('')}</svg></div>
 <h4 class="note" style="margin:14px 0 4px">${t('Votes per hour')}</h4><div class="hbars" aria-hidden="true">${h.overall.points.map(p=>`<div class="hb"><span class="hv">${p.votes||''}</span><span class="hcol" style="height:${p.votes/vmax*100}%"></span><span class="hl">${p.hour}</span></div>`).join('')}</div>${tbl}</div>`}
const toLocalInput=iso=>{const d=new Date(new Date(iso).getTime()+5.5*3600e3);return d.toISOString().slice(0,16)};
const fromLocalInput=v=>new Date(v+':00+05:30').toISOString();
async function renderOffice(){
 if(!officer){V.innerHTML=`<section class="auth band"><div class="wrap grid"><div><h1>${t('Election office')}</h1><p class="lede">${t('Each official has their own login. Returning officers run the election, presiding officers watch turnout, and observers have read-only access.')}</p></div>
  <form class="card authcard" id="f" novalidate><span class="badge">${ic('lock',18)} ${t('Officers only')}</span><h2>${t('Officer sign-in')}</h2><label for="un">${t('Username')}</label><input id="un" autocomplete="username" autocapitalize="none"><label for="pw">${t('Password')}</label><div class="group pw"><input id="pw" type="password" autocomplete="current-password"><button type="button" class="pre eye" id="eye" aria-label="${t('Show password')}" aria-pressed="false">👁</button></div>
  ${capHTML('oc')}<p class="err" id="e" role="alert"></p><button class="btn" style="width:100%">${t('Sign in')}</button></form></div></section>`;
  bindCap('oc');
  $('#eye').onclick=()=>{const p=$('#pw'),show=p.type==='password';p.type=show?'text':'password';$('#eye').setAttribute('aria-pressed',show)};
  $('#f').onsubmit=async e=>{e.preventDefault();$('#e').textContent='';try{me=await api('/office/login',{body:{username:$('#un').value,password:$('#pw').value,...capVal('oc')}});officer=me.token;renderOffice()}catch(x){showErr('#e',x);loadCap('oc')}};return}
 let d;try{d=await api('/office/dashboard?election='+sel.office)}catch(x){if(x.status===401){officer=null;me=null;return renderOffice()}throw x}
 elections=d.elections;const R=d.results,e=R.election,closed=e.status==='CLOSED';
 V.innerHTML=`<section class="band"><div class="wrap"><div class="ohead"><div><span class="badge">${esc(t(ROLE[me.role]))}</span><h1 style="margin:6px 0 0">${t('Election office')}</h1><p class="note">${t('Signed in as {n} ({u})',{n:esc(me.displayName),u:esc(me.username)})}</p></div><div class="row" style="margin:0"><button class="btn ghost sm" id="pwb">${t('Change password')}</button><button class="btn ghost sm" id="lo">${t('Sign out')}</button></div></div>
 <form class="card" id="pwf" hidden novalidate><h3>${t('Change password')}</h3><div class="two"><div><label for="cur">${t('Current password')}</label><input id="cur" type="password" autocomplete="current-password"></div><div><label for="nw">${t('New password (8+ characters)')}</label><input id="nw" type="password" autocomplete="new-password"></div></div><p class="err" id="pe" role="alert"></p><button class="btn sm">${t('Save')}</button></form>
 ${tabs(sel.office,'oe')}
 <div class="ctrl sec"><div class="card"><div class="ehead">${pill(e.status)}<span class="note">${esc(e.body)}</span></div><h2 style="margin-top:8px">${esc(e.name)}</h2>
  <p class="sched">${fmtT(e.start)} – ${fmtT(e.end)} IST</p>
  <div class="row">${can('POLL')&&e.status!=='UPCOMING'?`<button class="btn" id="tg">${t(e.closedByOfficer?'Reopen poll':'Close poll and count')}</button>`:''}${can('SIMULATE')?`<button class="btn ghost" id="sim" ${e.status!=='OPEN'?'disabled':''}>${t('Simulate 60 voters')}</button>`:''}${can('EXPORT')&&closed?`<button class="btn ghost" id="csv">${t('Download CSV')}</button>`:''}</div>
  ${!can('POLL')?`<p class="note">${t('Your role can view this election but not open or close it.')}</p>`:''}<p class="err" id="e" role="alert"></p></div>
  ${can('SCHEDULE')?`<form class="card" id="schf" novalidate><h3>${t('Polling schedule')}</h3><div class="two"><div><label for="ss">${t('Starts (IST)')}</label><input id="ss" type="datetime-local" value="${toLocalInput(e.start)}"></div><div><label for="se2">${t('Ends (IST)')}</label><input id="se2" type="datetime-local" value="${toLocalInput(e.end)}"></div></div><p class="err" id="sce" role="alert"></p><button class="btn sm">${t('Save schedule')}</button></form>`:''}</div>
 <div class="kpis"><div class="stat"><b>${nf(R.electors)}</b><span>${t('Electors on roll')}</span></div><div class="stat"><b>${nf(R.votesCast)}</b><span>${t('Votes cast')}</span></div><div class="stat"><b>${pc(R.votesCast,R.electors)}%</b><span>${t('Turnout')}</span></div><div class="stat"><b>${nf(d.pending)}</b><span>${t('Applications pending')}</span></div></div>
 ${hourlyChart(d.hourly)}<div class="sec">${resultCards(R)}</div>
 <div class="sec card"><h2>${t('Pending voter applications')}</h2>${d.pendingApplications.length?`<div class="scroll"><table class="stack"><thead><tr><th>${t('Ref')}</th><th>${t('Name')}</th><th>${t('Age')}</th><th>${t('Constituency')}</th><th>${t('Action')}</th></tr></thead><tbody>${d.pendingApplications.map(a=>`<tr><td>${esc(a.ref)}</td><td>${a.photo&&/^data:image\/(jpeg|png);base64,/.test(a.photo)?`<img class="regthumb" src="${esc(a.photo)}" alt="${t('Registered photo')}">`:''}${esc(a.name)}<br><span class="note">${esc(t(a.gender))} · +91 ${esc(a.mobile)}${a.email?' · '+esc(a.email):''} · ${esc(a.address)}</span>${a.duplicateWarning?`<br><span class="warnt">⚠ ${esc(a.duplicateWarning)}</span>`:''}</td><td>${age(a.dob)}</td><td>${esc((ACS.find(x=>x[0]===a.constituencyId)||[0,''])[1])}</td><td>${can('REGISTRATIONS')?`<button class="btn sm" data-ap="${esc(a.ref)}">${t('Approve')}</button> <button class="btn ghost sm" data-rj="${esc(a.ref)}">${t('Reject')}</button>`:`<span class="note">${t('Returning officer decides')}</span>`}</td></tr>`).join('')}</tbody></table></div>`:`<p class="note">${t('No applications waiting. New ones arrive from the Register tab.')}</p>`}</div>
 <div class="sec card"><h2>${t('Tamper-evident audit log')}</h2><p class="note">${t('Each entry includes the SHA-256 hash of the one before it, so editing any past entry breaks the chain.')}</p>
 <div class="scroll"><table class="stack"><thead><tr><th>${t('Time')}</th><th>${t('Event')}</th><th>${t('Detail')}</th><th>${t('Hash')}</th></tr></thead><tbody>${d.audit.map(l=>`<tr><td>${fmtT(l.time)}</td><td>${esc(l.type)}</td><td>${esc(l.detail)}</td><td><code>${esc(l.hash.slice(0,16))}…</code></td></tr>`).join('')}</tbody></table></div>
 <div class="row"><button class="btn ghost" id="ck">${t('Verify chain')}</button><span id="ckr" aria-live="polite"></span></div></div><div id="xoffice"></div><div class="sec card" id="trc"></div></div></section>`;
 bindTabs('oe',id=>{sel.office=id;renderOffice()});
 const act=(f,msg)=>async()=>{try{await f();toast(t(msg));announce(t(msg));renderOffice()}catch(x){showErr('#e',x);toast(tErr(x.message))}};
 if($('#tg'))$('#tg').onclick=act(()=>api(`/office/elections/${e.id}/poll`,{body:{open:e.closedByOfficer}}),e.closedByOfficer?'Poll reopened':'Poll closed. Results declared.');
 if($('#sim'))$('#sim').onclick=act(()=>api(`/office/elections/${e.id}/simulate`,{body:{}}),'60 simulated votes added.');
 if($('#csv'))$('#csv').onclick=async()=>{try{download(await api(`/office/elections/${e.id}/results.csv`,{blob:true}),`votesaathi-${e.id}-results.csv`);toast(t('Download started.'))}catch(x){toast(tErr(x.message))}};
 if($('#schf'))$('#schf').onsubmit=async ev=>{ev.preventDefault();try{await api(`/office/elections/${e.id}/schedule`,{body:{start:fromLocalInput($('#ss').value),end:fromLocalInput($('#se2').value)}});toast(t('Schedule saved.'));renderOffice()}catch(x){showErr('#sce',x)}};
 V.querySelectorAll('[data-ap]').forEach(b=>b.onclick=act(()=>api(`/office/registrations/${encodeURIComponent(b.dataset.ap)}/approve`,{body:{}}),'Application approved. EPIC issued.'));
 V.querySelectorAll('[data-rj]').forEach(b=>b.onclick=act(()=>api(`/office/registrations/${encodeURIComponent(b.dataset.rj)}/reject`,{body:{}}),'Application rejected.'));
 $('#ck').onclick=chainCheck;
 $('#pwb').onclick=()=>{$('#pwf').hidden=!$('#pwf').hidden;if(!$('#pwf').hidden)$('#cur').focus()};
 $('#pwf').onsubmit=async ev=>{ev.preventDefault();try{await api('/office/password',{body:{current:$('#cur').value,next:$('#nw').value}});toast(t('Password changed.'));$('#pwf').hidden=true}catch(x){showErr('#pe',x)}};
 $('#lo').onclick=async()=>{try{await api('/office/logout',{body:{}})}catch(e){}officer=null;me=null;renderOffice()};
 renderTr();
 if(window.VSX)VSX.office(e,d);
}
/* ---- officer: Hindi text ---- */
const tr={q:'',f:'all',data:null};
async function renderTr(reload){
 const el=$('#trc');if(!el)return;
 if(reload||!tr.data){try{tr.data=await api('/office/translations')}catch(x){el.innerHTML=`<h2>${t('Hindi text')}</h2><p class="err">${esc(tErr(x.message))}</p>`;return}}
 const d=tr.data;
 el.innerHTML=`<h2>${t('Hindi text')}</h2><p class="note">${t('Every piece of text on the site and its Hindi version. Correct any wording here; clear a box to go back to the built-in text.')}</p>
 <div class="trbar"><div><label for="trf">${t('Show')}</label><select id="trf">${[['all','All'],['officer','Corrected by officers']].map(([v,l])=>`<option value="${v}" ${v===tr.f?'selected':''}>${t(l)}</option>`).join('')}</select></div>
 <div><label for="trq">${t('Search')}</label><input id="trq" type="search" value="${esc(tr.q)}"></div></div>
 <p class="note">${t('{a} of {b} corrected by officers',{a:nf(d.corrected),b:nf(d.total)})}</p>
 <p class="err" id="tre" role="alert"></p><div id="trt"></div>`;
 $('#trf').onchange=()=>{tr.f=$('#trf').value;drawTr()};
 $('#trq').oninput=()=>{tr.q=$('#trq').value;drawTr()};
 drawTr();
}
function drawTr(){
 const d=tr.data,edit=can('TRANSLATE'),q=tr.q.trim().toLowerCase();
 const rows=d.rows.filter(r=>(tr.f==='all'||r.origin==='OFFICER')&&(!q||r.source.toLowerCase().includes(q)||r.text.toLowerCase().includes(q)));
 const shown=rows.slice(0,60);
 $('#trt').innerHTML=rows.length?`<div class="scroll"><table class="stack trtable"><thead><tr><th>${t('English')}</th><th>${t('Hindi')}</th><th>${t('Source')}</th>${edit?`<th>${t('Action')}</th>`:''}</tr></thead><tbody>${shown.map((r,i)=>`<tr>
  <td>${esc(r.source)}</td>
  <td>${edit?`<textarea rows="2" lang="hi" data-tri="${i}" aria-label="${t('Hindi')}">${esc(r.text)}</textarea>`:`<span lang="hi">${esc(r.text)}</span>`}</td>
  <td>${r.origin==='OFFICER'?`${t('Officer')}<br><span class="note">${esc(r.updatedBy||'')}</span>`:t('Built-in')}</td>
  ${edit?`<td><button class="btn sm" data-trs="${i}">${t('Save')}</button></td>`:''}</tr>`).join('')}</tbody></table></div>
  ${rows.length>shown.length?`<p class="note">${t('Showing {a} of {b}. Search to find others.',{a:shown.length,b:rows.length})}</p>`:''}`:`<p class="note">${t('Nothing matches.')}</p>`;
 $('#trt').querySelectorAll('[data-trs]').forEach(b=>b.onclick=async()=>{const r=shown[+b.dataset.trs],v=$(`[data-tri="${b.dataset.trs}"]`).value.trim();$('#tre').textContent='';
  try{await api('/office/translations',{body:{lang:'hi',source:r.source,text:v}});toast(t(v?'Translation saved.':'Built-in text restored.'));
   if(I18N.lang==='hi')await I18N.setLang('hi');await renderTr(true)}catch(x){showErr('#tre',x)}});
}

/* ---- shell ---- */
const NAV=[['home','Home'],['vote','Vote'],['candidates','Candidates'],['booth','Find booth'],['register','Register'],['verify','Verify receipt'],['results','Results'],['map','Live map'],['office','Election office']];
const R={home:renderHome,vote:renderVote,candidates:renderCandidates,booth:renderBooth,register:renderRegister,verify:renderVerify,results:renderResults,office:renderOffice};
const ZOOM=[1,1.15,1.3,1.5];let zi=0;
function applyZoom(){document.documentElement.style.setProperty('--zoom',ZOOM[zi]);$('#big').setAttribute('aria-label',t('Text size {p}%',{p:Math.round(ZOOM[zi]*100)}));$('#big').classList.toggle('on',zi>0)}
function applyContrast(){const on=document.documentElement.dataset.contrast==='high',b=$('#hc');b.setAttribute('aria-pressed',on);b.setAttribute('aria-label',t('High contrast'));b.title=t('High contrast');b.classList.toggle('on',on)}
/* Reads the visible text of the current page aloud, in the screen language. Press again to stop. */
let readTimer=0;
function readPage(){const b=$('#readpg');let busy=false;try{busy=speechSynthesis.speaking}catch(e){return}
 const idle=()=>{clearInterval(readTimer);b.classList.remove('on');b.setAttribute('aria-pressed','false')};
 if(busy){hush();idle();return}
 const txt=[...V.querySelectorAll('h1,h2,h3,p,li,label,th,td,button,a.btn')].filter(e=>e.offsetParent&&!e.closest('[aria-hidden=true]')&&!e.parentElement.closest('p,li,label,td,th,button')).map(e=>(e.innerText.trim()||e.getAttribute('aria-label')||'').trim()).filter(Boolean).join('.\n');
 const l=I18N.lang==='hi'&&voices().length&&!findVoice('hi')?'en':I18N.lang;
 if(l!==I18N.lang)toast(t('This device has no Hindi voice installed. Chrome and Edge include Hindi voices.'));
 speak(txt,l);b.classList.add('on');b.setAttribute('aria-pressed','true');clearInterval(readTimer);
 readTimer=setInterval(()=>{let s=false;try{s=speechSynthesis.speaking||speechSynthesis.pending}catch(e){}if(!s)idle()},500)}
function chrome(k){
 $('#links').innerHTML=NAV.map(([id,l])=>`<a href="#${id}" ${id===k?'aria-current="page"':''}>${t(l)}</a>`).join('');
 if(window.VSX&&VSX.chrome)VSX.chrome();
 $('#lang').textContent=I18N.lang==='hi'?'EN':'हिं';$('#lang').setAttribute('aria-label',I18N.lang==='hi'?'Switch to English':'हिंदी में देखें');
 const dark=document.documentElement.dataset.theme!=='light';$('#theme').innerHTML=`<svg viewBox="0 0 24 24" width="20" height="20" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round">${IC[dark?'sun':'moon']}</svg>`;$('#theme').setAttribute('aria-label',t(dark?'Switch to light theme':'Switch to dark theme'));
 applyZoom();applyContrast();
 $('#readpg').setAttribute('aria-label',t('Read this page aloud'));$('#readpg').title=t('Read this page aloud');$('#big').title=t('Larger text');
 $('#foot-text').textContent=t('A prototype that digitises the Indian voting process: registration, identity checks, EVM-style ballot, VVPAT slip, verifiable receipts and results.');
 $('#foot-fine').textContent=t('All voters, parties, candidates and constituencies are fictional sample data. Not affiliated with the Election Commission of India. Not for use in a real election.');
 document.title=t((NAV.find(n=>n[0]===k)||NAV[0])[1])+' · VoteSaathi';
}
let current='home';
window.VSApp={api,t,tErr,esc,$,V,ic,IC,toast,announce,fmtT,fmtD,nf,pc,money,SYM,COL,SYMNAME,LINE,pill,tabs,bindTabs,download,loadLeaflet,showErr,loadElections,avatar,store,sel,R,
 can,capHTML,bindCap,capVal,loadCap,fieldErr,steps,voterStrip,renderVote,renderOffice,get vs(){return vs},set vs(x){vs=x},get elections(){return elections},get me(){return me},get officer(){return officer},get current(){return current},route:()=>route(),chrome:k=>chrome(k)};
async function route(){const h=location.hash.slice(1),k=R[h]?h:'home',changed=k!==current;current=k;chrome(k);
 if(k==='vote'&&(vs.step==='vvpat'||vs.step==='casting'))return;
 try{await R[k]();if(changed){window.scrollTo(0,0);V.focus({preventScroll:true});announce(document.title)}}catch(x){V.innerHTML=`<section class="band"><div class="wrap"><div class="card"><h2>${t('Something went wrong')}</h2><p class="err">${esc(tErr(x.message))}</p><p class="note">${t('Make sure the Java server is running (mvnw spring-boot:run) and open http://localhost:8080.')}</p></div></div></section>`}}
$('#lang').onclick=async()=>{await I18N.setLang(I18N.lang==='hi'?'en':'hi');store.set('vs-lang',I18N.lang);if(current==='vote'&&['vvpat','casting'].includes(vs.step))chrome(current);else if(current==='vote'&&vs.step==='ballot'){chrome(current);renderVote()}else route()};
$('#theme').onclick=()=>{const n=document.documentElement.dataset.theme==='light'?'dark':'light';document.documentElement.dataset.theme=n;store.set('vs-theme',n);chrome(current)};
$('#hc').onclick=()=>{const on=document.documentElement.dataset.contrast!=='high';if(on)document.documentElement.dataset.contrast='high';else delete document.documentElement.dataset.contrast;store.set('vs-contrast',on?'1':'0');applyContrast();announce(t(on?'High contrast on':'High contrast off'))};
$('#readpg').onclick=readPage;
addEventListener('hashchange',()=>{if($('#readpg').classList.contains('on'))readPage()});
$('#big').onclick=()=>{zi=(zi+1)%ZOOM.length;store.set('vs-zoom',zi);applyZoom();announce($('#big').getAttribute('aria-label'))};
new MutationObserver(()=>{for(const c of document.querySelectorAll('.stack td:not([data-l])')){let i=0,p=c;while(p=p.previousElementSibling)i+=p.colSpan;c.dataset.l=c.closest('table').rows[0].cells[i]?.textContent||''}}).observe(document.body,{childList:true,subtree:true});
(async()=>{
 const th=(store.get('vs-theme')||store.get('cmv-theme'));if(th)document.documentElement.dataset.theme=th;
 if(store.get('vs-contrast')==='1')document.documentElement.dataset.contrast='high';
 zi=+((store.get('vs-zoom')||store.get('cmv-zoom'))||0)%ZOOM.length;
 await I18N.setLang((store.get('vs-lang')||store.get('cmv-lang'))||'en');
 try{await loadElections()}catch(e){}
 addEventListener('hashchange',route);route();
})();
}
