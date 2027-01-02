import csv,datetime as D,collections
Z=10800; P=lambda q:D.datetime.strptime(q,'%Y-%m-%d %H:%M:%S').replace(tzinfo=D.timezone.utc).timestamp()-Z
f=lambda t:D.datetime.fromtimestamp(t+Z,D.timezone.utc).strftime('%d %b %H:%M')
W=[(P(r['Sleep onset']),P(r['Wake onset']),r['Nap']) for r in csv.DictReader(open('wh/sleeps.csv')) if r['Wake onset']]
T=[];M=[];H=[]
for l in open('trial/raw.csv'):
    p=l.split(','); T.append(int(p[0])); M.append(p[4]); H.append(p[1])
def side(i,step):
    c=collections.Counter(); k=i
    while 0<=k<len(T) and abs(T[k]-T[i])<=120: c[M[k] or '-']+=1; k+=step
    return c
tab=collections.Counter()
for i in range(1,len(T)):
    g=T[i]-T[i-1]
    if g<=1200: continue
    a=side(i-1,-1); b=side(i,1); A=a['2']>.5*sum(a.values()); B=b['2']>.5*sum(b.values())
    s=sum(max(0,min(T[i],y)-max(T[i-1],x)) for x,y,_ in W)/g
    tab[(A,B,'asleep' if s>.9 else 'awake' if s<.1 else 'partly')]+=1
    if A or B: print(f(T[i-1]),f(T[i]),g//60,'min',dict(a),dict(b),'WHOOP asleep %.0f%%'%(100*s))
print(tab)
