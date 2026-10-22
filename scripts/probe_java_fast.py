import os,subprocess
cands=[]
# 已知 opencode 装 JDK 的目录(UE_Temp 下),按深度 1-3 层找 bin/java.exe,不递归全盘
for r in [r'D:\UE_Temp\opencode',r'D:\UE_Temp',r'D:\UE_Temp\jdk26',r'C:\Program Files\Java',r'C:\Program Files\Eclipse Adoptium']:
    if not os.path.isdir(r): continue
    for dp,dn,fn in os.walk(r):
        depth=os.path.relpath(dp,r).count(os.sep)
        if depth>4: dn[:]=[]; continue
        if 'node_modules' in dp or '\\Windows\\' in dp: continue
        if 'bin' in dn and os.path.isfile(os.path.join(dp,'bin','java.exe')):
            cands.append(os.path.join(dp,'bin','java.exe'))
        if 'java.exe' in fn: cands.append(os.path.join(dp,'java.exe'))
seen=set()
def probe(j):
    if j in seen: return None
    seen.add(j)
    try:
        r=subprocess.run([j,'-version'],capture_output=True,text=True,timeout=8)
        out=(r.stderr or r.stdout).strip()
        return out.splitlines()[0].strip() if out and 'version' in out else None
    except: return None
good=[]
for j in cands:
    v=probe(j)
    if v: print(f'OK  {j}  ->  {v}'); good.append(j)
print('TOTAL_GOOD=',len(good))