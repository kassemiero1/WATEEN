"""Lists what must not be in the public copy: names, dates, readings in comments, other projects' code, keys, local paths.

Usage: python3 scan.py <public copy>. Read every hit; test dates and "made-up data" lines are fine."""
import os,re,sys
T=sys.argv[1]
P={'name':r'(?i)mazen|مازن|kassem(?!iero1/(?:WATEEN-OPEN-SOURCE-|wateen-open-source-))',
'date':r'\b\d{1,2}(?:-\d{1,2})? (?:Nov|Dec|November|December)\b(?! ·)|\b(?:Nov|Dec|November|December) 20\d\d|\b2026-1[12]-\d\d|2026(?:, ?month: ?|, )1[12]\b',
'person':r'\b[Hh]is\b|\b[Hh]im\b|\bhe (?:woke|slept|was|said)\b|\b[Pp]ass \d\b|(?:recording|screenshot)s? (?:of|from) WHOOP|WHOOP(?:.s)? (?:recording|screenshot)|leave-one|[Rr]eplayed|\breal (?:night|data|backup)|(?:his|your|the) backup of',
'whoopval':r'(?:WHOOP|Whoop)(?:\'s)? ?\(?\d|(?:WHOOP|Whoop) (?:said|gave|showed|read|found|counted|ended|logged) ',
'third':r'(?i)noop\.1|openstrap\.1|stageNOOP|NOOP detection|NOOP-style|"NOOP|"OpenStrap',
'secret':r'(?i)-----BEGIN|AIza[0-9A-Za-z_-]{20}|sk-ant-[a-z0-9]{8}|ghp_[A-Za-z0-9]{10}|password\s*=\s*"[^"]+"|@gmail|@icloud',
'path':r'/tmp/claude|/root/|claude\.ai/code/session|scratchpad'}
n=0
for d,_,fs in os.walk(T):
    if '/.git' in d or '/build' in d: continue
    for f in fs:
        if not f.endswith(('.swift','.kt','.kts','.py','.md','.yml','.json','.js','.xml','.plist','.sh','.txt','.xcstrings','.html','.ts','.toml','.svg')): continue
        for i,l in enumerate(open(f'{d}/{f}',errors='replace')):
            for k,p in P.items():
                m=re.search(p,l)
                if m: n+=1; print(f"{k}\t{(d+'/'+f)[len(T)+1:].replace('src/commonMain/kotlin/com/wateen/','…')}:{i+1}\t{l.strip()[max(0,m.start()-90-len(l)+len(l.lstrip())):][:230]}")
print(n,'hits')
