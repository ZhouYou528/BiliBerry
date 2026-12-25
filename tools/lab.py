"""Produce the optional, isolated BBOS test install with its own COD and log."""
import os, subprocess, sys, tempfile, zipfile
from pathlib import Path
from build import ROOT, OUT, SDK, VERS
variant=VERS.replace('.','')
name='BiliBerryLab'+variant
app='bbtest'+variant
library='bblab'+variant
target=OUT/('BiliBerry-'+VERS+'-Lab-9900.zip')
with tempfile.TemporaryDirectory(dir=OUT) as tmp:
    w=Path(tmp)
    for folder in ('src','tests','tools','vendor','assets'):
        for f in (ROOT/folder).rglob('*'):
            if not f.is_file() or f.suffix not in ('.py','.java','.txt','.zip','.png','.mp4','.der') or f.name=='lab.py':continue
            rel=str(f.relative_to(ROOT)).replace('app/biliberry','app/'+app).replace('bbl21',library)
            dest=w/rel
            dest.parent.mkdir(parents=True,exist_ok=True)
            if f.suffix in ('.java','.py') or f.name=='tls-classes.txt':
                s=f.read_text().replace('app.biliberry','app.'+app).replace('app/biliberry','app/'+app).replace('bbl21',library)
                if f.name=='build.py':
                    s=s.replace("NAME='BiliBerry'","NAME='"+name+"'").replace('MIDlet-1: BiliBerry,icon.png,','MIDlet-1: '+name+',icon.png,')
                if f.name=='LogBook.java':s=s.replace('"BiliBerryLog"','"BBLabLog'+variant+'"')
                if f.name=='Pink.java':s=s.replace('right(g,caption,','right(g,"Lab   /   "+caption,')
                if f.name=='LogScreen.java':s=s.replace('String name="BiliBerry-latest.txt"','String name="'+name+'-latest.txt"')
                dest.write_text(s)
            else:dest.write_bytes(f.read_bytes())
    for step in ['build.py','test.py']:
        subprocess.run([sys.executable,str(w/'tools'/step)],cwd=w,env=dict(os.environ,BB_SDK=str(SDK)),check=True)
    build=w/'build'
    with zipfile.ZipFile(build/'client.jar') as jar:
        entries={n for n in jar.namelist() if n.endswith('.class')}
        assert all(n.startswith(('app/'+app+'/',library+'/')) for n in entries)
        if (OUT/'client.jar').exists():
            with zipfile.ZipFile(OUT/'client.jar') as base:
                assert not entries.intersection(base.namelist())
    jad=(build/(name+'.jad')).read_text()
    assert ('MIDlet-Name: '+name+'\n') in jad and ('RIM-COD-Module-Name: '+name+'\n') in jad
    with zipfile.ZipFile(w/'lab.zip','w',zipfile.ZIP_DEFLATED) as z:
        for f in [name+'.jad']+(build/'modules.txt').read_text().splitlines():
            z.write(build/f,name+'/'+f)
    (w/'lab.zip').replace(target)
    (build/(name+'-symbols.zip')).replace(OUT/(name+'-symbols.zip'))
    (OUT/'lab-client.jar').write_bytes((build/'client.jar').read_bytes())
    print('Verified isolated module and packages:',name,'/',len(entries),'classes')
    print(target)
