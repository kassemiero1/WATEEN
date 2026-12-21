import json,csv,datetime as dt,sys
TZ=dt.timezone(dt.timedelta(hours=3)); A=978307200
B=(__import__('os').environ.get('WATEEN_DATA','data').rstrip('/')+'/')
n=json.load(open(B+'bk19/band/nights.json')); d=json.load(open(B+'bk19/band/days.json'))
t=lambda x: dt.datetime.fromtimestamp(x+A,TZ)
W=list(csv.DictReader(open(B+'wh19/physiological_cycles.csv')))
S=list(csv.DictReader(open(B+'wh19/sleeps.csv')))
p=lambda s: dt.datetime.strptime(s,'%Y-%m-%d %H:%M:%S').replace(tzinfo=TZ)
print('WATEEN nights')
for x in n:
    m=x.get('minutes')
    print(t(x['inBed']).strftime('%m-%d %H:%M'), t(x['outOfBed']).strftime('%H:%M'), 'asleep',x['asleepMinutes'],'rhr',round(x['restingHR'],1),'hrv',round(x['rmssd'],1),'rr',round(x['respiratoryRate'] or 0,1),'temp',round(x.get('skinTemp') or 0,2),'min',m)
print('WATEEN days')
for x in d: print(t(x['day']).strftime('%m-%d'), {k:v for k,v in x.items() if k!='day'})
print('WHOOP cycles')
for r in W: print(r['Cycle start time'][5:16],'rec',r['Recovery score %'],'rhr',r['Resting heart rate (bpm)'],'hrv',r['Heart rate variability (ms)'],'temp',r['Skin temp (celsius)'],'strain',r['Day Strain'],'kcal',r['Energy burned (cal)'],'sleep',r['Sleep onset'][5:16],r['Wake onset'][11:16],'asleep',r['Asleep duration (min)'],'L/D/R/W',r['Light sleep duration (min)'],r['Deep (SWS) duration (min)'],r['REM duration (min)'],r['Awake duration (min)'],'rr',r['Respiratory rate (rpm)'],'perf',r['Sleep performance %'])
print('WHOOP sleeps')
for r in S: print(r['Sleep onset'][5:16],r['Wake onset'][11:16],'nap' if r['Nap']=='true' else '   ','asleep',r['Asleep duration (min)'],'L/D/R/W',r['Light sleep duration (min)'],r['Deep (SWS) duration (min)'],r['REM duration (min)'],r['Awake duration (min)'])
