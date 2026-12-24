"""Publish one ordinary installation folder. The build keeps its own debug symbols."""
import shutil
import sys
import hashlib
import zipfile
from build import ROOT as root, VERS, check
out=root/'build'/'install'
out.mkdir(parents=True,exist_ok=True)
target=out/f'BiliBerry-{VERS}'
build=root/'build'
jad=(build/'BiliBerry.jad').read_bytes()
if ('MIDlet-Version: '+VERS) not in jad.decode('ascii').splitlines():
    sys.exit('Rebuild before releasing this version')
parts=check(jad,(build/'bundle.bin').read_bytes())
if set(parts)!=set((build/'modules.txt').read_text().splitlines()):
    sys.exit('Rebuild to update module list')
files={**parts,'BiliBerry.jad':jad}
if any((build/name).read_bytes()!=data for name,data in files.items()):
    sys.exit('Module data differs from the checked build')
target.mkdir(exist_ok=True)
if any(file.name not in files for file in target.iterdir()):
    sys.exit('Unexpected files in installation directory')
for name in files:
    shutil.copyfile(build/name,target/name)
assert all((target/name).read_bytes()==data for name,data in files.items())
print(target.resolve())

if '--zip' in sys.argv:
    suffix='-9900' if VERS.startswith('0.') else ''
    archive=build/f'{target.name}{suffix}.zip'
    with zipfile.ZipFile(archive,'w',compression=zipfile.ZIP_DEFLATED) as bundle:
        for name in sorted(files):
            bundle.write(target/name,target.name+'/'+name)
    with zipfile.ZipFile(archive) as bundle:
        assert len(bundle.namelist())==len(files)
        for name in files:
            assert bundle.read(target.name+'/'+name)==files[name]
    print(archive.name,hashlib.sha256(archive.read_bytes()).hexdigest())
