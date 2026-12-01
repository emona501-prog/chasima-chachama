/* 🤖 בוט הסולם – עונה על שאלות על כל הנתונים. עובד בנגן, בלי בינה מלאכותית חיצונית (גם בלי אינטרנט, חוץ מזמן מסך/משחקים) */
(function(){
const dkOf = d => dk(d), today = () => dk(new Date());
const daysBack = n => { const a = []; for(let i = 0; i < n; i++) a.push(dk(new Date(Date.now() - i*864e5))); return a; };
const nf = n => Math.round(n).toLocaleString("he-IL");
const shek = p => (p / Math.max(1, +D.set.rate || 100));
const sh = p => shek(p).toLocaleString("he-IL", {maximumFractionDigits: 2}) + " ₪";
const minTxt = m => { m = Math.round(m); return m < 60 ? `${m} דקות` : `${Math.floor(m/60)} שעות${m%60 ? ` ו-${m%60} דקות` : ""}`; };
const LIMUD = () => items().filter(it => it.t === "min");
function studyMin(keys, id){ let s = 0; for(const k of keys){ const v = (D.days[k]||{}).v||{}; for(const it of LIMUD()) if(!id || it.id === id) s += +v[it.id]||0; } return s; }
function activeDays(keys){ return keys.filter(k => D.days[k] && calc(k).total > 0); }
function avg(keys){ const a = activeDays(keys); return a.length ? a.reduce((s,k)=>s+calc(k).total,0)/a.length : 0; }
function topStreak(){ let s = 0; for(const k of daysBack(400)){ if(k === today() && !calc(k).top) continue; if(calc(k).top) s++; else break; } return s; }
function perfectDays(keys){ return keys.filter(k => { try{ return wheelState(k).ok; }catch(e){ return false; } }).length; }
const strip = s => s.replace(/[?!.,״"׳']/g, " ").replace(/\s+/g, " ").trim();
const has = (q, ...w) => w.some(x => q.includes(x));
function period(q){
  if(has(q, "אתמול")) return {keys: [dk(new Date(Date.now()-864e5))], name: "אתמול"};
  if(has(q, "שבוע")) return {keys: daysBack(7), name: "בשבוע האחרון"};
  if(has(q, "חודש")) return {keys: daysBack(30), name: "בחודש האחרון"};
  if(has(q, "תמיד", "סך הכל", "סה\"כ", "מאז", "כל הזמן")) return {keys: Object.keys(D.days), name: "מאז שהתחלת"};
  return {keys: [today()], name: "היום"};
}
async function remoteSt(){ try{ return await fbD("GET", "st") || {}; }catch(e){ return null; } }
async function remoteAct(){ try{ return await fbD("GET", "act/" + today()) || {}; }catch(e){ return null; } }

const RULES = [
  // 📖 ספר מסוים (לפני הלימוד הכללי)
  {k: ["מוהר", "הלכות", "ליקוטי תפילות", "חומש", "פרשה", "גמרא", "משניות", "תהילים", "התבודדות"], f: q => {
    const map = {lm:["מוהר"], lh:["הלכות"], lt:["ליקוטי תפילות"], chumash:["חומש","פרשה"], gmara:["גמרא","משניות"], tehilim:["תהילים"], hitbo:["התבודדות"]};
    const id = Object.keys(map).find(k => map[k].some(w => q.includes(w))); const it = id && LIMUD().find(x => x.id === id);
    if(!it) return null;
    if(has(q, "היום","שבוע","חודש","אתמול")){ const p = period(q); return `📖 ${esc(it.n)} – ${p.name}: <b>${minTxt(studyMin(p.keys, it.id))}</b>.`; }
    return `📖 ${esc(it.n)}: היום <b>${minTxt(studyMin([today()], it.id))}</b>, בשבוע <b>${minTxt(studyMin(daysBack(7), it.id))}</b>, בחודש <b>${minTxt(studyMin(daysBack(30), it.id))}</b>.`; }},
  // ⭐ נקודות בתקופה (לפני היתרה)
  {k: ["צברתי", "נקודות היום", "נקודות השבוע", "נקודות החודש", "נקודות אתמול", "כמה עשיתי"], f: q => RULES_PERIOD(q)},
  // ⭐ נקודות וקופה
  {k: ["כמה נקודות יש לי", "קופה", "יתרה", "כמה כסף", "שווה בשקלים", "כמה שקל"], f: q => {
    const b = balance();
    return `💰 בקופה שלך יש <b>${nf(b)} נקודות</b> – שזה בערך <b>${sh(b)}</b>.<br>(כל ${D.set.rate||100} נקודות = ₪1)`; }},
  {k: ["ניקוד"], f: q => RULES_PERIOD(q)},
];
function RULES_PERIOD(q){ {
    const p = period(q); const tot = p.keys.reduce((s,k)=>s+calc(k).total,0);
    if(p.keys.length === 1){ const c = calc(p.keys[0]);
      return `⭐ ${p.name} צברת <b>${nf(c.total)} נקודות</b> (${c.pct}% מהיעד, שלב ${c.step} מתוך 10)${c.top ? " – <b>הגעת לפסגה! 🏆</b>" : ` – חסרות עוד <b>${nf(Math.max(0, c.target - c.raw))}</b> לפסגה`}.`; }
    return `⭐ ${p.name} צברת <b>${nf(tot)} נקודות</b> (≈ ${sh(tot)}).`; } }
RULES.push(
  {k: ["ממוצע", "בממוצע"], f: q => {
    const a7 = avg(daysBack(7)), a30 = avg(daysBack(30));
    return `📊 הממוצע שלך: <b>${nf(a7)}</b> נקודות ליום בשבוע האחרון, ו-<b>${nf(a30)}</b> בחודש האחרון.<br>${a7 >= a30 ? "📈 השבוע אתה מעל הממוצע – כל הכבוד!" : "💪 השבוע קצת מתחת – אפשר להשלים!"}`; }},
  {k: ["הכי טוב", "שיא", "יום הכי"], f: q => {
    let best = null; for(const k in D.days){ const c = calc(k); if(!best || c.total > best.t) best = {k, t: c.total}; }
    return best ? `🏅 השיא שלך: <b>${nf(best.t)} נקודות</b> ביום ${GDAY[fromDk(best.k).getDay()]} ${heb(fromDk(best.k)).s}.` : "עוד אין ימים 🙂"; }},
  {k: ["פסגה", "פסגות", "ראש הסולם", "רצף"], f: q => {
    const m = daysBack(30).filter(k => calc(k).top).length, s = topStreak();
    return `🏆 בחודש האחרון הגעת לפסגה <b>${m} פעמים</b>.<br>🔥 רצף הפסגות שלך עכשיו: <b>${s} ימים</b>${s >= 3 ? " – מדהים!" : ""}.`; }},
  // 📖 לימוד
  {k: ["למדתי", "לימוד", "כמה זמן למדתי", "דקות לימוד", "שעות לימוד"], f: q => {
    const p = period(q), tot = studyMin(p.keys);
    const per = LIMUD().map(it => [it, studyMin(p.keys, it.id)]).filter(x => x[1] > 0).sort((a,b)=>b[1]-a[1]);
    return `📖 ${p.name} למדת <b>${minTxt(tot)}</b>${tot ? ` – ששווים ${nf(per.reduce((s,[it,m])=>s+m*(+it.p||0),0))} נקודות` : ""}.` +
      (per.length ? "<br>" + per.map(([it,m]) => `• ${esc(it.n)}: ${minTxt(m)}`).join("<br>") : "<br>יאללה, אפילו 5 דקות זה התחלה! 💪"); }},
  // 🙏 תפילות
  {k: ["תפילות", "התפללתי", "שחרית", "מנחה", "ערבית", "כוונה"], f: q => {
    const ks = daysBack(7), pr = ["shacharit","mincha","arvit"]; let n = 0, kav = 0, talk = 0;
    for(const k of ks){ const v = (D.days[k]||{}).v||{}; for(const id of pr){ if(+v[id] > 0) n++; if(+v[id] === 2) kav++; } for(const id of ["talk_s","talk_m","talk_a"]) if(v[id]) talk++; }
    const t = (D.days[today()]||{}).v||{};
    return `🙏 היום: ${pr.map((id,i) => `${["שחרית","מנחה","ערבית"][i]} ${+t[id]===2 ? "🔥" : +t[id]>0 ? "✅" : "⬜"}`).join(" · ")}<br>בשבוע האחרון: <b>${n}</b> תפילות מתוך 21, מתוכן <b>${kav}</b> בכוונה 🔥${talk ? `, ודיברת באמצע ${talk} פעמים` : " – ובלי לדבר באמצע! 👏"}.`; }},
  // ✅ מה נשאר
  {k: ["מה נשאר", "מה חסר", "מה עוד", "מה לא עשיתי", "גלגל", "יום מושלם"], f: q => {
    const w = wheelState(today());
    if(w.spun) return `🎡 כבר סובבת היום וזכית ב: ${w.spun.e||""} <b>${esc(w.spun.l)}</b>!`;
    if(w.ok) return "🎡 <b>יום מושלם!</b> גלגל המזל פתוח – לך לסובב! 🎉";
    return `📋 כדי לפתוח את גלגל המזל חסרים עוד <b>${w.miss.length}</b>:<br>` + w.miss.slice(0,12).map(it => `• ${esc(it.n.split(" – ")[0])}`).join("<br>") + (w.bad.length ? "<br>⚠️ היום כבר סומן דיבור בתפילה/עצבים, אז הגלגל לא ייפתח היום – אבל הנקודות עדיין נספרות!" : ""); }},
  // 🎯 אתגרים
  {k: ["אתגר", "בונוס"], f: q => {
    const cs = chalsFor(new Date()), done = (D.days[today()]||{}).ch||{};
    if(!cs.length) return "🕯️ היום אין אתגרים (שבת/חג).";
    return "🎯 האתגרים של היום:<br>" + cs.map(c => `• ${done[c.id] !== undefined ? "✅" : c.at > nowHM() ? `🔒 (${c.at})` : "⬜"} ${esc(c.t)} – ${c.p} נק׳`).join("<br>"); }},
  // 🎁 פרסים
  {k: ["פרס", "פרסים", "לקנות", "לפדות", "מה אפשר"], f: q => {
    const b = balance(), ps = (D.set.prizes||[]).slice().sort((a,b)=>a.cost-b.cost);
    if(!ps.length) return "🎁 אבא עוד לא הוסיף פרסים.";
    const can = ps.filter(p => p.cost <= b), next = ps.find(p => p.cost > b);
    return `🎁 יש לך ${nf(b)} נקודות.<br>${can.length ? "אפשר כבר לקבל: " + can.map(p => `${p.e} ${esc(p.n)}`).join(", ") : "עוד אין פרס שמספיק לו"}${next ? `<br>➡️ הפרס הבא: ${next.e} ${esc(next.n)} – חסרות עוד <b>${nf(next.cost - b)}</b> נקודות` : ""}`; }},
  {k: ["בקשה", "אישר", "מחכה לאבא"], f: q => {
    const w = Object.values(D.kupa).filter(x => x.k === "redeem" && x.st === "wait");
    return w.length ? "⏳ מחכים לאבא: " + w.map(x => `${x.e||"🎁"} ${esc(x.n)}`).join(", ") : "✅ אין בקשות שמחכות."; }},
  // 📚 ברסלב PRO
  {k: ["ברסלב", "יעד", "יעדים"], f: q => {
    const g = ((D.bp||{}).goals)||[];
    return g.length ? "📚 היעדים שלך בברסלב PRO:<br>" + g.map(x => `• ${x.done ? "✅" : "⏳"} ${esc(x.lbl)}${x.tot ? ` – ${Math.round((x.pos||0)/x.tot*100)}%` : ""}`).join("<br>") : "📚 עוד אין יעדים בברסלב PRO – בוא נתכנן אחד עם אבא!"; }},
  // 🎮 משחקים וזמן מסך (מהשרת)
  {k: ["שיחקתי", "משחק", "משחקים"], f: async q => {
    const st = await remoteSt(); if(!st) return "📴 צריך אינטרנט כדי לבדוק זמן משחקים.";
    const c = await fbD("GET", "cfg/gameMin").catch(()=>null), used = st.day === today() ? (+st.gameUsed||0) : 0;
    return `🎮 היום שיחקת <b>${minTxt(used)}</b>` + (c == null ? " (בלי הגבלה)." : c === 0 ? ". היום אין משחקים." : ` מתוך ${minTxt(c)} – נשארו <b>${minTxt(Math.max(0, c - used))}</b>.`); }},
  {k: ["זמן מסך", "כמה זמן הייתי", "בנגן", "אפליקציה הכי"], f: async q => {
    const st = await remoteSt(); if(!st) return "📴 צריך אינטרנט כדי לבדוק זמן מסך.";
    const act = await remoteAct() || {}, tot = {};
    for(const a of Object.values(act)) if(a && a.s) tot[a.n] = (tot[a.n]||0) + (a.e - a.s);
    const top = Object.entries(tot).sort((a,b)=>b[1]-a[1]).slice(0,4);
    return `📱 היום השתמשת בנגן <b>${minTxt(st.day === today() ? (+st.used||0) : 0)}</b>.` + (top.length ? "<br>הכי הרבה: " + top.map(([n,ms]) => `${esc(n)} (${minTxt(ms/60000)})`).join(", ") : ""); }},
  // 🪙 הדרגה
  {k: ["דרגה", "שער", "לשקל", "90", "80", "70", "60"], f: q => {
    const L = lvlInfo();
    return `🪙 הדרגה שלך: <b>${L.r} נקודות = ₪1</b> על לימוד בספרי רבנו ותפילה בכוונה ⏰ בזמן.<br>` +
      (L.done ? "🎉 התוכנית הסתיימה – הדרגה שלך נשארת!" : `📊 הממוצע השבוע: <b>${L.avg}%</b> ${L.avg >= 80 ? "– בדרך לדרגה הבאה! 🚀" : "– צריך 80% לדרגה הבאה"}<br>🕯️ עוד ${L.daysLeft} ימים להילולה של רבי נתן`) +
      `<br>💎 הדרגה כבר הוסיפה לך <b>+${nf(L.total)}</b> נקודות.`; }},
  // 💌 אבא
  {k: ["הודעה מאבא", "אבא כתב", "מה אבא"], f: q => {
    const m = Object.values(D.msg||{}).sort((a,b)=>(b.t||0)-(a.t||0))[0];
    return m ? `💌 ההודעה האחרונה מאבא: "${esc(m.txt)}"` : "💌 עוד אין הודעות מאבא."; }}
);
function help(){
  return `🤖 שלום ${esc(FIRST)}! אני הבוט של הסולם. אפשר לשאול אותי למשל:<br>` +
    ["כמה נקודות יש לי?","כמה צברתי היום?","מה הממוצע שלי?","כמה למדתי השבוע?","מה נשאר לי היום?","איך התפילות שלי?","כמה שיחקתי היום?","מה הפרס הבא?","מה האתגרים היום?","מה השיא שלי?"].map(x => `<span class="chip" onclick="botAsk('${x}')">${x}</span>`).join(" ");
}
async function answer(raw){
  const q = strip(raw);
  if(!q || has(q, "עזרה", "מה אתה יודע", "שלום", "היי")) return help();
  // הכי ספציפי קודם: ספר לימוד בשם
  for(const r of RULES){ if(r.k.some(k => q.includes(k))){ const a = await r.f(q); if(a) return a; } }
  return "🤔 לא הבנתי… נסה לשאול אחרת, או בחר שאלה:<br>" + help();
}
window.botAsk = async function(t){
  const box = $("botList"); if(!box) return;
  t = (t || $("botIn").value || "").trim(); if(!t) return; $("botIn").value = "";
  box.insertAdjacentHTML("beforeend", `<div class="bm me">${esc(t)}</div>`);
  const id = "b" + Date.now(); box.insertAdjacentHTML("beforeend", `<div class="bm bot" id="${id}">…</div>`);
  scrollTo(0, document.body.scrollHeight);
  let a; try{ a = await answer(t); }catch(e){ a = "😅 משהו השתבש, נסה שוב"; }
  $(id).innerHTML = a; scrollTo(0, document.body.scrollHeight);
};
window.renderBot = function(){
  if(!$("botList").innerHTML) $("botList").innerHTML = `<div class="bm bot">${help()}</div>`;
};
})();
