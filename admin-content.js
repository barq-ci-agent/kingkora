/* لوحة المحتوى — مسودات مشفّرة + نشر يدوي + إشعارات اختيارية */
(function(){
'use strict';
if(window.__cms)return; window.__cms=1;

var $=function(id){return document.getElementById(id)};
var CATS=['فيلم','مسلسل','مباراة','قناة','أخرى'];
var SECTIONS=[], LOG={}, SALT=null, DKEY=null, PW=null, saveT=null, saving=false, again=false, edit=null, hlsObj=null, loaded=false;
var uid=function(){return Math.random().toString(36).slice(2,9)};
function esc(s){return String(s==null?'':s).replace(/&/g,'&amp;').replace(/</g,'&lt;').replace(/>/g,'&gt;').replace(/"/g,'&quot;')}
function clean(s){return String(s==null?'':s).trim()}
function setSt(t,c){ if(typeof setState==='function') setState(t,c) }
function hash(o){ var s=JSON.stringify(o),h=5381; for(var i=0;i<s.length;i++){h=((h<<5)+h+s.charCodeAt(i))|0} return String(h) }

/* ---------- crypto ---------- */
function b64d(s){ return Uint8Array.from(atob(s),function(c){return c.charCodeAt(0)}) }
function b64e(buf){ var b=new Uint8Array(buf),s=''; for(var i=0;i<b.length;i++)s+=String.fromCharCode(b[i]); return btoa(s) }
function rnd(n){ var a=new Uint8Array(n); crypto.getRandomValues(a); return b64e(a) }
async function makeKey(pw,salt){
  var base=await crypto.subtle.importKey('raw',new TextEncoder().encode(pw),'PBKDF2',false,['deriveKey']);
  return crypto.subtle.deriveKey({name:'PBKDF2',salt:b64d(salt),iterations:250000,hash:'SHA-256'},base,{name:'AES-GCM',length:256},true,['encrypt','decrypt']);
}
function saveKeyMem(){
  try{ if(!DKEY||!DKEY.extractable) return;
    crypto.subtle.exportKey('raw',DKEY).then(function(raw){
      localStorage.setItem('kk_dk',b64e(new Uint8Array(raw)));
      localStorage.setItem('kk_salt',SALT||'');
    }).catch(function(){});
  }catch(e){}
}
async function loadKeyMem(){
  try{
    var k=localStorage.getItem('kk_dk'); if(!k) return null;
    return await crypto.subtle.importKey('raw',b64d(k),{name:'AES-GCM'},true,['encrypt','decrypt']);
  }catch(e){ return null }
}
async function enc(obj){
  var iv=crypto.getRandomValues(new Uint8Array(12));
  var ct=await crypto.subtle.encrypt({name:'AES-GCM',iv:iv},DKEY,new TextEncoder().encode(JSON.stringify(obj)));
  return {v:1,salt:SALT,iv:b64e(iv),ct:b64e(ct)};
}
async function dec(o){
  var pt=await crypto.subtle.decrypt({name:'AES-GCM',iv:b64d(o.iv)},DKEY,b64d(o.ct));
  return JSON.parse(new TextDecoder().decode(pt));
}

/* ---------- styles ---------- */
var css=document.createElement('style');
css.textContent=`
.cmsbar{display:flex;gap:8px;flex-wrap:wrap;margin:0 0 12px}
.pubbar{display:flex;align-items:center;gap:10px;padding:12px 14px;border-radius:16px;margin-bottom:12px;
 background:rgba(245,196,69,.08);border:1px solid rgba(245,196,69,.28)}
.pubbar.done{background:rgba(34,197,94,.08);border-color:rgba(34,197,94,.28)}
.pubbar .t{flex:1;font-size:12.5px;color:var(--muted)}
.cmssec{border:1px solid var(--line);border-radius:18px;padding:14px;margin-bottom:12px;background:rgba(10,18,32,.55)}
.cmssec.off{opacity:.55}
.cmssech{display:flex;align-items:center;gap:8px;margin-bottom:10px}
.cmssech input{flex:1;padding:10px 12px;font-size:14px;border-radius:11px;font-weight:700}
.cmssech .cnt{font-size:11.5px;color:var(--muted);white-space:nowrap}
.cmsit{display:flex;gap:10px;align-items:center;padding:9px 0;border-bottom:1px solid rgba(148,163,184,.1)}
.cmsit:last-child{border-bottom:0}
.cmsit img,.cmsit .ph{width:46px;height:62px;flex:0 0 46px;border-radius:9px;object-fit:cover;background:#1b2740;display:grid;place-items:center;font-size:16px;color:#5d6b85}
.cmsit .meta{flex:1;min-width:0}
.cmsit .meta b{display:block;font-size:13.5px;overflow:hidden;text-overflow:ellipsis;white-space:nowrap}
.cmsit .meta small{color:var(--muted);font-size:11px}
.cmsit.off .meta b{text-decoration:line-through;color:var(--muted)}
.bdg{display:inline-block;font-size:10px;padding:1px 7px;border-radius:999px;margin-inline-start:5px;vertical-align:1px}
.bdg.d{background:rgba(148,163,184,.16);color:#cbd5e1}
.bdg.c{background:rgba(245,196,69,.16);color:var(--gold)}
.bdg.p{background:rgba(34,197,94,.16);color:#86efac}
.bdg.f{background:rgba(239,68,68,.18);color:#fca5a5}
.cmsacts{display:flex;gap:6px}
.cmsacts button{width:32px;height:32px;border-radius:9px;background:rgba(148,163,184,.1);color:var(--muted);display:grid;place-items:center;font-size:13px}
.cmsacts button.del{color:#fca5a5;background:rgba(239,68,68,.12)}
.cmsacts button.play{color:#bbf7d0;background:rgba(34,197,94,.14)}
.sheet{position:fixed;inset:0;z-index:60;background:rgba(3,6,12,.72);backdrop-filter:blur(6px);display:flex;align-items:flex-end;justify-content:center}
.sheet[hidden]{display:none}
.sheet .in{width:100%;max-width:640px;max-height:92dvh;overflow:auto;background:linear-gradient(180deg,#111a29,#0b1320);border:1px solid var(--line);border-radius:22px 22px 0 0;padding:16px 16px calc(18px + env(safe-area-inset-bottom))}
.sheet h3{margin:0 0 2px;font-size:16px}
.srvrow{border:1px solid var(--line);border-radius:14px;padding:10px;margin-bottom:9px;background:rgba(10,18,32,.6)}
.srvrow .two{display:grid;grid-template-columns:1fr 110px;gap:8px;margin-bottom:8px}
.srvrow input,.srvrow select{padding:10px 11px;font-size:13px;border-radius:10px}
.srvrow .acts{display:flex;gap:6px;align-items:center}
.srvrow .acts .btn{flex:1}
.pv{position:fixed;inset:0;z-index:70;background:rgba(3,6,12,.9);display:flex;flex-direction:column;padding:14px}
.pv[hidden]{display:none}
.pv .top{display:flex;align-items:center;gap:10px;margin-bottom:10px}
.pv .top b{flex:1;font-size:14px;overflow:hidden;text-overflow:ellipsis;white-space:nowrap}
.pv .stage{flex:1;background:#000;border-radius:14px;overflow:hidden;display:grid;place-items:center;min-height:0}
.pv .stage video,.pv .stage iframe{width:100%;height:100%;border:0;background:#000}
.pv .pnote{font-size:12.5px;color:var(--muted);margin-top:10px;text-align:center}
.pv .pnote.bad{color:#fca5a5}
.two2{display:grid;grid-template-columns:1fr 1fr;gap:9px}
.nbox{border:1px solid rgba(245,196,69,.3);border-radius:14px;padding:12px;background:rgba(245,196,69,.06);margin-bottom:12px}
.nbox .nrow{display:flex;align-items:center;gap:10px;margin-bottom:8px}
.nbox .nrow span{flex:1;font-size:13.5px}
`;
css.textContent+=`
.nprev{border:1px solid rgba(34,197,94,.35);background:linear-gradient(90deg,rgba(34,197,94,.16),rgba(10,18,32,.85));border-radius:14px;padding:10px 12px;display:flex;gap:10px;align-items:flex-start;box-shadow:0 6px 18px rgba(0,0,0,.35)}
.nprev .ic{width:30px;height:30px;border-radius:9px;background:rgba(34,197,94,.22);color:#86efac;display:flex;align-items:center;justify-content:center;font-size:15px;flex:0 0 auto}
.nprev .tx{flex:1;min-width:0}
.nprev .t1{font-size:12.5px;font-weight:800;color:#e8eef7;margin-bottom:2px}
.nprev .t2{font-size:11.5px;color:#9fb0c7;line-height:1.5}
.nprev .tm{font-size:10.5px;color:var(--gold);font-weight:700;margin-top:4px}
.nprev[hidden]{display:none}
.advb{margin-top:8px;font-size:11.5px;color:var(--muted);cursor:pointer;user-select:none}
.advbox{margin-top:8px;padding-top:8px;border-top:1px dashed rgba(148,163,184,.25)}
.advbox[hidden]{display:none}
`;
document.head.appendChild(css);

/* ---------- markup ---------- */
var btn=document.createElement('button');
btn.dataset.tab='content';btn.textContent='المحتوى';btn.id='cmsTabBtn';
$('tabs').insertBefore(btn,$('tabs').firstChild);

var sec=document.createElement('section');
sec.className='tab';sec.dataset.tab='content';
sec.innerHTML=`
<div class="card" id="cmsMainCard">
  <h3>محتوى التطبيق</h3>
  <p class="hint">بتعدّل هنا كمسودة، ومحدش يشوفها غيرك. اللي بيظهر للتطبيق هو اللي بتنشره.</p>
  <div class="pubbar" id="pubBar"><div class="t" id="pubTxt">بيحمّل...</div><button class="btn small" id="pubBtn">نشر</button></div>
  <div class="cmsbar" id="cmsQuick"></div>
  <div id="cmsList"></div>
  <button class="btn ghost" id="cmsAddSec" style="width:100%;margin-top:12px">+ قسم جديد</button>
  <div id="cmsLock" hidden>
    <div class="field" style="margin-top:14px"><label>الباسورد عشان تفتح المسودات</label><input type="password" id="cmsPw" placeholder="الباسورد"></div>
    <button class="btn" id="cmsUnlock" style="width:100%">فتح المسودات</button>
  </div>
</div>`;
$('app').querySelector('.wrap').appendChild(sec);

var sheet=document.createElement('div');
sheet.className='sheet';sheet.id='cmsSheet';sheet.hidden=true;
sheet.innerHTML=`<div class="in">
  <h3 id="shTitle">عنصر جديد</h3>
  <p class="hint" id="shSub">الاسم والصورة والتصنيف والسيرفرات</p>
  <div class="field"><label>الاسم</label><input id="shName" placeholder="مثال: الأهلي × الزمالك"></div>
  <div class="two2">
    <div class="field"><label>التصنيف</label><select id="shCat"></select></div>
    <div class="field"><label>ظاهر بعد النشر</label><div class="switch" style="padding:6px 0;border:0"><span id="shVisLbl">ظاهر</span><div class="sw on" id="shVis"></div></div></div>
  </div>
  <div class="field"><label>صورة (بوستر)</label><input id="shPoster" dir="ltr" placeholder="https://...jpg"></div>
  <div class="field"><label>وصف قصير</label><textarea id="shDesc" style="min-height:64px"></textarea></div>
  <div class="field"><label>سيرفرات التشغيل (اللي فوق بيجرب الأول)</label><div id="shSrv"></div>
    <button class="btn ghost small" id="shAddSrv" style="width:100%">+ سيرفر</button></div>
  <div class="nbox">
    <div class="nrow"><span>إشعار للمستخدمين لما ينشر</span><div class="sw" id="shNotify"></div></div>
    <div id="shNotifyBox" hidden>
      <div class="field" style="margin:0 0 8px"><label>وقت الإشعار (بتوقيت القاهرة)</label><input type="datetime-local" id="shAt"></div>
      <div class="field" style="margin:0"><label>نص الإشعار</label><input id="shBody" placeholder="نزلنا فيلم جديد..."></div>
      <div class="advb" id="shAdvBtn">خيارات متقدمة ▾</div>
      <div class="advbox" id="shAdvBox" hidden>
        <div class="field" style="margin:0"><label>مدة الظهور بالدقايق</label><input id="shTtl" type="number" min="5" max="10080" value="180" placeholder="180"></div>
      </div>
      <div class="hint" style="margin:10px 0 4px">كده هيبان للمستخدم في التطبيق:</div>
      <div class="nprev" id="shPrev"></div>
    </div>
  </div>
  <div class="hint" id="shErr" style="color:#fca5a5;font-weight:700;margin-top:6px" hidden></div>
  <div style="display:flex;gap:8px;margin-top:14px">
    <button class="btn" id="shSave" style="flex:1">حفظ كمسودة</button>
    <button class="btn ghost" id="shCancel">إلغاء</button>
  </div>
</div>`;
document.body.appendChild(sheet);

var pv=document.createElement('div');
pv.className='pv';pv.id='cmsPv';pv.hidden=true;
pv.innerHTML=`<div class="top"><b id="pvTitle">معاينة</b><button class="iconbtn" id="pvClose">✕</button></div>
 <div class="stage" id="pvStage"></div><div class="pnote" id="pvNote"></div>`;
document.body.appendChild(pv);

/* ---------- state ---------- */
function normItem(i){
  i=i||{}; i.id=i.id||uid(); i.title=i.title||''; i.cat=i.cat||''; i.poster=i.poster||''; i.desc=i.desc||'';
  i.visible=i.visible!==false; i.servers=Array.isArray(i.servers)?i.servers:[];
  i.servers.forEach(function(v){ v.type=(v.type||'hls') });
  i.notify=i.notify&&typeof i.notify==='object'?i.notify:{on:false,at:'',body:'',ttl:180}; if(i.notify.ttl==null)i.notify.ttl=180;
  i.pub=i.pub||null; i.nkey=i.nkey||null;
  return i;
}
function normSection(s){ s=s||{}; s.id=s.id||uid(); s.title=s.title||'قسم'; s.visible=s.visible!==false;
  s.items=Array.isArray(s.items)?s.items.map(normItem):[]; return s }

function pubItem(i){ return {title:clean(i.title),cat:clean(i.cat),poster:clean(i.poster),desc:clean(i.desc),
  servers:i.servers.map(function(v){return {name:clean(v.name),type:v.type||'hls',url:clean(v.url)}}) } }
function pubSections(){
  return SECTIONS.filter(function(s){return s.visible!==false}).map(function(s){
    return {id:s.id,title:clean(s.title),items:s.items.filter(function(i){return i.visible!==false}).map(pubItem)};
  });
}
function itemStatus(it){
  if(!it.pub) return 'draft';
  if(it.pub!==hash(pubItem(it))) return 'changed';
  return 'published';
}
function pendingCount(){
  var n=0; SECTIONS.forEach(function(s){ if(s.visible===false)n++; s.items.forEach(function(i){
    if(!i.pub||i.pub!==hash(pubItem(i))||(i.visible===false&&i.pub)) n++ }) });
  /* حذف/ترتيب/إخفاء قسم أو عنصر لازم يتحسب تغيير برضه */
  try{
    var rs=((typeof REMOTE!=='undefined'&&REMOTE&&REMOTE.sections)||[]).map(function(x){
      var c=normSection(JSON.parse(JSON.stringify(x)));
      return {id:c.id,title:clean(c.title),items:c.items.map(pubItem)} });
    if(hash(rs)!==hash(pubSections())) n++;
  }catch(e){}
  return n;
}

/* ---------- render ---------- */
function renderBar(){
  var n=pendingCount(), bar=$('pubBar');
  bar.classList.toggle('done',n===0);
  $('pubTxt').textContent = n===0 ? 'كله منشور ومطابق' : ('فيه '+n+' تغيير مش منشور');
  $('pubBtn').disabled = n===0 || !DKEY;
}
function render(){
  var box=$('cmsList'); box.innerHTML='';
  if(!SECTIONS.length) box.innerHTML='<p class="hint" style="margin:0 0 8px">مفيش أقسام لسه. ابدأ بقسم من اللي فوق.</p>';
  SECTIONS.forEach(function(s,si){
    var d=document.createElement('div');
    d.className='cmssec'+(s.visible===false?' off':'');
    d.innerHTML=`
      <div class="cmssech">
        <input data-k="title" value="${esc(s.title)}" placeholder="اسم القسم">
        <span class="cnt">${s.items.length} عنصر</span>
        <div class="cmsacts">
          <button data-up="1" title="فوق">▲</button>
          <button data-down="1" title="تحت">▼</button>
          <button data-vis="1" title="إظهار/إخفاء">${s.visible===false?'🚫':'👁'}</button>
          <button class="del" data-del="1" title="حذف القسم">✕</button>
        </div>
      </div>
      <div data-items></div>
      <button class="btn ghost small" data-additem="1" style="width:100%;margin-top:8px">+ عنصر في «${esc(s.title)}»</button>`;
    var itemsBox=d.querySelector('[data-items]');
    if(!s.items.length) itemsBox.innerHTML='<p class="hint" style="margin:6px 0">القسم فاضي.</p>';
    s.items.forEach(function(it,ii){
      var st=itemStatus(it);
      var bdg = st==='published' ? '<span class="bdg p">منشور</span>' : st==='changed' ? '<span class="bdg c">فيه تعديل</span>' : '<span class="bdg d">مسودة</span>';
      var nb='';
      if(it.notify&&it.notify.on){
        var lg=LOG[it.id];
        nb = lg && lg.status==='failed' ? ' <span class="bdg f">إشعار فشل</span>' : (lg && lg.status==='published' ? ' <span class="bdg c">إشعار مجدول</span>' : ' <span class="bdg d">إشعار مسودة</span>');
      }
      var row=document.createElement('div');
      row.className='cmsit'+(it.visible===false?' off':'');
      var th=it.poster?`<img src="${esc(it.poster)}" alt="" loading="lazy" onerror="this.style.display='none'">`:`<div class="ph"><svg viewBox="0 0 24 24" width="18" height="18" fill="none" stroke="currentColor" stroke-width="1.6"><rect x="3" y="4.5" width="18" height="15" rx="2.5"/><path d="M3 9h18M8 4.5v15M16 4.5v15"/></svg></div>`;
      row.innerHTML=`${th}
        <div class="meta"><b>${esc(it.title||'بدون اسم')}</b>
          <small>${esc(it.cat||'—')} · ${it.servers.length} سيرفر ${bdg}${nb}${it.visible===false?' · مخفي':''}</small></div>
        <div class="cmsacts">
          <button class="play" data-play="1" title="معاينة">▶</button>
          <button data-edit="1" title="تعديل">✎</button>
          <button data-vis="1" title="إظهار/إخفاء">${it.visible===false?'🚫':'👁'}</button>
          <button class="del" data-del="1" title="حذف">✕</button>
        </div>`;
      row.querySelector('[data-play]').onclick=function(){ preview(it) };
      row.querySelector('[data-edit]').onclick=function(){ openItem(si,ii) };
      row.querySelector('[data-vis]').onclick=function(){ it.visible=it.visible===false; render() };
      row.querySelector('[data-del]').onclick=function(){ if(confirm('تحذف «'+(it.title||'العنصر')+'» من المسودة؟')){ s.items.splice(ii,1); render() } };
      itemsBox.appendChild(row);
    });
    d.querySelector('[data-k="title"]').oninput=function(e){ s.title=e.target.value };
    d.querySelector('[data-up]').onclick=function(){ if(si>0){ SECTIONS.splice(si-1,0,SECTIONS.splice(si,1)[0]); render() } };
    d.querySelector('[data-down]').onclick=function(){ if(si<SECTIONS.length-1){ SECTIONS.splice(si+1,0,SECTIONS.splice(si,1)[0]); render() } };
    d.querySelector('[data-vis]').onclick=function(){ s.visible=s.visible===false; render() };
    d.querySelector('[data-del]').onclick=function(){ if(confirm('تحذف قسم «'+s.title+'» وكل عناصره من المسودة؟')){ SECTIONS.splice(si,1); render() } };
    d.querySelector('[data-additem]').onclick=function(){ openItem(si,null) };
    box.appendChild(d);
  });
  var q=$('cmsQuick'); q.innerHTML='';
  [['أفلام','movies'],['مسلسلات','series'],['مباريات','matches'],['قنوات','channels']].forEach(function(p){
    var b=document.createElement('button'); b.className='btn ghost small'; b.textContent='+ '+p[0];
    b.onclick=function(){ SECTIONS.push(normSection({id:p[1]+'-'+uid(),title:p[0]})); render() };
    q.appendChild(b);
  });
  renderBar(); scheduleDraft();
}

/* ---------- drafts ---------- */
function scheduleDraft(){ clearTimeout(saveT); saveT=setTimeout(function(){ saveDraft().catch(function(){}) },1200) }
async function saveDraft(){
  if(!DKEY) throw new Error('المسودات مقفولة — افتحها بالباسورد الأول');
  if(saving){ again=true; return }
  saving=true;
  try{
    await ghWrite('drafts.json',await enc({v:1,at:new Date().toISOString(),sections:SECTIONS,log:LOG}));
    setSt('المسودة اتحفظت ✓','ok');
  }catch(e){ setSt('مشكلة في حفظ المسودة: '+e.message,'bad'); throw e }
  finally{ saving=false; if(again){again=false;scheduleDraft()} }
}

/* ---------- صور: تحويل ico لـpng ورفعها ---------- */
var KK_REPO='barq-ci-agent/kingkora', KK_BR='gh-pages', KK_SITE='https://barq-ci-agent.github.io/kingkora/';
async function kkPutFile(path,b64){
  var sha=null;
  try{ var g=await fetch('https://api.github.com/repos/'+KK_REPO+'/contents/'+path+'?ref='+KK_BR,{headers:H()});
       if(g.ok){ sha=(await g.json()).sha } }catch(e){}
  var body={message:'لوحة التحكم: صورة '+path,content:b64,branch:KK_BR};
  if(sha) body.sha=sha;
  var r=await fetch('https://api.github.com/repos/'+KK_REPO+'/contents/'+path,{method:'PUT',headers:Object.assign({'Content-Type':'application/json'},H()),body:JSON.stringify(body)});
  if(!r.ok) throw new Error('رفع الصورة فشل');
}
async function kkPng(url){
  if(!/\.ico(\?|#|$)/i.test(url)) return url;
  var host=url.replace(/^https?:\/\//,'');
  var cands=[url,'https://images.weserv.nl/?url='+encodeURIComponent(host)+'&w=256&output=png'];
  for(var i=0;i<cands.length;i++){
    try{
      var r=await fetch(cands[i],{mode:'cors',cache:'no-store'});
      if(!r.ok) continue;
      var b=await r.blob();
      if(b.type && b.type.indexOf('png')<0 && b.type.indexOf('jpeg')<0 && b.type.indexOf('webp')<0) continue;
      var b64=await new Promise(function(res,rej){ var fr=new FileReader(); fr.onload=function(){ res(String(fr.result).split(',')[1]) }; fr.onerror=rej; fr.readAsDataURL(b) });
      if(!b64) continue;
      var path='logos/poster-'+Date.now()+'.png';
      await kkPutFile(path,b64);
      return KK_SITE+path;
    }catch(e){}
  }
  throw new Error('مش قادر أحوّل الصورة — استخدم لينك PNG أو JPG');
}

/* ---------- publish ---------- */
async function publish(){
  var btn=$('pubBtn'); btn.disabled=true; setSt('بينشر...','');
  var now=new Date(), pub=pubSections();
  var notifs=Array.isArray(REMOTE.notifications)?REMOTE.notifications.filter(function(x){return x&&x.id}):[];
  var keep={};
  SECTIONS.forEach(function(s){
    if(s.visible===false) return;
    s.items.forEach(function(it){
      if(it.visible===false) return;
      var n=it.notify||{};
      if(!n.on) return;
      var body=clean(n.body||it.title), atL=clean(n.at), ttl=(parseInt(n.ttl,10)||180), key=it.id+'|'+body+'|'+atL+'|'+ttl;
      if(it.nkey===key && it.pub){ keep[it.id]=1; return }
      var entry={id:it.id,title:clean(it.title),body:body,at:atL?withTz(atL):'',atLocal:atL,tz:'Africa/Cairo',ttlMinutes:ttl,publishedAt:now.toISOString()};
      var ix=-1; for(var i=0;i<notifs.length;i++) if(notifs[i].id===it.id) ix=i;
      if(ix>=0) notifs[ix]=entry; else notifs.push(entry);
      keep[it.id]=1; it.nkey=key;
    });
  });
  notifs=notifs.filter(function(x){ return keep[x.id] });
  try{
    var body=Object.assign({},REMOTE,{sections:pub});
    if(notifs.length) body.notifications=notifs; else delete body.notifications;
    await ghWrite('remote.json',body);
    REMOTE=body;
    SECTIONS.forEach(function(s){ s.items.forEach(function(it){
      if(it.visible!==false){ it.pub=hash(pubItem(it));
        if(it.notify&&it.notify.on) LOG[it.id]={status:'published',at:now.toISOString()};
      } })});
    await saveDraft(); render();
    setSt('اتنشر ✓ التطبيق هيقراه على طول','ok');
  }catch(e){
    SECTIONS.forEach(function(s){ s.items.forEach(function(it){
      if(it.notify&&it.notify.on) LOG[it.id]={status:'failed',at:now.toISOString(),error:e.message};
    })});
    await saveDraft(); render();
    setSt('النشر فشل: '+e.message,'bad');
  }finally{ btn.disabled=false; renderBar() }
}
function withTz(local){
  var dt=new Date(local+':00Z');
  var p=new Intl.DateTimeFormat('en-US',{timeZone:'Africa/Cairo',timeZoneName:'longOffset'}).formatToParts(dt);
  var z=(p.find(function(x){return x.type==='timeZoneName'})||{}).value||'GMT+02:00';
  var m=z.match(/GMT([+-])(\d{2}):?(\d{2})?/);
  var off=m?(m[1]+m[2]+':'+(m[3]||'00')):'+02:00';
  return local+':00'+off;
}

/* ---------- item sheet ---------- */
function openItem(si,ii){
  var s=SECTIONS[si]; if(!s) return;
  var base = ii==null ? normItem({cat:(s.title==='أفلام'?'فيلم':s.title==='مسلسلات'?'مسلسل':s.title==='مباريات'?'مباراة':'قناة')}) : s.items[ii];
  edit={si:si,ii:ii,item:JSON.parse(JSON.stringify(base))};
  var it=edit.item;
  $('shTitle').textContent = ii==null ? 'عنصر جديد في «'+s.title+'»' : 'تعديل «'+(it.title||'')+'»';
  $('shName').value=it.title||''; $('shPoster').value=it.poster||''; $('shDesc').value=it.desc||'';
  var sel=$('shCat'); sel.innerHTML=CATS.map(function(c){return `<option ${c===it.cat?'selected':''}>${c}</option>`}).join('');
  setVis(it.visible!==false);
  var n=it.notify||{on:false,at:'',body:''};
  $('shNotify').classList.toggle('on',!!n.on); $('shNotifyBox').hidden=!n.on;
  $('shAt').value=n.at||''; $('shBody').value=n.body||'';
  $('shTtl').value=(n.ttl||180); $('shAdvBox').hidden=true;
  if(!it.servers.length) it.servers.push({name:'سيرفر 1',type:'hls',url:''});
  renderSrv();
  sheet.hidden=false;
  updPrev();
}
function setVis(on){ $('shVis').classList.toggle('on',on); $('shVisLbl').textContent=on?'ظاهر':'مخفي' }
function renderSrv(){
  var box=$('shSrv'); box.innerHTML='';
  edit.item.servers.forEach(function(v,vi){
    var d=document.createElement('div'); d.className='srvrow';
    d.innerHTML=`<div class="two">
        <input data-k="name" placeholder="اسم السيرفر" value="${esc(v.name)}">
        <select data-k="type">${['hls','mp4','web'].map(function(t){return `<option value="${t}" ${t===v.type?'selected':''}>${t}</option>`}).join('')}</select>
      </div>
      <input data-k="url" dir="ltr" placeholder="https://..." value="${esc(v.url)}" style="margin-bottom:8px">
      <div class="acts">
        <button class="btn small" data-test="1">معاينة</button>
        <button class="btn small ghost" data-chk="1">اختبر</button>
        <button class="iconbtn" data-up="1">▲</button>
        <button class="iconbtn" data-down="1">▼</button>
        <button class="iconbtn del" data-del="1">✕</button>
      </div><div class="chkout" style="font-size:12.5px;margin-top:6px;min-height:16px"></div>`;
    d.querySelector('[data-chk]').onclick=function(){ testSrv(v,d.querySelector('.chkout'),d.querySelector('[data-chk]')) };
    d.querySelectorAll('[data-k]').forEach(function(el){ el.oninput=el.onchange=function(){ v[el.dataset.k]=el.value } });
    d.querySelector('[data-test]').onclick=function(){ preview(edit.item, vi) };
    d.querySelector('[data-up]').onclick=function(){ if(vi>0){ edit.item.servers.splice(vi-1,0,edit.item.servers.splice(vi,1)[0]); renderSrv() } };
    d.querySelector('[data-down]').onclick=function(){ if(vi<edit.item.servers.length-1){ edit.item.servers.splice(vi+1,0,edit.item.servers.splice(vi,1)[0]); renderSrv() } };
    d.querySelector('[data-del]').onclick=function(){ edit.item.servers.splice(vi,1); renderSrv() };
    box.appendChild(d);
  });
}
$('shAddSrv').onclick=function(){ edit.item.servers.push({name:'سيرفر '+(edit.item.servers.length+1),type:'hls',url:''}); renderSrv() };
$('shVis').onclick=function(){ edit.item.visible=!edit.item.visible; setVis(edit.item.visible) };
$('shNotify').onclick=function(){ var on=!$('shNotify').classList.contains('on'); $('shNotify').classList.toggle('on',on); $('shNotifyBox').hidden=!on; updPrev() };
function updPrev(){
  var box=$('shPrev'); if(!box) return;
  var on=$('shNotify').classList.contains('on');
  box.hidden=!on; if(!on){ box.innerHTML=''; return }
  var title=clean($('shName').value)||'عنوان العنصر';
  var body=clean($('shBody').value)||title;
  var at=clean($('shAt').value), ttl=parseInt($('shTtl').value,10)||180;
  var when=(at?('مجدول '+at.replace('T',' ')+' (القاهرة)'):'هيوصل مع النشر')+' · هيقعد '+ttl+' دقيقة';
  box.innerHTML='<div class="ic">🔔</div><div class="tx"><div class="t1">'+esc(title)+'</div><div class="t2">'+esc(body)+'</div><div class="tm">'+esc(when)+'</div></div>';
}
sheet.addEventListener('input',updPrev);
sheet.addEventListener('change',updPrev);
$('shAdvBtn').onclick=function(){ var b=$('shAdvBox'); b.hidden=!b.hidden; $('shAdvBtn').textContent=(b.hidden?'خيارات متقدمة ▾':'خيارات متقدمة ▴') };
$('shCancel').onclick=function(){ sheet.hidden=true; edit=null };
function shErr(t){ var e=$('shErr'); if(!e) return; e.textContent=t||''; e.hidden=!t }
$('shSave').onclick=async function(){
  if(!edit) return;
  shErr('');
  var it=edit.item, s=SECTIONS[edit.si], prev=(edit.ii==null?null:s.items[edit.ii]);
  it.title=clean($('shName').value); it.cat=$('shCat').value;
  var rawPoster=clean($('shPoster').value);
  if(rawPoster && !/^https?:\/\//i.test(rawPoster)){ shErr('لينك الصورة لازم يبدأ بـ https'); return }
  it.poster=rawPoster; it.desc=clean($('shDesc').value);
  it.servers=it.servers.filter(function(v){return clean(v.url)||clean(v.name)});
  it.servers.forEach(function(v){ v.name=clean(v.name)||'سيرفر'; v.url=clean(v.url); v.type=v.type||'hls' });
  it.notify={on:$('shNotify').classList.contains('on'),at:clean($('shAt').value),body:clean($('shBody').value)||clean(it.title),ttl:(parseInt($('shTtl').value,10)||180)};
  if(!it.title){ shErr('اكتب اسم العنصر'); return }
  if(!it.servers.length){ shErr('ضيف سيرفر واحد على الأقل — العنصر من غير لينك تشغيل مش هينفع'); return }
  if(edit.ii==null) s.items.push(it); else s.items[edit.ii]=it;
  var btn=$('shSave'); btn.disabled=true;
  try{
    if(it.poster && /\.ico(\?|#|$)/i.test(it.poster)){ shErr('بحوّل الصورة لـPNG...'); it.poster=await kkPng(it.poster); shErr(''); $('shPoster').value=it.poster }
    await saveDraft();
    sheet.hidden=true; edit=null; render();
    setSt('اتحفظت مسودة ✓ — اضغط نشر لما تكون جاهز','ok');
  }catch(e){
    if(prev===null) s.items.pop(); else s.items[edit.ii]=prev;
    var m=(e&&e.message)||'خطأ غير معروف';
    shErr('الحفظ فشل: '+m); setSt('الحفظ فشل: '+m,'bad');
  }finally{ btn.disabled=false }
};
$('cmsAddSec').onclick=function(){ var t=prompt('اسم القسم (مثال: أفلام، مسلسلات، مباريات)'); if(!t)return;
  SECTIONS.push(normSection({title:t})); render() };
$('pubBtn').onclick=publish;

/* ---------- player ---------- */

/* اختبار سيرفر: بيجرب يشغّل اللينك في المتصفح ويقول النتيجة. المتصفح بيتقيّد بـCORS فنتيجة "مش شغال" مش دايمًا نهائية */
async function testSrv(v,out,btn){
  var url=clean(v.url), type=(v.type||'hls').toLowerCase();
  function say(t,c){ out.textContent=t; out.style.color=c==='ok'?'#86efac':(c==='bad'?'#fca5a5':'#94a3b8') }
  if(!/^https:\/\//i.test(url)){ say('اللينك لازم يبدأ بـhttps://','bad'); return }
  var isHls=type==='hls'||/\.m3u8(\?|$)/i.test(url), isMp4=type==='mp4'||/\.mp4(\?|$)/i.test(url);
  if(!isHls&&!isMp4){ say('نوع web: مينفعش يتجرب أوتوماتيك. افتحه بـ«معاينة» وشوف بعينك.'); return }
  btn.disabled=true; say('بيجرب...');
  var vid=document.createElement('video'); vid.muted=true; vid.playsInline=true; vid.preload='auto'; vid.style.cssText='position:fixed;left:-9999px;width:2px;height:2px';
  document.body.appendChild(vid);
  var done=false, hls=null, timer=null;
  function fin(ok,msg){ if(done) return; done=true; clearTimeout(timer); try{ if(hls) hls.destroy() }catch(e){}; try{ vid.removeAttribute('src'); vid.load(); vid.remove() }catch(e){}; say(msg,ok?'ok':'bad'); btn.disabled=false }
  timer=setTimeout(function(){ fin(false,'مردّش في 12 ثانية. غالبًا مش شغال (أو بطيء جدًا).') },12000);
  vid.addEventListener('loadeddata',function(){ fin(true,'شغال ✓ الفيديو بدأ يحمّل') });
  try{
    if(isMp4){ vid.addEventListener('error',function(){ fin(false,'مش شغال (mp4). ممكن السيرفر بيمنع المتصفح بس.') }); vid.src=url; return }
    if(vid.canPlayType('application/vnd.apple.mpegurl')){ vid.addEventListener('error',function(){ fin(false,'مش شغال (HLS)') }); vid.src=url; return }
    if(!window.Hls) await loadScript('https://cdn.jsdelivr.net/npm/hls.js@1.5.17/dist/hls.min.js');
    if(!(window.Hls&&window.Hls.isSupported())){ fin(false,'المتصفح مش بيدعم HLS'); return }
    hls=new window.Hls({maxBufferLength:8});
    hls.on(window.Hls.Events.FRAG_LOADED,function(){ fin(true,'شغال ✓ المقطع الأول اتحمّل') });
    hls.on(window.Hls.Events.ERROR,function(e,d){ if(d&&d.fatal){
      var net=d.type==='networkError'; fin(false, net?'مش بيرد من المتصفح. ممكن السيرفر بيمنع المتصفح (CORS) وهو شغال في التطبيق، أو اللينك ميت.':'اللينك مش HLS صالح') } });
    hls.loadSource(url); hls.attachMedia(vid);
  }catch(e){ fin(false,'حصلت مشكلة في الاختبار') }
}
function loadScript(src){ return new Promise(function(res,rej){ var s=document.createElement('script'); s.src=src; s.onload=res; s.onerror=rej; document.head.appendChild(s) }) }
function stopPv(){ var st=$('pvStage'); st.innerHTML=''; if(hlsObj){ try{hlsObj.destroy()}catch(e){}; hlsObj=null } }
async function preview(item, vi){
  var srv=item.servers[vi||0];
  if(!srv||!clean(srv.url)){ alert('مفيش لينك في السيرفر ده'); return }
  stopPv();
  $('pvTitle').textContent=(item.title||'معاينة')+' — '+(srv.name||'سيرفر');
  var note=$('pvNote'); note.className='pnote'; note.textContent=(srv.type||'hls').toUpperCase()+' · '+srv.url;
  var stage=$('pvStage'), url=clean(srv.url), type=(srv.type||'hls').toLowerCase();
  pv.hidden=false;
  var isHls=type==='hls'||/\.m3u8(\?|$)/i.test(url), isMp4=type==='mp4'||/\.mp4(\?|$)/i.test(url);
  if(type==='web'||(!isHls&&!isMp4)){
    var f=document.createElement('iframe'); f.src=url; f.allow='autoplay; fullscreen'; f.allowFullscreen=true; f.referrerPolicy='no-referrer';
    stage.appendChild(f); note.textContent='صفحة ويب · لو رفضت العرض افتح اللينك في تاب جديد'; return;
  }
  var v=document.createElement('video'); v.controls=true; v.autoplay=true; v.playsInline=true; v.setAttribute('playsinline','');
  stage.appendChild(v);
  if(isMp4){ v.src=url; v.onerror=function(){ note.className='pnote bad'; note.textContent='اللينك مش شغال (mp4)' }; return }
  if(v.canPlayType('application/vnd.apple.mpegurl')){ v.src=url; v.onerror=function(){ note.className='pnote bad'; note.textContent='السيرفر مش بيرد' }; return }
  try{
    if(!window.Hls) await loadScript('https://cdn.jsdelivr.net/npm/hls.js@1.5.17/dist/hls.min.js');
    if(window.Hls && window.Hls.isSupported()){
      hlsObj=new window.Hls({maxBufferLength:20});
      hlsObj.loadSource(url); hlsObj.attachMedia(v);
      hlsObj.on(window.Hls.Events.ERROR,function(e,d){ if(d&&d.fatal){ note.className='pnote bad'; note.textContent='اللينك مش شغال أو مش HLS صالح' } });
    } else { v.src=url }
  }catch(e){ note.className='pnote bad'; note.textContent='مش قادر أحمّل المشغل' }
}
$('pvClose').onclick=function(){ pv.hidden=true; stopPv() };

function lockUI(on){
  ['cmsQuick','cmsList','cmsAddSec'].forEach(function(id){ var e=$(id); if(e) e.style.display=on?'none':'' });
  var ex=$('exCard'); if(ex) ex.style.display=on?'none':'';
  if(on){ $('pubTxt').textContent='المسودات مقفولة — اكتب الباسورد تحت'; $('pubBtn').disabled=true; }
}

/* ---------- boot ---------- */
async function boot(){
  if(loaded) return; loaded=true;
  try{
    var d=null; try{ d=await ghRead('drafts.json') }catch(e){ d=null }
    if(d&&d.ct&&d.salt){
      SALT=d.salt;
      if(!PW && !DKEY){ var km=await loadKeyMem(); if(km) DKEY=km }
      if(DKEY){
        try{ var payload=await dec(d);
          SECTIONS=(payload.sections||[]).map(normSection); LOG=payload.log||{}; }
        catch(e){ DKEY=null }
      } else if(PW){
        try{ DKEY=await makeKey(PW,SALT); var payload2=await dec(d);
          SECTIONS=(payload2.sections||[]).map(normSection); LOG=payload2.log||{}; }
        catch(e){ DKEY=null }
      }
    } else {
      SALT=rnd(16);
      var r=(typeof REMOTE!=='undefined'&&REMOTE)||{};
      SECTIONS=(Array.isArray(r.sections)?r.sections:[]).map(function(s){
        var x=normSection(JSON.parse(JSON.stringify(s)));
        x.items.forEach(function(i){ i.pub=hash(pubItem(i)) }); return x });
      if(PW){ DKEY=await makeKey(PW,SALT) }
      else if(!DKEY){ var km2=await loadKeyMem(); if(km2) DKEY=km2 }
    }
    if(!DKEY && !PW){
      /* دخول باللينك: مفيش باسورد، فنعمل مفتاح عشوائي على الجهاز ونبدأ من المنشور */
      DKEY=await crypto.subtle.generateKey({name:'AES-GCM',length:256},true,['encrypt','decrypt']);
      SALT=rnd(16);
      var r3=(typeof REMOTE!=='undefined'&&REMOTE)||{};
      SECTIONS=(Array.isArray(r3.sections)?r3.sections:[]).map(function(s){
        var x=normSection(JSON.parse(JSON.stringify(s)));
        x.items.forEach(function(i){ i.pub=hash(pubItem(i)) }); return x });
      LOG={};
    }
    if(DKEY) saveKeyMem();
    $('cmsLock').hidden=!!DKEY;
    lockUI(!DKEY);
    render();
    if(DKEY) setSt('جاهز','');
  }catch(e){ setSt('مشكلة في التحميل: '+e.message,'bad') }
}
$('cmsUnlock').onclick=async function(){
  var pw=$('cmsPw').value; if(!pw) return;
  try{
    PW=pw; if(!SALT) SALT=rnd(16);
    DKEY=await makeKey(PW,SALT);
    saveKeyMem();
    var d=null; try{ d=await ghRead('drafts.json') }catch(e){}
    if(d&&d.ct){ var payload=await dec(d); SECTIONS=(payload.sections||[]).map(normSection); LOG=payload.log||{}; }
    $('cmsLock').hidden=true; lockUI(false); render(); setSt('المسودات اتفتحت','ok');
  }catch(e){ DKEY=null; alert('الباسورد غلط أو المسودة مش قابلة للفتح — المسودات هتفضل مقفولة والحفظ مش هيشتغل') }
};
document.addEventListener('click',function(e){
  if(e.target&&e.target.id==='loginBtn'){ var p=$('pw'); if(p&&p.value) PW=p.value }
},true);
var tries=0;
var t=setInterval(function(){
  tries++;
  var app=$('app');
  if(app&&!app.hidden&&typeof TOKEN!=='undefined'&&TOKEN&&typeof REMOTE!=='undefined'&&Object.keys(REMOTE).length){ clearInterval(t); boot() }
  else if(tries>300) clearInterval(t);
},400);

/* API for other panel modules */
window.CMS={ sections:function(){return SECTIONS}, render:render, save:scheduleDraft, uid:uid,
  addServer:function(itemId,srv){ SECTIONS.forEach(function(s){ s.items.forEach(function(i){ if(i.id===itemId){ i.servers.push(srv) } }) }); render() },
  addItem:function(sectionId,item){ var s=SECTIONS.filter(function(x){return x.id===sectionId})[0]; if(s){ s.items.push(normItem(item)); render(); return true } return false },
  openItem:openItem, setStatus:setSt,
  previewLink:function(url,type,name){ preview({title:name||'معاينة',servers:[{name:(type||'hls'),type:(type||'hls'),url:url}]},0) },
  sectionsList:function(){ return SECTIONS.map(function(s){ return {id:s.id,title:s.title,items:s.items.map(function(i){return {id:i.id,title:i.title,cat:i.cat}}) } }) } };
})();
