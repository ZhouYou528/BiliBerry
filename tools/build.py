"""Build a BlackBerry Java application. Requires JDK 8, RIM API and RAPC 7.1."""
from pathlib import Path
from vendor import vendor
from hello_steps import STEPS
from subprocess import run
from tempfile import TemporaryDirectory
import sys, zipfile, os, hashlib, re
ROOT=Path(__file__).resolve().parents[1]
SDK=Path(os.getenv('BB_SDK',ROOT.parent/'toolchain')).resolve()
HOME=Path(os.getenv('BILI_JDK',SDK/'jdk8/Contents/Home')).resolve()
API=SDK/'net_rim_api.jar'
RAPC=SDK/'rapc.jar'
PROGUARD=SDK/'proguard-base.jar'
EXE='.exe' if os.name=='nt' else ''
JAVA=HOME/'bin'/('java'+EXE)
JAVAC=HOME/'bin'/('javac'+EXE)
NAME='BiliBerry'
VENDOR='BiliBerry Lab'
DESCRIPTION='Unofficial Bilibili video client for BlackBerry OS (Custom Edition)'
if not __debug__:
    sys.exit('Run the build and release tools without -O to enable package checks')
VERS=re.search(r'VERSION = "([0-9.]+)"',(ROOT/'src/app/biliberry/BiliBerry.java').read_text()).group(1)
OUT=ROOT/'build'
OUT.mkdir(exist_ok=True)
def call(*args,cwd=None):
    run(list(map(str,args)),check=True,cwd=cwd)

def check_linkage(jar):
    # Validate the actual staged application, after shrinking and preverification.
    # The presence of a type in the SDK is not a device compatibility guarantee.
    classes={n for n in jar.namelist() if n.endswith('.class')}
    with zipfile.ZipFile(API) as api:
        known=classes.union(api.namelist())
    refs=set()
    for name in classes:
        data=jar.read(name)
        if data[:8]!=bytes.fromhex('cafebabe00000030'):
            sys.exit('Unexpected class version: '+name)
        refs.update(x.decode('ascii')+'.class' for x in
                    re.findall(rb'(?:bbl21|app/biliberry|net/rim|com/google/zxing|java|javax)/[\w$/]+',data))
    if refs-known:sys.exit('Unresolved type references: '+str(sorted(refs-known)))
    tls='bbl21/bc/crypto/tls/'
    for name in ('BBClient',)+STEPS:
        data=jar.read(tls+name+'.class')
        if b'StackMap' not in data or b'StackMapTable' in data:
            sys.exit('Expected CLDC preverification for '+name)
    for name in ('BBServerHello',)+STEPS:
        data=jar.read(tls+name+'.class')
        step_refs={r.decode('ascii') for r in re.findall(rb'bbl21/bc/crypto/tls/(\w+)',data)}
        forbidden={'BBClient'}
        if name in STEPS:forbidden.update({'BBServerHello',*STEPS}-{name})
        if step_refs & forbidden:sys.exit('Unexpected step dependency in '+name+': '+str(step_refs & forbidden))
    print('Checked',len(classes),'Java 1.4 classes and',len(refs),'type references against JAR and SDK.')

def check_layout(folder,parts):
    # RAPC 7.1 writes one UTF-16BE symbol file per COD. Use members defined
    # by the class rather than class names, which are also imported by callers.
    markers=('bbLoadBase','bbLoadClient','writeClientOptions','on_certificate',
             'readHeader','setWriteVersion','offeredCipherSuites',
             'offeredCompressionMethods','getSessionID','getExtensionData')
    locations={m:[] for m in markers}
    peers={'notifySecureRenegotiation':0,'shouldUseGMTUnixTime':0}
    for part in parts:
        raw=(folder/Path(part).with_suffix('.debug')).read_bytes()
        for method in peers:
            peers[method]+=raw.count(len(method).to_bytes(4,'big')+method.encode('utf-16-be'))
        for m in markers:
            if len(m).to_bytes(4,'big')+m.encode('utf-16-be') in raw:
                locations[m].append(part)
    # RAPC can place BBOptions, BBHeader and utilities in other siblings.
    # Require each definition exactly once; the adapted fork accepts RAPC moving
    # the TLS classes between COD modules as application code grows.
    if any(len(v)!=1 for v in locations.values()):
        sys.exit('Unexpected RAPC protocol layout: '+str(locations))
    print('Verified protocol symbols:',locations)
    if min(peers.values())<2:sys.exit('Missing TLS peer symbols after RAPC: '+str(peers))
    print('Verified RAPC TLS peer symbols:',peers)

def protocol_list(jar):
    # Internal names in CONSTANT_Class entries and field/method descriptors.
    # Derive the diagnostic inventory from the final, shrunk, namespaced JAR.
    names=set()
    for cls in ('BBBase','BBClient','BBClientFlow','BBServerHello','BBExtKey','BBVersions','BBOffers','BBResume','BBHelloData')+STEPS:
        data=jar.read('bbl21/bc/crypto/tls/'+cls+'.class')
        if b'<clinit>' in data:sys.exit('Unexpected protocol initializer in '+cls)
        names.update(m.decode('ascii') for m in re.findall(rb'bbl21/[\w$/]+',data))
    missing={n for n in names if n+'.class' not in jar.namelist()}
    if missing or not names:sys.exit('Invalid protocol inventory: '+str(missing))
    return ''.join(n.replace('/','.')+'\n' for n in sorted(names)).encode('ascii')

def check(jad, cod):
    fields=[x.split(': ',1) for x in jad.decode('ascii').splitlines() if x]
    desc=dict(fields)
    assert len(fields)==len({key.lower() for key in desc}), 'Duplicate JAD attribute'
    assert desc['MIDlet-Name']==NAME and desc['MIDlet-Vendor']==VENDOR
    assert desc['MIDlet-Description']==DESCRIPTION
    assert desc['MIDlet-Jar-URL']==NAME+'.jar'
    assert desc['RIM-COD-URL']==NAME+'.cod'
    assert desc['MIDlet-Version']==VERS
    assert desc['RIM-COD-Module-Name']==NAME
    parts={NAME+'.cod':cod}
    if cod[:2]==b'PK':
        import io
        with zipfile.ZipFile(io.BytesIO(cod)) as z:
            assert len(z.namelist())==len(set(z.namelist())), 'Duplicate COD in bundle'
            parts={name:z.read(name) for name in z.namelist()}
    refs=[k for k in desc if k.startswith("RIM-COD-URL")]
    suffixes=['' if i==0 else '-'+str(i) for i in range(len(parts))]
    assert refs==['RIM-COD-URL'+s for s in suffixes]
    assert [desc[k] for k in refs]==[NAME+s+'.cod' for s in suffixes]
    assert set(parts)==set(desc[k] for k in refs)
    for k in refs:
        name=desc[k]; suffix=k[len('RIM-COD-URL'):]
        assert re.fullmatch(NAME+r'(?:-\d+)?\.cod',name)
        body=parts[name]
        assert body.startswith(bytes.fromhex("dec0ffff"))
        assert int(desc['RIM-COD-Size'+suffix])==len(body)
        assert desc['RIM-COD-SHA1'+suffix].replace(' ','').lower()==hashlib.sha1(body).hexdigest()
    for r in ('wordmark.png','beta-id.txt','NOTICES.txt'):
        assert any((ROOT/'assets'/r).read_bytes() in b for b in parts.values())
    assert any((ROOT/'tests/api-checked.der').read_bytes() in b for b in parts.values())
    print('Checked',len(parts),'modules; resources, size, hashes and descriptor OK.')
    return parts
if __name__=='__main__':
    for f in (JAVA, JAVAC,RAPC,API,PROGUARD):
        if not f.is_file():sys.exit('Missing '+str(f)+' (see README.md)')
    dependency=vendor(ROOT,HOME,API,call,OUT)
    with TemporaryDirectory(dir=OUT) as folder:
        w=Path(folder); cl=w/'classes';cl.mkdir()
        call(JAVAC,'-source','1.4','-target','1.4','-Xlint:-options','-encoding','UTF-8',
             '-bootclasspath',API,'-cp',dependency,'-d',cl,*sorted((ROOT/'src').rglob('*.java')))
        jar=w/'unverified.jar'
        with zipfile.ZipFile(jar,'w',zipfile.ZIP_DEFLATED) as z:
            for f in sorted(cl.rglob('*.class')):z.write(f,f.relative_to(cl).as_posix())
            for f in ['icon.png','wordmark.png','beta-id.txt','NOTICES.txt']:z.write(ROOT/'assets'/f,f)
            z.write(ROOT/'tests/api-checked.der','api.der')
        staged=w/(NAME+'.jar')
        call(JAVA,'-cp',PROGUARD,'proguard.ProGuard','-injars',jar.name,'-injars',dependency,'-outjars',staged.name,
             '-libraryjars',API,'-microedition','-keep','class app.biliberry.** { *; }',
             '-dontoptimize','-dontobfuscate','-dontnote',cwd=w)
        # Check the live request dependency set and keep the full registries off the phone.
        with zipfile.ZipFile(staged,'a',zipfile.ZIP_DEFLATED) as z:
            check_linkage(z)
            required={n.replace('.','/')+'.class' for n in (ROOT/'tools/tls-classes.txt').read_text().splitlines()}
            missing=required-set(z.namelist())
            if missing:sys.exit('Missing TLS classes: '+str(sorted(missing)))
            expected={'bbl21/bc/math/ec/custom/sec/SecP'+bits+'R1'+role+'.class'
                      for bits in ('256','384') for role in ('Curve','Point','Field','FieldElement')}
            actual={s for s in z.namelist() if '/math/ec/custom/' in s and s.endswith('.class')}
            if actual!=expected:sys.exit('Unexpected SEC suite: '+str(actual^expected))
            unwanted=[s for s in z.namelist() if s.endswith(('RecordStream$1.class','BBRecord$1.class','SessionParameters$1.class','BBBase$HandshakeMessage.class','/TracedProtocol.class')) or 'NamedCurves' in s or 'ECNamedCurveTable' in s]
            if unwanted:sys.exit('Unexpected legacy dependency: '+str(unwanted))
            print('Checked',len(required),'TLS dependency classes in staged JAR.')
            inventory=protocol_list(z)
            z.writestr('protocol.txt',inventory)
            print('Protocol inventory:',len(inventory.splitlines()),'classes, no protocol class initializers.')
        jar=staged
        d=['MIDlet-Name: '+NAME, 'MIDlet-Version: '+VERS, 'MIDlet-Vendor: '+VENDOR,
           'MIDlet-Description: '+DESCRIPTION, 'MIDlet-Jar-URL: '+jar.name,
           'MIDlet-Jar-Size: '+str(jar.stat().st_size), 'MicroEdition-Profile: MIDP-2.0',
           'MicroEdition-Configuration: CLDC-1.1','MIDlet-1: BiliBerry,icon.png,',
           'RIM-MIDlet-Icon-1-1: icon.png','RIM-MIDlet-Icon-Count-1: 1','RIM-MIDlet-Flags-1: 0',
           'TY-Flavor: Custom Edition - based on BiliBerry '+VERS]
        rapc=w/(NAME+'.rapc')
        rapc.write_bytes(('\r\n'.join(d)+'\r\n').encode('ascii'))
        call(JAVA,'-Dfile.encoding=UTF-8','-jar',RAPC,'-quiet','-nolimit','-nooptimize','-target=java6',
             'import='+str(API),'codename='+NAME,rapc.name,jar.name,cwd=w)
        for csl in w.glob('*.csl'):
            if csl.stat().st_size:sys.exit('Required signatures detected: '+csl.read_text())
        cod=(w/(NAME+'.cod')).read_bytes()
        jad=(w/(NAME+'.jad')).read_bytes()
        print('COD',len(cod),'bytes')
        parts=check(jad,cod)
        check_layout(w,parts)
        assert any(inventory in part for part in parts.values()),'Missing protocol inventory'
        # Keep symbols for matching handset stack offsets locally. They are
        # tied to this build and are never shipped in the installer.
        with zipfile.ZipFile(OUT/(NAME+'-symbols.zip'),'w',zipfile.ZIP_DEFLATED) as dbg:
            dbg.writestr(NAME+'.jad',jad)
            for part in parts:
                f=w/Path(part).with_suffix('.debug')
                dbg.write(f,f.name)
        (OUT/(NAME+'.jad')).write_bytes(jad)
        (OUT/'bundle.bin').write_bytes(cod)
        for name,content in parts.items(): (OUT/name).write_bytes(content)
        (OUT/'modules.txt').write_text('\n'.join(parts))
        (OUT/'client.jar').write_bytes(staged.read_bytes())
        (OUT/'reference.txt').write_text(dependency.name)
        print('Wrote',OUT)
