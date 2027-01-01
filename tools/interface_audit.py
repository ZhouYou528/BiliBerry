"""Regression check for inherited invokeinterface references in the final JAR.

These calls are legal Java. For RAPC 7.1 we require the declaring interface as
the symbolic owner of every intra-JAR call. Platform interfaces are external.
"""
import re
import subprocess
import zipfile


def check_interfaces(javap,jar):
    with zipfile.ZipFile(jar) as archive:
        names=[n[:-6].replace('/','.') for n in archive.namelist() if n.endswith('.class')]
    listing=subprocess.check_output([str(javap),'-p','-s','-c','-classpath',str(jar)]+names).decode('utf-8','replace')
    declarations={}
    calls=[]
    for line in listing.splitlines():
        if not line.startswith(' '):
            match=re.search(r'(?:class|interface) (\S+)',line)
            if match:
                owner=match.group(1).replace('.','/')
                declarations[owner]=set()
            continue
        match=re.match(r'  [^ ].*?([^ .]+)\(.*;',line)
        if match:method=match.group(1)
        if 'descriptor: (' in line:declarations[owner].add((method,line.split()[-1]))
        match=re.search(r'invokeinterface .*// InterfaceMethod ([^.]+)\.(\w+):(\S+)',line)
        if match:calls.append((owner,*match.groups()))
    assert len(declarations)==len(names)
    assert all(any(t.endswith('/TlsPeer') and m==name for _,t,m,_ in calls)
               for name in ('notifySecureRenegotiation','shouldUseGMTUnixTime'))
    unresolved=[(src,target,method,sig) for src,target,method,sig in calls
                if target in declarations and (method,sig) not in declarations[target]]
    assert not unresolved,unresolved
    print('PASS / checked interface owners in',len(names),'classes,',len(calls),'calls',flush=True)
