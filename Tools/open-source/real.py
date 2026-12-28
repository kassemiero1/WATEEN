"""Compares every line of the public copy with the days in a WHOOP export, on this machine only.

Usage: python3 -I real.py <public copy> <unzipped WHOOP export>. A line with 3 or more values of one
real day is printed; 4 or more is worth a look. Keep the export outside both repositories."""
import csv,glob,re,os,sys
T,W=sys.argv[1:3]
rows=[]
for f in glob.glob(W+'/**/*.csv',recursive=True):
    if 'journal' in f: continue
    for r in csv.DictReader(open(f)):
        v=set()
        for k,x in r.items():
            if not isinstance(x,str) or not k: continue
            if re.fullmatch(r'\d+(\.\d+)?',x):
                n=float(x)
                if n>21 and n not in(24,25,30,40,50,60,70,80,90,95,100): v.add(x.rstrip('0').rstrip('.') if '.' in x else x)
                if '(min)' in k and n>60: v.add(f'{int(n)//60}:{int(n)%60:02}')
                if '.' in x: v.add(x)
            m=re.fullmatch(r'\d{4}-\d\d-\d\d (\d\d):(\d\d):\d\d',x)
            if m: v.add(f'{int(m[1])%12 or 12}:{m[2]}')
        rows.append((os.path.basename(f)[:8]+' '+str(r.get('Cycle start time'))[:10],v))
out=[]
for p,_,fs in os.walk(T):
    if '.git' in p: continue
    for f in fs:
        if not f.endswith(('.kt','.swift','.js','.py','.md','.xcstrings')): continue
        L=open(p+'/'+f,errors='replace').read().split('\n')
        for i in range(len(L)):
            t=re.sub(r'0x\w+|\d_\d[\d_]*|M\d[^"]*Z','',' '.join(L[i:i+2]))[:1500]
            n=set(re.findall(r'(?<![\w.:])\d+(?::\d\d|\.\d+)?(?![\w:])',t))
            if len(n)>45: continue
            for d,v in rows:
                c=n&v
                if len(c)>=3: out.append((len(c),(p+'/'+f)[-55:],i+1,d,sorted(c)))
seen=set()
for o in sorted(out,key=lambda o:-o[0]):
    if (o[1],o[2]) in seen or (o[1],o[2]-1) in seen: continue
    seen.add((o[1],o[2])); print(*o)
