"""First step of the public copy: takes the files that go in, and drops comment sentences with names, dates or readings.

Usage: python3 export.py <WATEEN checkout> <new empty folder>. What it removed is listed next to that folder.
The steps after it are by hand: docs/handover/OPEN_SOURCE_COPY.md."""
import re,os,shutil,subprocess,sys
SRC,OUT=[os.path.abspath(p) for p in sys.argv[1:3]]
os.makedirs(OUT)
KEEP=('Packages/','Shared/','Wateen/','WateenWidget/','WateenUITests/','connector/','wateen-android/','Tools/FakeBand/','Tools/intro-art/','Tools/badge-art/','docs/strings/','docs/arabic-style.md','project.yml','.gitignore')
DROP=('wateen-android/app/src/main/assets/pairing/','Wateen/Resources/Pairing/','Wateen/Resources/Assets.xcassets/Intro/','Wateen/Resources/Assets.xcassets/BandRender.imageset/band_render.png')
files=[f for f in subprocess.run(['git','-C',SRC,'ls-files'],capture_output=True,text=True).stdout.split('\n') if f.startswith(KEEP) and not f.startswith(DROP)]
SENS=re.compile(r"\b[Rr]ecordings?\b.{0,24}\d\d|\bREC[- ]\d|\b\d\d-\d\d-\d\d\b|WHOOP(?:.s)? (?:recording|screenshot|page)|(?:recording|screenshot)s? (?:of|from) WHOOP|Mazen|مازن|\b\d{1,2}(?:-\d{1,2})? (?:Nov|Dec|November|December)\b|\b(?:Nov|Dec|November|December) 20\d\d|\b2026-1[12]-\d\d|IMG_\d|\b[Hh]is\b|\b[Hh]im\b|\b[Hh]e\b|\b[Pp]ass \d\b")
removed=[]; changed=[]
SOFT=re.compile(r"leave-one|held[- ]out|\bmiss(?:ed)?\b|\bnever saw\b|\bper-night\b|every night\)|[Rr]eplayed|\d ?(?:->|→) ?\d|\d[\d.:]* (?:min|ms|points?)\b.*\b(?:was|from|instead|before|WHOOP|Whoop)|(?:WHOOP|Whoop)\b[^.]*\b(?:said|gave|showed|read|found|counted|ended|logged)\b|full days\b")
def scrub(t,f):
    """t: comment text without markers, newlines kept. Drops parentheses, then sentences, that carry personal readings or dates."""
    if not SENS.search(t): return t
    prev=None
    while prev!=t:
        prev=t
        t=re.sub(r'\s*\(([^()]*)\)',lambda m:'' if SENS.search(m[1]) else m[0],t)
    if not SENS.search(t): return t
    parts=re.split(r'(?<=[.!?;:])(?<!al\.)(?<!e\.g\.)(?<!vs\.)(\s+)(?=[A-Z("`]|\d)',t)
    out=''
    for i in range(0,len(parts),2):
        s=parts[i]; gap=parts[i+1] if i+1<len(parts) else ''
        if SENS.search(s) or SOFT.search(s) or re.match(r'^[a-z\d.)]',s) and i: removed.append((f,re.sub(r'\s+',' ',s))); out+= '\n' if '\n' in gap and not out.endswith('\n') else ''
        else: out+=s+gap
    return out
def swift(src,f):
    L=src.split('\n'); out=[]; i=0
    while i<len(L):
        m=re.match(r'^(\s*)(///|//)(?!/)( ?)',L[i])
        if m:
            ind,mk=m[1],m[2]; j=i; body=[]
            while j<len(L):
                n=re.match(r'^(\s*)(///|//)(?!/)',L[j])
                if not n or n[1]!=ind or n[2]!=mk: break
                body.append(L[j][n.end():]); j+=1
            t='\n'.join(body); s=scrub(t,f)
            if s==t: out+=L[i:j]
            else:
                changed.append((f,s))
                ls=[re.sub(r'\s+$','',x) for x in s.split('\n')]
                while ls and not ls[0].strip(): ls.pop(0)
                while ls and not ls[-1].strip(): ls.pop()
                ls=[x if x.startswith(' ') or not x else ' '+x for x in ls]
                ls=[x for k,x in enumerate(ls) if x.strip() or (k and ls[k-1].strip() and '' in body)]
                out+=[ind+mk+x for x in ls]
            i=j; continue
        m=re.match(r'^(.*?\S)(\s+//+ ?)(?!/)(.*)$',L[i])
        if m and SENS.search(m[3]) and m[1].count('"')%2==0:
            s=scrub(m[3],f).strip(); out.append(m[1]+(m[2]+s if s else ''))
        else: out.append(L[i])
        i+=1
    return '\n'.join(out)
def kdoc(src,f):
    def one(m):
        t=m[2]; lines=[re.sub(r'^\s*\* ?','',x) if k else x for k,x in enumerate(t.split('\n'))]
        body='\n'.join(lines).strip(); s=scrub(body,f)
        if s==body: return m[0]
        changed.append((f,s)); s=s.strip()
        if not s: return ''
        L=s.split('\n'); ind=m[1]
        return ind+'/** '+s+' */'+m[3] if len(L)==1 else ind+'/**\n'+'\n'.join(ind+' * '+x for x in L)+'\n'+ind+' */'+m[3]
    return re.sub(r'(?m)^([ \t]*)/\*\*(.*?)\*/([ \t]*\n)',one,src,flags=re.S)
for f in files:
    p=f'{SRC}/{f}'; q=f'{OUT}/{f}'; os.makedirs(os.path.dirname(q),exist_ok=True); shutil.copyfile(p,q)
    if f.endswith('.swift'): 
        s=open(p).read(); open(q,'w').write(swift(s,f))
    if f.endswith('.kt'):
        s=open(p).read(); open(q,'w').write(swift(kdoc(s,f),f))
open(OUT+'-removed.txt','w').write('\n'.join(f'{a}: {b}' for a,b in removed))
open(OUT+'-changed.txt','w').write('\n\n'.join(f'## {a}\n{b.strip()}' for a,b in changed))
print(len(files),'files; sentences removed',len(removed))
