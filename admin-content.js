/* لوحة المحتوى: أقسام + عناصر + سيرفرات، بتتحفظ في remote.json على طول */
(function(){
'use strict';
if(window.__cms)return; window.__cms=1;

var $=function(id){return document.getElementById(id)};
var CATS=['فيلم','مسلسل','مباراة','قناة','أخرى'];
var SECTIONS=[], saveT=null, saving=false, again=false, edit=null, cur=null, hlsObj=null;
var uid=function(){return Math.random().toString(36).slice(2,9)};
function esc(s){return String(s==null?'':s).replace(/&/g,'&amp;').replace(/</g,'&lt;').replace(/>/g,'&gt;').replace(/"/g,'&quot;')}
function clean(s){return String(s==null?'':s).trim()}

/* ---------- styles ---------- */
var css=document.createElement('style');
css.textContent=`
.cmsbar{display:flex;gap:8px;flex-wrap:wrap;margin:0 0 14px}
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
.cmsacts{display:flex;gap:6px}
.cmsacts button{width:32px;height:32px;border-radius:9px;background:rgba(148,163,184,.1);color:var(--muted);display:grid;place-items:center;font-size:13px}
.cmsacts button.del{color:#fca5a5;background:rgba(239,68,68,.12)}
.cmsacts button.play{color:#bbf7d0;background:rgba(34,197,94,.14)}
.sheet{position:fixed;inset:0;z-index:60;background:rgba(3,6,12,.72);backdrop-filter:blur(6px);display:flex;align-items:flex-end;justify-content:center;padding:0}
.sheet[hidden]{display:none}
.sheet .in{width:100%;max-width:640px;max-height:92dvh;overflow:auto;background:linear-gradient(180deg,#111a29,#0b1320);border:1px solid var(--line);border-radius:22px 22px 0 0;padding:16px 16px calc(18px + env(safe-area-inset-bottom))}
.sheet h3{margin:0 0 2px;font-size:16px}
.sheet .hint{margin:0 0 14px}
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
`;
document.head.appendChild(css);

/* ---------- markup ---------- */
var btn=document.createElement('button');
btn.dataset.tab='content';btn.textContent='المحتوى';btn.id='cmsTabBtn';
var tabs=$('tabs'); tabs.insertBefore(btn,tabs.firstChild);

var sec=document.createElement('section');
sec.className='tab';sec.dataset.tab='content';
sec.innerHTML=`
<div class="card">
  <h3>محتوى التطبيق</h3>
  <p class="hint">أقسام وعناصر وسيرفرات. أي تعديل بيتحفظ في remote.json على طول — مفيش زرار نشر.</p>
  <div class="cmsbar" id="cmsQuick"></div>
  <div id="cmsList"></div>
  <button class="btn" id="cmsAddSec" style="width:100%;margin-top:12px">+ قسم جديد</button>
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
    <div class="field"><label>ظاهر للتطبيق</label><div class="switch" style="padding:6px 0;border:0"><span id="shVisLbl">ظاهر</span><div class="sw on" id="shVis"></div></div></div>
  </div>
  <div class="field"><label>صورة (بوستر)</label><input id="shPoster" dir="ltr" placeholder="https://...jpg"></div>
  <div class="field"><label>وصف قصير</label><textarea id="shDesc" style="min-height:64px"></textarea></div>
  <div class="field"><label>سيرفرات التشغيل (اللي فوق بيجرب الأول)</label><div id="shSrv"></div>
    <button class="btn ghost small" id="shAddSrv" style="width:100%">+ سيرفر</button></div>
  <div style="display:flex;gap:8px;margin-top:14px">
    <button class="btn" id="shSave" style="flex:1">حفظ</button>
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
function fromRemote(){
  var r=(typeof REMOTE!=='undefined'&&REMOTE)||{};
  SECTIONS=Array.isArray(r.sections)?JSON.parse(JSON.stringify(r.sections)):[];
  SECTIONS.forEach(function(s){ s.id=s.id||uid(); s.title=s.title||'قسم'; s.visible=s.visible!==false;
    s.items=Array.isArray(s.items)?s.items:[]; s.items.forEach(function(i){ i.id=i.id||uid(); i.visible=i.visible!==false;
      i.servers=Array.isArray(i.servers)?i.servers:[]; i.servers.forEach(function(v){v.type=(v.type||'hls')}) }) });
}
function toRemote(){
  return SECTIONS.map(function(s){return {id:s.id,title:clean(s.title),visible:s.visible!==false,
    items:s.items.map(function(i){return {id:i.id,title:clean(i.title),cat:clean(i.cat),poster:clean(i.poster),desc:clean(i.desc),
      visible:i.visible!==false,servers:i.servers.map(function(v){return {name:clean(v.name),type:(v.type||'hls'),url:clean(v.url)}})}})}});
}
function schedule(){
  if(typeof REMOTE!=='undefined'&&REMOTE) REMOTE.sections=toRemote();
  if(typeof setState==='function') setState('بيتحفظ...','');
  clearTimeout(saveT); saveT=setTimeout(save,900);
}
async function save(){
  if(saving){again=true;return}
  saving=true;
  try{
    var body=Object.assign({},REMOTE,{sections:toRemote()});
    await ghWrite('remote.json',body);
    if(typeof setState==='function') setState('اتحفظ في remote.json ✓','ok');
  }catch(e){
    if(typeof setState==='function') setState('مشكلة في الحفظ: '+e.message,'bad');
  }finally{ saving=false; if(again){again=false;schedule()} }
}

/* ---------- render ---------- */
function render(){
  var box=$('cmsList'); box.innerHTML='';
  if(!SECTIONS.length){ box.innerHTML='<p class="hint" style="margin:0 0 8px">مفيش أقسام لسه. ابدأ بقسم من اللي فوق.</p>'; }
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
      var row=document.createElement('div');
      row.className='cmsit'+(it.visible===false?' off':'');
      var th=it.poster?`<img src="${esc(it.poster)}" alt="" loading="lazy" onerror="this.style.display='none'">`:`<div class="ph">🎬</div>`;
      row.innerHTML=`${th}
        <div class="meta"><b>${esc(it.title||'بدون اسم')}</b>
          <small>${esc(it.cat||'—')} · ${it.servers.length} سيرفر${it.visible===false?' · مخفي':''}</small></div>
        <div class="cmsacts">
          <button class="play" data-play="1" title="معاينة">▶</button>
          <button data-edit="1" title="تعديل">✎</button>
          <button data-vis="1" title="إظهار/إخفاء">${it.visible===false?'🚫':'👁'}</button>
          <button class="del" data-del="1" title="حذف">✕</button>
        </div>`;
      row.querySelector('[data-play]').onclick=function(){ preview(it) };
      row.querySelector('[data-edit]').onclick=function(){ openItem(si,ii) };
      row.querySelector('[data-vis]').onclick=function(){ it.visible=it.visible===false; render(); schedule() };
      row.querySelector('[data-del]').onclick=function(){ if(confirm('تحذف «'+(it.title||'العنصر')+'»؟')){ s.items.splice(ii,1); render(); schedule() } };
      itemsBox.appendChild(row);
    });
    d.querySelector('[data-k="title"]').oninput=function(e){ s.title=e.target.value; schedule() };
    d.querySelector('[data-up]').onclick=function(){ if(si>0){ SECTIONS.splice(si-1,0,SECTIONS.splice(si,1)[0]); render(); schedule() } };
    d.querySelector('[data-down]').onclick=function(){ if(si<SECTIONS.length-1){ SECTIONS.splice(si+1,0,SECTIONS.splice(si,1)[0]); render(); schedule() } };
    d.querySelector('[data-vis]').onclick=function(){ s.visible=s.visible===false; render(); schedule() };
    d.querySelector('[data-del]').onclick=function(){ if(confirm('تحذف قسم «'+s.title+'» وكل عناصره؟')){ SECTIONS.splice(si,1); render(); schedule() } };
    d.querySelector('[data-additem]').onclick=function(){ openItem(si,null) };
    box.appendChild(d);
  });
  var q=$('cmsQuick'); q.innerHTML='';
  [['أفلام','movies'],['مسلسلات','series'],['مباريات','matches'],['قنوات','channels']].forEach(function(p){
    var b=document.createElement('button'); b.className='btn ghost small'; b.textContent='+ '+p[0];
    b.onclick=function(){ SECTIONS.push({id:p[1]+'-'+uid(),title:p[0],visible:true,items:[]}); render(); schedule() };
    q.appendChild(b);
  });
}

/* ---------- item sheet ---------- */
function openItem(si,ii){
  var s=SECTIONS[si]; if(!s) return;
  var it = ii==null ? {id:uid(),title:'',cat:(s.title==='أفلام'?'فيلم':s.title==='مسلسلات'?'مسلسل':s.title==='مباريات'?'مباراة':'قناة'),poster:'',desc:'',visible:true,servers:[]}
                    : s.items[ii];
  edit={si:si,ii:ii,item:JSON.parse(JSON.stringify(it))};
  $('shTitle').textContent = ii==null ? 'عنصر جديد في «'+s.title+'»' : 'تعديل «'+(it.title||'')+'»';
  $('shName').value=it.title||''; $('shPoster').value=it.poster||''; $('shDesc').value=it.desc||'';
  var sel=$('shCat'); sel.innerHTML=CATS.map(function(c){return `<option ${c===it.cat?'selected':''}>${c}</option>`}).join('');
  setVis(it.visible!==false);
  if(!edit.item.servers.length) edit.item.servers.push({name:'سيرفر 1',type:'hls',url:''});
  renderSrv();
  sheet.hidden=false;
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
        <button class="iconbtn" data-up="1">▲</button>
        <button class="iconbtn" data-down="1">▼</button>
        <button class="iconbtn del" data-del="1">✕</button>
      </div>`;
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
$('shCancel').onclick=function(){ sheet.hidden=true; edit=null };
$('shSave').onclick=function(){
  if(!edit) return;
  var it=edit.item, s=SECTIONS[edit.si];
  it.title=clean($('shName').value); it.cat=$('shCat').value;
  it.poster=clean($('shPoster').value); it.desc=clean($('shDesc').value);
  it.servers=it.servers.filter(function(v){return clean(v.url)||clean(v.name)});
  it.servers.forEach(function(v){ v.name=clean(v.name)||'سيرفر'; v.url=clean(v.url); v.type=v.type||'hls' });
  if(!it.title){ alert('اكتب اسم العنصر'); return }
  if(!it.servers.length){ alert('ضيف سيرفر واحد على الأقل'); return }
  if(edit.ii==null) s.items.push(it); else s.items[edit.ii]=it;
  sheet.hidden=true; edit=null; render(); schedule();
};
$('cmsAddSec').onclick=function(){ var t=prompt('اسم القسم (مثال: أفلام، مسلسلات، مباريات)'); if(!t)return;
  SECTIONS.push({id:uid(),title:t,visible:true,items:[]}); render(); schedule() };

/* ---------- player ---------- */
function loadScript(src){ return new Promise(function(res,rej){ var s=document.createElement('script'); s.src=src; s.onload=res; s.onerror=rej; document.head.appendChild(s) }) }
function stopPv(){
  var st=$('pvStage'); st.innerHTML='';
  if(hlsObj){ try{hlsObj.destroy()}catch(e){}; hlsObj=null }
}
async function preview(item, vi){
  var srv = item.servers[vi||0];
  if(!srv || !clean(srv.url)){ alert('مفيش لينك في السيرفر ده'); return }
  stopPv();
  $('pvTitle').textContent=(item.title||'معاينة')+' — '+(srv.name||'سيرفر');
  var note=$('pvNote'); note.className='pnote'; note.textContent=srv.type.toUpperCase()+' · '+srv.url;
  var stage=$('pvStage'), url=clean(srv.url), type=(srv.type||'hls').toLowerCase();
  pv.hidden=false;
  var isHls=type==='hls'||/\.m3u8(\?|$)/i.test(url), isMp4=type==='mp4'||/\.mp4(\?|$)/i.test(url);
  if(type==='web'||(!isHls&&!isMp4)){
    var f=document.createElement('iframe'); f.src=url; f.allow='autoplay; fullscreen'; f.allowFullscreen=true; f.referrerPolicy='no-referrer';
    stage.appendChild(f);
    note.textContent='صفحة ويب · لو رفضت العرض، افتح اللينك في تاب جديد';
    return;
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
      hlsObj.on(window.Hls.Events.ERROR,function(e,d){ if(d && d.fatal){ note.className='pnote bad'; note.textContent='اللينك مش شغال أو مش HLS صالح (fatal)' } });
    } else { v.src=url }
  }catch(e){ note.className='pnote bad'; note.textContent='مش قادر أحمّل المشغل' }
}
$('pvClose').onclick=function(){ pv.hidden=true; stopPv() };

/* ---------- boot ---------- */
var tries=0;
var t=setInterval(function(){
  tries++;
  var app=$('app');
  if(app && !app.hidden && typeof TOKEN!=='undefined' && TOKEN && typeof REMOTE!=='undefined' && Object.keys(REMOTE).length){
    clearInterval(t); fromRemote(); render();
    if(typeof setState==='function') setState('جاهز');
  } else if(tries>200) clearInterval(t);
},400);
})();
