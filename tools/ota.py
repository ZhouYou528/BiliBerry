"""Stage the public update tree from checked install files only."""
from pathlib import Path
from hashlib import sha256
from build import check, OUT, VERS
import re

def stage():
    if not re.fullmatch(r'[0-9]{1,3}\.[0-9]{1,3}\.[0-9]{1,3}',VERS):
        raise ValueError('version')
    jad=(OUT/'BiliBerry.jad').read_bytes()
    if 'MIDlet-Version: '+VERS not in jad.decode('ascii').splitlines():
        raise ValueError('stale JAD')
    parts=check(jad,(OUT/'bundle.bin').read_bytes())
    names=['BiliBerry'+('-'+str(i) if i else '')+'.cod' for i in range(len(parts))]
    if not 1<=len(names)<=16 or set(parts)!=set(names):
        raise ValueError('unexpected modules')
    source=OUT/'install'/('BiliBerry-'+VERS)
    root=OUT/'ota'
    folder=root/('v'+VERS)
    folder.mkdir(exist_ok=True,parents=True)
    parts['BiliBerry.jad']=jad
    if any(f.name not in parts for f in folder.iterdir()):
        raise ValueError('extra file')
    lines=['BiliBerry/1',VERS]
    for name in names+['BiliBerry.jad']:
        b=parts[name]
        if (source/name).read_bytes()!=b or not 0<len(b)<=(8192 if name.endswith('.jad') else 131072):
            raise ValueError(name)
        (folder/name).write_bytes(b)
        lines.append(str(len(b))+' '+sha256(b).hexdigest())
    (root/'latest.txt').write_bytes(('\n'.join(lines)+'\n').encode('ascii'))
    print('OTA',VERS,len(names),'modules + JAD',sum(map(len,parts.values())),'bytes')
if __name__=='__main__':
    stage()
