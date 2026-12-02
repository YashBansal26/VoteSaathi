/* English / Hindi text. Keys are the English strings; anything missing falls back to English.
   Hindi comes from the server (built-in dictionary i18n/hi.json plus officers' corrections);
   if the server cannot be reached, the dictionary file is used directly. */
window.I18N=(()=>{
let lang='en',HI={};
const fill=(s,v)=>v?s.replace(/\{(\w+)\}/g,(m,k)=>v[k]??m):s;
async function getJson(url){const r=await fetch(url);if(!r.ok)throw new Error('HTTP '+r.status);return r.json()}
function t(s,v){return tIn(lang,s,v)}
/* Text in a given language, whatever the screen language (used by the voice reader). */
function tIn(l,s,v){return fill(l==='hi'&&HI[s]?HI[s]:s,v)}
function tErr(msg){if(lang!=='hi'||!msg)return msg;if(HI[msg])return HI[msg];const nums=msg.match(/\d+/g)||[],k=msg.replace(/\d+/g,'{n}');if(HI[k]){let i=0;return HI[k].replace(/\{n\}/g,()=>nums[i++])}return msg}
let hiLoaded=false;
async function loadHi(){try{HI=(await getJson('/api/i18n/hi')).translations||{}}catch(e){try{HI=await getJson('i18n/hi.json')}catch(x){}}hiLoaded=true}
async function setLang(l){
 lang=l==='hi'?'hi':'en';document.documentElement.lang=lang;
 if(lang==='hi')await loadHi();
}
/* Loads the Hindi dictionary once without switching the screen language. */
async function ensureHi(){if(!hiLoaded)await loadHi()}
return{t,tIn,tErr,setLang,ensureHi,get lang(){return lang},get locale(){return lang==='hi'?'hi-IN':'en-IN'}};
})();
