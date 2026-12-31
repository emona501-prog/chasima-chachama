/* 💬 chatx.js – תוספות וואטסאפ לצ'אט אבא↔נחמן (משותף לנגן ולאתר ההורים)
   הודעה קולית 🎤 · לייקים/לבבות ❤️ · תגובה להודעה ↩️ · תמונות פרופיל · ✓✓ נקרא
   הדף מגדיר לפני השימוש: window.CX = {me:"k"|"p", req(method, rel, body), msgs(), names:{k,p}, av:{k,p},
     cls:"cm"|"msg", mineStart:true|false, rerender(), canDel(k,m), del(k), sendVoice(blob, sec)} */
(function(){
const css = `
.cxmom{background:linear-gradient(135deg,#db2777,#f472b6)!important;color:#fff!important}
.cxmom small{color:rgba(255,255,255,.85)!important}
.cxsib{background:linear-gradient(135deg,#0f766e,#14b8a6)!important;color:#fff!important}
.cxwho{display:block;font-size:12.5px;font-weight:800;margin-bottom:2px;color:#fde68a}.cm.p .cxwho{color:#b45309}
.cxb:has(.vc){min-width:218px!important}.cxw:has(.vc){min-width:260px}
.cxr{display:flex;align-items:flex-end;gap:6px;max-width:88%}
.cxr.st{align-self:flex-start}.cxr.en{align-self:flex-end}
.cxr>.cxb{max-width:none!important;align-self:auto!important;min-width:70px;-webkit-user-select:none;user-select:none;-webkit-touch-callout:none}
.cxr .av{width:34px;height:34px;border-radius:50%;object-fit:cover;flex:none;border:2px solid #ffffff55;background:#0003}
.cxr.gap .av{visibility:hidden;height:4px}
.cxq{display:block;border-inline-start:4px solid #fbbf24;background:#0000002a;border-radius:9px;padding:5px 8px;margin-bottom:5px;font-size:13px;opacity:.95;cursor:pointer;white-space:nowrap;overflow:hidden;text-overflow:ellipsis}
.cxq b{display:block;font-size:12px;color:#fbbf24}
.cxre{display:flex;gap:2px;margin-top:-10px;margin-bottom:2px;position:relative;z-index:1}
.cxr.st .cxre{justify-content:flex-start;padding-inline-start:44px}.cxr.en .cxre{justify-content:flex-end;padding-inline-end:44px}
.cxre span{background:#1f2937;border:1px solid #ffffff33;border-radius:99px;padding:1px 6px;font-size:14px;box-shadow:0 2px 6px #0005}
.cxw{display:flex;flex-direction:column;position:relative}.cxswi{position:absolute;top:50%;left:6px;transform:translateY(-50%) scale(.5);width:36px;height:36px;border-radius:50%;background:#0006;color:#fff;display:flex;align-items:center;justify-content:center;font-size:20px;opacity:0;pointer-events:none}
.cxw{display:flex;flex-direction:column}.cxw.st{align-self:flex-start;max-width:88%}.cxw.en{align-self:flex-end;max-width:88%}
.cxtk{font-size:12px;margin-inline-start:4px;letter-spacing:-3px}.cxb.cxsel{outline:3px solid #f59e0b;outline-offset:2px;filter:brightness(1.15)}.cxl{color:#fde68a;text-decoration:underline;word-break:break-all}.cxtk.rd{color:#22c55e;font-weight:bold}
.vc{display:flex;align-items:center;gap:8px;min-width:190px;padding:2px 0}
.vc button{width:38px;height:38px;border-radius:50%;border:0;padding:0;font-size:16px;flex:none;background:#22c55e;color:#fff}
.vc .vb{flex:1;height:6px;border-radius:9px;background:#00000033;overflow:hidden}.vc .vb i{display:block;height:100%;width:0;background:#fbbf24;transition:width .2s linear}
.vc span{font-size:12px;opacity:.8;min-width:32px}
.cxm{position:fixed;inset:0;background:#0008;z-index:60;display:flex;align-items:flex-end;justify-content:center}
.cxm .sh{background:#1e1b4b;border-radius:20px 20px 0 0;padding:14px 12px calc(16px + env(safe-area-inset-bottom));width:100%;max-width:520px;box-shadow:0 -6px 24px #0008}
.cxm .em{display:flex;justify-content:space-around;margin-bottom:12px}
.cxm .em button{font-size:30px;background:#ffffff14;border:0;border-radius:50%;width:52px;height:52px;padding:0}
.cxm .em button.on{background:#fbbf2466;outline:2px solid #fbbf24}
.cxm .ac{display:flex;gap:8px}.cxm .ac button{flex:1;padding:12px;border-radius:14px;border:0;font-size:15px;font-weight:700;background:#ffffff1a;color:#fff}
.cxm .pv{font-size:13px;opacity:.8;margin-bottom:10px;white-space:nowrap;overflow:hidden;text-overflow:ellipsis;text-align:center}
.cxrb{position:fixed;left:0;right:0;z-index:20;display:flex;align-items:center;gap:8px;padding:7px 12px;background:#2a2470;border-top:1px solid #ffffff22;font-size:13px}
.cxrb .q{flex:1;min-width:0;border-inline-start:4px solid #fbbf24;padding-inline-start:8px;white-space:nowrap;overflow:hidden;text-overflow:ellipsis}.cxrb .q b{color:#fbbf24;display:block;font-size:12px}
.cxrb button{flex:none;width:32px;height:32px;border-radius:50%;border:0;background:#ffffff22;color:#fff;padding:0}
.cxrec{position:fixed;left:0;right:0;z-index:21;display:flex;align-items:center;gap:10px;padding:8px 12px;background:#3b0d2e;border-top:1px solid #ffffff22}
.cxrec .dot{width:12px;height:12px;border-radius:50%;background:#ef4444;animation:cxp 1s infinite}
@keyframes cxp{50%{opacity:.25}}
.cxrec .tm{flex:1;font-weight:800;font-size:17px}
.cxrec button{flex:none;border:0;border-radius:99px;padding:10px 14px;font-size:16px;font-weight:800;color:#fff}
.cxrec .x{background:#ffffff22}.cxrec .s{background:#22c55e}
.cxfl{animation:cxfl 1.4s}@keyframes cxfl{0%,100%{filter:none}30%,70%{filter:brightness(1.5) drop-shadow(0 0 6px #fbbf24)}}
.cxmic{font-size:20px!important}
.pttb{background:#f59e0b!important;color:#241a00!important;touch-action:none;-webkit-user-select:none;user-select:none}.pttb svg{width:22px;height:22px;vertical-align:middle}
.pttb.pttOn{background:#ef4444!important;transform:scale(1.15);box-shadow:0 0 0 6px #ef444455}
.pttb.muted{background:#6b7280!important;opacity:.8}
.cxonce{display:block;width:100%;background:#0f172a99;border:1px dashed #a5b4fc;color:#e0e7ff;border-radius:12px;padding:10px;margin:2px 0 4px;font-size:15px;text-align:center}.cxonce.go{cursor:pointer;background:#4f46e5;border:0;color:#fff}.cxonce.done{opacity:.7}
.cxpl{position:fixed;top:10px;left:50%;transform:translateX(-50%);z-index:9999;display:flex;align-items:center;gap:10px;background:#1e293b;color:#fff;border:2px solid #f59e0b;border-radius:30px;padding:6px 8px 6px 14px;box-shadow:0 6px 20px #0008;font-size:15px;direction:rtl}.cxpl button{background:#ef4444;color:#fff;border:0;border-radius:20px;padding:8px 14px;font-size:15px;font-weight:bold}
.cxptt{display:flex;align-items:center;gap:6px;font-size:13px;margin-bottom:4px;color:#f59e0b}
.vc.pt button{background:#f59e0b;color:#241a00}.vc.pt .vb i{background:#fff}
`;
const st = document.createElement("style"); st.textContent = css; document.head.appendChild(st);

const EM = ["❤️","👍","😂","😮","🙏","🔥"];
const PTT_SVG = sz => `<svg viewBox="0 0 24 24" style="width:${sz}px;height:${sz}px;vertical-align:middle;flex:none" fill="currentColor"><rect x="5.5" y="6.3" width="13" height="15.7" rx="3"/><rect x="8.7" y="1.8" width="2" height="5.8" rx="1"/><circle cx="9.7" cy="2.4" r="1.4"/><rect x="16.6" y="3.3" width="2" height="4.8" rx="1"/><rect x="7.6" y="8.4" width="9" height="5" rx="1.2" fill="rgba(0,0,0,.45)"/><circle cx="9.6" cy="17.6" r="1.15" fill="rgba(0,0,0,.4)"/><circle cx="14.4" cy="17.6" r="1.15" fill="rgba(0,0,0,.4)"/></svg>`;
const esc = s => String(s == null ? "" : s).replace(/[&<>"']/g, c => ({"&":"&amp;","<":"&lt;",">":"&gt;","'":"&#39;",'"':"&quot;"}[c]));
const C = () => window.CX;
const fmt = s => { s = Math.max(0, Math.round(s||0)); return Math.floor(s/60) + ":" + String(s%60).padStart(2,"0"); };
window.cxFmt = fmt;
// 👨‍👦‍👦 בקבוצה: הודעה של אח/אחות (from:"s") מגיעה עם השם והתמונה שלו
const nameOf = m => m.sn || C().names[m.from] || "";
const avOf = m => m.from === "s" ? (m.sa === "daniel" ? "img/av_daniel.png" : "img/av_kid.png") : C().av[m.from];

function snippet(m){
  if(!m) return "";
  if(m.once) return "👁️ צפייה אחת";
  if(m.ptt) return "📻 מכשיר קשר " + fmt(m.d);
  if(m.f && m.f.v) return "🎤 הודעה קולית " + fmt(m.f.d);
  if(m.f){ const t = m.f.m||""; return (t.startsWith("image/") ? "📷 תמונה" : t.startsWith("audio/") ? "🎵 " + m.f.n : t.startsWith("video/") ? "🎬 סרטון" : "📎 " + m.f.n) + (m.txt ? " · " + m.txt : ""); }
  return m.txt || "";
}

/* ---------- בועה ---------- */
// 🔗 קישורים בהודעות – לחיצים. קישור שאבא שלח נפתח בנגן ישר ומאושר אוטומטית.
const CX_URL = /((?:https?:\/\/|www\.)[^\s<>"']+[^\s<>"'.,;:!?)\]])/gi;
window.cxLink = function(txt, from){
  return esc(txt).replace(CX_URL, u => { const href = u.replace(/&amp;/g, "&"); const full = /^https?:/i.test(href) ? href : "https://" + href;
    return `<a class="cxl" href="#" data-u="${esc(full)}" data-f="${esc(from||"")}" onclick="return cxOpen(event,this)">${u}</a>`; });
};
window.cxOpen = function(ev, a){
  ev.preventDefault(); ev.stopPropagation();
  const u = a.dataset.u, f = a.dataset.f;
  try{
    if(window.Sulam && Sulam.openLink){ if(f === "p") Sulam.openLink(u); else { try{ navigator.clipboard.writeText(u); }catch(_){} } return false; }
    location.href = u;   // אצל אבא – נפתח בדפדפן / באפליקציה המתאימה
  }catch(e){}
  return false;
};
window.cxRow = function(k, m, prevFrom, seenKey, dlvKey){
  const c = C(), mine = m.from === c.me, side = (mine === c.mineStart) ? "st" : "en";
  const t = m.t ? new Date(m.t).toLocaleTimeString("he-IL",{hour:"2-digit",minute:"2-digit"}) : "";
  const d = m.t ? new Date(m.t).toLocaleDateString("he-IL",{day:"numeric",month:"numeric"}) : "";
  let q = "";
  if(m.re && m.re.k === "req") q = `<span class="cxq" style="border-color:#f59e0b"><b>📩 תגובה לבקשה</b>${esc(m.re.s)}</span>`;   // אבא עונה על בקשת אפליקציה/משחק
  else if(m.re){ q = `<span class="cxq" onclick="event.stopPropagation();cxJump('${esc(m.re.k)}')"><b>${esc(m.re.n||c.names[m.re.from]||"")}</b>${esc(m.re.s)}</span>`; }
  let body = "";
  if(m.ptt) body = `<div class="cxptt">${PTT_SVG(18)} <b>מכשיר קשר</b></div><div class="vc pt" id="vc_ptt${esc(m.ptt)}"><button onclick="event.stopPropagation();cxPlay('${esc(m.ptt)}', true)">▶️</button><div class="vb"><i></i></div><span>${fmt(m.d)}</span></div>`;
  else if(m.f && m.f.v) body = `<div class="vc" id="vc_${esc(m.f.k)}"><button onclick="event.stopPropagation();cxPlay('${esc(m.f.k)}')">▶️</button><div class="vb"><i></i></div><span>${fmt(m.f.d)}</span></div>`;
  else if(m.f) body = fileHtml(m.f);
  if(m.once){                                       // 👁️ לצפייה אחת – אחרי הפתיחה נמחק
    const fm = (m.f && m.f.m) || "", kind = !m.f ? "💬 הודעה" : m.f.v ? "🎤 הודעה קולית" : fm.startsWith("image/") ? "📷 תמונה" : fm.startsWith("video/") ? "🎥 סרטון" : "📎 קובץ";
    body = m.opened ? `<div class="cxonce done">👁️ ${kind} לצפייה אחת · נפתחה ✓</div>`
      : mine ? `<div class="cxonce">👁️ ${kind} לצפייה אחת · עוד לא נפתחה</div>`
      : `<button class="cxonce go" onclick="event.stopPropagation();cxOnce('${esc(k)}')">👁️ ${kind} לצפייה אחת<br><b>לחץ לפתיחה</b></button>`;
  }
  // ✓ נשלח (המכשיר השני לא מחובר) · ✓✓ אפור – הגיע למכשיר · ✓✓ ירוק – נקרא
  const rd = seenKey && seenKey >= k, dl = rd || (dlvKey && dlvKey >= k);
  const tick = mine && !String(k).startsWith("zzlocal") ? `<span class="cxtk ${rd ? "rd" : ""}">${dl ? "✓✓" : "✓"}</span>` : (mine ? `<span class="cxtk">🕓</span>` : "");
  const del = mine && c.canDel && c.canDel(k, m) ? ` <button class="mdel" onclick="event.stopPropagation();cxDel('${k}')">🗑️</button>` : "";
  const canEd = mine && m.txt && !m.ptt && !m.once && c.canEdit && c.canEdit(k, m);
  const edb = canEd ? ` <button class="mdel" onclick="event.stopPropagation();cxEdit('${k}')" title="עריכה">✏️</button>` : "";
  const edl = (m.ed ? ` · <i style="opacity:.75">נערך</i>` : "") + (m.q ? ` · <span title="נשלח בשקט">🌙</span>` : "");
  const bub = `<div class="${c.cls} ${m.from==="p"?"p":m.from==="m"?"p cxmom":m.from==="s"?"k cxsib":"k"} cxb" data-k="${esc(k)}">${m.g && !mine ? `<b class="cxwho">${esc(nameOf(m))}</b>` : ""}${q}${body}${m.txt && !m.once ? cxLink(m.txt, m.from) : ""}<small>${m.g && c.tagG ? "👨‍👦‍👦 בקבוצה · " : ""}${esc(nameOf(m))} · ${d} ${t}${edl}${tick}${edb}${del}</small></div>`;
  const av = `<img class="av" src="${avOf(m)}" alt="">`;
  const row = `<div class="cxr ${side} ${prevFrom === m.from ? "gap" : ""}" id="cx_${esc(k)}">${side === "st" ? av + bub : bub + av}</div>`;
  const r = m.r || {}, rs = Object.keys(r).filter(x => r[x]);
  const reacts = rs.length ? `<div class="cxre" onclick="cxMenu('${esc(k)}')">${rs.map(x => `<span title="${esc(c.names[x]||"")}">${esc(r[x])}</span>`).join("")}</div>` : "";
  return `<div class="cxw ${side}">${row}${reacts}</div>`;
};

/* ---------- לחיצה ארוכה / כפולה ---------- */
let pt = null, lastTap = {k:"", t:0}, moved = false;
document.addEventListener("pointerdown", e => {
  const b = e.target.closest && e.target.closest(".cxb"); if(!b || e.target.closest("button,img.th,audio,video,.cxq")) return;
  moved = false; const k = b.dataset.k, x0 = e.clientX, y0 = e.clientY;
  clearTimeout(pt); pt = setTimeout(() => { if(!moved){ try{ navigator.vibrate && navigator.vibrate(25); }catch(_){} cxMenu(k); } }, 450);
  const mv = ev => { if(Math.abs(ev.clientX-x0) + Math.abs(ev.clientY-y0) > 12){ moved = true; clearTimeout(pt); } };
  document.addEventListener("pointermove", mv, {passive:true});
  document.addEventListener("pointerup", function up(){ clearTimeout(pt); document.removeEventListener("pointermove", mv); document.removeEventListener("pointerup", up); }, {once:true});
}, {passive:true});
document.addEventListener("click", e => {
  const b = e.target.closest && e.target.closest(".cxb"); if(!b || e.target.closest("button,img.th,audio,video,.cxq")) return;
  const k = b.dataset.k, now = Date.now();
  if(lastTap.k === k && now - lastTap.t < 330){ lastTap = {k:"", t:0}; cxReact(k, "❤️", true); }
  else lastTap = {k, t: now};
});
document.addEventListener("contextmenu", e => { if(e.target.closest && e.target.closest(".cxb")) e.preventDefault(); });

/* ---------- ↔️ גרירה של הודעה הצידה = תגובה עליה (כמו בוואטסאפ) ---------- */
let SW = null;
document.addEventListener("touchstart", e => {
  const b = e.target.closest && e.target.closest(".cxb");
  if(!b || e.touches.length !== 1 || e.target.closest("button,.vc,audio,video,img.th,.cxq")) return;
  const t = e.touches[0];
  SW = {b, k: b.dataset.k, x: t.clientX, y: t.clientY, dir: 0, d: 0, hit: false, row: b.closest(".cxr"), w: b.closest(".cxw"), ic: null};
}, {passive: true});
document.addEventListener("touchmove", e => {
  if(!SW) return;
  const t = e.touches[0], dx = t.clientX - SW.x, dy = t.clientY - SW.y;
  if(!SW.dir){
    if(Math.abs(dx) > 10 && Math.abs(dx) > Math.abs(dy) * 1.4) SW.dir = 1;
    else if(Math.abs(dy) > 10){ SW = null; return; }
    else return;
    clearTimeout(pt); moved = true;                      // לא לפתוח תפריט לחיצה ארוכה
    SW.ic = document.createElement("div"); SW.ic.className = "cxswi"; SW.ic.textContent = "↩️";
    if(dx < 0){ SW.ic.style.left = "auto"; SW.ic.style.right = "6px"; }
    SW.w.appendChild(SW.ic);
  }
  e.preventDefault();
  const d = Math.max(-95, Math.min(95, dx)); SW.d = d;
  SW.row.style.transition = "none"; SW.row.style.transform = `translateX(${d}px)`;
  const p = Math.min(1, Math.abs(d) / 65);
  SW.ic.style.opacity = p; SW.ic.style.transform = `translateY(-50%) scale(${.5 + p * .5})`;
  if(Math.abs(d) >= 65 && !SW.hit){ SW.hit = true; try{ navigator.vibrate && navigator.vibrate(18); }catch(_){} }
  if(Math.abs(d) < 65) SW.hit = false;
}, {passive: false});
function swEnd(){
  if(!SW) return;
  const s = SW; SW = null;
  if(!s.dir) return;
  s.row.style.transition = "transform .2s"; s.row.style.transform = "";
  if(s.ic) s.ic.remove();
  if(s.hit) cxReply(s.k);
}
document.addEventListener("touchend", swEnd); document.addEventListener("touchcancel", swEnd);

/* ☑️ בחירה מרובה – מחיקה אצלי בלבד (אצל הצד השני ההודעות נשארות) */
let SEL = null, selT = null;
const hideKey = () => "cxHide_" + (C().me || "");
function hideSet(){ try{ return new Set(JSON.parse(localStorage.getItem(hideKey()) || "[]")); }catch(_){ return new Set(); } }
window.cxHidden = k => hideSet().has(k);
function selBar(){
  let b = document.getElementById("cxSelBar");
  if(!SEL){ if(b) b.remove(); document.querySelectorAll(".cxb.cxsel").forEach(e => e.classList.remove("cxsel")); return; }
  if(!b){ b = document.createElement("div"); b.id = "cxSelBar"; b.style.cssText = "position:fixed;top:0;left:0;right:0;z-index:300;display:flex;gap:8px;align-items:center;padding:10px 12px;background:#1e293b;border-bottom:2px solid #f59e0b;direction:rtl";
    b.innerHTML = `<b id="cxSelN" style="flex:1;color:#fff"></b><button id="cxSelAll" style="padding:8px 10px">בחר הכל</button><button id="cxSelDel" style="padding:8px 12px;background:#dc2626;color:#fff">🗑️ מחק אצלי</button><button id="cxSelX" style="padding:8px 12px">✕</button>`;
    document.body.appendChild(b);
    b.querySelector("#cxSelX").onclick = () => { SEL = null; selBar(); };
    b.querySelector("#cxSelAll").onclick = () => { document.querySelectorAll(".cxb[data-k]").forEach(e => SEL.add(e.dataset.k)); selBar(); };
    b.querySelector("#cxSelDel").onclick = () => {
      if(!SEL.size) return;
      if(!confirm(`למחוק ${SEL.size} הודעות? (רק אצלך)`)) return;
      const h = hideSet(); SEL.forEach(k => h.add(k));
      try{ localStorage.setItem(hideKey(), JSON.stringify([...h].slice(-3000))); }catch(_){}
      SEL = null; selBar(); C().rerender && C().rerender(true);
    };
  }
  b.querySelector("#cxSelN").textContent = `☑️ נבחרו ${SEL.size}`;
  document.querySelectorAll(".cxb[data-k]").forEach(e => e.classList.toggle("cxsel", SEL.has(e.dataset.k)));
}
window.cxSelStart = function(k){ SEL = new Set(k ? [k] : []); selBar(); clearInterval(selT); selT = setInterval(() => { if(!SEL){ clearInterval(selT); return; } selBar(); }, 500); };
document.addEventListener("click", e => {
  if(!SEL) return;
  const b = e.target.closest && e.target.closest(".cxb[data-k]"); if(!b) return;
  e.preventDefault(); e.stopPropagation();
  const k = b.dataset.k; SEL.has(k) ? SEL.delete(k) : SEL.add(k); selBar();
}, true);
window.cxMenu = function(k){
  if(SEL) return;
  const c = C(), m = (c.msgs()||{})[k]; if(!m || String(k).startsWith("zzlocal")) return;
  const my = (m.r||{})[c.me] || "";
  const d = document.createElement("div"); d.className = "cxm";
  d.innerHTML = `<div class="sh"><div class="pv">${esc(snippet(m)).slice(0,80)}</div>
    <div class="em">${EM.map(e => `<button class="${e===my?"on":""}" data-e="${e}">${e}</button>`).join("")}</div>
    <div class="ac"><button data-a="sel">☑️ בחירה</button><button data-a="re">↩️ השב</button>${m.txt && !m.once ? `<button data-a="cp">📋 העתק</button>` : ""}${m.from === c.me && m.txt && c.canEdit && c.canEdit(k,m) ? `<button data-a="ed">✏️ ערוך</button>` : ""}${m.from === c.me && c.canDel && c.canDel(k,m) ? `<button data-a="del">🗑️ מחק</button>` : ""}</div></div>`;
  d.onclick = e => {
    if(e.target === d) return d.remove();
    const em = e.target.closest("[data-e]"), a = e.target.closest("[data-a]");
    if(em){ d.remove(); cxReact(k, em.dataset.e); }
    if(a){ d.remove(); if(a.dataset.a === "re") cxReply(k); if(a.dataset.a === "cp") { try{ navigator.clipboard.writeText(m.txt); }catch(_){} } if(a.dataset.a === "del") cxDel(k); if(a.dataset.a === "ed") cxEdit(k); if(a.dataset.a === "sel") cxSelStart(k); }
  };
  document.body.appendChild(d);
};
window.cxDel = k => C().del && C().del(k);

/* ---------- 👁️ פתיחת הודעה לצפייה אחת (בלי צילום מסך) – בסגירה נמחקת ---------- */
window.cxOnce = async function(k){
  const c = C(), m = (c.msgs()||{})[k]; if(!m || !m.once || m.opened) return;
  const B = window.Sulam || window.ChasimaApp; const sec = on => { try{ B && B.secure && B.secure(on); }catch(_){} };
  const d = document.createElement("div");
  d.style.cssText = "position:fixed;inset:0;background:#000;z-index:9999;display:flex;flex-direction:column;align-items:center;justify-content:center;padding:14px;direction:rtl;color:#fff";
  d.innerHTML = `<div style="position:absolute;top:12px;right:14px;left:14px;display:flex;align-items:center;gap:8px"><span style="flex:1;opacity:.8">👁️ צפייה אחת – אחרי הסגירה זה נמחק</span><button id="cxOx" style="background:#ef4444;color:#fff;border:0;border-radius:20px;padding:10px 18px;font-size:16px;font-weight:bold">✕ סגור</button></div><div id="cxOb" style="max-width:100%;max-height:82vh;overflow:auto;text-align:center">⏳ טוען…</div>`;
  document.body.appendChild(d); sec(true);
  const box = d.querySelector("#cxOb");
  let url = "";
  try{
    let h = m.txt ? `<div style="font-size:22px;line-height:1.6;white-space:pre-wrap;margin-bottom:10px">${esc(m.txt)}</div>` : "";
    if(m.f){
      const {meta, b64} = await fileGet(m.f.k); url = URL.createObjectURL(b64Blob(b64, meta.m || m.f.m));
      const fm = meta.m || m.f.m || "";
      h += fm.startsWith("image/") ? `<img src="${url}" style="max-width:100%;max-height:72vh;border-radius:12px">`
        : fm.startsWith("video/") ? `<video src="${url}" controls autoplay playsinline style="max-width:100%;max-height:72vh;border-radius:12px"></video>`
        : fm.startsWith("audio/") || m.f.v ? `<audio src="${url}" controls autoplay></audio>`
        : `<div>📎 ${esc(m.f.n||"")}</div>`;
    }
    box.innerHTML = h || "—";
  }catch(e){ box.textContent = "❌ " + (e && e.message || "לא נטען"); }
  d.querySelector("#cxOx").onclick = async () => {
    try{ d.querySelectorAll("video,audio").forEach(x => x.pause()); }catch(_){}
    d.remove(); sec(false); if(url) URL.revokeObjectURL(url);
    m.opened = Date.now(); delete m.txt; c.rerender(true);
    try{
      await c.req("PATCH", `chat/${k}`, {opened: {".sv":"timestamp"}, txt: null});
      if(m.f){ await c.req("DELETE", `fc/${m.f.k}`); await c.req("DELETE", `files/${m.f.k}`); try{ delete FCACHE[m.f.k]; }catch(_){} }
    }catch(_){}
  };
};

/* ---------- ✏️ עריכת הודעה שכתבתי ---------- */
window.cxEdit = function(k){
  const c = C(), m = (c.msgs()||{})[k]; if(!m || m.from !== c.me || String(k).startsWith("zzlocal")) return;
  const d = document.createElement("div"); d.className = "cxm";
  d.innerHTML = `<div class="sh"><div class="pv">✏️ עריכת ההודעה</div>
    <textarea id="cxEdT" rows="4" style="width:100%;box-sizing:border-box;font:inherit;font-size:17px;padding:10px;border-radius:12px;border:1px solid #475569;background:#0f172a;color:#fff;direction:rtl"></textarea>
    <div class="ac"><button data-a="save" style="background:#22c55e;color:#04210f;font-weight:bold">✅ שמור</button><button data-a="no">ביטול</button></div></div>`;
  document.body.appendChild(d);
  const ta = d.querySelector("#cxEdT"); ta.value = m.txt || ""; setTimeout(() => { ta.focus(); ta.setSelectionRange(ta.value.length, ta.value.length); }, 50);
  d.onclick = async e => {
    if(e.target === d) return d.remove();
    const a = e.target.closest("[data-a]"); if(!a) return;
    if(a.dataset.a === "no") return d.remove();
    const nv = ta.value.trim();
    if(!nv) return window.toast && toast("ההודעה ריקה – כדי למחוק לוחצים 🗑️");
    if(nv === m.txt) return d.remove();
    a.disabled = true; a.textContent = "⏳";
    try{
      await c.req("PATCH", `chat/${k}`, {txt: nv, ed: {".sv": "timestamp"}});
      m.txt = nv; m.ed = Date.now(); d.remove(); c.rerender(true);
      window.toast && toast("✏️ ההודעה עודכנה");
    }catch(_){ a.disabled = false; a.textContent = "✅ שמור"; window.toast && toast("❌ אין אינטרנט – לא נשמר"); }
  };
};

/* ---------- לייקים ---------- */
window.cxReact = async function(k, e, onlyAdd){
  const c = C(), all = c.msgs()||{}, m = all[k]; if(!m) return;
  const cur = (m.r||{})[c.me];
  const nv = (cur === e && !onlyAdd) ? null : e;
  if(cur === nv) return;
  m.r = Object.assign({}, m.r); if(nv) m.r[c.me] = nv; else delete m.r[c.me];
  c.rerender(true);
  try{ if(nv) await c.req("PUT", `chat/${k}/r/${c.me}`, nv); else await c.req("DELETE", `chat/${k}/r/${c.me}`); }
  catch(_){ if(window.toast) toast("❌ אין אינטרנט"); }
};

/* ---------- תגובה להודעה ---------- */
let RE = null;
window.cxReply = function(k){
  const c = C(), m = (c.msgs()||{})[k]; if(!m) return;
  RE = {k, from: m.from, n: nameOf(m), s: snippet(m).slice(0, 90)};
  let b = document.getElementById("cxRB");
  if(!b){ b = document.createElement("div"); b.id = "cxRB"; b.className = "cxrb"; document.body.appendChild(b); }
  b.style.bottom = (c.barBottom ? c.barBottom() : 120) + "px";
  b.innerHTML = `<div class="q"><b>↩️ תגובה ל${esc(nameOf(m))}</b>${esc(RE.s)}</div><button onclick="cxNoReply()">✕</button>`;
  try{ const bb = document.querySelector(`#cx_${CSS.escape(k)} .cxb`); if(bb){ bb.classList.remove("cxfl"); void bb.offsetWidth; bb.classList.add("cxfl"); } }catch(_){}
  try{ document.getElementById(c.input).focus(); }catch(_){}
};
window.cxNoReply = () => { RE = null; const b = document.getElementById("cxRB"); if(b) b.remove(); };
window.cxTakeRe = () => { const r = RE; cxNoReply(); return r; };
window.cxJump = function(k){
  const el = document.getElementById("cx_" + k);
  if(!el) return window.toast && toast("ההודעה ישנה מדי");
  el.scrollIntoView({behavior:"smooth", block:"center"});
  const b = el.querySelector(".cxb"); b.classList.remove("cxfl"); void b.offsetWidth; b.classList.add("cxfl");
};

/* ---------- 🔊 נגן אחד לכל ההשמעות (הודעות קוליות + מכשיר קשר) – תמיד אפשר לעצור ---------- */
let AU = null, AUbox = "", AUtotal = 0, AUptt = false;
let LQ = [];                                   // תור שידורים חיים שמגיעים בזמן שמשהו מתנגן
const $id = x => document.getElementById(x);
function boxSet(id, playing, cur, total){
  const el = id && $id(id); if(!el) return;
  el.querySelector("button").textContent = playing ? "⏸️" : "▶️";
  const T = total || 0; el.querySelector(".vb i").style.width = (T && cur ? Math.min(100, cur / T * 100) : 0) + "%";
  el.querySelector("span").textContent = fmt(cur || T);
}
function plBar(on, lbl){
  let bar = $id("cxPl");
  if(!on){ if(bar) bar.remove(); return; }
  if(!bar){ bar = document.createElement("div"); bar.id = "cxPl"; bar.className = "cxpl"; document.body.appendChild(bar); }
  bar.innerHTML = `<span>${lbl || "🔊 מתנגן…"}</span><button onclick="cxStopAll()">⏹ עצור</button>`;
}
function auKill(){
  if(AU){ try{ AU.onended = AU.onerror = AU.ontimeupdate = null; AU.pause(); AU.src = ""; }catch(_){} }
  const id = AUbox; AU = null; AUbox = ""; AUptt = false; boxSet(id, false, 0, AUtotal); AUtotal = 0;
}
// עוצר הכול: מה שמתנגן כאן, התור, וגם השמעה מקומית של האפליקציה
window.cxStopAll = function(){
  LQ = []; auKill(); plBar(false);
  try{ const B = window.ChasimaApp || window.Sulam; if(B && B.pttStop) B.pttStop(); }catch(_){}
  clearTimeout(window._natT);
};
function auStart(blob, id, total, lbl, ptt){
  auKill();
  const a = new Audio(URL.createObjectURL(blob));
  AU = a; AUbox = id || ""; AUtotal = total || 0; AUptt = !!ptt;
  a.ontimeupdate = () => { if(AU !== a) return; const T = isFinite(a.duration) && a.duration > 0 ? a.duration : AUtotal; boxSet(AUbox, !a.paused, a.currentTime, T); };
  const done = () => { if(AU !== a) return; const wasPtt = AUptt; auKill(); if(wasPtt) pttFx(false); if(LQ.length) setTimeout(liveNext, 350); else plBar(false); };
  a.onended = done; a.onerror = done;
  plBar(true, lbl);
  boxSet(AUbox, true, 0, AUtotal);
  return a.play().catch(err => { if(AU === a){ auKill(); plBar(false); } throw err; });
}
window.cxPlay = async function(fk, isPtt){
  const id = "vc_" + (isPtt ? "ptt" : "") + fk, box = $id(id); if(!box) return;
  const btn = box.querySelector("button");
  if(AU && AUbox === id){                       // אותה הודעה → עצירה/המשך
    if(AU.paused){ AU.play(); btn.textContent = "⏸️"; plBar(true, isPtt ? "📻 מכשיר קשר" : "🔊 הודעה קולית"); }
    else { AU.pause(); btn.textContent = "▶️"; plBar(false); }
    return;
  }
  cxStopAll();
  try{
    btn.textContent = "⏳";
    let blob, total;
    if(isPtt){
      const p = await C().req("GET", "ptt/" + fk);
      if(!p || !p.b64){ btn.textContent = "▶️"; return window.toast && toast("השידור הישן נמחק"); }
      blob = b64Blob(p.b64, p.m || "audio/webm"); total = p.d || 0;
      pttFx(true); await new Promise(r => setTimeout(r, 230));
    }else{
      const {meta, b64} = await fileGet(fk);
      blob = b64Blob(b64, meta.m); total = meta.d || 0;
    }
    await auStart(blob, id, total, isPtt ? "📻 מכשיר קשר" : "🔊 הודעה קולית", isPtt);
  }catch(e){ btn.textContent = "▶️"; if(window.toast) toast("❌ " + (e && e.message && !/play|interact|NotAllowed/i.test(e.message) ? e.message : "לא הצלחתי להשמיע")); }
};
/* שידור חי שמגיע כשהדף פתוח (רק כשאין השמעה מקומית של האפליקציה) */
window.pttPlay = function(b64, mime, lbl){
  if(LQ.length >= 3) LQ.shift();
  LQ.push({b64, mime, lbl});
  if(!AU) liveNext();
};
function liveNext(){
  const x = LQ.shift(); if(!x) return plBar(false);
  pttFx(true);
  setTimeout(() => {
    auStart(b64Blob(x.b64, x.mime || "audio/webm"), "", 0, x.lbl || "📻 שידור נכנס…", true)
      .catch(() => { window.toast && toast("📻 הגיע שידור – לוחצים ▶️ בצ'אט כדי לשמוע"); if(LQ.length) liveNext(); });
  }, 230);
}
/* האפליקציה משמיעה בעצמה – כאן רק פס עם ⏹ עצור */
window.pttNativeBar = function(lbl, sec){
  plBar(true, lbl || "📻 שידור נכנס…");
  clearTimeout(window._natT);
  const B = window.ChasimaApp || window.Sulam, t0 = Date.now(), max = ((sec || 20) + 8) * 1000;
  const tick = () => { let p = true; try{ p = B && B.pttPlaying ? B.pttPlaying() : true; }catch(_){}
    if(AU) return;                                         // משהו אחר מתנגן – הפס שלו
    if((Date.now() - t0 > 2500 && !p) || Date.now() - t0 > max) return plBar(false);
    window._natT = setTimeout(tick, 500); };
  window._natT = setTimeout(tick, 1200);
};

/* ---------- הקלטה ---------- */
let REC = null;
window.cxRec = async function(){
  const c = C();
  if(REC) return;
  if(!navigator.mediaDevices || !window.MediaRecorder) return window.toast && toast("ההקלטה לא נתמכת כאן");
  // 🔑 לפני ההקלטה: אם אין אישור – ישר לחלון האישור / למסך ההרשאות
  const B = window.ChasimaApp || window.Sulam || null;
  let pst = "";
  try{ pst = B && B.permState ? B.permState("mic") : ""; }catch(_){}
  if(c.me === "p"){
    if(window.ChasimaApp && !ChasimaApp.permState){
      if(confirm("כדי לשלוח הודעות קוליות צריך לעדכן את אפליקציית ההורים.\nלעדכן עכשיו?")){ try{ ChasimaApp.selfUpdate ? ChasimaApp.selfUpdate(false) : (location.href = "https://github.com/emona501-prog/chasima-chachama/releases/latest/download/chasima-horim.apk"); }catch(_){} }
      return;
    }
    if(pst && pst !== "granted"){
      window.onPermMic = (n, s2) => { if(n === "mic" && s2 === "granted"){ window.onPermMic = null; window.toast && toast("✅ המיקרופון מאושר – לוחצים 🎤 ומקליטים"); } };
      if(window.toast) toast(pst === "blocked" ? "🔑 פותח את מסך ההרשאות – לאשר מיקרופון" : "🔑 לאשר מיקרופון…");
      return ChasimaApp.askPerm("mic");
    }
  }else if(pst === "blocked"){
    return window.toast && toast("🎤 המיקרופון לא מאושר – אבא צריך לאשר: חסימה חכמה ← קוד ← ✅ לאשר הרשאות");
  }
  let ms;
  try{ ms = await navigator.mediaDevices.getUserMedia({audio:{echoCancellation:true, noiseSuppression:true}}); }
  catch(e){
    if(c.me === "p" && window.ChasimaApp && ChasimaApp.askPerm){ ChasimaApp.askPerm("mic"); return window.toast && toast("🔑 פותח אישור מיקרופון…"); }
    return window.toast && toast(c.me === "k" ? "🎤 אין אישור למיקרופון – בקש מאבא לאשר" : "🎤 צריך לאשר גישה למיקרופון בדפדפן");
  }
  const mt = ["audio/webm;codecs=opus","audio/ogg;codecs=opus","audio/mp4","audio/webm"].find(t => { try{ return MediaRecorder.isTypeSupported(t); }catch(_){ return false; } }) || "";
  const mr = new MediaRecorder(ms, mt ? {mimeType: mt, audioBitsPerSecond: 32000} : undefined), ch = [], t0 = Date.now();
  REC = {mr, ms, t0, cancel:false};
  mr.ondataavailable = e => e.data && e.data.size && ch.push(e.data);
  mr.onstop = () => {
    ms.getTracks().forEach(t => t.stop());
    const r = REC; REC = null; clearInterval(r.iv);
    const bar = document.getElementById("cxRec"); if(bar) bar.remove();
    if(r.cancel) return;
    const sec = (Date.now() - r.t0) / 1000;
    if(sec < 0.8) return window.toast && toast("ההקלטה קצרה מדי – לוחצים 🎤, מדברים, ואז ➤");
    const type = (ch[0] && ch[0].type) || mt || "audio/webm";
    c.sendVoice(new Blob(ch, {type: type.split(";")[0]}), Math.round(sec));
  };
  mr.start(250);
  const bar = document.createElement("div"); bar.id = "cxRec"; bar.className = "cxrec";
  bar.style.bottom = (c.recBottom ? c.recBottom() : c.barBottom ? c.barBottom() - 62 : 60) + "px";
  bar.innerHTML = `<div class="dot"></div><div class="tm">0:00</div><button class="x" onclick="cxRecStop(true)">🗑️ בטל</button><button class="s" onclick="cxRecStop(false)">➤ שלח</button>`;
  document.body.appendChild(bar);
  REC.iv = setInterval(() => { const s = (Date.now() - t0)/1000; bar.querySelector(".tm").textContent = "🎤 " + fmt(s); if(s >= 180) cxRecStop(false); }, 250);
  try{ navigator.vibrate && navigator.vibrate(30); }catch(_){}
};
window.cxRecStop = function(cancel){ if(!REC) return; REC.cancel = !!cancel; try{ REC.mr.stop(); }catch(_){ } };


/* ---------- 📻 מכשיר קשר: לוחצים ומחזיקים, מחכים לצפצוף, מדברים, עוזבים – ומתנגן מיד אצל הצד השני ----------
   · מקליטים את המיקרופון ישירות (בלי עיבוד שעלול להשתיק)
   · הצפצוף = "אפשר לדבר". עזבת לפני הצפצוף → מבוטל עם הסבר
   · לחיצה קצרה = מצב "לחץ שוב לשליחה" */
let PT = null, PTac = null;
function pttAC(){
  try{ PTac = PTac || new (window.AudioContext || window.webkitAudioContext)(); if(PTac.state !== "running") PTac.resume(); }catch(_){}
  return PTac;
}
function pttFx(beep){
  try{
    const ac = pttAC(); if(!ac) return;
    const t = ac.currentTime, g = ac.createGain(); g.connect(ac.destination);
    if(beep){
      const o = ac.createOscillator(); o.type = "sine"; o.frequency.setValueAtTime(1400, t); o.frequency.setValueAtTime(1850, t + .09);
      g.gain.setValueAtTime(.0001, t); g.gain.exponentialRampToValueAtTime(.3, t + .01); g.gain.setValueAtTime(.3, t + .16); g.gain.exponentialRampToValueAtTime(.0001, t + .19);
      o.connect(g); o.start(t); o.stop(t + .2);
    }else{
      const n = ac.sampleRate * .28 | 0, b = ac.createBuffer(1, n, ac.sampleRate), d = b.getChannelData(0);
      for(let i = 0; i < n; i++) d[i] = (Math.random()*2-1) * .3 * (1 - i/n);
      const s = ac.createBufferSource(), bp = ac.createBiquadFilter(); bp.type = "bandpass"; bp.frequency.value = 2200; bp.Q.value = .6;
      s.buffer = b; s.connect(bp); bp.connect(g); g.gain.value = 1; s.start(t);
    }
  }catch(_){}
}
window.pttFx = pttFx;
async function pttDown(){
  const c = C();
  if(PT) return;
  cxStopAll();                                   // לא מקליטים מעל השמעה
  PT = {t0: Date.now(), pending: true};
  pttUi(true, "⏳ רגע…");
  const fail = m => { PT = null; pttUi(false); if(m) toast(m); };
  if(c.pttGate){ let ok = false; try{ ok = await c.pttGate(); }catch(_){ ok = false; } if(!ok) return fail(""); }
  const B = window.ChasimaApp || window.Sulam || null;
  try{
    const ps = B && B.permState ? B.permState("mic") : "";
    if(c.me === "p" && ps && ps !== "granted" && B.askPerm){ B.askPerm("mic"); return fail("🔑 לאשר מיקרופון – ואז ללחוץ שוב על 📻"); }
    if(c.me === "k" && ps === "blocked") return fail("🎤 המיקרופון חסום – אבא צריך לאשר: חסימה חכמה ← קוד ← לאשר הרשאות");
  }catch(_){}
  if(!navigator.mediaDevices || !window.MediaRecorder) return fail("📻 הקלטה לא נתמכת כאן – צריך לעדכן את האפליקציה");
  if(!PT) return;
  pttUi(true, "⏳ פותח מיקרופון…");
  let ms;
  try{ ms = await navigator.mediaDevices.getUserMedia({audio:{echoCancellation:true, noiseSuppression:true, autoGainControl:true}}); }
  catch(err){ PT = null; pttUi(false);
    if(c.me === "p" && window.ChasimaApp && ChasimaApp.askPerm){ ChasimaApp.askPerm("mic"); return toast("🔑 לאשר מיקרופון – ואז ללחוץ שוב"); }
    if(c.me === "p" && window.ChasimaApp && !ChasimaApp.askPerm) return toast("📻 צריך לעדכן את אפליקציית ההורים (פעם אחת)");
    return toast("🎤 אין גישה למיקרופון" + (c.me === "k" ? " – אבא צריך לאשר" : "") + " (" + (err && err.name || "") + ")"); }
  if(!PT || PT.released){                        // עזב לפני שהמיקרופון נפתח
    ms.getTracks().forEach(t => t.stop());
    const why = PT && PT.released && !PT.cancel; PT = null; pttUi(false);
    if(why) toast("📻 מחזיקים את הכפתור, מחכים לצפצוף – ורק אז מדברים");
    return;
  }
  const mt = ["audio/webm;codecs=opus","audio/ogg;codecs=opus","audio/mp4","audio/webm"].find(t => { try{ return MediaRecorder.isTypeSupported(t); }catch(_){ return false; } }) || "";
  let mr;
  try{ mr = new MediaRecorder(ms, mt ? {mimeType: mt, audioBitsPerSecond: 32000} : undefined); }
  catch(_){ ms.getTracks().forEach(t => t.stop()); return fail("📻 ההקלטה לא נתמכת במכשיר הזה"); }
  const ch = [], me = PT;
  mr.ondataavailable = ev => { if(ev.data && ev.data.size) ch.push(ev.data); };
  mr.onstop = () => {
    ms.getTracks().forEach(t => t.stop());
    clearInterval(me.iv);
    const sec = (Date.now() - me.t1) / 1000, cancel = me.cancel;
    if(PT === me) PT = null;
    pttUi(false);
    if(cancel) return;
    if(sec < 0.7) return toast("📻 קצר מדי – מחזיקים את הכפתור כל זמן שמדברים");
    const blob = new Blob(ch, {type: ((ch[0] && ch[0].type) || mt || "audio/webm").split(";")[0]});
    if(blob.size < 600 + sec * 200) return toast("📻 לא נקלט קול – בדוק שהמיקרופון לא חסום ונסה שוב");
    pttFx(false);
    Promise.resolve(c.sendPtt(blob, Math.max(1, Math.round(sec)))).catch(err => toast("❌ לא נשלח – " + ((err && err.message) || "אין אינטרנט")));
  };
  try{ mr.start(250); }catch(_){ ms.getTracks().forEach(t => t.stop()); return fail("📻 ההקלטה לא התחילה – נסה שוב"); }
  PT.mr = mr; PT.t1 = Date.now(); PT.pending = false;
  pttFx(true);                                   // 🔔 "אפשר לדבר"
  try{ navigator.vibrate && navigator.vibrate(40); }catch(_){}
  pttUi(true, "🔴 דבר עכשיו…");
  PT.iv = setInterval(() => { if(PT !== me) return; const s = (Date.now() - me.t1)/1000; const el = $id("pttLbl"); if(el) el.textContent = "🔴 משדר… " + fmt(s); if(s >= 60) pttStop(false); }, 250);
  if(PT.stopWhenReady) pttStop(PT.cancel);       // לחץ "שלח" בזמן שהמיקרופון נפתח
}
function pttUp(){
  if(!PT || PT.upDone) return;
  const held = Date.now() - PT.t0;
  if(held < 450 && !PT.tap){ PT.tap = true; pttUi(true, PT.pending ? "⏳ פותח מיקרופון…" : "🔴 משדר… לחץ שוב לשליחה"); return; }
  if(PT.tap) return;                             // במצב לחיצה – השליחה בלחיצה נוספת
  if(PT.pending){ PT.released = true; return; }  // עזב לפני הצפצוף
  pttStop(false);
}
function pttStop(cancel){
  if(!PT) return;
  PT.cancel = !!cancel; PT.upDone = true;
  if(PT.pending){ if(cancel) PT.released = true; else PT.stopWhenReady = true; return; }
  try{ PT.mr.state !== "inactive" ? PT.mr.stop() : null; }catch(_){}
}
window.pttStop = pttStop;
function pttUi(on, lbl){
  const b = $id(C().pttBtn); if(b) b.classList.toggle("pttOn", on);
  let bar = $id("pttBar");
  if(!on){ if(bar) bar.remove(); return; }
  if(!bar){ bar = document.createElement("div"); bar.id = "pttBar"; bar.className = "cxrec"; bar.style.bottom = (C().recBottom ? C().recBottom() : C().barBottom ? C().barBottom() - 62 : 60) + "px"; document.body.appendChild(bar); }
  const tap = PT && PT.tap;
  bar.innerHTML = `<div class="dot"></div><div class="tm" id="pttLbl">${lbl || "🔴 משדר…"}</div>` +
    (tap ? `<button class="x" onclick="pttStop(true)">🗑️</button><button class="s" onclick="pttStop(false)">➤ שלח</button>` : `<span style="font-size:13px;opacity:.8">עוזבים = נשלח</span>`);
}
window.pttBind = function(){
  try{ const pb = $id(C().pttBtn); if(pb && !/svg/.test(pb.innerHTML)) pb.innerHTML = PTT_SVG(22); }catch(_){}
  const b = $id(C().pttBtn); if(!b || b._ptt) return; b._ptt = 1;
  b.addEventListener("pointerdown", e => {
    e.preventDefault(); pttAC();                 // פותח את השמע בלחיצה עצמה
    try{ b.setPointerCapture(e.pointerId); }catch(_){}
    if(PT && PT.tap){ pttStop(false); return; }
    pttDown();
  });
  b.addEventListener("pointerup", e => { e.preventDefault(); pttUp(); });
  b.addEventListener("pointercancel", () => pttUp());
  b.addEventListener("contextmenu", e => e.preventDefault());
  b.addEventListener("click", e => e.preventDefault());
};

/* כפתור 🎤 מתחלף ב-➤ כשכותבים */
window.cxSync = function(){
  const c = C(), i = document.getElementById(c.input), s = document.getElementById(c.sendBtn), mic = document.getElementById(c.micBtn);
  if(!i || !s || !mic) return;
  const has = !!i.value.trim() || !!(c.hasPend && c.hasPend());
  s.classList.toggle("hide", !has); mic.classList.toggle("hide", has);
};
})();
