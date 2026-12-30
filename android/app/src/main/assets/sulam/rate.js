/* 🪙 תוכנית "הדרגה שלי" – לקראת ההילולה של רבי נתן (י' טבת)
   נקודות של לימוד בספרי רבנו + תפילה בכוונה, בזמן ובלי דיבורים – שוות יותר.
   מתחילים ב-90 נקודות לשקל. כל שבוע מוצלח (ממוצע 80%+) – דרגה למטה (80, 70, 60).
   שבוע של רפיון (מתחת ל-60%) – דרגה למעלה בחזרה. אחרי י' טבת – הדרגה נשארת.
   הדרגה חלה רק מהיום שבו הושגה והלאה – אף פעם לא אחורה. */
(function(){
const START = "2026-12-01", END = "2026-12-20";   // ב' טבת → י' טבת תשפ"ז
const LEVELS = [90, 80, 70, 60];
const SPECIAL_MIN = ["lm","lh","lt"];             // ליקוטי מוהר"ן, ליקוטי הלכות, ליקוטי תפילות
const PRAY = [["shacharit","talk_s"],["mincha","talk_m"],["arvit","talk_a"]];
const addDays = (k, n) => { const d = fromDk(k); d.setDate(d.getDate()+n); return dk(d); };
function evalDates(){   // מוצאי שבת: הערכה של השבוע (א'–ש'), חל מיום ראשון
  const out = []; let d = fromDk(START);
  while(d.getDay() !== 6) d.setDate(d.getDate()+1);
  for(let k = dk(d); k < END; k = addDays(k, 7)) out.push(k);
  return out;
}
function weekAvg(endKey){
  let s = 0, n = 0;
  for(let i = 0; i < 7; i++){ const k = addDays(endKey, -i); if(k < START) break; s += calc(k).pct; n++; }
  return n ? Math.round(s / n) : 0;
}
/** היסטוריית הדרגות: [{from, i}] – i = אינדקס ב-LEVELS */
window.lvlHistory = function(){
  const h = [{from: START, i: 0, why: "start"}], today = dk(new Date());
  let i = 0;
  for(const e of evalDates()){
    const from = addDays(e, 1); if(from > today) break;
    const a = weekAvg(e);
    const ni = a >= 80 ? Math.min(LEVELS.length-1, i+1) : a < 60 ? Math.max(0, i-1) : i;
    if(ni !== i){ h.push({from, i: ni, avg: a, why: ni > i ? "up" : "down"}); i = ni; }
  }
  return h;
};
window.lvlRate = function(key){
  if(IS_D || key < START) return 100;            // הדרגות הן רק בסולם של נחמן
  let r = LEVELS[0]; for(const x of lvlHistory()) if(x.from <= key) r = LEVELS[x.i];
  return r;
};
/** תפילה בכוונה, בזמן ובלי דיבורים. סימון ישן: 2 + "בזמן"; סימון חדש (16.12): ⏰ z · 🤐 r · 💯 m */
function prayOk(v, pid, tid){
  const x = v[pid]; if(!x || v[tid]) return false;
  return typeof x === "object" ? !!(x.b && !x.l && x.z && x.r && x.m) : (+x === 2 && !!v[pid+"_ot"]);
}
/** נקודות שנספרות בשער המיוחד */
window.specialPts = function(key){
  const day = D.days[key] || {}, v = day.v || {};
  let p = 0;
  for(const id of SPECIAL_MIN){ const it = items().find(x=>x.id===id); if(it) p += itemPts(it, v[id]); }
  for(const [pid, tid] of PRAY){ const it = items().find(x=>x.id===pid); if(it && prayOk(v, pid, tid)) p += itemPts(it, v[pid]); }
  return p;
};
/** תוספת הנקודות מהדרגה (כדי שהכל יישאר ב-100 נקודות = ₪1) */
window.lvlBonus = function(key){
  const r = lvlRate(key); if(r >= 100) return 0;
  return Math.round(specialPts(key) * (100 / r - 1));
};
/** 🪙 סימון ליד משימה ששווה יותר: כמה הדרגה מוסיפה, או מה חסר כדי שתוסיף */
window.lvlTag = function(it, v, key){
  const r = lvlRate(key); if(r >= 100) return "";
  const pr = PRAY.find(x => x[0] === it.id), st = SPECIAL_MIN.includes(it.id); if(!pr && !st) return "";
  const x = v[it.id], ok = st ? itemPts(it, x) > 0 : prayOk(v, pr[0], pr[1]);
  if(ok) return `<span class="lvt">🪙 עוד +${Math.round(itemPts(it, x) * (100 / r - 1))} לקופה</span>`;
  if(st) return `<span class="lvt">🪙 ${r} = ₪1</span>`;
  if(v[pr[1]]) return `<span class="lvt" style="opacity:.6">🪙 דיברת באמצע – בלי תוספת הדרגה</span>`;
  if(prObj(x).x) return ""; if(prObj(x).l) return `<span class="lvt" style="opacity:.6">🪙 אחרי הזמן – בלי תוספת הדרגה</span>`;
  const o = prObj(x), miss = [["z","⏰ בזמן"],["r","🤐 רצופה"],["m","💯 מאה אחוז"]].filter(a => !o[a[0]]).map(a => a[1]).join(" + ");
  return `<span class="lvt">🪙 שווה יותר (${r} = ₪1) עם ${miss || "✅ התפללתי"}</span>`;
};
window.lvlInfo = function(){
  const today = dk(new Date()), h = lvlHistory(), cur = h[h.length-1], r = LEVELS[cur.i];
  const nextEval = evalDates().find(e => e >= today);
  const weekEnd = nextEval || evalDates().slice(-1)[0];
  let total = 0; for(const k in D.days) if(k >= START && k <= today) total += lvlBonus(k);
  const daysLeft = Math.max(0, Math.round((fromDk(END) - fromDk(today)) / 864e5));
  return {r, i: cur.i, avg: nextEval ? weekAvg(today) : null, nextEval, daysLeft, total, done: today >= END, h};
};

/* ---------- ⏰ הגעתי בזמן לתפילה ---------- */
window.toggleOT = function(pid){
  if(!editable(VIEW)) return;
  const day = D.days[VIEW] = D.days[VIEW] || {v:{}}; day.v = day.v || {};
  if(day.v[pid+"_ot"]) delete day.v[pid+"_ot"]; else day.v[pid+"_ot"] = true;
  day.at = Date.now(); save(); enqueue("PUT", "days/"+VIEW, day); writeSum(); renderToday();
  if(day.v[pid+"_ot"]) toast("⏰ כל הכבוד שהגעת בזמן!");
};

/* ---------- 🪙 כרטיס "הדרגה שלי" בקופה ---------- */
window.renderLvl = function(){
  const el = $("lvlCard"); if(!el) return;
  if(IS_D){ el.classList.add("hide"); return; }
  const L = lvlInfo();
  const steps = LEVELS.map((x, i) => `<div class="lv ${i===L.i?"on":""} ${i<L.i?"ok":""}"><b>${x}</b><small>${i===0?"התחלה":i===LEVELS.length-1?"🏆 היעד":""}</small></div>`).join("<i>←</i>");
  el.innerHTML = `<h2>🪙 הדרגה שלי <small class="muted" style="font-size:12px">לקראת ההילולה של רבי נתן</small></h2>
    <div class="lvrow">${steps}</div>
    <p style="margin:8px 0 4px">עכשיו: <b style="color:#fde68a">${L.r} נקודות = ₪1</b> על הדברים האלה:</p>
    <div class="lvl2">📖 ליקוטי מוהר"ן · ליקוטי הלכות · ליקוטי תפילות<br>🙏 שחרית, מנחה וערבית – כשסימנת גם ⏰ בזמן, 🤐 רצופה ו-💯 מאה אחוז, ולא דיברת באמצע<br><span class="muted">כל שאר המשימות: 100 נקודות = ₪1</span></div>
    ${L.done ? `<p class="muted">🎉 התוכנית הסתיימה בי' טבת – הדרגה שלך נשארת!</p>` :
      `<p class="muted">📊 הממוצע השבוע: <b style="color:#fff">${L.avg}%</b> ${L.avg >= 80 ? "– בדרך לדרגה הבאה! 🚀" : L.avg < 60 ? "– זהירות, צריך להתחזק 💪" : "– עוד קצת ל-80%!"}<br>
      🗓️ בדיקה הבאה: מוצאי שבת · עוד ${L.daysLeft} ימים להילולה (י' טבת)</p>`}
    <p class="muted">💎 הדרגה כבר הוסיפה לך: <b style="color:#86efac">+${L.total.toLocaleString("he-IL")} נקודות</b></p>
    <button class="ghost sm" style="width:100%" onclick="lvlAnn(true)">📜 ההסבר המלא</button>`;
};

/* ---------- 📜 הפתק מאבא ---------- */
window.lvlAnn = function(full){
  const name = FIRST || "נחמן";
  const head = `<div style="text-align:center"><img src="img/dad.png" style="height:110px" onerror="this.remove()">
    <h2 style="margin:6px 0;color:#fde68a">📜 ${esc(name)}, יש לנו הודעה חשובה!</h2></div>`;
  const short = `${head}
    <div style="font-size:16px;line-height:1.8">
    <p style="margin:6px 0">בגלל שאתה <b>באמת מתמיד בסולם</b>, ואתה מוכיח שאתה מסוגל להגיע לפסגה – <b>שקלנו והחלטנו לעלות לך!</b> 🎉</p>
    <div class="annl">
      <div>🪙 מהיום: <b>90 נקודות = ₪1</b> (במקום 100)</div>
      <div>📖 על לימוד בספרי רבנו</div>
      <div>🙏 ועל תפילה בכוונה, בזמן ובלי דיבורים</div>
      <div>📈 כל שבוע מוצלח – הדרגה עולה: 80 ← 70 ← 60!</div>
      <div>🕯️ עד ההילולה של רבי נתן – י' טבת</div>
    </div></div>
    <button class="y" style="width:100%;margin-top:12px;font-size:17px" onclick="lvlAnn(true)">📖 להסבר המלא</button>
    <button class="ghost" style="width:100%;margin-top:8px" onclick="lvlSeen()">אחר כך</button>`;
  const long = `${head}
    <div class="annlong">
    <p><b>${esc(name)} היקר שלי,</b></p>
    <p>אני רוצה שתדע כמה <b>אני גאה בך</b>. ראיתי אותך כל יום מחדש פותח את הסולם, מסמן, מתאמץ, מטפס – גם בימים שלא היה קל. זה לא מובן מאליו בכלל! 💛</p>
    <p>אתה הוכחת שאתה <b>מסוגל להגיע לפסגה</b>. ואתה יודע מה? מגיע לך. <b>באמת מגיע לך</b>, כי אתה ילד מוצלח, עם לב טוב ורצון חזק. רבי נחמן אומר שאין שום ייאוש בעולם כלל – ואתה חי את זה! 🔥</p>
    <h3>🪙 אז מה משתנה?</h3>
    <p>מהיום, כל <b>90 נקודות = ₪1</b> (במקום 100) – על הדברים הכי חשובים:</p>
    <ul>
      <li>📖 <b>לימוד בספרי רבנו</b> – ליקוטי מוהר"ן, ליקוטי הלכות וליקוטי תפילות</li>
      <li>🙏 <b>תפילה בכוונה 🔥</b> – שהגעת אליה <b>בזמן ⏰</b> ו<b>בלי דיבורים</b>. בסולם מסמנים: ⏰ בזמן, 🤐 רצופה ו-💯 מאה אחוז</li>
    </ul>
    <p>כל שאר המשימות נשארות כרגיל – 100 נקודות לשקל.</p>
    <h3>📈 איך עולים בדרגה?</h3>
    <p>בכל מוצאי שבת המערכת בודקת את השבוע שלך. <b>שבוע מוצלח = ממוצע של 80% ומעלה מהפסגה</b>:</p>
    <div class="lvrow" style="margin:8px 0">${LEVELS.map((x,i)=>`<div class="lv ${i===0?"on":""}"><b>${x}</b></div>`).join("<i>←</i>")}</div>
    <p>שבוע מוצלח ראשון – <b>80</b> לשקל. עוד שבוע – <b>70</b>. ועד <b>ההילולה של רבי נתן, י' טבת</b> – אתה יכול להגיע ל-<b>60 נקודות לשקל!</b> 🏆 ומשם זה נשאר שלך.</p>
    <h3>⚠️ ואם יש רפיון?</h3>
    <p>אם שבוע יורד מתחת ל-60%, הדרגה חוזרת שלב אחד אחורה – אבל אל דאגה: <b>מה שכבר הרווחת נשאר שלך לתמיד</b>, ושבוע טוב אחד מחזיר אותך למעלה. כל ירידה – לצורך עלייה! 💪</p>
    <p>בקופה יש כרטיס חדש <b>"🪙 הדרגה שלי"</b> – שם תראה כל הזמן באיזו דרגה אתה, מה הממוצע השבוע, וכמה הדרגה כבר הוסיפה לך.</p>
    <p style="font-size:17px">${esc(name)}, אני כל כך אוהב אותך, וכל כך מאמין בך. אתה הגיבור שלי! 💛🦁<br><b>יאללה – לפסגה! 🚀</b></p>
    <p style="text-align:left"><b>אבא</b> ❤️</p>
    </div>
    <button class="y" style="width:100%;margin-top:10px;font-size:17px" onclick="lvlSeen(true)">💪 יאללה, אני בפנים!</button>`;
  $("modal").innerHTML = `<div class="modal"><div class="box" style="max-height:88vh;overflow:auto">${full ? long : short}</div></div>`;
  if(!full){ try{ celebrate(); }catch(e){} }
};
/* ---------- 🙏 מה חדש בתפילה (פעם אחת) ---------- */
(function wait(n){ setTimeout(() => { try{
  if(IS_D || CHATONLY || LS.get("prNew") || !LS.get("lvlAnn")) return;
  const intro = $("intro"); if((intro && !intro.classList.contains("hide") && getComputedStyle(intro).display !== "none") || $("modal").innerHTML) return n < 60 ? wait(n+1) : 0;
  LS.set("prNew", "1");
  const s = items().find(i => i.id==="shacharit"), k = items().find(i => i.id==="ks"); if(!s || !k || !s.pw) return;
  showModal("🙏", "חדש בתפילה!", `<div style="text-align:right;line-height:1.75">👥 <b>במניין</b> – ${s.pw.p} נקודות · 👤 <b>ביחיד</b> – ${s.pw.y}<br>➕ כל התוספות (בזמן, שלמה, רצופה, מאה אחוז) כמו קודם<br>📖 <b>קריאת שמע בזמנה</b> – ${k.o[1].p} נקודות, ומוקדם לפי המגן אברהם – ${k.o[2].p}!<br>⏰ השעות של כל יום כתובות בסולם, ויש תזכורת<br>⚠️ עבר זמן קריאת שמע −${Math.abs(k.o[3].p)} · שחרית אחרי הזמן −${s.lt} · לא התפללתי −${s.ms}<br>🎯 ממחר ראש הסולם: <b>${D.set.target}</b> נקודות</div>`, "💪 אני בפנים!");
}catch(e){} }, 1500); })(0);
window.lvlSeen = function(go){
  LS.set("lvlAnn", "1"); closeModal();
  if(go){ try{ celebrate(); praise("top"); }catch(e){} }
  try{ renderLvl(); }catch(e){}
};
// פעם ראשונה – קופץ מיד
(function wait(n){ setTimeout(() => { try{
  if(IS_D || LS.get("lvlAnn") || dk(new Date()) < START || CHATONLY) return;
  const intro = $("intro"); if(intro && !intro.classList.contains("hide") && getComputedStyle(intro).display !== "none" && n < 40) return wait(n+1);   // מחכים שהסרטון ייגמר
  if($("modal").innerHTML) return wait(n+1);
  lvlAnn(false);
}catch(e){} }, 1500); })(0);
})();
