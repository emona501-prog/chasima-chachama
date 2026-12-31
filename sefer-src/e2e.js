// בדיקה מקצה לקצה: דניאל קורא → הדיווח אצל אבא → אישור → נקודות בסולם (שרת מדומה בזיכרון)
const {chromium}=require('playwright');(async()=>{
const b=await chromium.launch({executablePath:'/opt/pw-browsers/chromium-1243/chrome-linux64/chrome',args:['--allow-file-access-from-files=false']});
const DB={d:{dan:{cfg:{name:'דניאל',kidAv:'daniel',prof:'d'},s:{}}}},chat=[];
const http=(m,p,body)=>{p=p.split('?')[0];const K=p.split('/');let o=DB;for(const k of K.slice(0,-1))o=o[k]=o[k]||{};const l=K[K.length-1];if(m==='GET')return JSON.stringify(o[l]??null);if(m==='DELETE'){delete o[l];return 'null'}const v=JSON.parse(body);if(m==='PATCH')o[l]=Object.assign(o[l]||{},v);else if(m==='POST'){o[l]=o[l]||{};o[l]['p'+Date.now()]=v}else o[l]=v;return body};
const mk=async()=>{const c=await b.newContext({viewport:{width:393,height:800},deviceScaleFactor:1.5});await c.exposeFunction('__http',http);await c.exposeFunction('__chat',t=>{chat.push(t)});return c};
const kc=await mk();const k=await kc.newPage();const E=[];k.on('pageerror',e=>E.push('kid '+e.message));
await k.addInitScript(()=>{localStorage.setItem('pinAsked','1');localStorage.setItem('introMode','never');localStorage.setItem('voice','false');
 const W=window.top===window?window:null;window.Sulam=new Proxy({id:()=>'dan',kidName:()=>'דניאל',kid:()=>JSON.stringify({name:'דניאל',av:'daniel',prof:'d'}),http:(id,m,p,body)=>{window.__http(m,p,body).then(t=>window.__scb(id,1,t==='null'?'':t))},chat:t=>{window.__chat(t)},srOk:()=>true,srStart:()=>{window.top.postMessage('SR+','*')},srStop:()=>{},pinOk:()=>true,ver:()=>'3.10.0',permState:()=>'granted'},{get:(o,p)=>p in o?o[p]:()=>'' })});
await k.goto('file:///home/claude/chasima-chachama/android/app/src/main/assets/sulam/index.html');await k.waitForTimeout(2500);
await k.evaluate(()=>{try{introEnd()}catch(e){};closeModal&&closeModal()});await k.waitForTimeout(400);
await k.evaluate(()=>document.querySelector('.libBtn').scrollIntoView({block:'center'}));await k.waitForTimeout(300);await k.screenshot({path:'/tmp/e1.png'});
const sc0=await k.evaluate(()=>calc(dk(new Date())).total);
await k.click('.libBtn');await k.waitForTimeout(900);const f=k.frames().find(x=>x.url().includes('sefer'));await k.screenshot({path:'/tmp/e2.png'});
await f.click('.tiles [data-k=teh]');await f.waitForTimeout(300);await f.click('.chip[data-u="0"]');await f.waitForTimeout(500);await f.click('#mic');
const say=(t,fin)=>k.evaluate(([t,fin])=>window.onSR(fin?{t,f:true,end:1}:{t,f:false}),[t,fin]);
await say('אשרי האיש אשר לא הלך',false);await say('אשרי האיש אשר לא הלך בעצת רשעים ובדרך חטאים לא עמד ובמושב לצים לא ישב',true);await k.waitForTimeout(200);
await say('כי אם בתורת השם חפצו ובתורתו יהגה יומם ולילה והיה כעץ שתול על פלגי מים אשר פריו יתן בעתו',true);await k.waitForTimeout(200);
await f.evaluate(()=>{R.secs=62;R.mic=58;R.t0=Date.now()-62e3});await f.click('#fin');await k.waitForTimeout(500);await k.screenshot({path:'/tmp/e3.png'});
// פרק שני – בלי מיקרופון
await f.click('#sh .big');await f.waitForTimeout(500);await f.evaluate(()=>{R.secs=40});await f.click('#fin');await f.waitForTimeout(200);await f.click('#sh .big.q');await k.waitForTimeout(500);
console.log('chat',chat);console.log('lib',JSON.stringify(DB.d.dan.s.lib));
const pc=await mk();const p=await pc.newPage();p.on('pageerror',e=>E.push('dad '+e.message));
await p.addInitScript(()=>{localStorage.setItem('ch_id','dan');localStorage.setItem('ch_kids',JSON.stringify([{id:'dan',n:'דניאל'}]));window.ChasimaApp=new Proxy({http:(id,m,pa,body)=>{window.__http(m,pa,body).then(t=>window.__fbcb(id,1,t==='null'?'':t))}},{get:(o,q)=>q in o?o[q]:()=>''})});
await p.goto('http://localhost:8912/docs/index.html');await p.waitForTimeout(5500);await p.screenshot({path:'/tmp/e4.png'});
const n=await p.evaluate(()=>[document.querySelectorAll('#libPend .g').length,$('libPend').innerText]);console.log(n[0],n[1]);
await p.evaluate(()=>{const k=Object.keys(LIB.d).sort()[0];libP(k,1);return libOk(k).then(()=>libOk(k))});await p.waitForTimeout(300);
await p.evaluate(()=>tab('sulam'));await p.waitForTimeout(900);await p.evaluate(()=>$('libCard').scrollIntoView());await p.screenshot({path:'/tmp/e5.png'});
await p.evaluate(()=>{const k=Object.keys(LIB.d).sort()[1];return libNo(k)});
console.log('kupa',JSON.stringify(DB.d.dan.s.kupa));
await k.evaluate(()=>onBack());await k.waitForTimeout(300);await k.evaluate(()=>{for(let i=0;i<6;i++)onBack()});await k.waitForTimeout(700);
let g=0;while(await k.evaluate(()=>!!$('libF'))&&g++<6){await k.evaluate(()=>onBack());await k.waitForTimeout(250)}
await k.evaluate(()=>pull(false));await k.waitForTimeout(900);await k.screenshot({path:'/tmp/e6.png'});
console.log('score',sc0,'→',await k.evaluate(()=>calc(dk(new Date())).total),'libOpen',await k.evaluate(()=>!!$('libF')));
await k.evaluate(()=>{closeModal();return pull(false)});console.log('second pull score',await k.evaluate(()=>calc(dk(new Date())).total));
console.log('errs',E);await b.close()})().catch(e=>{console.log('FAIL',e.message.slice(0,600));process.exit(1)});
