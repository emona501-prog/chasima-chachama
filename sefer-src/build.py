# בונה את הנתונים של "הספרים שלי" מתוך ספרי ברסלב PRO (טקסט מילה במילה, בלי מפרשים)
import json,re,glob,sys,os
W='/home/claude/breslever-pro/www/';O=os.path.join(os.path.dirname(os.path.abspath(__file__)),'../android/app/src/main/assets/sulam/sefer/data/')
s=open('/home/claude/breslever-pro/devsrc/shell.html',encoding='utf-8').read()
urls=json.loads(re.search(r'window\.BOOK_DATA_URLS=(\[.*?\])',s).group(1))
B=json.loads(re.search(r'id="bookcfg">(.*?)</script>',s,re.S)[1])['books']
D={};a=[]
for u in urls:
    d=json.load(open(W+u,encoding='utf-8'));v=int(re.search(r'_V(\d+)',u)[1]);D[v]=d
    for q in d:
        for c in q.get('c',[]):
            for it in c.get('i',[]):
                b=it.get('b')
                if isinstance(b,dict) and '@' in b: it['b']=a[b['@']]
                else: a.append(b)
strip=lambda t:re.sub('<[^>]+>','',t)
nn=lambda t:re.sub('[\u0591-\u05bd\u05bf-\u05c7]','',strip(t))
def html(t):
    t=t.replace('&nbsp;',' ').replace('&nbsp',' ')
    t=re.sub(r'<small[^>]*>','<small>',t); t=re.sub(r'<span class="alt">(.*?)</span>',r'\1',t,flags=re.S)
    t=re.sub(r'<(/?)(?!/?(?:b|small|br)\b)[^>]*>','',t); t=re.sub(r'<b [^>]*>','<b>',t)
    t=re.sub(r'\s*\((?:פ|ס)\)\s*',' ',t); t=re.sub(r"(?<=[\u05b0-\u05ea])-(?=[\u05d0-\u05ea])",'־',t)
    return re.sub(r'[ \t\n]+',' ',t).strip()
wc=lambda t:len(re.sub('<small>.*?</small>',' ',t).replace('־',' ').split())
rep=[]
def verses(ch,num=True):
    out=[]
    for it in ch['i']:
        n=it.get('n') or ''
        for x in it.get('b') or []:
            if not isinstance(x,list) or len(x)<2 or not isinstance(x[1],str): continue
            k=x[0]
            if k not in('p','h','H','sl'): rep.append((k,nn(str(x[1]))[:60])); continue
            t=html(x[1])
            if not nn(t).strip(): continue
            if k!='p': out.append(['',t,1]); continue
            P=re.split(r'\{([א-ת]{1,3})\}',t)
            out.append([n if num else '',P[0].strip(),0]); n=''
            for j in range(1,len(P),2): out.append([P[j],P[j+1].strip(),0])
    return [v for v in out if nn(v[1]).strip()]
CAT={};N={}
def put(key,groups):
    """groups=[(title,[(unit title,verses)])] """
    U=[];G=[]
    for t,us in groups:
        G.append([t,len(U),len(us)]);U+=[[x[0],x[1]] for x in us]
    js='SD(%s,%s);\n'%(json.dumps(key),json.dumps(U,ensure_ascii=False,separators=(',',':')))
    open(O+key+'.js','w',encoding='utf-8').write(js)
    N[key]=[u[0] for u in U]; return G
heb=lambda t:nn(t).strip()
def simple(key,v,num=True,gt=None):
    return put(key,[(heb(q.get('short','')) if gt is None else gt,[(heb(c['t']),verses(c,num)) for c in q['c'] if 'הפטר' not in heb(c['t'])]) for q in D[v]])
def parts(title,vs,lim=420):
    out=[];cur=[];w=0
    for x in vs:
        k=wc(x[1])
        if cur and x[2]!=1 and w+k*.5>lim: out.append(cur);cur=[];w=0
        cur.append(x);w+=k
    if cur:
        if w<140 and out: out[-1]+=cur
        else: out.append(cur)
    H='א ב ג ד ה ו ז ח ט י יא יב יג יד טו טז יז יח יט כ כא כב כג כד כה כו כז כח כט ל לא לב לג לד לה לו לז לח לט מ מא מב מג מד מה מו מז מח מט נ'.split()
    return [(title,out[0])] if len(out)==1 else [('%s · חלק %s'%(title,H[i]),p) for i,p in enumerate(out)]
def book(sec,key,name,G,**k): CAT.setdefault(sec,[]).append(dict(k=key,n=name,g=G,u=N[key],**k))
# תורה
for v,n in zip((59,78,79,80,81),('בראשית','שמות','ויקרא','במדבר','דברים')): book('tora','to%d'%v,n,simple('to%d'%v,v))
Nv=[(87,),(88,),(89,),(90,),(91,),(92,),(93,),(148,),(149,)]; TA=[150,151,94,95,152,96,97,98,99,100,101,102]
for v in (87,88,89,90,91,92,93,148,149)+tuple(TA): book('navi','nv%d'%v,B[v]['title'],simple('nv%d'%v,v,gt=''),s='תרי עשר' if v in TA else 'נביאים')
for v in (104,153,105,106,154,107,155,156,108,109,157,158): book('ktuv','kt%d'%v,B[v]['title'].split(' ·')[0],simple('kt%d'%v,v,gt=''))
book('teh','teh','תהילים',simple('teh',103))
# משנה
SED=[('זרעים',159,169),('מועד',170,181),('נשים',182,188),('נזיקין',189,198),('קדשים',199,209),('טהרות',210,221)]
for sn,x,y in SED:
    for v in range(x,y+1): book('mish','ms%d'%v,re.sub('^מסכת ','',B[v]['title']),simple('ms%d'%v,v,gt=''),s='סדר '+sn)
# תיקון הכללי
book('tik','tik','תיקון הכללי',simple('tik',23,gt=''))
# תפילות
S=D[49];gi={heb(q['short']):q for q in S}
sh=[]
for sec,skip in(('סדר השכמת הבוקר',()),('תפילת שחרית לימי החול',('סדר הנחת תפילין',))):
    us=[(heb(c['t']),verses(c,False)) for c in gi[sec]['c'] if heb(c['t']) not in skip]
    sh.append((sec,us))
book('tfi','bsh','ברכות השחר',put('bsh',[('',sh[0][1])]))
book('tfi','shr','שחרית',put('shr',[('',sh[1][1])]))
ks=D[30][0]['c'][0]; book('tfi','ksm','קריאת שמע שעל המיטה',put('ksm',[('',[('קריאת שמע שעל המיטה',verses(ks,False))])]))
# ברכות
OPT={'זימון':'זימון','על הנסים - חנוכה ופורים':'על הנסים – בחנוכה ובפורים','יעלה ויבוא - ראש חודש ומועדים':'יעלה ויבוא – בראש חודש ובחג','ברכת האורח':'ברכת האורח'}
bh=[];am=None
for c in D[7][0]['c']:
    t=heb(c['t']);vs=verses(c,False)
    if vs and re.fullmatch(r'<small>.*?</small>',vs[0][1]) : vs=vs[1:]
    if t.startswith('ברכת מעין'): am=vs;continue
    if t in OPT: bh.append(['',OPT[t],2,[re.sub(r'^<small>(.{30,})</small>$',r'\1',v[1],flags=re.S) for v in vs]])
    else: bh.append(['',t,1]);bh+=vs
book('bra','bhm','ברכת המזון',put('bhm',[('',[('ברכת המזון',bh)])]))
book('bra','ham','על המחיה',put('ham',[('',[('על המחיה (ברכה מעין שלוש)',am)])]))
nf=[it for q in D[66] for c in q['c'] for it in c['i'] if 'נפשות' in nn(' '.join(x[1] for x in it['b']))]
book('bra','brn','בורא נפשות',put('brn',[('',[('בורא נפשות',verses({'i':nf},False))])]))
bn=[it for q in D[66] for c in q['c'] for it in c['i'] if it not in nf]
book('bra','bhn','ברכות הנהנין',put('bhn',[('',[('ברכות הנהנין',verses({'i':bn},False))])]))
# סיפורי מעשיות
q=D[2][1];g=[]
for c in q['c']:
    t=heb(c['t']).replace('בתמלך','בת מלך').replace('מבןמלך','מבן מלך').replace('ובןשפחה','ובן שפחה').replace('מבעלתפלה','מבעל תפלה'); g.append((t,parts(t.split(' – ')[0],verses(c,False))))
book('sip','sip','סיפורי מעשיות',put('sip',g))
q=D[2][3]; book('sip','sik','סיפורים קצרים ומשלים',put('sik',[('',[(heb(c['t']),verses(c,False)) for c in q['c']])]))
# שמות הצדיקים
g=[]
for c in D[6][0]['c']: g.append((heb(c['t']),parts(heb(c['t']),verses(c,False),300)))
book('tzd','tzd','שמות הצדיקים',put('tzd',g))
# הלכות – שולחן ערוך אורח חיים, סימנים שמתאימים לילד
HAL=json.load(open(''+os.path.dirname(os.path.abspath(__file__))+'/hal.json')) if os.path.exists(''+os.path.dirname(os.path.abspath(__file__))+'/hal.json') else {}
sim={re.match(r'סימן (\S+)',heb(c['t']))[1]:c for q in D[136] for c in q['c']}
if HAL:
    g=[]
    for t,L in HAL: g.append((t,[(heb(sim[x]['t']).replace("''",'״'),[[v[0],re.sub(r'\s*\([א-ת]{1,2}\)','',v[1]),v[2]] for v in verses(sim[x])]) for x in L]))
    book('hal','hal','שולחן ערוך',put('hal',g))
json.dump(dict(N=0),open('/dev/null','w'))
open(O+'cat.js','w',encoding='utf-8').write('window.CAT='+json.dumps(CAT,ensure_ascii=False,separators=(',',':'))+';\n')
from collections import Counter
print('dropped',Counter(k for k,_ in rep));print([r for r in rep][:12])
print({k:len(v) for k,v in CAT.items()});print(sum(os.path.getsize(f) for f in glob.glob(O+'*'))/1e6,'MB')
