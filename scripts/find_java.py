import os, subprocess

roots = [
    r"C:\Program Files\Java",
    r"C:\Program Files\Eclipse Adoptium",
    r"C:\Program Files\Zulu",
    r"D:\UE_Temp",
    r"D:\",
    r"C:\",
]
skip_sub = ("node_modules", ".git", "$RECYCLE.BIN", "System Volume Information", "Windows Kits", "Program Files (x86)Windows", "WindowsApps")

# 手动给定候选(最大深度浅,快速)
extra = [
    r"D:\UE_Temp\opencode\jdk21\jdk-21.0.12.1+1\bin\java.exe",
    r"D:\UE_Temp\opencode\jdk21\jdk-21.0.12.1+1+123\bin\java.exe",
    r"C:\Program Files\Java\jdk-21\bin\java.exe",
    r"C:\Program Files\Java\jdk-21.0.12+1\bin\java.exe",
]

found = None
checked = 0

def probe(j):
    global found
    if found:
        return
    if not os.path.isfile(j):
        return
    try:
        r = subprocess.run([j, "-version"], capture_output=True, text=True, timeout=6)
        o = (r.stderr or r.stdout).strip().splitlines()
        if o and "version" in (o[0] or ""):
            print("FOUND  " + j + "  ->  " + o[0].strip())
            found = j
    except Exception:
        pass

for j in extra:
    probe(j)
    if found:
        break

if not found:
    for root in roots:
        if found or not os.path.isdir(root):
            continue
        for dp, dn, fn in os.walk(root):
            if found:
                break
            if any(s in dp for s in skip_sub):
                dn[:] = []
                continue
            rel = os.path.relpath(dp, root)
            depth = 0 if rel == "." else rel.count(os.sep) + 1
            if depth > 5:
                dn[:] = []
                continue
            if "java.exe" in fn:
                j = os.path.join(dp, "java.exe")
                probe(j)
            if "bin" in dn:
                j2 = os.path.join(dp, "bin", "java.exe")
                if os.path.isfile(j2):
                    probe(j2)
        checked += 1

print("RESULT=" + (found if found else "NONE"))
