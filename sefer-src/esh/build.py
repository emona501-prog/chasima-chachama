"""האש שלי לספרייה של דניאל: לוקח את www/esh/index.html של ברסלב PRO ומוסיף הפתעות של דניאל.
שימוש: python3 sefer-src/esh/build.py <נתיב ל-breslever-pro>/www/esh/index.html
בלי קישורים החוצה: הערוץ נפתח רק דרך "השירים" של הנגן (Sulam.openSongs)."""
import re, sys
s = open(sys.argv[1], encoding='utf-8').read()
def rep(a, b, n=1):
    global s
    assert s.count(a) == n, (s.count(a), a[:90]); s = s.replace(a, b)
# --- קישורים: רק השירים, בתוך הנגן ---
i = s.index('<a href="https://emona501-prog.github.io/breslever-pro/get.html"'); j = s.index('<a href="https://www.youtube.com/', i)
s = s[:i] + s[j:]
s, n = re.subn(r'<a href="https://www\.youtube\.com/[^>]*>(.*?)</a>', lambda m: '<button class="go" id="sng">' + m[1].replace('ערוץ גאולה וישועה', 'השירים של אבא').replace('השירים ביוטיוב', 'נפתח בתוך הנגן') + '</button>', s, flags=re.S); assert n == 1
i = s.index('<button class="go" id="shr">'); j = s.index('</button>', i) + 9; s = s[:i] + s[j:]
i = s.index("$('shr').onclick"); j = s.index('\n', i); s = s[:i] + "$('sng').onclick=songs;" + s[j:]
rep('aria-label="קישורים ושיתוף"', 'aria-label="השירים של אבא"')
i = s.index('<button id="lnk"'); j = s.index('<svg', i); k = s.index('</svg>', j) + 6
s = s[:j] + '<svg viewBox="0 0 24 24"><path d="M9 18V5.5l11-2V16"/><circle cx="6.5" cy="18" r="2.6"/><circle cx="17.5" cy="16" r="2.6"/></svg>' + s[k:]
rep("'השירים ביוטיוב · גררו כדי לסובב'", "'השירים של אבא · גררו כדי לסובב'"); rep("b:'לחצו כדי להיכנס לערוץ'", "b:'לחצו כדי לפתוח את השירים'")
rep("go:()=>document.querySelector('#links a[href*=youtube]').click()}", 'go:songs}')
i = s.index(",bk:{t:['בְּרֶסְלֶב PRO'"); j = s.index('}};', i); s = s[:i] + s[j + 1:]
# --- יציאה: גם מהאש הראשית יש חזרה לספרייה ---
rep("$('back').classList.toggle('off',!st.path.length);", "$('back').classList.remove('off');")
rep("$('back').onclick=back;", "const out=()=>{if(busy)return;if($('links').classList.contains('on')||sayEnd||st.path.length)back();else window.eshClose()};window.eshBack=out;$('back').onclick=out;")
rep("else if(e.key==='Escape')back()", "else if(e.key==='Escape')out()")
# --- דניאל מתחבא באשים ---
rep("for(const o of['yt','bk'])PL[k+o]={", "{PL[k+'dan']={...PL[k]};for(const o of['yt'])PL[k+o]={")
rep("obj:o==='yt'?'dj':'bk',go:o},...near(k).slice(1)]}}", "obj:'dj',go:o},...near(k).slice(1)]}}}")
rep("const SEQ=['','','','yt','','','bk','','',''];", "const SEQ=['','','dan','','','','dan','','yt','dan','','','','dan',''];")
rep("const dvShow=()=>{", "const dvShow=()=>{if(st.place.endsWith('dan'))return danShow();")
rep("f={...f,go2:SEQ[dn++%SEQ.length]};", "{f={...f,go2:SEQ[dn++%SEQ.length]};if(f.go2==='dan')dnI++}")
c = s.count("$('dv').className=''"); assert c == 3, c
s = s.replace("$('dv').className=''", 'hid()')
rep("let tips=3;", r"""let tips=3;
function songs(){try{window.Sulam.openSongs()}catch(e){}}
function hid(){$('dv').className='';$('dan').className=''}
const D='../../',DAN=[['img/kidD_top.png','קוֹפֵץ מִשִּׂמְחָה'],['img/waitD.jpg','לוֹמֵד תּוֹרָה'],['img/kidD.png','מְטַפֵּס לְמַעְלָה לְמַעְלָה'],['icd/sister.jpg','הָאָח הַגָּדוֹל שֶׁל חֵן'],['img/topD.jpg','עִם הַכֶּתֶר'],['icd/hasaga.jpg','יֵשׁ לוֹ רַעֲיוֹן'],['icd/kibud.jpg','מְכַבֵּד אַבָּא וְאִמָּא'],['img/modehD.jpg','מוֹדֶה אֲנִי'],['icd/brachot.jpg','מְבָרֵךְ בְּכַוָּנָה'],['icd/top.jpg','אֵיזוֹ חֲגִיגָה']];
let found=[];try{found=JSON.parse(localStorage.getItem('esh_dan'))||[]}catch(e){}
let dnI=found.length-1;                                         // ממשיכים מהתמונה הבאה שעוד לא נמצאה
function danShow(){const i=((dnI%DAN.length)+DAN.length)%DAN.length,[src,t]=DAN[i],b=$('dan');if(!found.includes(i)){found.push(i);try{localStorage.setItem('esh_dan',JSON.stringify(found))}catch(e){}}
 b.innerHTML='<div class="'+(/png$/.test(src)?'cut':/icd/.test(src)?'rnd':'pic')+'"><img alt="דניאל" src="'+D+src+'"></div><b>'+(i%2?'דָּנִיֵּאל צַדִּיק':'דָּנִיֵּאל הַצַּדִּיק')+'</b><span>'+t+'</span><small>'+(found.length>=DAN.length?'מצאת את כל התמונות!':'מצאת '+found.length+' מתוך '+DAN.length+' תמונות')+'</small>';void b.offsetWidth;b.className='on'}""")
rep('<div id="dv" aria-live="polite"></div>', '<div id="dv" aria-live="polite"></div>\n<div id="dan" aria-live="polite"></div>')
rep('</style>\n</head>', """#dan{position:fixed;left:0;right:0;top:calc(64px + env(safe-area-inset-top));height:56vh;display:flex;flex-direction:column;align-items:center;justify-content:center;text-align:center;pointer-events:none;opacity:0;visibility:hidden;color:#ffe3a8;text-shadow:0 0 .12em #ffb347aa,0 0 .5em #ff7a1a99,0 1px .3em #000,0 0 1em #000}
#dan.on{opacity:1;visibility:visible;transition:opacity .8s .3s}
#dan>div{animation:dnf 3.4s ease-in-out infinite alternate}#dan.on>div img{animation:dnp .9s .35s cubic-bezier(.2,1.5,.4,1) both}
#dan img{display:block}#dan .cut img{height:36vh;filter:drop-shadow(0 0 14px #ffb347) drop-shadow(0 0 34px #ff6a1a99)}
#dan .pic img{height:34vh;max-width:74vw;object-fit:cover;border-radius:26px;border:3px solid #ffd27a;box-shadow:0 0 34px #ff7a1acc}
#dan .rnd img{width:min(56vw,28vh);height:min(56vw,28vh);object-fit:cover;border-radius:50%;clip-path:circle(48.5%);filter:none}#dan .rnd{border-radius:50%;box-shadow:0 0 36px #ff7a1acc}
#dan b{font-weight:500;font-size:min(12vw,6vh,54px);line-height:1.35;margin-top:1vh}#dan span{font-size:min(6vw,3.2vh,27px);line-height:1.35}
@keyframes dnp{from{transform:scale(.1) rotate(-14deg);opacity:0}to{transform:none;opacity:1}}@keyframes dnf{from{transform:translateY(-5px)}to{transform:translateY(7px)}}
</style>
</head>""")
rep('הדפדפן הזה לא תומך בתלת-ממד. נסו לפתוח בכרום מעודכן.', 'המכשיר הזה לא תומך בתלת-ממד.')
# --- קשר עם הספרייה (גם אם אין תלת-ממד במכשיר) ---
rep('</body>', """<script>
window.eshClose=()=>{try{parent.postMessage({eshClose:1},'*')}catch(e){}};
addEventListener('message',e=>{if(e.source===parent&&e.data&&e.data.eshBack)(window.eshBack||window.eshClose)()});
if(!window.eshBack){const b=document.getElementById('back');const q=document.getElementById('pst');q&&q.remove();b.classList.remove('off');b.style.zIndex=9;b.onclick=window.eshClose}
</script>
</body>""")
s = re.sub(r'<meta property="og:[^>]*>', '', s)
left = [u for u in re.findall(r'https?://[^\s"\'<>)]+', s) if 'w3.org' not in u]; assert not left, left
open('android/app/src/main/assets/sulam/sefer/esh/index.html', 'w', encoding='utf-8').write(s)
print('ok', len(s))
