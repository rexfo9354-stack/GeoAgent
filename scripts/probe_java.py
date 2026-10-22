import os,subprocess,glob,json
roots=[r'C:\Program Files\Java',r'C:\Program Files\Eclipse Adoptium',r'C:\Program Files\Zulu',r'D:\Software',r'D:\Program Files',r'D:\UE_Temp',r'E:\项目\地磁',r'C:\Users\Admin\.jdks']
# 只在已知可能存在 java 的浅层探测,不递归全盘(避免超时)
cands=set()
def add(j):
    try: cands.add(os.path.normcase(j))
    except: pass
for r in roots:
    if not r or not os.path.isdir(r): continue
    # 一层内找 bin\java.exe(bin 直接在子目录下,深2-3层)
    try:
        for dp,dn,fn in os.walk(r):
            depth=os.path.relpath(dp,r).count(os.sep)
            if depth>3: 
                dn[:]=[]  # 修剪
                continue
            if 'node_modules' in dp or 'jdk21' not in dp and depth>1 and os.path.basename(dp)=='bin':
                pass
            if 'java.exe' in fn and ('jdk' in os.path.basename(os.path.dirname(dp)).lower() or 'jdk' in dp.lower()):
                add(os.path.join(dp,'java.exe'))
    except Exception as e: pass
# 额外已知候选
for j in [
 r'D:\UE_Temp\opencode\jdk21\jdk-21.0.12.1+1\bin\java.exe',
 r'D:\UE_Temp\opencode\jdk21\bin\java.exe',
 r'D:\UE_Temp\jdk21\bin\java.exe',
 r'C:\Program Files\Java\jdk-21\bin\java.exe',
 r'C:\Program Files\Eclipse Adoptium\jdk-21*\bin\java.exe',
]:
    add(j)
def good(j):
    try:
        r=subprocess.run([j,'-version'],capture_output=True,text=True,timeout=8)
        v=(r.stderr or r.stdout).strip().splitlines()
        return v[0].strip() if v else None
    except: return None
found=[]
for j in sorted(cands):
    if not os.path.isfile(j): continue
    v=good(j)
    if v and ('21' in v or '17' in v or '22' in v):
        found.append((j,v))
print('CANDIDS=',len(cands))
for j,v in found[:10]: print(' OK',j,'->',v)
if not found:
    # 最后兜底: 只在 Program Files\Java 递归
    for r in [r'C:\Program Files\Java',r'C:\Program Files\Eclipse Adoptium']:
        if not os.path.isdir(r): continue
        for dp,dn,fn in os.walk(r):
            if 'java.exe' in fn:
                j=os.path.join(dp,'java.exe'); v=good(j)
                if v: print(' FALLBACK',j,'->',v); found.append((j,v))
    print('TOTAL_GOOD',len(found))