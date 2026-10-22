import os,subprocess,glob
roots=[r'C:\Program Files\Java',r'C:\Program Files\Eclipse Adoptium',r'C:\Program Files\Microsoft',r'D:\',r'C:',r'E:\']
skip=('node_modules','.git','.BIN','System Volume Information','Windows Kits','WindowsApps','\\Windows\\','ProgramData\\Microsoft')

def probe(j):
    try:
        r=subprocess.run([j,'-version'],capture_output=True,text=True,timeout=6)
        o=(r.stderr or r.stdout).strip().splitlines()
        if o and 'version ' in (o[0] or ''):
            return o[0].strip()
    except: pass
    return None
found=None; checked=0
for root in roots:
    if not os.path.isdir(root): continue
    for dp,dn,fn in os.walk(root):
        depth=os.path.relpath(dp,root).count(os.sep)
        if depth>4: dn[:]=[]; continue
        if any(s in dp for s in skip): dn[:]=[]; continue
        checked+=1
        if 'java.exe' in fn:
            j=os.path.join(dp,'java.exe')
            v=probe(j)
            if v: print('  FOUND '+j+'  ->  '+v); found=j; break
    if found: break
if not found:
    # 兜底: 全局提 spec: jdk 常见手工解压
    for pat in [r'D:\*jdk*\bin\java.exe',r'C:\*jdk*\bin\java.exe',r'D:\*jdk-*\bin\java.exe']:
        for j in glob.glob(pat):
            if os.path.sep in j and os.path.isfile(j):
                v=probe(j)
                if v: print('  FALLBACK '+j+'  ->  '+v); found=j; break
        if found: break
print('RESULT_JAVA='+(found if found else 'NONE  (checked=%d dirs)'%checked))