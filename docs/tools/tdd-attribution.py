# -*- coding: utf-8 -*-
"""行级 + 方法级 TDD 归属（规则 B：写下这行时，覆盖它的测试是否已存在）"""
import json,os,re,subprocess
from collections import defaultdict
S=os.path.dirname(os.path.abspath(__file__))
def sh(a): return subprocess.run(a,capture_output=True,text=True,encoding='utf-8',errors='ignore').stdout

meta={}
for line in sh(['git','log','--all','--format=%H\x01%ct\x01%an\x01%s']).strip().split('\n'):
    h,ct,an,s=line.split('\x01',3); meta[h]=(int(ct),an,s)

# 每个测试文件最早出现时间（含所有分支）
test_first={}
cur=None
for line in sh(['git','log','--all','--reverse','--diff-filter=A','--name-only','--format=\x02%ct']).split('\n'):
    line=line.rstrip()
    if line.startswith('\x02'): cur=int(line[1:])
    elif line.strip():
        b=os.path.basename(line.strip())
        if (b.endswith('Test.java') or b.endswith('.test.js')) and b not in test_first:
            test_first[b]=cur

rows=json.load(open(S+'/rows.json',encoding='utf-8'))
# 当前所有测试文件内容，用于"内容提及类名"的关联
tests={}
for root,d,files in os.walk('.'):
    if 'node_modules' in root or '/target' in root: continue
    for f in files:
        p=(os.path.join(root,f).replace('\\','/'))[2:]
        if ('/src/test/java/' in p and f.endswith('.java')) or f.endswith('.test.js'):
            try: tests[f]=open(p,encoding='utf-8',errors='ignore').read()
            except: pass

def t_test(base):
    """覆盖该类的最早测试出现时间"""
    cands=[]
    for name in (base+'Test.java', base+'SliceTest.java', base+'ImplTest.java', base+'.test.js'):
        if name in test_first: cands.append(test_first[name])
    for tf,txt in tests.items():
        if re.search(r'\b'+re.escape(base)+r'\b',txt) and tf in test_first:
            cands.append(test_first[tf])
    return min(cands) if cands else None

# 用户指定例外：scaffold 分支 + 合并提交的前端代码算无 TDD，request.js 绿灯除外
scaffold=set(sh(['git','log','--format=%H','origin/feature/frontend-scaffold','^master']).split())
merge=set(sh(['git','log','--format=%H','--grep=合并前端项目到 master']).split())
legacy=scaffold|merge
green_req={h for h in scaffold if '补全 request' in meta.get(h,(0,'',''))[2]}
legacy-=green_req

line_commit={}; agg=defaultdict(lambda:defaultdict(int))
for r in rows:
    p=r['p']; base=os.path.basename(p).rsplit('.',1)[0]
    tt=t_test(base)
    out=sh(['git','blame','--line-porcelain',p]); cur=None; n=0; d={}
    for line in out.split('\n'):
        m=re.match(r'^([0-9a-f]{40}) \d+ (\d+)',line)
        if m: cur=m.group(1); n=int(m.group(2))
        elif line.startswith('\t'):
            code=line[1:].strip()
            if not code or code.startswith(('//','*','/*','<!--')): continue
            ct=meta.get(cur,(0,'',''))[0]
            if cur in legacy: k='NONE'
            elif cur in green_req: k='TDD'
            elif tt is None: k='NONE'
            elif ct>=tt: k='TDD'
            else: k='NONE'
            d[n]=k; agg[r['kind']][k]+=1
    line_commit[p]=d
json.dump({k:dict(v) for k,v in agg.items()},open(S+'/agg3.json','w',encoding='utf-8'),ensure_ascii=False)
json.dump(line_commit,open(S+'/line3.json','w',encoding='utf-8'))
print('===== 行级（规则 B）=====',flush=True)
G=defaultdict(lambda:[0,0])
for kind,d in agg.items():
    tot=sum(d.values()); tdd=d.get('TDD',0); G['ALL'][0]+=tdd; G['ALL'][1]+=tot
    print('%s: %d/%d 行有 TDD 证据 (%.1f%%)' % (kind,tdd,tot,100*tdd/tot),flush=True)
print('全项目: %d/%d 行 (%.1f%%)' % (G['ALL'][0],G['ALL'][1],100*G['ALL'][0]/G['ALL'][1]),flush=True)

import xml.etree.ElementTree as ET
srcmap=defaultdict(list)
for f in ['elm-app/target/site/jacoco-aggregate/jacoco.xml','elm-app/target/site/jacoco/jacoco.xml']:
    for c in ET.parse(f).getroot().iter('class'):
        sf=c.get('sourcefilename')
        if sf: srcmap[sf].extend([(int(m.get('line')),m.get('name')) for m in c.findall('method') if m.get('line')])
path_of={os.path.basename(r['p']):r['p'] for r in rows if r['kind'].startswith('后端')}
tot_m=tdd_m=0; bad=[]
for sf,ms in srcmap.items():
    p=path_of.get(sf)
    if not p or p not in line_commit: continue
    d={int(k):v for k,v in line_commit[p].items()}; ms=sorted(set(ms))
    for i,(ln,name) in enumerate(ms):
        end=ms[i+1][0]-1 if i+1<len(ms) else 10**9
        ks=[v for k,v in d.items() if ln<=k<=end]
        if not ks: continue
        tot_m+=1
        if sum(1 for k in ks if k=='TDD')*2>len(ks): tdd_m+=1
        else: bad.append(sf+'::'+name)
print('\n===== 方法级（后端）=====',flush=True)
print('可判定方法 %d 个，有 TDD 证据 %d 个 (%.1f%%)' % (tot_m,tdd_m,100*tdd_m/tot_m),flush=True)
print('无证据：'+', '.join(sorted(bad)),flush=True)
