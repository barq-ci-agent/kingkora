/* خانة «لينك الموقع»: استخراج لينكات التشغيل من صفحة عبر متصفح headless في GitHub Actions */
(function(){
'use strict';
if(window.__ex)return; window.__ex=1;
var $=function(id){return document.getElementById(id)};
function esc(s){return String(s==null?'':s).replace(/&/g,'&amp;').replace(/</g,'&lt;').replace(/>/g,'&gt;').replace(/"/g,'&quot;')}
function sleep(ms){return new Promise(function(r){setTimeout(r,ms)})}
var results=[];

var css=document.createElement('style');
css.textContent=`
.exwrap{border:1px solid rgba(34,197,94,.28);background:rgba(34,197,94,.05);border-radius:18px;padding:14px;margin-top:12px}
.exwrap h3{margin:0 0 4px;font-size:15px}
.exrow{display:flex;gap:8px;margin-top:10px}
.exrow input{flex:1}
.exlink{border:1px solid var(--line);border-radius:14px;padding:10px;margin-bottom:8px;background:rgba(10,18,32,.6)}
.exlink .h{display:flex;gap:8px;align-items:center;margin-bottom:6px}
.exlink .ty{font-size:10.5px;padding:2px 8px;border-radius:999px;background:rgba(34,197,94,.16);color:#86efac;font-weight:700;flex:0 0 auto}
.exlink .ty.mp4{background:rgba(245,196,69,.16);color:var(--gold)}
.exlink .ty.web{background:rgba(148,163,184,.16);color:#cbd5e1}
.exlink .u{flex:1;font-size:11.5px;color:var(--muted);direction:ltr;text-align:left;overflow:hidden;text-overflow:ellipsis;white-space:nowrap;font-family:ui-monospace,Menlo,Consolas,monospace}
.exlink .src{font-size:11px;color:var(--muted)}
.exlink .acts{display:flex;gap:6px;margin-top:8px}
.exlink .acts .btn{flex:1}
.addbar{display:grid;gap:8px;margin-top:8px;padding-top:8px;border-top:1px dashed rgba(148,163,184,.25)}
.addbar[hidden]{display:none}
`;
document.head.appendChild(css);

var card=document.createElement('div');
card.className='card exwrap';card.id='exCard';
card.innerHTML=`
  <h3>لينك الموقع</h3>
  <p class="hint">حط لينك صفحة فيها بث، واللوحة تطلّع اللينكات اللي جوّاها. الاستخراج بيشتغل على سيرفر بمتصفح كامل، فبيقرا صفحات الجافاسكريبت كمان.</p>
  <div class="exrow"><input id="exUrl" dir="ltr" placeholder="https://example.com/live"><button class="btn" id="exGo">استخرج اللينكات</button></div>
  <div class="hint" id="exMsg" style="margin-top:10px;margin-bottom:0"></div>
  <div id="exList" style="margin-top:10px"></div>`;
function mount(){ var m=$('cmsList'); if(m&&m.parentNode&&!$('exCard')){ m.parentNode.insertBefore(card,m); $('exGo').onclick=run } }

async function dispatch(url,id){
  var r=await fetch('https://api.github.com/repos/'+REPO+'/actions/workflows/extract.yml/dispatches',{
    method:'POST',headers:Object.assign({'Content-Type':'application/json'},H()),
    body:JSON.stringify({ref:'main',inputs:{url:url,id:id}})});
  if(r.status!==204){ var t=''; try{t=(await r.json()).message||''}catch(e){}; throw new Error(t||('HTTP '+r.status)) }
}
function setMsg(t,cls){ var m=$('exMsg'); m.textContent=t; m.style.color=cls==='bad'?'#fca5a5':(cls==='ok'?'#86efac':'var(--muted)') }

async function run(){
  var url=($('exUrl').value||'').trim();
  if(!/^https?:\/\/\S+\.\S+/.test(url)){ setMsg('اكتب لينك صحيح يبدأ بـ http','bad'); return }
  var id='ex'+Date.now();
  $('exGo').disabled=true; $('exList').innerHTML='';
  setMsg('بيبعت الطلب...');
  try{ await dispatch(url,id) }
  catch(e){ setMsg('مش قادر أبدأ الاستخراج: '+e.message,'bad'); $('exGo').disabled=false; return }
  setMsg('بيستخرج… أول مرة بياخد دقيقتين (بيجهّز متصفح كامل)');
  var started=Date.now(), data=null;
  for(var i=0;i<70;i++){
    await sleep(4000);
    var j=null; try{ j=await ghRead('extract.json') }catch(e){ j=null }
    if(j&&j.id===id){ data=j; break }
    setMsg('بيستخرج… ('+Math.round((Date.now()-started)/1000)+' ثانية)');
  }
  $('exGo').disabled=false;
  if(!data){ setMsg('الاستخراج خد وقت أطول من المتوقع. جرّب تاني بعد شوية.','bad'); return }
  results=data.links||[];
  if(!results.length){ setMsg(data.message||'مفيش لينكات تشغيل ظاهرة في الصفحة دي.','bad'); return }
  setMsg('لقيت '+results.length+' لينك — اختار واحد وضيفه','ok');
  renderList();
}

function renderList(){
  var box=$('exList'); box.innerHTML='';
  results.forEach(function(l){
    var d=document.createElement('div'); d.className='exlink';
    d.innerHTML=`<div class="h"><span class="ty ${esc(l.type)}">${esc(l.type)}</span><span class="u">${esc(l.url)}</span></div>
      <div class="src">${esc(l.source||'')}</div>
      <div class="acts"><button class="btn ghost small" data-pv="1">معاينة</button><button class="btn small" data-add="1">ضيفه لعنصر</button></div>
      <div class="addbar" hidden>
        <select data-target><option value="">— اختار عنصر موجود —</option></select>
        <div style="display:flex;gap:8px"><input data-new placeholder="أو اسم عنصر جديد" style="flex:1">
          <select data-sec style="width:130px"></select></div>
        <div style="display:flex;gap:8px"><button class="btn small" data-ok style="flex:1">إضافة</button><button class="btn ghost small" data-no>إلغاء</button></div>
      </div>`;
    d.querySelector('[data-pv]').onclick=function(){ if(window.CMS&&CMS.previewLink) CMS.previewLink(l.url,l.type,l.type.toUpperCase()+' — معاينة') };
    var bar=d.querySelector('.addbar'), sel=d.querySelector('[data-target]'), sec=d.querySelector('[data-sec]');
    if(window.CMS){
      CMS.sectionsList().forEach(function(s){
        var og=document.createElement('optgroup'); og.label=s.title;
        s.items.forEach(function(it){ var o=document.createElement('option'); o.value=it.id; o.textContent=it.title||'بدون اسم'; og.appendChild(o) });
        if(s.items.length) sel.appendChild(og);
        var os=document.createElement('option'); os.value=s.id; os.textContent=s.title; sec.appendChild(os);
      });
    }
    d.querySelector('[data-add]').onclick=function(){ bar.hidden=!bar.hidden };
    d.querySelector('[data-no]').onclick=function(){ bar.hidden=true };
    d.querySelector('[data-ok]').onclick=function(){
      var tid=sel.value, name=(d.querySelector('[data-new]').value||'').trim(), sid=sec.value;
      var srv={name:(l.type==='hls'?'سيرفر HLS':(l.type==='mp4'?'سيرفر MP4':'صفحة')),type:l.type,url:l.url};
      if(!window.CMS){ setMsg('اللوحة لسه بتفتح، استنى ثانية','bad'); return }
      if(tid){ CMS.addServer(tid,srv); setMsg('اتضاف للسيرفرات — لسه مسودة، انشر عشان يظهر','ok'); bar.hidden=true; return }
      if(!name){ setMsg('اكتب اسم العنصر الجديد أو اختار عنصر موجود','bad'); return }
      if(!sid){ setMsg('اختار القسم','bad'); return }
      CMS.addItem(sid,{title:name,cat:'',poster:'',desc:'',servers:[srv]});
      setMsg('اتعمل عنصر جديد «'+name+'» كمسودة','ok'); bar.hidden=true;
    };
    box.appendChild(d);
  });
}
var tries=0;
var t=setInterval(function(){
  tries++;
  if($('cmsMainCard')){ clearInterval(t); mount() }
  else if(tries>300) clearInterval(t);
},400);
})();
