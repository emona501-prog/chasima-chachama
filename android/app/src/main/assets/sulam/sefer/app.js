"use strict";
/* הספרים שלי – ספרייה קטנה לילד: פותחים וקוראים. קריאה בקול נבדקת מול הטקסט, וכל סיום נשלח ל"הסולם שלי". */
const $ = (i) => document.getElementById(i);
const LS = { g(k, d) { try { const v = localStorage.getItem("sfr_" + k); return v == null ? d : JSON.parse(v); } catch (e) { return d; } }, s(k, v) { try { localStorage.setItem("sfr_" + k, JSON.stringify(v)); } catch (e) {} } };
const esc = (s) => String(s == null ? "" : s).replace(/[&<>"]/g, (c) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;" })[c]);
const nik = (s) => String(s).replace(/[\u0591-\u05bd\u05bf-\u05c7]/g, "");
const pad = (n) => String(n).padStart(2, "0");
const dk = (d) => ((d = d || new Date()), d.getFullYear() + "-" + pad(d.getMonth() + 1) + "-" + pad(d.getDate()));
const NB = (() => { try { return window.Sulam || null; } catch (e) { return null; } })();
const KID = (() => { try { return (NB && JSON.parse(NB.kid()).name.split(" ")[0]) || ""; } catch (e) { return ""; } })();
const EMB = window.parent !== window; // בתוך הסולם
const NAME = KID ? "הספרייה של " + KID : "הספרים שלי";
const BACK = '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="3" stroke-linecap="round" stroke-linejoin="round"><path d="M9 5l7 7-7 7"/></svg>';
document.querySelectorAll('[data-a="back"]').forEach((b) => (b.innerHTML = BACK));

/* ---------- הספרים ---------- */
const SEC = [
  ["tora", "תורה", "torah"], ["navi", "נביאים", "scroll"], ["ktuv", "כתובים", "quill"],
  ["teh", "תהילים", "harp"], ["tik", "תיקון הכללי", "crown"], ["mish", "משניות", "books"],
  ["tfi", "תפילות", "sunrise"], ["bra", "ברכות", "wheat"], ["hal", "הלכות", "scales"],
  ["sip", "סיפורי מעשיות", "book"], ["tzd", "שמות הצדיקים", "candle"],
];
const SN = Object.fromEntries(SEC.map((s) => [s[0], s]));
const BK = {};
for (const k in CAT) CAT[k].forEach((b) => ((b.sec = k), (BK[b.k] = b)));
const DATA = {}, WAIT = {};
window.SD = (k, u) => { DATA[k] = u; };
function load(k) {
  if (DATA[k]) return Promise.resolve(DATA[k]);
  return (WAIT[k] = WAIT[k] || new Promise((ok, no) => {
    const s = document.createElement("script");
    s.src = "data/" + k + ".js";
    s.onload = () => (DATA[k] ? ok(DATA[k]) : no());
    s.onerror = () => { delete WAIT[k]; s.remove(); no(); };
    document.head.appendChild(s);
  }));
}
// תצוגה קצרה של שם היחידה ("פרק ג" → "ג")
const short = (t) => { const m = /^(?:פרק|תהלים)\s+([א-ת"׳״']{1,5})$/.exec(t); return m ? m[1].replace(/["״׳']/g, "") : null; };
const unitName = (b, u) => { const t = b.u[u], g = b.g.find((x) => u >= x[1] && u < x[1] + x[2]); return b.u.length === 1 ? b.n : b.sec === "tora" ? b.n + " " + t : (b.sec === "navi" || b.sec === "ktuv" || b.sec === "mish" || b.sec === "teh") ? b.n + " " + t : t; };

/* ---------- יומן ---------- */
let LOG = LS.g("log", []), DONE = LS.g("done", {});
const SET = Object.assign({ fs: 25, th: "", lvl: 35, novoice: true, pin: "" }, LS.g("set", {}));
if (!SET.v2) { SET.v2 = 1; SET.lvl = 35; } // ילד לא קורא מדויק: מספיק שנשמע שהוא באמת קורא מהטקסט
const saveSet = () => LS.s("set", SET);
const today = () => { const d = dk(); return LOG.filter((x) => x.dk === d); };
const isDone = (k, u) => !!(DONE[k] && DONE[k][u]);
const doneToday = (k, u) => LOG.some((x) => x.dk === dk() && x.key === k && x.u === u);
const mins = (L) => Math.round(L.reduce((a, x) => a + x.secs, 0) / 60);
const cnt = (L, s) => new Set(L.filter((x) => x.sec === s).map((x) => x.key + ":" + x.u + ":" + x.dk)).size;
/* הודעה לסולם: אותו מבנה גם ל"יחידה" וגם לסט שהושלם */
function emit(ev) {
  try { if (NB && NB.sefer) NB.sefer(JSON.stringify(ev)); } catch (e) {}
  try { if (window.parent !== window) window.parent.postMessage({ sefer: ev }, "*"); } catch (e) {}
}

/* ---------- ניווט ---------- */
let NAV = [{ s: "hm" }];
const top_ = () => NAV[NAV.length - 1];
function show() {
  const t = top_();
  document.querySelectorAll(".scr").forEach((e) => e.classList.toggle("on", e.id === t.s));
  ({ hm: home, ct: cat, lg: log, rd: read })[t.s](t);
}
function go(o) { leave(); const c = top_(); const b = document.querySelector(".scr.on .body"); if (b) c.y = b.scrollTop; NAV.push(o); if (!EMB) try { history.pushState(NAV.length, ""); } catch (e) {} show(); }
function leave() { if (top_().s === "rd") { micOff(); saveProg(); } }
// "האש שלי": מסע בתלת-ממד במסך מלא. "חזרה" הולכת קודם צעד אחורה בתוך המסע
function esh() { if ($("eshF")) return; const f = document.createElement("iframe"); f.id = "eshF"; f.src = "esh/index.html"; f.title = "האש שלי"; document.body.appendChild(f); if (!EMB) try { history.pushState(0, ""); } catch (e) {} }
addEventListener("message", (e) => { const f = $("eshF"); if (f && e.source === f.contentWindow && e.data && e.data.eshClose) f.remove(); });
function back(fromPop) {
  if ($("eshF")) { $("eshF").contentWindow.postMessage({ eshBack: 1 }, "*"); if (fromPop) try { history.pushState(NAV.length, ""); } catch (e) {} return true; }
  if ($("ov").classList.contains("on")) { close_(); if (fromPop) try { history.pushState(NAV.length, ""); } catch (e) {} return true; }
  if (NAV.length < 2) { try { if (window.parent !== window) window.parent.postMessage({ seferClose: 1 }, "*"); } catch (e) {} return false; }
  leave(); NAV.pop(); show();
  const b = document.querySelector(".scr.on .body"); if (b) b.scrollTop = top_().y || 0;
  return true;
}
window.onBack = () => back();
addEventListener("popstate", () => { back(true); });

/* ---------- בית ---------- */
// אחרי השקיעה כבר התאריך של מחר: בשעות הביניים מציגים רק את היום, ובלילה "ליל…"
function hebDate(h) { try { const d = new Date(), f = (o) => new Intl.DateTimeFormat("he-u-ca-hebrew", o).format(d); if (h >= 16 && h < 20) return f({ weekday: "long" }); if (h >= 20) d.setDate(d.getDate() + 1); const s = f({ weekday: "long", day: "numeric", month: "long" }); return h >= 20 ? s.replace(/^יום /, "ליל ") : s; } catch (e) { return ""; } }
const G = ["", "א", "ב", "ג", "ד", "ה", "ו", "ז", "ח", "ט", "י", "יא", "יב", "יג", "יד", "טו", "טז", "יז", "יח", "יט", "כ", "כא", "כב", "כג", "כד", "כה", "כו", "כז", "כח", "כט", "ל"];
function home() {
  const h = new Date().getHours(), T = today(), last = LS.g("last", null), lb = last && BK[last.k];
  const D4 = [["bsh", "ברכות השחר", "sunrise", () => CAT.tfi[0].u.every((_, u) => doneToday("bsh", u))], ["teh", "תהילים", "harp", () => T.some((x) => x.sec === "teh" || x.sec === "tik")], ["mish", "משניות", "books", () => T.some((x) => x.sec === "mish")], ["ksm", "קריאת שמע", "moon", () => doneToday("ksm", 0)]];
  const hd = hebDate(h).replace(/(\d+)/, (m) => { const n = G[+m]; return n.length > 1 ? n[0] + "״" + n[1] : n + "׳"; });
  $("hmB").innerHTML =
    `<div class="hi">${EMB ? `<button class="bk" data-a="back" aria-label="חזרה לסולם">${BACK}</button>` : ""}<div><b>${h >= 5 && h < 12 ? "בוקר טוב" : h >= 12 && h < 17 ? "צהריים טובים" : "ערב טוב"}${KID ? ", " + esc(KID) : ""}!</b><span>${esc(hd)}</span></div><button class="g" data-a="set" aria-label="הגדרות להורים"><img src="ic/gear.webp" alt=""></button></div>` +
    (lb ? `<button class="cont" data-a="open" data-k="${last.k}" data-u="${last.u}"><img src="ic/bookmark.webp" alt=""><span><b>ממשיכים לקרוא</b><small>${esc(unitName(lb, last.u))}</small></span></button>` : "") +
    `<h2>היום שלי</h2><div class="day">` + D4.map((d) => `<button data-a="d4" data-k="${d[0]}" class="${d[3]() ? "d" : ""}"><i><img src="ic/${d[2]}.webp" alt=""></i>${d[1]}</button>`).join("") + `</div>` +
    `<h2>${esc(NAME)}</h2><div class="tiles">` + SEC.map((s) => `<button data-a="sec" data-k="${s[0]}"><img src="ic/${s[2]}.webp" alt="">${s[1]}</button>`).join("") + `<button data-a="log"><img src="ic/chart.webp" alt="">הקריאות שלי</button></div>` +
    `<button class="esh" data-a="esh"><img src="ic/esh.webp" alt=""><span><b>האש שלי</b><small>מסע בתלת־ממד: הכותל, בית המקדש, רבנו והכוכבים</small></span></button>` +
    (!T.length ? "" : `<button class="sum" data-a="log"><img src="ic/chart.webp" alt=""><span>${T.length ? `היום קראתי ${mins(T) || "פחות מ־1"} דק׳` + (cnt(T, "teh") ? ` · ${cnt(T, "teh")} פרקי תהילים` : "") + (cnt(T, "mish") ? ` · ${cnt(T, "mish")} פרקי משנה` : "") : ""}</span></button>`);
}

/* ---------- לשונית ספרים ---------- */
function openSec(k) {
  const L = CAT[k];
  if (L.length === 1 && L[0].u.length === 1) return openU(L[0].k, 0);
  go({ s: "ct", k, b: L.length === 1 ? L[0].k : null });
}
function cat(t) {
  $("tabs").innerHTML = SEC.map((s) => `<button data-a="tab" data-k="${s[0]}" class="${s[0] === t.k ? "on" : ""}"><img src="ic/${s[2]}.webp" alt="">${s[1]}</button>`).join("");
  const on = $("tabs").querySelector(".on"); on && on.scrollIntoView({ inline: "center", block: "nearest" });
  const L = CAT[t.k], b = t.b && BK[t.b];
  $("ctT").textContent = b ? b.n : SN[t.k][1];
  let h = "";
  if (!b) {
    const small = L.every((x) => x.u.length < 25 && (t.k === "tfi" || t.k === "bra"));
    if (small || L.length < 4) h = L.map((x) => { const n = x.u.filter((_, u) => doneToday(x.k, u)).length; return `<button class="row ${n === x.u.length ? "d" : ""}" data-a="bk" data-k="${x.k}"><span class="ck"></span><span>${esc(x.n)}</span>${x.u.length > 1 ? `<em>${n ? n + " מתוך " : ""}${x.u.length} חלקים</em>` : ""}</button>`; }).join("");
    else {
      let s = null;
      L.forEach((x) => { if ((x.s || "") !== s) { h += (s === null ? "" : "</div>") + (x.s ? `<h2>${esc(x.s)}</h2>` : "") + '<div class="bks">'; s = x.s || ""; } const n = x.u.filter((_, u) => isDone(x.k, u)).length; h += `<button data-a="bk" data-k="${x.k}">${esc(x.n)}<small>${n ? n + " מתוך " + x.u.length : x.u.length + " פרקים"}</small></button>`; });
      h += "</div>";
    }
  } else {
    const daily = b.sec === "tfi" || b.sec === "tik", dn = (u) => (daily ? doneToday(b.k, u) : isDone(b.k, u)), last = LS.g("last", {});
    const list = (a, n) => { const U = [...Array(n)].map((_, i) => a + i), ch = U.every((u) => short(b.u[u])); return ch ? `<div class="chips">` + U.map((u) => `<button class="chip ${dn(u) ? "d" : ""} ${last && last.k === b.k && last.u === u ? "c" : ""}" data-a="open" data-k="${b.k}" data-u="${u}">${short(b.u[u])}</button>`).join("") + `</div>` : U.map((u) => `<button class="row ${dn(u) ? "d" : ""}" data-a="open" data-k="${b.k}" data-u="${u}"><span class="ck"></span><span>${esc(b.u[u])}</span></button>`).join(""); };
    if (b.g.length === 1) h = list(b.g[0][1], b.g[0][2]);
    else h = b.g.map((g, i) => { const n = [...Array(g[2])].filter((_, j) => dn(g[1] + j)).length, o = (t.o || {})[i] ?? (b.sec === "teh" || (last && last.k === b.k && last.u >= g[1] && last.u < g[1] + g[2])); return g[2] === 1 && b.sec !== "tora" ? list(g[1], 1) : `<div class="grp ${o ? "o" : ""}"><button data-a="grp" data-i="${i}">${esc(g[0])}<em>${n ? n + " מתוך " : ""}${g[2]}</em></button><div class="in">${list(g[1], g[2])}</div></div>`; }).join("");
  }
  $("ctB").innerHTML = h;
}

/* ---------- קריאה ---------- */
let R = null; // {k,u,W:[{w,k}],H:Set,secs,ptr,need}
const DIV = "אדני";
const FN = { ך: "כ", ם: "מ", ן: "נ", ף: "פ", ץ: "צ" };
const plain = (s) => nik(s).replace(/[ךםןףץ]/g, (c) => FN[c]).replace(/[^א-ת]/g, "");
/* מפתח "שמיעתי": זיהוי הדיבור כותב בכתיב מלא ומחליף אותיות שנשמעות אותו דבר */
function key(p) {
  if (/^[ובלמכשה]?(יהוה|ידוד|אדני|אדוני|השמ)$/.test(p)) return DIV;
  p = p.replace(/אלוק/, "אלוה").replace(/אלק/, "אלה");
  let k = p.replace(/^ו/, "ב").replace(/(?!^)[וי]/g, "").replace(/[עה]/g, "א").replace(/ט/g, "ת").replace(/[קח]/g, "כ").replace(/ס/g, "ש");
  return k[0] + k.slice(1).replace(/א/g, "");
}
function expKey(w) { const p = plain(w); if (!p) return null; if (/^(ו|ב|ל|מ|כ|ש)?(יי|ה)$/.test(p) && (p.endsWith("יי") || /[׳']/.test(w))) return { p, k: DIV }; return { p, k: key(p) }; }
function lev1(a, b) { const d = a.length - b.length; if (d > 1 || d < -1) return false; let i = 0; while (i < a.length && a[i] === b[i]) i++; let x = a.length, y = b.length; while (x > i && y > i && a[x - 1] === b[y - 1]) x--, y--; return x - i <= 1 && y - i <= 1; }
const eq = (a, b) => (a.p === b.p || (a.k === b.k && (a.k.length > 1 || a.p.length < 3)) || (a.k.length > 3 && b.k.length > 3 && lev1(a.k, b.k)) ? (a.k.length > 2 ? 3 : 2) : a.k.length > 2 && b.k.length > 2 && a.k[0] === b.k[0] && lev1(a.k, b.k) ? 1.5 : 0);

function wrap(html, opt) {
  // כל מילה מקבלת <span>; הערות קטנות לא נספרות
  let sm = 0;
  return html.split(/(<[^>]+>)/).map((x) => {
    if (x[0] === "<") { if (x === "<small>") sm++; if (x === "</small>") sm--; return x; }
    if (sm || opt) return esc(x).replace(/&amp;/g, "&");
    return x.replace(/\([^()\u05b0-\u05bc]*\)|[^\s־]+/g, (w) => { if (w[0] === "(" && w.endsWith(")")) return `<small>${esc(w)}</small>`; const k = expKey(w); if (!k) return esc(w); R.W.push(k); return `<span data-w="${R.W.length - 1}">${esc(w)}</span>`; });
  }).join("");
}
function render(v) {
  const [n, h, k, sub] = v;
  if (k === 1) return `<h3>${h}</h3>`;
  if (k === 2) return `<details><summary>${esc(h)}</summary>${sub.map((x) => `<p>${x}</p>`).join("")}</details>`;
  const m = /^<small>\(?([^:<]{2,60}):\)?\s*([^<]{4,})<\/small>$/.exec(h);
  if (m) return `<p class="cd"><u>${m[1].replace(/[()]/g, "")}</u>${m[2]}</p>`;
  return `<p>${n ? `<span class="n">${n}</span>` : ""}${wrap(h)}</p>`;
}
function openU(k, u, rep) { const o = { s: "rd", k, u }; if (rep) { leave(); NAV[NAV.length - 1] = o; show(); } else go(o); }
const PK = () => R.k + ":" + R.u;
function saveProg() {
  if (!R || R.over) return;
  const P = LS.g("prog", {}); if (P.dk !== dk()) { for (const x in P) delete P[x]; P.dk = dk(); }
  P[PK()] = { s: R.secs, h: [...R.H], v: R.voice, m: R.mic, t: R.t0, g: R.got, i: R.hit }; LS.s("prog", P);
  LS.s("last", { k: R.k, u: R.u, y: $("txt").scrollTop });
}
async function read(t) {
  const b = BK[t.k];
  $("rdT").innerHTML = esc(unitName(b, t.u)) + (b.u.length > 1 && !["tora", "navi", "ktuv", "mish", "teh"].includes(b.sec) ? `<small>${esc(b.n)}</small>` : b.sec === "tora" ? `<small>${esc(b.g.find((g) => t.u >= g[1] && t.u < g[1] + g[2])[0])}</small>` : "");
  $("txt").innerHTML = ""; R = null; look();
  let D; try { D = await load(t.k); } catch (e) { $("txt").innerHTML = "<p>הספר לא נטען. בדקו שיש אינטרנט ונסו שוב.</p>"; return; }
  if (top_() !== t) return;
  R = { k: t.k, u: t.u, W: [], H: new Set(), secs: 0, ptr: 0, voice: 0, act: Date.now(), mic: 0, got: 0, hit: 0, t0: Date.now() };
  const body = D[t.u][1].map(render).join(""), P = LS.g("prog", {}), p = P.dk === dk() && P[PK()], L = LS.g("last", null);
  $("txt").innerHTML = body + `<div class="nx">${t.u > 0 ? '<button data-a="prv">הקודם</button>' : ""}${t.u < b.u.length - 1 ? '<button data-a="nxt">הבא</button>' : ""}</div>`;
  R.quiet = /עמידה/.test(b.u[t.u]); // תפילת עמידה נאמרת בלחש – בלי מיקרופון, לפי הזמן בלבד
  $("mic").style.display = R.quiet ? "none" : ""; document.querySelector(".pb").style.display = R.quiet ? "none" : "";
  R.el = $("txt").querySelectorAll("[data-w]");
  R.min = Math.max(4, Math.round(R.W.length / 3.3));
  if (p) { R.secs = p.s; R.voice = p.v || 0; R.mic = p.m || 0; R.got = p.g || 0; R.hit = p.i || 0; R.t0 = p.t || R.t0; p.h.forEach((i) => R.el[i] && (R.H.add(i), R.el[i].classList.add("h"))); R.ptr = p.h.length ? Math.max(...p.h) : 0; }
  $("txt").scrollTop = L && L.k === t.k && L.u === t.u ? L.y || 0 : 0;
  saveProg(); stat();
}
const pct = () => (R && R.W.length ? Math.min(100, Math.round((R.H.size / R.W.length) * 100)) : 0);
const good = () => R && (R.quiet || pct() >= SET.lvl) && R.secs >= R.min;
const mmss = (s) => Math.floor(s / 60) + ":" + pad(s % 60);
function stat(msg) {
  if (!R) { $("stA").textContent = "טוען…"; $("stB").textContent = ""; return; }
  const p = pct(), on = REC.on;
  $("mic").classList.toggle("on", on);
  $("stA").textContent = msg || (R.quiet ? (good() ? "סיימנו? לוחצים סיימתי" : "תפילה בלחש, בלי הקשבה") : good() ? "קראת יפה מאוד!" : on ? "אני שומע אותך…" : R.H.size ? "ממשיכים לקרוא בקול?" : "לוחצים וקוראים בקול");
  $("stB").textContent = mmss(R.secs) + (R.H.size ? ` · שמעתי ${p}%` : "");
  $("pbI").style.width = p + "%"; $("pbS").style.right = SET.lvl + "%";
  $("fin").classList.toggle("ok", good());
}
["touchstart", "scroll", "pointerdown"].forEach((e) => $("txt").addEventListener(e, () => R && (R.act = Date.now()), { passive: true }));
setInterval(() => { if (!R || R.over || top_().s !== "rd" || document.hidden || $("ov").classList.contains("on")) return; if (Date.now() - R.act > 75e3) return; R.secs++; REC.on && R.mic++; R.secs % 5 || saveProg(); stat(REC.msg); }, 1000);
addEventListener("visibilitychange", () => { if (document.hidden) { micOff(); saveProg(); } });

/* ---------- השוואת מה ששמענו לטקסט ---------- */
function hear(txt, fin) {
  if (!R || R.over) return;
  const T = txt.split(/[\s־-]+/).map(plain).filter(Boolean).map((p) => ({ p, k: key(p) }));
  if (!T.length) return;
  R.act = Date.now(); if (fin) R.got += T.length;
  const h = T.slice(-45);
  let r = align(h, Math.max(0, REC.lo - 4), Math.min(R.W.length, Math.max(R.ptr, REC.lo) + 70));
  if (!r && h.length >= 5) { r = align(h, 0, R.W.length); if (r && r.n < 4) r = null; }
  if (r) {
    r.m.forEach((i, j) => { mark(i); const q = r.m[j + 1]; if (q > i + 1 && q <= i + 3) for (let z = i + 1; z < q; z++) mark(z); }); // עד שתי מילים שנבלעו באמצע רצף
    R.ptr = r.m[r.m.length - 1];
    if (fin) R.hit += r.m.length;
  }
  if (fin) { REC.lo = R.ptr; saveProg(); }
  const g0 = R.g; R.g = good(); if (R.g && !g0) { vib(60); chime(1); }
  stat();
}
function mark(i) { if (R.H.has(i)) return; R.H.add(i); R.voice++; const e = R.el[i]; e.classList.add("h"); e.classList.remove("m"); }
/** התאמה מקומית (Smith-Waterman): הקטע בטקסט שהכי דומה למה שנשמע */
function align(h, lo, hi) {
  const n = hi - lo, m = h.length, W = R.W; if (n < 1) return null;
  const S = new Float32Array((n + 1) * (m + 1)), B = new Uint8Array((n + 1) * (m + 1)); let best = 0, bi = 0;
  for (let i = 1; i <= n; i++) for (let j = 1; j <= m; j++) {
    const c = i * (m + 1) + j, e = eq(W[lo + i - 1], h[j - 1]);
    let v = S[c - m - 2] + (e || -0.8), b = 1, x = S[c - m - 1] - 0.6; if (x > v) (v = x), (b = 2); x = S[c - 1] - 0.5; if (x > v) (v = x), (b = 3); if (v <= 0) (v = 0), (b = 0);
    S[c] = v; B[c] = b; if (v > best) (best = v), (bi = c);
  }
  const M = []; let c = bi;
  while (B[c]) { const b = B[c]; if (b === 1) { const i = Math.floor(c / (m + 1)), j = c % (m + 1); if (eq(W[lo + i - 1], h[j - 1])) M.push(lo + i - 1); c -= m + 2; } else c -= b === 2 ? m + 1 : 1; }
  M.reverse();
  if (M.length >= 2 && best >= 4) return { m: M, n: M.length };
  if (M.length === 1 && M[0] >= R.ptr - 2 && M[0] <= R.ptr + 5 && W[M[0]].k.length > 2) return { m: M, n: 1 };
  return null;
}

/* ---------- מיקרופון: בסולם – הזיהוי של אנדרואיד; בדפדפן – של כרום ---------- */
const REC = { on: false, r: null, lo: 0, msg: "", fails: 0 };
const SR = window.SpeechRecognition || window.webkitSpeechRecognition;
const NSR = !!(NB && NB.srStart && NB.srOk()); // גשר מקומי (כשהאפליקציה בתוך הסולם)
const hasSR = () => NSR || !!SR || window.__srHost;
function micOn() {
  if (!R) return;
  if (!hasSR()) return ask("הקשבה לא זמינה כאן", "בדפדפן הזה אין זיהוי דיבור. אפשר לקרוא, והזמן נספר כרגיל.", [["הבנתי", close_]]);
  REC.on = true; REC.msg = ""; REC.fails = 0; REC.lo = R.ptr; R.act = Date.now(); stat(); startSR(); wake(1);
}
function micOff() { if (!REC.on) return; REC.on = false; clearTimeout(REC.t); try { NSR ? NB.srStop() : window.__srHost ? parent.postMessage({ seferSR: "stop" }, "*") : REC.r && REC.r.abort(); } catch (e) {} REC.r = null; wake(0); stat(); }
function again(ms) { clearTimeout(REC.t); if (REC.on) REC.t = setTimeout(startSR, ms || 150); }
function srErr(c) {
  if (!/^[67]$|no-speech|aborted/.test(c)) REC.err = c;
  if (/not-allowed|service|perm|9/.test(c)) { micOff(); return ask("צריך לאשר את המיקרופון", "כדי שאשמע אותך קורא, אבא או אמא צריכים לאשר את המיקרופון.", [["הבנתי", close_]]); }
  if (/network|^[124]$/.test(c)) { if (++REC.fails > 3) { micOff(); toast("אין אינטרנט – הזמן ממשיך להיספר"); } else REC.msg = "אין אינטרנט, מנסה שוב…"; }
}
/* אירועים מהגשר של אנדרואיד / מהסולם שעוטף אותנו */
window.onSR = (e) => { if (!REC.on) return; if (e.t) { REC.fails = 0; REC.msg = ""; hear(e.t, e.f); } if (e.err != null) srErr(String(e.err)); if (e.end) again(120); };
addEventListener("message", (e) => { if (e.source !== window.parent || !e.data) return; if (e.data.srHost) window.__srHost = true; if (e.data.sr) window.onSR(e.data.sr); if (e.data.seferBack) back(); });
function startSR() {
  if (!REC.on || !R) return;
  REC.lo = R.ptr;
  try {
    if (NSR) return void NB.srStart("he-IL");
    if (window.__srHost) return void parent.postMessage({ seferSR: "start" }, "*");
    const r = (REC.r = new SR()); r.lang = "he-IL"; r.interimResults = true; r.continuous = !/Android/i.test(navigator.userAgent); r.maxAlternatives = 1;
    let fin = 0;
    r.onresult = (e) => {
      if (REC.r !== r) return; REC.fails = 0; REC.msg = "";
      let s = "", f = true; for (let i = Math.max(fin, e.resultIndex); i < e.results.length; i++) { s += " " + e.results[i][0].transcript; if (!e.results[i].isFinal) f = false; }
      hear(s, f); if (f) fin = e.results.length;
    };
    r.onerror = (e) => { if (REC.r === r) srErr(e.error || ""); };
    r.onend = () => { if (REC.r === r) again(120); };
    r.start();
  } catch (e) { again(500); }
}
let WL = null;
async function wake(on) { try { if (on) WL = await navigator.wakeLock.request("screen"); else if (WL) { WL.release(); WL = null; } } catch (e) {} }

/* ---------- סיום ---------- */
function finish() {
  if (!R) return;
  if (R.secs < R.min) return ask("רגע, צדיק!", "עוד לא עבר מספיק זמן כדי לקרוא את הכול. קוראים לאט ויפה, ואז לוחצים סיימתי.", [["חוזרים לקרוא", close_]]);
  if (good()) return complete(R.quiet ? "quiet" : "voice");
  const B = [["ממשיכים לקרוא בקול", () => { close_(); REC.on || micOn(); }]];
  if (SET.novoice) B.push(["קראתי, לסיים בלי ההקשבה", () => complete("time"), 1]);
  ask(R.H.size ? "יפה! עוד קצת" : "עוד לא שמעתי אותך", R.H.size ? "ממשיכים לקרוא בקול, קצת יותר חזק וקרוב, ומה שאני שומע נצבע בירוק." : "לוחצים על המיקרופון וקוראים בקול, והמילים נצבעות בירוק.", B);
}
/* כמה נקודות מציעים לאבא. בלי אימות בקול – חצי; קריאה חוזרת של אותו פרק באותו יום – 0. אבא מחליט */
const PTS = { teh: 5, mish: 5, tora: 5, navi: 5, ktuv: 5, hal: 5, sip: 5, tzd: 5, tik: 3 }, PTK = { ksm: 10, bsh: [1, 6, 3], shr: 1, bhm: 5, ham: 3, brn: 2, bhn: 2 };
function points(e) { if (e.rep) return 0; let p = PTK[e.key] ?? PTS[e.sec] ?? 3; if (Array.isArray(p)) p = p[e.u] ?? 1; return e.ok === "time" ? Math.floor(p / 2) : p; }
function complete(ok) {
  micOff();
  const b = BK[R.k], v = (DATA[R.k][R.u][1] || []).filter((x) => x[0]).length;
  const ev = { v: 1, id: Date.now().toString(36), at: Date.now(), dk: dk(), sec: b.sec, key: R.k, u: R.u, n: unitName(b, R.u), ok, pct: pct(), secs: R.secs, words: R.W.length, items: v,
    // לאבחון של אבא
    t0: R.t0, mic: R.mic, got: R.got, hit: R.hit, heard: R.H.size, lvl: SET.lvl, err: hasSR() ? REC.err || "" : "none", rep: doneToday(R.k, R.u) ? 1 : 0 };
  ev.pts = points(ev);
  LOG.push(ev); if (LOG.length > 1500) LOG = LOG.slice(-1500); LS.s("log", LOG);
  ((DONE[R.k] = DONE[R.k] || {})[R.u] = ev.dk); LS.s("done", DONE);
  const P = LS.g("prog", {}); delete P[PK()]; LS.s("prog", P);
  R.over = 1; emit(ev);
  // סט שלם: תיקון הכללי (עשרת המזמורים), ברכות השחר, שחרית
  let set = "";
  if (["tik", "bsh", "shr"].includes(R.k)) { const U = R.k === "tik" ? [1, 2, 3, 4, 5, 6, 7, 8, 9, 10] : b.u.map((_, i) => i); if (U.includes(R.u) && U.every((u) => doneToday(R.k, u))) { set = b.n; emit({ v: 1, id: ev.id + "s", at: ev.at, dk: ev.dk, sec: b.sec, key: R.k, set: 1, n: b.n, ok: LOG.filter((x) => x.dk === ev.dk && x.key === R.k).every((x) => x.ok !== "time") ? "voice" : "time" }); } }
  const nx = R.u < b.u.length - 1;
  if (nx) LS.s("last", { k: R.k, u: R.u + 1, y: 0 }); else LS.s("last", null);
  chime(3); vib(120); confetti();
  const T = today(), c = cnt(T, b.sec);
  ask(set ? `סיימת ${set}!` : "כל הכבוד!", `${esc(ev.n)} · ${mmss(ev.secs)} דק׳${ok === "voice" ? "<br>שמעתי אותך קורא, מאושר!" : ""}${b.sec === "teh" ? `<br>היום כבר ${c === 1 ? "פרק אחד" : c + " פרקים"} של תהילים` : b.sec === "mish" ? `<br>היום כבר ${c === 1 ? "פרק אחד" : c + " פרקים"} של משניות` : ""}${EMB ? `<br><b>${ev.pts ? `${ev.pts} נקודות נשלחו לאבא לאישור` : "הקריאה נשלחה לאבא"}</b>` : ""}`,
    (nx ? [["ממשיכים ל" + b.u[R.u + 1], () => { $("ov").className = "ov"; openU(R.k, R.u + 1, 1); }]] : []).concat([["חזרה לספרים", close_, nx ? 1 : 0]]), 1);
}
function confetti() { const d = document.createElement("div"); d.className = "cf"; const C = ["#f6c453", "#3ecf8e", "#8f7bff", "#ff8a7a", "#fff3cf"]; for (let i = 0; i < 46; i++) d.innerHTML += `<i style="left:${Math.random() * 100}%;background:${C[i % 5]};animation-duration:${1.6 + Math.random() * 1.8}s;animation-delay:${Math.random() * 0.5}s"></i>`; document.body.appendChild(d); setTimeout(() => d.remove(), 4300); }
let AC; function chime(n) { try { AC = AC || new (window.AudioContext || window.webkitAudioContext)(); for (let i = 0; i < n; i++) { const o = AC.createOscillator(), g = AC.createGain(), t = AC.currentTime + i * 0.14; o.frequency.value = [659, 784, 1047][i + (n === 1 ? 1 : 0)]; g.gain.setValueAtTime(0.0001, t); g.gain.exponentialRampToValueAtTime(0.16, t + 0.02); g.gain.exponentialRampToValueAtTime(0.0001, t + 0.5); o.connect(g).connect(AC.destination); o.start(t); o.stop(t + 0.55); } } catch (e) {} }
function vib(m) { try { NB ? NB.vibrate(m) : navigator.vibrate && navigator.vibrate(m); } catch (e) {} }

/* ---------- חלונות ---------- */
let CB = [];
function ask(h, p, B, mid) { CB = B; $("ov").className = "ov on mid"; $("sh").innerHTML = `<h3>${h}</h3><p>${p}</p>` + B.map((b, i) => `<button class="big ${b[2] ? "q" : ""}" data-a="cb" data-i="${i}">${b[0]}</button>`).join(""); }
function sheet(h) { $("ov").className = "ov on"; $("sh").innerHTML = h; }
function close_() { $("ov").className = "ov"; if (R && top_().s === "rd" && R.over) back(); }
function toast(t) { const e = $("to"); e.textContent = t; e.classList.add("on"); clearTimeout(e._t); e._t = setTimeout(() => e.classList.remove("on"), 2800); }
function look() { document.documentElement.style.setProperty("--fs", SET.fs + "px"); $("rd").className = "scr" + ($("rd").classList.contains("on") ? " on" : "") + (SET.th ? " t-" + SET.th : ""); }
const seg = (a, L, v) => `<div class="seg">${L.map((x) => `<button data-a="${a}" data-v="${x[0]}" class="${String(x[0]) === String(v) ? "on" : ""}">${x[1]}</button>`).join("")}</div>`;
function aa() { sheet(`<label for="fsR">גודל האותיות</label><input type="range" id="fsR" min="18" max="44" value="${SET.fs}"><label>צבע הדף</label>${seg("th", [["", "קלף"], ["white", "לבן"], ["dark", "לילה"]], SET.th)}<button class="big" data-a="close">סגירה</button>`); $("ov").style.background = "transparent"; $("fsR").oninput = (e) => { SET.fs = +e.target.value; saveSet(); look(); }; }
function parent_() { // הגדרות – נעולות בקוד
  const A = (ok) => { if (ok) settings(); else toast("הקוד לא נכון"); };
  sheet(`<h3>להורים</h3><p>${NB || SET.pin ? "מקלידים את קוד ההורה:" : "בוחרים קוד הורה של 4 ספרות (פעם אחת):"}</p><div style="text-align:center"><input class="pin" id="pn" inputmode="numeric" maxlength="8" type="password" autocomplete="off" aria-label="קוד הורה"></div><button class="big" id="pnB">כניסה</button><button class="big q" data-a="close">ביטול</button>`);
  $("pnB").onclick = () => { const v = $("pn").value.trim(); if (NB && NB.pinOk) return A(NB.pinOk(v)); if (!SET.pin) { if (!/^\d{4,8}$/.test(v)) return toast("צריך לפחות 4 ספרות"); SET.pin = v; saveSet(); return A(true); } A(v === SET.pin); };
  $("pn").focus();
}
function settings() {
  sheet(`<h3>להורים</h3><label>כמה מהמילים צריך לשמוע כדי לאשר קריאה</label>${seg("lvl", [[25, "קל · 25%"], [35, "רגיל · 35%"], [55, "מדויק · 55%"]], SET.lvl)}<label>לסיים גם בלי שהאפליקציה שמעה</label>${seg("nv", [[1, "מותר, ומסומן"], [0, "רק בקול"]], SET.novoice ? 1 : 0)}<p style="font-size:14.5px;color:var(--dim)">זיהוי הדיבור נעשה דרך גוגל וצריך אינטרנט. הוא לא שומע כל מילה של ילד, לכן לא דורשים 100%. הוא בודק מילים, לא דיוק בניקוד.</p><button class="big" data-a="close">סגירה</button>`);
}
/* ---------- הקריאות שלי ---------- */
function log() {
  const T = today().slice().reverse(), days = [...Array(7)].map((_, i) => { const d = new Date(); d.setDate(d.getDate() - 6 + i); return d; }), M = days.map((d) => mins(LOG.filter((x) => x.dk === dk(d)))), mx = Math.max(10, ...M);
  const all = (s) => cnt(LOG, s);
  $("lgB").innerHTML = `<h2>היום</h2>` + (T.length ? T.map((x) => `<div class="row d"><span class="ck"></span><span>${esc(x.n)}<small>${x.ok === "voice" ? `נקרא בקול · נשמעו ${x.pct}%` : x.ok === "quiet" ? "תפילה בלחש" : "סומן בלי הקשבה"}</small></span><em>${mmss(x.secs)}</em></div>`).join("") : `<div class="row">עוד לא קראנו היום. פותחים ספר ומתחילים!</div>`) +
    `<h2>דקות קריאה השבוע</h2><div class="wk">${days.map((d, i) => `<div>${M[i] || ""}<i style="height:${Math.round((M[i] / mx) * 80)}%"></i>${["א", "ב", "ג", "ד", "ה", "ו", "ש"][d.getDay()]}׳</div>`).join("")}</div>` +
    `<h2>בסך הכול</h2><div class="tot"><div><b>${all("teh")}</b>פרקי תהילים</div><div><b>${all("mish")}</b>פרקי משנה</div><div><b>${all("tora") + all("navi") + all("ktuv")}</b>פרקי תנ״ך</div></div>`;
}

/* ---------- לחיצות ---------- */
const ACT = {
  back: () => back(), esh, close: close_, log: () => go({ s: "lg" }), set: parent_, aa,
  sec: (d) => openSec(d.k), open: (d) => openU(d.k, +d.u),
  bk: (d) => (BK[d.k].u.length === 1 ? openU(d.k, 0) : go({ s: "ct", k: BK[d.k].sec, b: d.k })),
  tab: (d) => { const L = CAT[d.k]; const o = { s: "ct", k: d.k, b: L.length === 1 ? L[0].k : null }; while (NAV.length > 2) NAV.pop(); NAV[1] = o; show(); $("ctB").scrollTop = 0; },
  d4: (d) => { if (d.k === "bsh") { const u = CAT.tfi[0].u.findIndex((_, i) => !doneToday("bsh", i)); return openU("bsh", Math.max(0, u)); } if (d.k === "ksm") return openU("ksm", 0); openSec(d.k); },
  grp: (d, e) => { const t = top_(), g = e.parentNode; g.classList.toggle("o"); (t.o = t.o || {})[d.i] = g.classList.contains("o"); },
  mic: () => (REC.on ? micOff() : micOn()), fin: finish,
  nxt: () => openU(R.k, R.u + 1, 1), prv: () => openU(R.k, R.u - 1, 1),
  cb: (d) => CB[+d.i][1](),
  th: (d) => { SET.th = d.v; saveSet(); look(); aa(); }, lvl: (d) => { SET.lvl = +d.v; saveSet(); settings(); }, nv: (d) => { SET.novoice = d.v === "1"; saveSet(); settings(); },
};
document.addEventListener("click", (e) => { const b = e.target.closest("[data-a]"); if (b) { ACT[b.dataset.a](b.dataset, b); return; } if (e.target === $("ov")) close_(); });
new MutationObserver(() => { if (!$("ov").classList.contains("on")) $("ov").style.background = ""; }).observe($("ov"), { attributes: true, attributeFilter: ["class"] });
document.title = NAME; look(); show();
// כניסה ישירה מהסולם: #teh / #ksm / #mish …
{ const h = location.hash.slice(1); if (SN[h]) openSec(h); else if (BK[h]) ACT.bk({ k: h }); }
try { if (window.parent !== window) window.parent.postMessage({ seferReady: 1 }, "*"); } catch (e) {}
