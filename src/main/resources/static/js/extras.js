/* VoteSaathi: vote ledger, live map, turnout forecast, help chatbot, plain-language summaries, face check,
   offline booth mode, and the officer screens for import, duplicates, fraud alerts and booth kits.
   Uses the helpers app.js exports as window.VSApp. Every visible string goes through t() so Hindi works offline. */
(()=>{
const A=window.VSApp;if(!A)return;
const {api,esc,$,ic,toast,announce,fmtT,nf,pc,money,SYM,COL,pill,tabs,bindTabs,download,loadLeaflet,showErr,store}=A;
const t=(s,v)=>I18N.t(s,v),tErr=m=>I18N.tErr(m),V=A.V;
const lang=()=>I18N.lang;

/* ---- extra party symbols for imported candidates ---- */
Object.assign(SYM,{
tree:'<svg viewBox="0 0 40 40"><circle cx="20" cy="15" r="11" fill="#2e9d4f"/><circle cx="12" cy="20" r="7" fill="#3cb35f"/><circle cx="28" cy="20" r="7" fill="#3cb35f"/><rect x="18" y="22" width="4" height="15" fill="#7a4a22"/></svg>',
cycle:'<svg viewBox="0 0 40 40"><circle cx="10" cy="27" r="7" fill="none" stroke="#333" stroke-width="2.5"/><circle cx="30" cy="27" r="7" fill="none" stroke="#333" stroke-width="2.5"/><path d="M10 27l7-12h10l3 12M17 15l5 12M15 12h5" stroke="#d32f2f" stroke-width="2.5" fill="none"/></svg>',
flower:'<svg viewBox="0 0 40 40"><g fill="#ec4899"><circle cx="20" cy="10" r="6"/><circle cx="29" cy="17" r="6"/><circle cx="26" cy="27" r="6"/><circle cx="14" cy="27" r="6"/><circle cx="11" cy="17" r="6"/></g><circle cx="20" cy="19" r="5" fill="#fbbf24"/></svg>',
key:'<svg viewBox="0 0 40 40"><circle cx="13" cy="20" r="8" fill="none" stroke="#b45309" stroke-width="4"/><path d="M21 20h16M31 20v6M36 20v5" stroke="#b45309" stroke-width="4"/></svg>'});
Object.assign(COL,{tree:'#2e9d4f',cycle:'#d32f2f',flower:'#ec4899',key:'#b45309'});
Object.assign(A.SYMNAME||{},{tree:'Tree',cycle:'Cycle',flower:'Flower',key:'Key'});
const sym=s=>SYM[s]||'';
const time=ms=>fmtT(new Date(ms).toISOString());

/* =================== vote ledger (Verify page) =================== */
async function sha256(s){const b=await crypto.subtle.digest('SHA-256',new TextEncoder().encode(s));return[...new Uint8Array(b)].map(x=>x.toString(16).padStart(2,'0')).join('')}
const blockText=(prev,b)=>`${prev}|${b.seq}|${b.electionId}|${b.constituencyId}|${b.receiptHash}|${b.epochMillis}|${b.channel}`;
const CHAN={ONLINE:'Online',BOOTH:'Polling booth',TEST:'Test vote',MIGRATED:'Earlier vote'};
async function ledger(){
 const el=$('#xledger');if(!el)return;
 let d;try{d=await api('/ledger')}catch(x){el.innerHTML=`<p class="err">${esc(tErr(x.message))}</p>`;return}
 const c=d.check;
 el.innerHTML=`<h2>${ic('chain',22)} ${t('Public vote ledger')}</h2>
 <p class="note">${t('Every counted vote adds a block to a public chain. Each block holds the election, the constituency, a fingerprint of the receipt code and the time, plus the SHA-256 hash of the block before it. It never holds who voted or for whom. Changing, removing or adding any block breaks every hash after it.')}</p>
 <div class="kpis"><div class="stat"><b>${nf(c.blocks)}</b><span>${t('Blocks')}</span></div><div class="stat"><b class="${c.intact?'okt':'err'}">${c.intact?'✓':'✗'}</b><span>${t(c.intact?'Chain intact':'Chain broken')}</span></div><div class="stat"><b class="${c.countsMatch?'okt':'err'}">${c.countsMatch?'✓':'✗'}</b><span>${t(c.countsMatch?'Blocks match ballots':'Blocks and ballots differ')}</span></div></div>
 ${c.intact?'':`<p class="err">${esc(c.reason||'')}</p>`}
 <p class="note">${t('Latest block hash (write it down to compare later):')}<br><code class="hash">${esc(c.headHash)}</code></p>
 <div class="row"><button class="btn" id="lgchk">${t('Check the whole ledger in my browser')}</button><button class="btn ghost" id="lgdl">${t('Download ledger (JSON)')}</button></div>
 <p id="lgres" aria-live="polite"></p>
 <details><summary>${t('Blocks per constituency')}</summary><div class="scroll"><table class="stack"><thead><tr><th>${t('Election')}</th><th>${t('Constituency')}</th><th class="r">${t('Blocks')}</th><th class="r">${t('Ballots')}</th><th>${t('Match')}</th></tr></thead><tbody>${c.counts.map(k=>`<tr><td>${esc(k.election)}</td><td>${esc(k.constituency)}</td><td class="r">${nf(k.blocks)}</td><td class="r">${nf(k.ballots)}</td><td>${k.matches?'<span class="okt">✓</span>':'<span class="err">✗</span>'}</td></tr>`).join('')||`<tr><td colspan="5">${t('No votes cast yet.')}</td></tr>`}</tbody></table></div></details>
 <h3 class="sec">${t('Latest blocks')}</h3><div class="scroll"><table class="stack"><thead><tr><th>#</th><th>${t('Time')}</th><th>${t('Constituency')}</th><th>${t('Channel')}</th><th>${t('Hash')}</th></tr></thead><tbody>${d.latest.map(b=>`<tr><td>${b.seq}</td><td>${time(b.epochMillis)}</td><td>${esc(b.electionId)} · ${esc(b.constituencyId)}</td><td>${t(CHAN[b.channel]||b.channel)}</td><td><code>${esc(b.hash.slice(0,16))}…</code></td></tr>`).join('')||`<tr><td colspan="5">${t('No votes cast yet.')}</td></tr>`}</tbody></table></div>`;
 $('#lgchk').onclick=checkLedger;
 $('#lgdl').onclick=async()=>{try{const all=await allBlocks();download(new Blob([JSON.stringify({head:c.headHash,blocks:all},null,1)],{type:'application/json'}),'votesaathi-ledger.json');toast(t('Download started.'))}catch(x){toast(tErr(x.message))}};
}
async function allBlocks(){let out=[],after=0;for(;;){const p=await api('/ledger/blocks?after='+after+'&size=2000');out=out.concat(p);if(p.length<2000)return out;after=p[p.length-1].seq}}
async function checkLedger(){
 const el=$('#lgres');if(!crypto.subtle){el.innerHTML=`<span class="err">${t('This browser cannot check hashes here. Open the site over https or on localhost.')}</span>`;return}
 el.textContent=t('Checking…');
 try{const all=await allBlocks();let prev='0'.repeat(64),n=1;
  for(const b of all){
   if(b.seq!==n)return el.innerHTML=`<span class="err">✗ ${t('Block {n} is missing.',{n})}</span>`;
   if(b.prevHash!==prev)return el.innerHTML=`<span class="err">✗ ${t('Block {n} does not point to the block before it.',{n:b.seq})}</span>`;
   if(await sha256(blockText(prev,b))!==b.hash)return el.innerHTML=`<span class="err">✗ ${t('Block {n} was changed after it was written.',{n:b.seq})}</span>`;
   prev=b.hash;n++;if(n%500===0)el.textContent=t('Checking…')+' '+n}
  el.innerHTML=`<span class="okt">✓ ${t('Your browser recomputed all {n} blocks: the chain is intact. Latest hash {h}…',{n:nf(all.length),h:esc(prev.slice(0,16))})}</span>`;announce(el.textContent)}
 catch(x){el.innerHTML=`<span class="err">${esc(tErr(x.message))}</span>`}}
async function receiptBlock(code,sel){
 try{const b=await api('/ledger/receipt/'+encodeURIComponent(code));const mine=await sha256('receipt:'+code.trim().toUpperCase());
  $(sel).insertAdjacentHTML('beforeend',`<br><span class="note">${t('It is block {n} of the public vote ledger.',{n:b.seq})} ${mine===b.receiptHash?'✓ '+t('The fingerprint matches your code.'):''}<br><code class="hash">${esc(b.hash)}</code></span>`)}catch(x){}}

/* =================== live results map =================== */
let mapSel='VS',mapObj=null,mapTimer=null,mapLayer=null;
const STAT={OPEN:'Poll is open',UPCOMING:'Upcoming',CLOSED:'Poll is closed'};
async function renderMap(){
 clearInterval(mapTimer);await A.loadElections();
 V.innerHTML=`<section class="band"><div class="wrap"><h1>${t('Live results map')}</h1><p class="lede">${t('Constituencies on the map of India, coloured by the leading party once counting opens. While polling is open, the counts stay sealed and the map shows turnout instead. Updates every 30 seconds.')}</p>
 ${tabs(mapSel,'me')}
 <div class="mapwrap sec"><div class="card mapbig"><div id="bigmap" role="img" aria-label="${t('Map of India showing constituencies')}"></div><div class="row" style="margin-top:8px"><button class="btn ghost sm" id="india">${t('Show all of India')}</button><button class="btn ghost sm" id="zoomc">${t('Zoom to constituencies')}</button><span class="note" id="mupd"></span></div></div>
 <div class="card" id="mside"></div></div><div class="card sec" id="mlist"></div><p class="note">${t('Constituencies and locations are fictional sample data.')}</p></div></section>`;
 bindTabs('me',id=>{mapSel=id;renderMap()});
 mapObj=null;
 try{await loadLeaflet();mapObj=L.map('bigmap',{scrollWheelZoom:false,minZoom:4}).setView([22.5,80],5);
  L.tileLayer('https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png',{maxZoom:18,attribution:'&copy; OpenStreetMap contributors'}).addTo(mapObj);
  $('#india').onclick=()=>mapObj.setView([22.5,80],5)}
 catch(x){$('#bigmap').innerHTML=`<div class="mapfall">${ic('pin',40)}<p>${t('The map could not load. The table below has the same information.')}</p></div>`;$('#india').hidden=$('#zoomc').hidden=true}
 await drawMap(true);
 mapTimer=setInterval(()=>{if(A.current!=='map'){clearInterval(mapTimer);return}drawMap(false)},30000);
}
async function drawMap(fit){
 let d;try{d=await api('/map/'+mapSel)}catch(x){$('#mside').innerHTML=`<p class="err">${esc(tErr(x.message))}</p>`;return}
 const closed=d.status==='CLOSED';
 const color=s=>s.leader&&!s.leader.tie?COL[s.leader.symbol]||'#888':closed?'#888':`hsl(225 70% ${Math.max(30,80-s.turnoutPct/2)}%)`;
 if(mapObj){if(mapLayer)mapLayer.remove();mapLayer=L.layerGroup().addTo(mapObj);const pts=[];
  d.seats.forEach((s,i)=>{const off=d.seats.length>1?[(i%3-1)*0.012,(Math.floor(i/3)-0.5)*0.016]:[0,0],p=[s.lat+off[0],s.lon+off[1]];pts.push(p);
   const m=L.circleMarker(p,{radius:closed?16:10+s.turnoutPct/8,color:'#fff',weight:2,fillColor:color(s),fillOpacity:.85}).addTo(mapLayer);
   m.bindTooltip(`${s.number} · ${esc(s.name)}`,{permanent:d.seats.length<=4,direction:['right','left','top'][i%3],offset:[[14,0],[-14,0],[0,-14]][i%3]});
   m.bindPopup(`<b>${s.number} · ${esc(s.name)}</b><br>${t('Turnout')}: ${s.turnoutPct}% (${nf(s.votesCast)} / ${nf(s.electors)})<br>${s.leader?(s.leader.tie?t('Tie between the leading candidates.'):`🏆 ${esc(s.leader.candidate)} (${esc(t(s.leader.party))})<br>${t('Wins by {m} votes',{m:nf(s.leader.margin)})}`):closed?t('No votes cast.'):'🔒 '+t('Counts sealed until the poll closes')}`)});
  const z=()=>pts.length&&mapObj.fitBounds(L.latLngBounds(pts).pad(.6),{maxZoom:12});$('#zoomc').onclick=z;if(fit)z()}
 $('#mupd').textContent=t('Updated {t}',{t:new Date().toLocaleTimeString(I18N.locale,{hour:'2-digit',minute:'2-digit',second:'2-digit'})});
 $('#mside').innerHTML=`${pill(d.status)}<h2 style="margin-top:10px">${esc(d.electionName)}</h2>
  ${closed?`<p class="note">${t('{a} of {b} seats declared',{a:d.declared,b:d.total})}</p>
  <div class="tally">${d.tally.map(x=>`<div class="trow"><span class="sym mini">${sym(x.symbol)}</span><span>${esc(t(x.party))}</span><b>${x.seats}</b><span class="track"><span class="fill" style="width:${pc(x.seats,d.total)}%;background:${COL[x.symbol]||'#888'}"></span></span></div>`).join('')||`<p class="note">${t('No votes cast.')}</p>`}</div>`
  :`<p class="note">${t('Colour shows turnout: darker means more people have voted.')}</p><div class="tgrad"><span>0%</span><i></i><span>100%</span></div>`}`;
 $('#mlist').innerHTML=`<div class="scroll"><table class="stack"><thead><tr><th>${t('Constituency')}</th><th class="r">${t('Turnout')}</th><th>${t('Leading')}</th><th class="r">${t('Margin')}</th></tr></thead><tbody>${d.seats.map(s=>`<tr><td><i class="sw" style="background:${color(s)}"></i> ${s.number} · ${esc(s.name)}</td><td class="r">${s.turnoutPct}%</td><td>${s.leader?(s.leader.tie?t('Tie'):`<span class="sym mini">${sym(s.leader.symbol)}</span> ${esc(s.leader.candidate)} (${esc(s.leader.partyCode)})`):closed?'—':'🔒 '+t('Sealed')}</td><td class="r">${s.leader&&!s.leader.tie?nf(s.leader.margin):'—'}</td></tr>`).join('')}</tbody></table></div>`;
}

/* =================== summaries and forecast =================== */
let aiOn=false;
async function features(){try{const f=await api('/features');aiOn=!!f.ai;A.faceRequired=!!f.faceRequired}catch(x){}}
function summaryCard(el,title,url){
 const draw=async(useAi)=>{el.innerHTML=`<h2>${title}</h2><p class="note">${t('Writing…')}</p>`;
  let s;try{s=await api(url+(url.includes('?')?'&':'?')+'lang='+lang()+(useAi?'&ai=true':''))}catch(x){el.innerHTML=`<h2>${title}</h2><p class="err">${esc(tErr(x.message))}</p>`;return}
  el.innerHTML=`<h2>${title}</h2>${s.source==='ai'?`<p lang="${s.lang}">${esc(s.text)}</p>`:`<ul class="plain sumlist" lang="${s.lang}">${s.points.map(p=>`<li>${esc(p)}</li>`).join('')}</ul>`}
  <p class="note">${s.source==='ai'?t('Written by AI from the facts above. Check the figures before relying on them.'):t('Written automatically from the official figures, in {l}.',{l:lang()==='hi'?'हिंदी':'English'})}</p>
  ${s.aiAvailable?`<button class="btn ghost sm" id="${el.id}-ai">${t(s.source==='ai'?'Show the fact list':'Explain in simpler words (AI)')}</button>`:''}`;
  const b=$('#'+el.id+'-ai');if(b)b.onclick=()=>draw(s.source!=='ai')};
 draw(false)}
function candidateSummary(eid,cid){const el=$('#xsum');if(el)summaryCard(el,t('In plain words'),`/elections/${eid}/constituencies/${cid}/summary`)}
function resultsSummary(eid){const el=$('#xsum');if(el)summaryCard(el,t('What the results say'),`/elections/${eid}/summary`)}
async function forecast(eid,sel){
 const el=$(sel);if(!el)return;let f;try{f=await api(`/elections/${eid}/forecast`)}catch(x){el.innerHTML='';return}
 if(f.status==='UPCOMING'){el.innerHTML='';return}
 const CONF={LOW:'Low confidence',MEDIUM:'Medium confidence',HIGH:'High confidence',FINAL:'Final'};
 const W=600,H=170,n=f.curve.length,max=Math.max(10,Math.ceil(Math.max(f.highPct||0,...f.curve.map(p=>p.pct))/10)*10);
 const xy=(p,i)=>`${(i/(Math.max(1,n-1))*W).toFixed(1)},${(H-p.pct/max*H).toFixed(1)}`;
 const past=f.curve.map((p,i)=>[p,i]).filter(([p])=>!p.predicted),fut=f.curve.map((p,i)=>[p,i]).filter(([p])=>p.predicted);
 const line=(arr,dash)=>arr.length?`<polyline fill="none" stroke="${dash?'var(--saf)':'var(--pri)'}" stroke-width="3" ${dash?'stroke-dasharray="7 5"':''} vector-effect="non-scaling-stroke" points="${arr.map(([p,i])=>xy(p,i)).join(' ')}"/>`:'';
 const joinPt=past.length&&fut.length?[past[past.length-1],...fut]:fut;
 el.innerHTML=`<div class="card"><h3>${ic('chart',18)} ${t('Turnout prediction')}</h3>
  <div class="kpis"><div class="stat"><b>${f.nowPct}%</b><span>${t('Turnout now')}</span></div><div class="stat"><b>${f.predictedPct??'—'}%</b><span>${t(f.status==='CLOSED'?'Final turnout':'Expected at close')}</span></div><div class="stat"><b>${f.lowPct??'—'}–${f.highPct??'—'}%</b><span>${t('Likely range')}</span></div><div class="stat"><b style="font-size:20px">${t(CONF[f.confidence]||f.confidence)}</b><span>${t('{p}% of polling time past',{p:f.elapsedPct})}</span></div></div>
  ${n>1?`<div class="fchart" aria-hidden="true"><svg viewBox="0 0 ${W} ${H}" preserveAspectRatio="none"><line x1="0" y1="${H/2}" x2="${W}" y2="${H/2}" stroke="var(--line)"/>${line(past,false)}${line(joinPt,true)}</svg><div class="yax"><span>${max}%</span><span>${max/2}%</span><span>0%</span></div></div>
  <div class="legend"><span><i class="sw" style="background:var(--pri)"></i>${t('Actual')}</span><span><i class="sw" style="background:var(--saf)"></i>${t('Predicted')}</span><span class="note">${t('Poll closes {t}',{t:fmtT(f.closesAt)})}</span></div>`:''}
  <p class="note">${esc(tErr(f.explanation))}</p>
  ${f.mlPrior?`<p class="note">${t('ML prior: {p}% (range {a}–{b}%), used while little of the poll has passed.',{p:f.mlPrior.pct,a:f.mlPrior.low,b:f.mlPrior.high})}</p>`:'' }
  ${f.constituencies.length>1?`<div class="scroll"><table class="stack"><thead><tr><th>${t('Constituency')}</th><th class="r">${t('Turnout now')}</th><th class="r">${t('Expected at close')}</th></tr></thead><tbody>${f.constituencies.map(c=>`<tr><td>${esc(c.name)}</td><td class="r">${c.nowPct}%</td><td class="r">${c.predictedPct}%</td></tr>`).join('')}</tbody></table></div>`:''}</div>`;
}

/* =================== face check (in the browser) =================== */
const FACE_LIB='https://cdn.jsdelivr.net/npm/@vladmandic/face-api@1.7.14/dist/face-api.js',FACE_MODELS='https://cdn.jsdelivr.net/npm/@vladmandic/face-api@1.7.14/model/';
let faceP=null;
function loadFace(){if(faceP)return faceP;faceP=new Promise((ok,no)=>{const s=document.createElement('script');s.src=FACE_LIB;s.crossOrigin='anonymous';s.onload=ok;s.onerror=()=>no(new Error('Face model could not load'));document.head.append(s)})
 .then(()=>Promise.all([faceapi.nets.tinyFaceDetector.loadFromUri(FACE_MODELS),faceapi.nets.faceLandmark68Net.loadFromUri(FACE_MODELS),faceapi.nets.faceRecognitionNet.loadFromUri(FACE_MODELS)]))
 .catch(e=>{faceP=null;throw e});return faceP}
async function describe(input){await loadFace();const r=await faceapi.detectSingleFace(input,new faceapi.TinyFaceDetectorOptions({inputSize:416,scoreThreshold:.5})).withFaceLandmarks().withFaceDescriptor();return r?Array.from(r.descriptor):null}
async function startCam(video){if(!navigator.mediaDevices||!navigator.mediaDevices.getUserMedia)throw new Error('No camera');const st=await navigator.mediaDevices.getUserMedia({video:{facingMode:'user',width:{ideal:640}},audio:false});video.srcObject=st;await video.play();return st}
const stopCam=st=>{try{st&&st.getTracks().forEach(x=>x.stop())}catch(e){}};
function snapshot(video,max=320){const c=document.createElement('canvas'),s=Math.min(1,max/Math.max(video.videoWidth,video.videoHeight));c.width=Math.round(video.videoWidth*s);c.height=Math.round(video.videoHeight*s);c.getContext('2d').drawImage(video,0,0,c.width,c.height);return c}
async function renderFace(){
 const vs=A.vs;let stream=null;
 V.innerHTML=`<section class="auth band"><div class="wrap">${A.steps(1)}<div class="grid"><div><h1>${t('Face check')}</h1><p class="lede">${t('You registered with a photo, so we check that it is really you before showing the ballot. Your camera picture stays on this device; only a set of numbers describing your face is sent and compared.')}</p>
 <ul class="plain note"><li>✓ ${t('Face the camera in good light')}</li><li>✓ ${t('Remove sunglasses or a mask')}</li><li>✓ ${t('Only you in the picture')}</li></ul></div>
 <div class="card authcard"><span class="badge">${ic('shield',18)} ${t('Step 2 of 6')}</span><div class="camwrap"><video id="cam" playsinline muted aria-label="${t('Camera preview')}"></video><div class="camring"></div></div>
 <p class="note" id="fst" aria-live="polite">${t('Loading the face model…')}</p><p class="err" id="e" role="alert"></p>
 <div class="row"><button class="btn" id="fgo" disabled style="flex:1">${t('Check my face')}</button><button class="btn ghost" id="fskip" ${vs.faceRequired?'hidden':''}>${t('My camera does not work')}</button></div></div></div></div></section>`;
 const done=()=>{stopCam(stream);A.vs.step='choose';A.renderVote()};
 $('#fskip').onclick=async()=>{try{await api('/voter/face/skip',{body:{reason:$('#e').textContent||'camera not available'}});stopCam(stream);toast(t('Face check skipped. This is recorded.'));done()}catch(x){showErr('#e',x)}};
 try{await Promise.all([loadFace(),startCam($('#cam')).then(s=>stream=s)]);$('#fst').textContent=t('Ready. Look at the camera and press the button.');$('#fgo').disabled=false}
 catch(x){$('#fst').textContent='';$('#e').textContent=t(String(x.message).includes('model')?'The face model could not load. Check your internet connection.':'The camera could not start. Allow camera access, or use the other button.');return}
 $('#fgo').onclick=async()=>{$('#e').textContent='';$('#fgo').disabled=true;$('#fst').textContent=t('Checking…');
  try{const d=await describe($('#cam'));if(!d){$('#fst').textContent='';$('#e').textContent=t('No face found. Move closer to the camera, in good light.');return}
   const r=await api('/voter/face',{body:{descriptor:d}});
   if(r.matched){$('#fst').innerHTML=`<span class="okt">✓ ${t('Face matched.')}</span>`;announce(t('Face matched.'));setTimeout(done,700)}
   else{$('#fst').textContent='';$('#e').textContent=t('Your face did not match the registered photo. {n} tries left.',{n:r.triesLeft})}}
  catch(x){showErr('#e',x);if(x.status===403||x.status===401){stopCam(stream);setTimeout(()=>{A.vs={step:'login'};A.renderVote()},3500)}}
  finally{if($('#fgo'))$('#fgo').disabled=false}};
}
/* registration photo: camera or file; the face numbers are worked out here, in the browser */
let reg={photo:null,desc:null,stream:null};
function bindRegPhoto(){
 const el=$('#regphoto');if(!el)return;reg={photo:null,desc:null,stream:null};
 el.innerHTML=`<fieldset class="photofs"><legend>${t('Photo (optional)')}</legend><p class="hint">${t('Add a clear photo of your face to sign in with a face check later. It is shown to the election office with your application.')}</p>
 <div class="photorow"><div class="pbox" id="pbox">${ic('one',40)}</div><div class="row" style="margin:0;flex-direction:column;align-items:stretch">
 <button type="button" class="btn ghost sm" id="pcam">${t('Use camera')}</button><label class="btn ghost sm" style="margin:0">${t('Choose a file')}<input type="file" id="pfile" accept="image/jpeg,image/png" hidden></label>
 <button type="button" class="btn sm" id="psnap" hidden>${t('Take photo')}</button><button type="button" class="btn ghost sm" id="pclear" hidden>${t('Remove photo')}</button></div></div><p class="note" id="pst" aria-live="polite"></p></fieldset>`;
 const set=async(canvas)=>{$('#pst').textContent=t('Checking the photo…');reg.photo=canvas.toDataURL('image/jpeg',.82);$('#pbox').innerHTML=`<img src="${reg.photo}" alt="${t('Your photo')}">`;$('#pclear').hidden=false;
  try{reg.desc=await describe(canvas);$('#pst').innerHTML=reg.desc?`<span class="okt">✓ ${t('Face found. You can use the face check when voting.')}</span>`:`<span class="err">${t('No face found in this photo. Try another one.')}</span>`;if(!reg.desc)reg.photo=null}
  catch(x){reg.desc=null;$('#pst').textContent=t('The photo is saved, but the face model could not load, so the face check will not be used.')}};
 $('#pfile').onchange=e=>{const f=e.target.files[0];if(!f)return;if(f.size>8e6){$('#pst').textContent=t('Choose a photo smaller than 8 MB.');return}
  const img=new Image();img.onload=()=>{const c=document.createElement('canvas'),s=Math.min(1,320/Math.max(img.width,img.height));c.width=Math.round(img.width*s);c.height=Math.round(img.height*s);c.getContext('2d').drawImage(img,0,0,c.width,c.height);URL.revokeObjectURL(img.src);set(c)};img.src=URL.createObjectURL(f)};
 $('#pcam').onclick=async()=>{try{$('#pbox').innerHTML='<video id="pvid" playsinline muted></video>';reg.stream=await startCam($('#pvid'));$('#psnap').hidden=false;loadFace().catch(()=>{})}catch(x){$('#pst').textContent=t('The camera could not start. Choose a file instead.')}};
 $('#psnap').onclick=()=>{const c=snapshot($('#pvid'));stopCam(reg.stream);reg.stream=null;$('#psnap').hidden=true;set(c)};
 $('#pclear').onclick=()=>{stopCam(reg.stream);reg={photo:null,desc:null,stream:null};bindRegPhoto()};
}
function regPhoto(){stopCam(reg.stream);return reg.photo?{photo:reg.photo,faceDescriptor:reg.desc}:{}}

/* =================== help chatbot =================== */
let chatLog=[];
function chatWidget(){
 if($('#chatbtn'))return;
 document.body.insertAdjacentHTML('beforeend',`<button class="chatbtn" id="chatbtn" type="button" aria-expanded="false" aria-controls="chatbox"><svg viewBox="0 0 24 24" width="26" height="26" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M21 12a8 8 0 0 1-11.6 7.1L4 20l1.1-4.6A8 8 0 1 1 21 12Z"/><path d="M8.5 11h.01M12 11h.01M15.5 11h.01"/></svg><span id="chatlbl"></span></button>
 <div class="chatbox" id="chatbox" role="dialog" aria-labelledby="chathead" hidden><div class="chathead"><b id="chathead"></b><button class="iconbtn" id="chatx" type="button">✕</button></div><div class="chatlog" id="chatlog" aria-live="polite"></div><div class="chips" id="chatsug"></div>
 <form id="chatf" class="chatf"><input id="chatq" maxlength="500" autocomplete="off"><button class="btn sm" id="chatsend"></button></form></div>`);
 $('#chatbtn').onclick=()=>{const b=$('#chatbox'),open=b.hidden;b.hidden=!open;$('#chatbtn').setAttribute('aria-expanded',open);if(open){drawChat();$('#chatq').focus()}};
 $('#chatx').onclick=()=>{$('#chatbox').hidden=true;$('#chatbtn').setAttribute('aria-expanded','false');$('#chatbtn').focus()};
 $('#chatf').onsubmit=e=>{e.preventDefault();ask($('#chatq').value)};
 chatText()}
function chatText(){if(!$('#chatbtn'))return;$('#chatlbl').textContent=t('Help');$('#chathead').textContent=t('VoteSaathi help');$('#chatx').setAttribute('aria-label',t('Close help'));$('#chatq').placeholder=t('Ask in Hindi or English');$('#chatq').setAttribute('aria-label',t('Your question'));$('#chatsend').textContent=t('Send');if(!$('#chatbox').hidden)drawChat()}
function drawChat(sugg){
 const log=$('#chatlog');
 log.innerHTML=(chatLog.length?'':`<div class="msg bot">${t('Namaste! Ask me how to vote, register, find your booth, or check your receipt. You can ask in Hindi or English.')}</div>`)
  +chatLog.map(m=>`<div class="msg ${m.who}" ${m.lang?`lang="${m.lang}"`:''}>${esc(m.text)}${m.link?` <a href="${esc(m.link)}">${t('Open page')} →</a>`:''}${m.src==='ai'?`<small>${t('AI answer')}</small>`:''}</div>`).join('');
 log.scrollTop=log.scrollHeight;
 const s=sugg||(lang()==='hi'?['वोट कैसे दें?','मेरा बूथ कहाँ है?','OTP नहीं आया','परिणाम कब आएँगे?']:['How do I vote?','Where is my booth?','I did not get the OTP','When are the results?']);
 $('#chatsug').innerHTML=s.map(q=>`<button type="button" class="chip" data-q="${esc(q)}">${esc(q)}</button>`).join('');
 $('#chatsug').querySelectorAll('[data-q]').forEach(b=>b.onclick=()=>ask(b.dataset.q))}
async function ask(q){q=(q||'').trim();if(!q)return;$('#chatq').value='';chatLog.push({who:'me',text:q});chatLog.push({who:'bot',text:'…'});drawChat();
 try{const r=await api('/chat',{body:{question:q,lang:lang()}});chatLog[chatLog.length-1]={who:'bot',text:r.answer,link:r.link,lang:r.lang,src:r.source};drawChat(r.suggestions)}
 catch(x){chatLog[chatLog.length-1]={who:'bot',text:tErr(x.message)};drawChat()}
 if(chatLog.length>40)chatLog=chatLog.slice(-40)}

/* =================== officer panels =================== */
const ACS=[['NVP','12 · Navapur'],['STE','27 · Sitapura East'],['RGN','41 · Rangnagar North']];
const LEVEL={HIGH:['closed','High'],MEDIUM:['pend','Medium'],LOW:['open','Low']};
let fraudTest=false;
function office(e,d){
 const el=$('#xoffice');if(!el)return;const can=A.can;
 el.innerHTML=`<div class="sec" id="ofc"></div>
 <div class="sec card" id="ofraud"></div>
 <div class="sec card" id="odup"></div>
 ${can('BOOTH')||can('VIEW')?`<div class="sec card" id="okits"></div>`:''}
 ${can('IMPORT')?`<div class="sec card" id="oimp"></div>`:''}`;
 forecast(e.id,'#ofc');fraudPanel(e);dupPanel();kitPanel(e);if(can('IMPORT'))importPanel();
}
async function fraudPanel(e){
 const el=$('#ofraud');el.innerHTML=`<h2>${t('Unusual voting patterns')}</h2><p class="note">${t('Checking…')}</p>`;
 let r;try{r=await api(`/office/fraud?election=${e.id}&includeTest=${fraudTest}`)}catch(x){el.innerHTML=`<h2>${t('Unusual voting patterns')}</h2><p class="err">${esc(tErr(x.message))}</p>`;return}
 el.innerHTML=`<h2>${t('Unusual voting patterns')}</h2><p class="note">${t('Simple, explainable checks: bursts of votes, many electors on one device, night voting, very high turnout, votes straight after joining the roll, repeated wrong OTPs or face checks, double votes at booths, one-sided results and the vote ledger. Alerts are leads to look into, not proof.')}</p>
 <label class="check"><input type="checkbox" id="ftest" ${fraudTest?'checked':''}> ${t('Include test votes')}</label>
 <p class="note">${r.mlModel?'✓ '+t('The machine-learning model ({m}) also scored the real votes.',{m:esc(r.mlModel)}):t('Machine-learning service is off; the rules above still run.')}</p>
 <p class="note">${t('{n} votes checked',{n:nf(r.votesChecked)})} · <span class="pill closed">${r.high} ${t('High')}</span> <span class="pill pend">${r.medium} ${t('Medium')}</span> <span class="pill open">${r.low} ${t('Low')}</span></p>
 ${r.alerts.length?`<ul class="alerts">${r.alerts.map(a=>`<li class="alert ${a.level.toLowerCase()}"><span class="pill ${LEVEL[a.level][0]}">${t(LEVEL[a.level][1])}</span> <b>${esc(t(a.title))}</b>${a.constituency?` · ${esc(a.constituency)}`:''}<br><span class="note">${esc(a.detail)}</span></li>`).join('')}</ul>`:`<p class="okt">✓ ${t('Nothing unusual found.')}</p>`}`;
 $('#ftest').onchange=ev=>{fraudTest=ev.target.checked;fraudPanel(e)};
}
async function dupPanel(){
 const el=$('#odup');el.innerHTML=`<h2>${t('Possible duplicate electors')}</h2><p class="note">${t('Finds people who may be on the roll twice: the same name spelled differently, day and month of birth swapped, or the same mobile number. Test voters are left out.')}</p><button class="btn ghost" id="dupgo">${t('Scan the roll')}</button><div id="dupres" aria-live="polite"></div>`;
 $('#dupgo').onclick=async()=>{const o=$('#dupres');o.innerHTML=`<p class="note">${t('Checking…')}</p>`;
  try{const s=await api('/office/duplicates');
   o.innerHTML=`<p class="note">${t('{n} electors checked',{n:nf(s.checked)})} · <span class="pill closed">${s.high} ${t('High')}</span> <span class="pill pend">${s.medium} ${t('Medium')}</span> <span class="pill open">${s.low} ${t('Low')}</span></p>
   ${s.matches.length?`<div class="scroll"><table class="stack"><thead><tr><th>${t('Level')}</th><th>${t('Electors')}</th><th>${t('Why')}</th><th class="r">${t('Name match')}</th></tr></thead><tbody>${s.matches.map(m=>`<tr><td><span class="pill ${LEVEL[m.severity][0]}">${t(LEVEL[m.severity][1])}</span></td><td>${m.voters.map(v=>`<b>${esc(v.epic)}</b> ${esc(v.name)}<br><span class="note">${esc(v.dob)} · ${esc(v.assembly)} · ${esc(v.mobileHint)}</span>`).join('<br>')}</td><td>${esc(t(m.reason))}</td><td class="r">${m.score}%</td></tr>`).join('')}</tbody></table></div>`:`<p class="okt">✓ ${t('No likely duplicates found.')}</p>`}`}
  catch(x){o.innerHTML=`<p class="err">${esc(tErr(x.message))}</p>`}};
}
async function kitPanel(e){
 const el=$('#okits');if(!el)return;let kits=[];try{kits=await api('/office/booth-kits?election='+e.id)}catch(x){}
 const can=A.can;
 el.innerHTML=`<h2>${t('Offline polling booths')}</h2><p class="note">${t('Download a booth kit while online. The booth device then works without internet: the presiding officer checks each elector\'s ID, and the elector votes on the device. Votes upload automatically, signed with the kit\'s key, when the connection returns. An elector who already voted elsewhere is refused at upload.')}</p>
 ${can('BOOTH')&&e.status!=='CLOSED'?`<form class="row" id="kitf"><select id="kac" aria-label="${t('Assembly constituency')}" style="max-width:240px">${ACS.map(([id,n])=>`<option value="${id}">${n}</option>`).join('')}</select><select id="kbo" aria-label="${t('Polling booth')}" style="max-width:120px"><option value="0">${t('Booth')} 1</option><option value="1">${t('Booth')} 2</option></select><button class="btn">${t('Download booth kit')}</button></form>`:''}
 <p class="err" id="ke" role="alert"></p>
 ${kits.length?`<div class="scroll"><table class="stack"><thead><tr><th>${t('Kit')}</th><th>${t('Booth')}</th><th>${t('Issued')}</th><th>${t('Last upload')}</th><th class="r">${t('Counted')}</th><th class="r">${t('Refused')}</th><th>${t('Action')}</th></tr></thead><tbody>${kits.map(k=>`<tr><td><code>${esc(k.kitId)}</code>${k.revoked?` <span class="pill closed">${t('Revoked')}</span>`:''}</td><td>${esc(k.assembly)} · ${t('Part {n}',{n:k.partNo})}<br><span class="note">${esc(k.station)}</span></td><td>${fmtT(k.issuedAt)}<br><span class="note">${esc(k.issuedBy)}</span></td><td>${k.lastSyncAt?fmtT(k.lastSyncAt):'—'}</td><td class="r">${k.accepted}</td><td class="r">${k.rejected}</td><td>${can('POLL')&&!k.revoked?`<button class="btn ghost sm" data-rv="${esc(k.kitId)}">${t('Revoke')}</button>`:''}</td></tr>`).join('')}</tbody></table></div>`:''}
 <p><a class="btn ghost sm" href="#booth-mode">${t('Open booth mode on this device')} →</a></p>`;
 if($('#kitf'))$('#kitf').onsubmit=async ev=>{ev.preventDefault();try{const k=await api('/office/booth-kits',{body:{electionId:e.id,acId:$('#kac').value,booth:+$('#kbo').value}});saveKit(k);toast(t('Booth kit saved on this device.'));location.hash='#booth-mode'}catch(x){showErr('#ke',x)}};
 el.querySelectorAll('[data-rv]').forEach(b=>b.onclick=async()=>{if(!confirm(t('Revoke this kit? Its votes not yet uploaded will be refused.')))return;try{await api(`/office/booth-kits/${encodeURIComponent(b.dataset.rv)}/revoke`,{body:{}});kitPanel(e)}catch(x){showErr('#ke',x)}});
}
function importPanel(){
 const el=$('#oimp');let kind='voters',file=null;
 el.innerHTML=`<h2>${t('Bulk import from Excel or CSV')}</h2><p class="note">${t('Add many electors or candidates at once from an .xlsx or .csv file. Preview first: every row is checked with the same rules as the online form and against the roll for duplicates. Candidates can only be added before polling starts.')}</p>
 <div class="row"><select id="ikind" aria-label="${t('What to import')}" style="max-width:220px"><option value="voters">${t('Electors')}</option><option value="candidates">${t('Candidates')}</option></select>
 <a class="btn ghost sm" id="itpl" href="/api/office/import/voters/template">${t('Download template')}</a></div>
 <div class="drop" id="idrop" tabindex="0" role="button" aria-label="${t('Choose a file')}">${ic('doc',28)}<span id="iname">${t('Drop a file here or click to choose (.xlsx or .csv, up to 5 MB)')}</span><input type="file" id="ifile" accept=".xlsx,.csv,text/csv,application/vnd.openxmlformats-officedocument.spreadsheetml.sheet" hidden></div>
 <div class="row"><button class="btn ghost" id="iprev" disabled>${t('Preview')}</button><button class="btn" id="igo" disabled>${t('Import')}</button></div><p class="err" id="ie" role="alert"></p><div id="ires" aria-live="polite"></div>`;
 const pick=f=>{if(!f)return;file=f;$('#iname').textContent=f.name+' · '+Math.ceil(f.size/1024)+' KB';$('#iprev').disabled=false;$('#igo').disabled=true;$('#ires').innerHTML=''};
 $('#ikind').onchange=ev=>{kind=ev.target.value;$('#itpl').href=`/api/office/import/${kind}/template`;$('#igo').disabled=true;$('#ires').innerHTML=''};
 $('#idrop').onclick=()=>$('#ifile').click();$('#idrop').onkeydown=ev=>{if(ev.key==='Enter'||ev.key===' '){ev.preventDefault();$('#ifile').click()}};
 $('#ifile').onchange=ev=>pick(ev.target.files[0]);
 $('#idrop').ondragover=ev=>{ev.preventDefault();$('#idrop').classList.add('on')};$('#idrop').ondragleave=()=>$('#idrop').classList.remove('on');
 $('#idrop').ondrop=ev=>{ev.preventDefault();$('#idrop').classList.remove('on');pick(ev.dataTransfer.files[0])};
 const send=async commit=>{$('#ie').textContent='';const fd=new FormData();fd.append('file',file);
  let r;try{const res=await fetch(`/api/office/import/${kind}?commit=${commit}`,{method:'POST',headers:{'X-Officer-Token':A.officer},body:fd});const d=await res.json().catch(()=>({}));if(!res.ok)throw Object.assign(new Error(d.error||'Request failed'),{status:res.status});r=d}catch(x){showErr('#ie',x);return}
  const ST={OK:['open','Ready'],WARN:['pend','Check'],SKIP:['pend','Skipped'],ERROR:['closed','Error']};
  $('#ires').innerHTML=`<p>${r.committed?`<b class="okt">✓ ${t('{n} added.',{n:r.added})}</b>`:`<b>${t('Preview: {n} rows can be added.',{n:r.added})}</b>`} ${t('{a} skipped as duplicates, {b} with errors, {c} to check.',{a:r.skipped,b:r.errors,c:r.warnings})}</p>
  <div class="scroll" style="max-height:340px"><table class="stack"><thead><tr><th>${t('Row')}</th><th>${t('Status')}</th><th>${t('Name')}</th><th>${t('Detail')}</th></tr></thead><tbody>${r.results.map(x=>`<tr><td>${x.row}</td><td><span class="pill ${ST[x.status][0]}">${t(ST[x.status][1])}</span></td><td>${esc(x.name)}</td><td>${esc(tErr(x.detail))}</td></tr>`).join('')}</tbody></table></div>`;
  $('#igo').disabled=r.committed||r.added===0;if(r.committed){toast(t('{n} added.',{n:r.added}));file=null;$('#iprev').disabled=true}};
 $('#iprev').onclick=()=>send(false);$('#igo').onclick=()=>send(true);
}

/* =================== offline booth mode =================== */
const KITS='vs-booth-kits',PEND='vs-booth-pending';
const jget=(k,d)=>{try{return JSON.parse(store.get(k))||d}catch(e){return d}},jset=(k,v)=>store.set(k,JSON.stringify(v));
function saveKit(k){const all=jget(KITS,{});all[k.kitId]={...k,marked:{}};jset(KITS,all);store.set('vs-booth-current',k.kitId)}
let bm={step:'roll',q:'',voter:null},syncing=false;
function curKit(){const all=jget(KITS,{}),id=store.get('vs-booth-current');return all[id]||Object.values(all)[0]||null}
function pending(){return jget(PEND,[])}
async function hmac(hex,text){const key=await crypto.subtle.importKey('raw',new Uint8Array(hex.match(/../g).map(h=>parseInt(h,16))),{name:'HMAC',hash:'SHA-256'},false,['sign']);
 const s=await crypto.subtle.sign('HMAC',key,new TextEncoder().encode(text));return[...new Uint8Array(s)].map(x=>x.toString(16).padStart(2,'0')).join('')}
async function sync(quiet){
 if(syncing||!navigator.onLine)return;const all=pending();if(!all.length)return;syncing=true;
 const kits=jget(KITS,{});let ok=0,bad=0;
 try{for(const kitId of [...new Set(all.map(v=>v.kitId))]){const k=kits[kitId];if(!k)continue;
   const votes=all.filter(v=>v.kitId===kitId).slice(0,500).map(v=>({id:v.id,epic:v.epic,candidateIndex:v.candidateIndex,castAt:v.castAt}));
   const text=kitId+votes.map(v=>`\n${v.id}|${v.epic}|${v.candidateIndex}|${v.castAt}`).join('');
   const r=await api('/booth-sync',{body:{kitId,votes,signature:await hmac(k.secret,text)}});
   const done=new Set();r.outcomes.forEach(o=>{if(o.status!=='RETRY'){done.add(o.id);if(o.status==='ACCEPTED')ok++;else{bad++;const v=all.find(x=>x.id===o.id);if(v&&k.marked[v.epic])k.marked[v.epic]='refused'}}});
   jset(PEND,pending().filter(v=>!done.has(v.id)));kits[kitId]=k;jset(KITS,kits)}
  if(!quiet||ok||bad)toast(t('Uploaded: {a} counted, {b} refused.',{a:ok,b:bad}))}
 catch(x){if(!quiet)toast(tErr(x.message))}
 finally{syncing=false;if(A.current==='booth-mode')drawBooth()}}
addEventListener('online',()=>{sync(true);if(A.current==='booth-mode')drawBooth()});addEventListener('offline',()=>{if(A.current==='booth-mode')drawBooth()});
setInterval(()=>sync(true),60000);
function renderBoothMode(){bm={step:'roll',q:'',voter:null};drawBooth()}
function drawBooth(){
 const k=curKit(),pend=pending(),online=navigator.onLine;
 const head=`<div class="ohead"><div><span class="badge">${ic('pin',16)} ${t('Booth mode')}</span><h1 style="margin:6px 0 0">${t('Offline polling booth')}</h1></div><div class="row" style="margin:0"><span class="pill ${online?'open':'closed'}"><i class="dot"></i>${t(online?'Online':'Offline')}</span><span class="pill pend">${t('{n} votes waiting to upload',{n:pend.length})}</span><button class="btn ghost sm" id="bsync" ${online&&pend.length?'':'disabled'}>${t('Upload now')}</button></div></div>`;
 if(!k){V.innerHTML=`<section class="band"><div class="wrap">${head}<div class="card sec"><h2>${t('No booth kit on this device')}</h2><p>${t('A presiding or returning officer downloads a kit from Election office → Offline polling booths, while online.')}</p><a class="btn" href="#office">${t('Election office')}</a></div></div></section>`;bindSync();return}
 const c=k.constituency,ended=Date.now()>new Date(k.end).getTime(),notYet=Date.now()<new Date(k.start).getTime();
 let body='';
 if(bm.step==='roll'){
  const q=bm.q.trim().toUpperCase(),list=k.voters.filter(v=>!q||v.epic.includes(q)||v.name.toUpperCase().includes(q)).slice(0,50);
  body=`<div class="grid sec"><div class="card"><h2>${esc(k.electionName)}</h2><p class="note">${esc(k.assembly)} · ${t('Part {n}',{n:k.partNo})} · ${esc(k.station)}<br>${t('Kit')} <code>${esc(k.kitId)}</code> · ${fmtT(k.start)} – ${fmtT(k.end)}</p>
   ${ended?`<p class="err">${t('Polling hours are over. Upload any waiting votes.')}</p>`:notYet?`<p class="err">${t('Polling has not started yet.')}</p>`:''}
   <p class="note">${t('1. Check the elector\'s photo ID. 2. Find them below and press Allow to vote. 3. Turn the screen to the elector. Each elector can vote once on this device; the server also refuses anyone who already voted elsewhere.')}</p>
   ${Object.keys(jget(KITS,{})).length>1?`<label for="bkit">${t('Kit')}</label><select id="bkit">${Object.values(jget(KITS,{})).map(x=>`<option value="${esc(x.kitId)}" ${x.kitId===k.kitId?'selected':''}>${esc(x.electionName)} · ${t('Part {n}',{n:x.partNo})}</option>`).join('')}</select>`:''}
   <button class="btn ghost sm" id="bdel" style="margin-top:10px">${t('Remove this kit from the device')}</button></div>
   <div class="card"><label for="bq" style="margin-top:0">${t('Find elector by EPIC or name')}</label><input id="bq" value="${esc(bm.q)}" autocomplete="off">
   <ul class="plain roll">${list.map(v=>{const m=k.marked[v.epic];return`<li><span><b>${esc(v.name)}</b><br><span class="note">${esc(v.epic)} · ${t('Born {y}',{y:v.birthYear})}</span></span>${v.voted||m==='voted'?`<span class="pill open">✓ ${t('Voted')}</span>`:m==='refused'?`<span class="pill closed">${t('Refused')}</span>`:`<button class="btn sm" data-allow="${esc(v.epic)}" ${ended||notYet?'disabled':''}>${t('Allow to vote')}</button>`}</li>`}).join('')||`<li class="note">${t('Nothing matches.')}</li>`}</ul></div></div>`;
 }else if(bm.step==='ballot'){
  body=`<div class="sec"><div class="card vstrip"><div><b>${t('Voter')}</b>${esc(bm.voter.name)}</div><div><b>${t('EPIC no.')}</b>${esc(bm.voter.epic.slice(0,3))}••••${esc(bm.voter.epic.slice(7))}</div><div><b>${t('Constituency')}</b>${c.number} · ${esc(c.name)}</div></div>
   <h2 class="sec">${t('Press the blue button next to your choice')}</h2><div class="booth"><div class="evm" role="group" aria-label="${t('Ballot unit')}"><div class="evmtop"><span>${t('Ballot unit')} · ${c.number} ${esc(c.name)}</span><span><i class="lamp g"></i>${t('Ready')}</span></div>
   ${c.candidates.map((x,i)=>{const nota=x.party.code==='NOTA';return`<div class="cand"><span class="sn" aria-hidden="true">${i+1}</span><span class="nm" aria-hidden="true">${nota?'NOTA':esc(x.name)}<small>${esc(t(x.party.name))}</small></span><span class="sym" aria-hidden="true">${sym(x.party.symbol)}</span><i class="lamp" aria-hidden="true"></i><button class="vbtn" data-bv="${i}" aria-label="${esc(nota?t('None of the above'):x.name+', '+t(x.party.name))}"></button></div>`}).join('')}</div></div>
   <button class="btn ghost" id="bcancel">${t('Cancel')}</button></div>`;
 }else if(bm.step==='done'){
  body=`<div class="card sec authcard"><h2>✓ ${t('Vote recorded on this device')}</h2><p>${t('It will be uploaded when the booth is online. Please hand the device back to the officer.')}</p><button class="btn" id="bnext">${t('Next elector')}</button></div>`;
 }
 V.innerHTML=`<section class="band"><div class="wrap">${head}${body}<p class="note">${t('Votes are kept in this browser until they are uploaded. Do not clear the browser data on a booth device.')}</p></div></section>`;
 bindSync();
 if($('#bq')){$('#bq').oninput=e=>{bm.q=e.target.value;const pos=e.target.selectionStart;drawBooth();const q=$('#bq');q.focus();q.setSelectionRange(pos,pos)}}
 if($('#bkit'))$('#bkit').onchange=e=>{store.set('vs-booth-current',e.target.value);drawBooth()};
 if($('#bdel'))$('#bdel').onclick=()=>{if(pending().some(v=>v.kitId===k.kitId)){toast(t('Upload the waiting votes first.'));return}if(!confirm(t('Remove this kit from the device?')))return;const all=jget(KITS,{});delete all[k.kitId];jset(KITS,all);drawBooth()};
 V.querySelectorAll('[data-allow]').forEach(b=>b.onclick=()=>{bm.voter=k.voters.find(v=>v.epic===b.dataset.allow);bm.step='ballot';drawBooth();window.scrollTo(0,0)});
 V.querySelectorAll('[data-bv]').forEach(b=>b.onclick=()=>{
  const id=(crypto.randomUUID?crypto.randomUUID():Date.now().toString(36)+Math.random().toString(36).slice(2,12));
  const p=pending();p.push({id,kitId:k.kitId,epic:bm.voter.epic,candidateIndex:+b.dataset.bv,castAt:Date.now()});jset(PEND,p);
  const all=jget(KITS,{});all[k.kitId].marked[bm.voter.epic]='voted';jset(KITS,all);
  try{const a=new(window.AudioContext||window.webkitAudioContext)(),o=a.createOscillator(),g=a.createGain();o.frequency.value=1250;g.gain.value=.08;o.connect(g).connect(a.destination);o.start();o.stop(a.currentTime+1)}catch(e){}
  bm={step:'done',q:'',voter:null};drawBooth();sync(true)});
 if($('#bcancel'))$('#bcancel').onclick=()=>{bm.step='roll';drawBooth()};
 if($('#bnext'))$('#bnext').onclick=()=>{bm.step='roll';drawBooth()};
}
function bindSync(){const b=$('#bsync');if(b)b.onclick=()=>sync(false)}

/* =================== wiring =================== */
A.R.map=renderMap;A.R['booth-mode']=renderBoothMode;
window.VSX={renderFace,bindRegPhoto,regPhoto,candidateSummary,resultsSummary,forecast,ledger,receiptBlock,office,chrome:chatText};
features();chatWidget();
if('serviceWorker' in navigator&&location.protocol!=='file:')addEventListener('load',()=>navigator.serviceWorker.register('/sw.js').catch(()=>{}));
})();
