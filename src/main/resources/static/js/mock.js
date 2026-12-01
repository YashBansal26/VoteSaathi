/* In-browser stand-in for the Java API. Used only when no VoteSaathi server answers (for example the online preview).
   It mirrors the server's rules so the preview behaves the same; the real logic lives in the Spring Boot services. */
window.CMVMock=(()=>{
const K='castmyvote-preview-v2';
const P={JPD:['JPD','Jan Pragati Dal','kite'],LEM:['LEM','Lok Ekta Morcha','lantern'],NNP:['NNP','Navnirman Party','boat'],KSS:['KSS','Kisan Shakti Sangh','bell'],IB:['IND','Independent','book'],IS:['IND','Independent','star'],NOTA:['NOTA','None of the above','nota']};
const mk=(list)=>list.map(([n,p],i)=>({index:i,name:n,party:{code:P[p][0],name:P[p][1],symbol:P[p][2]}}));
const CONS=[{id:'NVP',number:12,name:'Navapur',booths:['Govt. School, Ward 3','Panchayat Bhawan'],candidates:mk([['Meera Deshpande','JPD'],['Arjun Rathore','LEM'],['Salim Qureshi','NNP'],['Kavita Nair','IB'],['NOTA','NOTA']])},
 {id:'STE',number:27,name:'Sitapura East',booths:['Community Hall, Sector 4','Girls College'],candidates:mk([['Rohit Verma','JPD'],['Anjali Bose','KSS'],['Harpreet Gill','LEM'],['Devendra Patil','IS'],['NOTA','NOTA']])},
 {id:'RGN',number:41,name:'Rangnagar North',booths:['Primary School, Old Market','Railway Colony Hall'],candidates:mk([['Lakshmi Iyer','NNP'],['Faizan Ahmed','JPD'],['Sunita Yadav','KSS'],['NOTA','NOTA']])}];
const cons=id=>CONS.find(c=>c.id===id);
const SEED=[['NVP1024581','Aarav Sharma','1990-04-12','9810010000'],['NVP1024592','Priya Menon','1985-11-03','9810110137'],['NVP1024603','Imran Khan','2001-01-26','9810210274'],['STE2048117','Sneha Kulkarni','1995-08-15','9810310411'],['STE2048128','Gurpreet Kaur','1978-02-09','9810410548'],['STE2048139','Rahul Das','2003-06-30','9810510685'],['RGN3072254','Ananya Reddy','1999-12-01','9810610822'],['RGN3072265','Vikram Joshi','1968-07-21','9810710959'],['RGN3072276','Fatima Shaikh','1992-03-18','9810811096']];
const rnd=n=>Math.floor(Math.random()*n),hex=n=>Array.from({length:n},()=>rnd(16).toString(16)).join('').toUpperCase(),uid=()=>hex(32);
let S;try{S=JSON.parse(localStorage.getItem(K))}catch(e){}
if(!S||!S.voters){S={voters:SEED.map(([epic,name,dob,mob],i)=>({epic,name,dob,mob,c:epic.slice(0,3),booth:i%2,voted:false})),ballots:[],receipts:[],apps:[],poll:true,log:[],seq:100};log('POLL_OPEN','Poll opened for Navapur, Sitapura East, Rangnagar North')}
const save=()=>{try{localStorage.setItem(K,JSON.stringify(S))}catch(e){}};
const caps={},otps={},tokens={},officers=new Set(),otpReq={};
function hash(s){let h1=0x811c9dc5,h2=0x1b873593;for(const ch of s){const c=ch.charCodeAt(0);h1=Math.imul(h1^c,16777619)>>>0;h2=Math.imul(h2^c,2246822519)>>>0}return(h1.toString(16).padStart(8,'0')+h2.toString(16).padStart(8,'0')).repeat(4)}
function log(type,detail){const prev=S.log.length?S.log[S.log.length-1].hash:'0'.repeat(64),t=Date.now();S.log.push({seq:S.log.length+1,type,detail,time:new Date(t).toISOString(),t,prev,hash:hash(prev+'|'+type+'|'+detail+'|'+t)})}
const fail=(status,msg)=>{throw Object.assign(new Error(msg),{status})};
function capCheck(b){const a=caps[b.captchaId];delete caps[b.captchaId];if(!a)fail(400,'The captcha has expired. Try the new one.');if(!b.captcha||a.toUpperCase()!==b.captcha.toUpperCase())fail(400,'The captcha does not match. Try the new one.')}
function capSvg(txt){const C=['#3a5bc7','#c2410c','#0f766e','#7c3aed','#be123c'];let s='<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 170 56"><rect width="170" height="56" rx="8" fill="#eef1fb"/>';
 for(let i=0;i<7;i++)s+=`<path d="M${rnd(30)} ${rnd(56)} Q${40+rnd(90)} ${rnd(56)} ${140+rnd(30)} ${rnd(56)}" stroke="${C[rnd(5)]}" stroke-width="1.4" fill="none" opacity=".55"/>`;
 [...txt].forEach((ch,i)=>{const x=18+i*30+rnd(6),y=38+rnd(8);s+=`<text x="${x}" y="${y}" transform="rotate(${rnd(50)-25} ${x} ${y})" font-family="Verdana,sans-serif" font-size="${26+rnd(6)}" font-weight="700" fill="${C[rnd(5)]}">${ch}</text>`});
 for(let i=0;i<30;i++)s+=`<circle cx="${rnd(170)}" cy="${rnd(56)}" r="1.2" fill="#334" opacity=".4"/>`;return s+'</svg>'}
const age=dob=>{const d=new Date(dob),n=new Date();let a=n.getFullYear()-d.getFullYear();if(n<new Date(n.getFullYear(),d.getMonth(),d.getDate()))a--;return a};
const view=v=>{const c=cons(v.c);return{epicMasked:v.epic.slice(0,3)+'••••'+v.epic.slice(7),name:v.name,constituencyId:c.id,constituencyNumber:c.number,constituencyName:c.name,pollingStation:c.booths[v.booth%2]}};
function results(){const list=CONS.map(c=>{const el=S.voters.filter(v=>v.c===c.id),cast=el.filter(v=>v.voted).length;let rows=null,outcome=null;
  if(!S.poll){rows=c.candidates.map(k=>({serial:k.index+1,name:k.name,partyCode:k.party.code,party:k.party.name,symbol:k.party.symbol,votes:S.ballots.filter(b=>b.c===c.id&&b.i===k.index).length}))}
  return{id:c.id,number:c.number,name:c.name,electors:el.length,votesCast:cast,candidates:c.candidates.length,rows,outcome}});
 return{pollOpen:S.poll,electors:S.voters.length,votesCast:S.voters.filter(v=>v.voted).length,constituencies:list}}
const needOff=o=>{if(!o||!officers.has(o))fail(401,'Officer sign-in required.')};
function route(path,b,off){
 let m;
 if(path==='/stats')return{pollOpen:S.poll,electors:S.voters.length,votesCast:S.voters.filter(v=>v.voted).length,constituencies:CONS.length,receipts:S.receipts.length};
 if(path==='/election')return{pollOpen:S.poll,constituencies:CONS};
 if(path==='/demo/voters')return S.voters.filter(v=>!v.sim).slice(0,12).map(v=>({epic:v.epic,dob:v.dob,voted:v.voted}));
 if(path==='/captcha'){const C='ABCDEFGHJKMNPQRSTUVWXYZ23456789';let a='';for(let i=0;i<5;i++)a+=C[rnd(C.length)];const id=uid();caps[id]=a;return{id,svg:capSvg(a)}}
 if(path==='/auth/otp'){capCheck(b);const ep=(b.epic||'').trim().toUpperCase();if(!/^[A-Z]{3}\d{7}$/.test(ep))fail(400,'An EPIC number is 3 letters and 7 digits.');
  const v=S.voters.find(x=>x.epic===ep&&x.dob===b.dob);if(!v)fail(404,'No voter matches that EPIC number and date of birth.');if(!S.poll)fail(409,'The poll is closed. Voting is not possible right now.');if(v.voted)fail(409,'This voter has already voted. One person, one vote.');
  const q=(otpReq[ep]=(otpReq[ep]||[]).filter(t=>t>Date.now()-6e5));if(q.length>=5)fail(429,'Too many OTP requests. Try again in 10 minutes.');q.push(Date.now());
  const id=uid(),otp=String(100000+rnd(900000));otps[id]={ep,otp,exp:Date.now()+3e5,tries:3};return{sessionId:id,mobileHint:'ending in '+v.mob.slice(-4),demoOtp:otp}}
 if(path==='/auth/verify'){const o=otps[b.sessionId];if(!o||o.exp<Date.now()){delete otps[b.sessionId];fail(410,'This OTP has expired. Start again.')}
  if(o.otp!==String(b.otp||'').trim()){o.tries--;if(o.tries<=0){delete otps[b.sessionId];fail(410,'Too many wrong OTPs. Start again.')}fail(401,`Wrong OTP. ${o.tries} tries left.`)}
  delete otps[b.sessionId];const tk=uid();tokens[tk]={ep:o.ep,exp:Date.now()+6e5};return{ballotToken:tk,voter:view(S.voters.find(v=>v.epic===o.ep))}}
 if(path==='/vote'){const s=tokens[b.ballotToken];delete tokens[b.ballotToken];if(!s||s.exp<Date.now())fail(401,'Your ballot session has expired. Sign in again.');if(!S.poll)fail(409,'The poll is closed.');
  const v=S.voters.find(x=>x.epic===s.ep);if(v.voted)fail(409,'This voter has already voted. One person, one vote.');const c=cons(v.c),k=c.candidates[b.candidateIndex];if(!k)fail(400,'That is not a candidate on this ballot.');
  const t=new Date().toISOString(),code=hex(12).match(/.{4}/g).join('-');v.voted=true;S.ballots.splice(rnd(S.ballots.length+1),0,{c:c.id,i:k.index});S.receipts.push({code,c:c.id,t});log('VOTE_CAST',`Ballot recorded in ${c.name}, receipt ${code}`);save();
  return{receipt:code,castAt:t,serial:k.index+1,candidate:k.name,party:k.party.name,symbol:k.party.symbol,constituencyName:c.name}}
 if((m=path.match(/^\/receipts\/(.+)$/))){const r=S.receipts.find(x=>x.code===decodeURIComponent(m[1]).toUpperCase());if(!r)fail(404,'That code is not on the bulletin board.');return{code:r.code,constituency:cons(r.c).name,castAt:r.t}}
 if(path==='/bulletin'){const per={};CONS.forEach(c=>per[c.name]=S.receipts.filter(r=>r.c===c.id).length);return{total:S.receipts.length,perConstituency:per,latest:S.receipts.slice(-12).reverse().map(r=>({code:r.code,constituency:cons(r.c).name,castAt:r.t}))}}
 if(path==='/audit/verify'){let prev='0'.repeat(64);for(const e of S.log){if(e.prev!==prev||hash(prev+'|'+e.type+'|'+e.detail+'|'+e.t)!==e.hash)return{intact:false,entries:S.log.length,brokenAt:e.seq};prev=e.hash}return{intact:true,entries:S.log.length,brokenAt:null}}
 if(path==='/results')return results();
 if(path==='/registrations'){capCheck(b);const n=(b.name||'').trim().replace(/\s+/g,' ');
  if(n.length<3||!/^[\p{L}\p{M}][\p{L}\p{M} .'-]*$/u.test(n))fail(400,'Enter your full name using letters only.');if(!b.dob)fail(400,'Enter your date of birth.');if(age(b.dob)<18)fail(400,'You must be 18 or older to register.');
  if(!/^[6-9]\d{9}$/.test(b.mobile||''))fail(400,'Enter a valid 10-digit mobile number.');if(!b.address||b.address.trim().length<5)fail(400,'Enter your full address.');if(!b.declaration)fail(400,'Please tick the declaration.');
  if(S.voters.some(v=>v.name.toLowerCase()===n.toLowerCase()&&v.dob===b.dob))fail(409,'A voter with this name and date of birth is already on the roll.');
  const ref='REG-'+(++S.seq);S.apps.push({ref,name:n,dob:b.dob,gender:b.gender,mobile:b.mobile,constituencyId:b.constituencyId,address:b.address,status:'PENDING'});log('REG_SUBMIT',`Application ${ref} for ${cons(b.constituencyId).name}`);save();return{ref}}
 if((m=path.match(/^\/registrations\/([^/]+)$/))){const a=S.apps.find(x=>x.ref===decodeURIComponent(m[1]).toUpperCase());if(!a)fail(404,'No application with that reference.');return{ref:a.ref,status:a.status,epic:a.epic||null}}
 if(path==='/office/login'){capCheck(b);if(b.pin!=='1950')fail(401,'Wrong PIN.');const tk=uid();officers.add(tk);return{token:tk}}
 if(path==='/office/logout'){officers.delete(off);return null}
 needOff(off);
 if(path==='/office/dashboard'){const r=results(),pend=S.apps.filter(a=>a.status==='PENDING');return{...r,pending:pend.length,pendingApplications:pend,audit:S.log.slice(-10).reverse()}}
 if(path==='/office/poll'){S.poll=!!b.open;log(S.poll?'POLL_OPEN':'POLL_CLOSE',S.poll?'Poll reopened':`Poll closed with ${S.voters.filter(v=>v.voted).length} votes cast`);save();return null}
 if((m=path.match(/^\/office\/registrations\/([^/]+)\/(approve|reject)$/))){const a=S.apps.find(x=>x.ref===decodeURIComponent(m[1]));if(!a)fail(404,'No application with that reference.');if(a.status!=='PENDING')fail(409,'Already decided.');
  if(m[2]==='reject'){a.status='REJECTED';log('REG_REJECT',a.ref+' rejected');save();return null}
  let ep;do{ep=a.constituencyId+(1000000+rnd(9000000))}while(S.voters.some(v=>v.epic===ep));a.status='APPROVED';a.epic=ep;S.voters.push({epic:ep,name:a.name,dob:a.dob,mob:a.mobile,c:a.constituencyId,booth:0,voted:false});log('REG_APPROVE',a.ref+' approved, EPIC issued');save();return{epic:ep}}
 if(path==='/office/simulate'){if(!S.poll)fail(409,'Open the poll first.');for(let k=0;k<60;k++){const c=CONS[k%3],w=c.candidates.map(x=>x.party.code==='NOTA'?.4:1+((x.index*7+c.number)%5)),sum=w.reduce((a,b)=>a+b);let r=Math.random()*sum,i=0;for(;i<w.length-1;i++){r-=w[i];if(r<0)break}
  S.voters.push({epic:c.id+'9'+hex(6),name:'Simulated voter',dob:'1990-01-01',mob:'0000000000',c:c.id,booth:k%2,voted:true,sim:true});S.ballots.splice(rnd(S.ballots.length+1),0,{c:c.id,i});S.receipts.push({code:hex(12).match(/.{4}/g).join('-'),c:c.id,t:new Date().toISOString()})}
  log('SIMULATION','60 simulated votes added for testing');save();return null}
 if(path==='/office/results.csv'){const r=results();if(r.pollOpen)fail(409,'Results are published after the poll closes.');let s='constituency_no,constituency,serial,candidate,party,votes,electors,votes_cast\n';r.constituencies.forEach(c=>c.rows.forEach(x=>s+=`${c.number},"${c.name}",${x.serial},"${x.name}","${x.party}",${x.votes},${c.electors},${c.votesCast}\n`));return s}
 fail(404,'Request failed');
}
return{async call(path,opt,off){await new Promise(r=>setTimeout(r,120));return JSON.parse(JSON.stringify(route(path,opt.body||{},off)??null))}};
})();
