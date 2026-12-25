"""Stage the public update tree from checked install files only."""
from pathlib import Path
from hashlib import sha256
from build import check, OUT, ROOT, VERS
import argparse, re, subprocess

def release_notes(version, previous, summary):
    def parts(v):
        if not re.fullmatch(r'(?:0|[1-9][0-9]{0,2})(?:\.(?:0|[1-9][0-9]{0,2})){2}',v):
            raise ValueError('invalid version')
        return tuple(map(int,v.split('.')))
    if parts(previous)>=parts(version):
        raise ValueError('target must be newer than the published version')
    line='较 '+previous+' '+summary.strip()
    if not summary.strip() or not line.isprintable() or len(line.encode('utf-16-be'))>96:
        raise ValueError('use a short single-line summary, 48 characters including the base version')
    return (version+'\n'+line+'\n').encode('utf-8')

def stage(summary=None):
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
    if any(f.name not in parts and f.name!='changes.txt' for f in folder.iterdir()):
        raise ValueError('extra file')
    if summary is not None:
        # Never infer the previous public release by subtracting a patch number.
        published=subprocess.check_output(['git','show','origin/ota:latest.txt'],cwd=ROOT).decode('ascii').splitlines()
        if published[0]!='BiliBerry/1':raise ValueError('published manifest')
        note=release_notes(VERS,published[1],summary)
    elif (folder/'changes.txt').exists():
        raise ValueError('provide --summary to refresh the existing release note')
    lines=['BiliBerry/1',VERS]
    for name in names+['BiliBerry.jad']:
        b=parts[name]
        if (source/name).read_bytes()!=b or not 0<len(b)<=(8192 if name.endswith('.jad') else 131072):
            raise ValueError(name)
        (folder/name).write_bytes(b)
        lines.append(str(len(b))+' '+sha256(b).hexdigest())
    if summary is not None:
        (folder/'changes.txt').write_bytes(note)
        print(note.decode('utf-8').splitlines()[1])
    (root/'latest.txt').write_bytes(('\n'.join(lines)+'\n').encode('ascii'))
    print('OTA',VERS,len(names),'modules + JAD',sum(map(len,parts.values())),'bytes')
if __name__=='__main__':
    parser=argparse.ArgumentParser()
    parser.add_argument('--summary',help='public update card text relative to origin/ota:latest.txt')
    stage(parser.parse_args().summary)
