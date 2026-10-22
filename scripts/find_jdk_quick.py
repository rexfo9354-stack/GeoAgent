import os,subprocess
roots=[r'D:\UE_Temp',r'C:\Program Files\Java',r'C:\Program Files\Eclipse Adoptium',r'C:\Program Files\Zulu',r'D:\',r'E:\项目\地磁']
seen=set()
def probe(j):
    if j in seen: return False
    seen.add(j)
    try:
        r=subprocess.run([j,'-version'],capture_output=True,text=True,timeout=6)
        o=(r.stderr or r.stdout).strip().splitlines()
        v=o[0].strip() if o else ''
        if 'version' in v: print('  OK  '+j+'  =>  '+v); return True
    except: pass
    return False
found=None
# 已知精确候选(直接判)
precise=[r'D:\UE_Temp\opencode\jdk21\jdk-21.0.12.1+1\bin\java.exe',
 r'D:\UE_Temp\opencode\jdk21\bin\java.exe',
 r'D:\UE_Temp\jdk21\bin\java.exe',
 r'C:\Program Files\Java\jdk-21\bin\java.exe',
 r'C:\Program Files\Eclipse Adoptium\jdk-21*\bin\java.exe']
# 深度受限 walk
for root in roots:
    if not os.path.isdir(root): continue
    for dp,dn,fn in os.walk(root):
        depth=os.path.relpath(dp,root).count(os.sep)
        if depth>4: dn[:]=[]; continue
        if 'node_modules' in dp or 'Windows' in root: continue
        j=os.path.join(dp,'java.exe')
        if os.path.isfile(j) and probe(j): found=j; break
        j=os.path.join(dp,'bin','java.exe')
        if os.path.isfile(j) and probe(j): found=j; break
    if found: break
print('FOUND=',found if found else 'NONE (这台机 JDK21 真损,需真 JDK 才起 8080)')