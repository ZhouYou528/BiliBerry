"""Build the J2ME Bouncy Castle subset locally, without running third-party scripts."""
import zipfile,hashlib,tempfile,re
import profiles,transport
from pathlib import Path

SHA='1d03f8b52965539c577ed3ccc326f63b2a3c9237b120c583171ba18a5a8d054c'
# Group the protocol entry and dispatch classes. build.py checks their RAPC symbols.
GROUP={b'TlsProtocol':b'BBBase', b'TlsClientProtocol':b'BBClient',
       b'TlsSession':b'BBSession', b'TlsSessionImpl':b'BBSessionImpl',
       b'TlsUtils':b'BBTlsUtils', b'RecordStream':b'BBRecord'}
TOKENS=re.compile(rb'\b(?:'+b'|'.join(GROUP)+rb')\b')
def grouped(data):
    return TOKENS.sub(lambda m:GROUP[m.group()],data)

def vendor(root, home, api, call, out, media=True):
    src=root/'vendor/SocketTLS.zip'
    if hashlib.sha256(src.read_bytes()).hexdigest()!=SHA:raise ValueError('Unexpected SDK archive')
    extra=b''
    if media:
        import media_tls
        archive,extra=media_tls.checked(root)
    key=hashlib.sha256(extra+Path(__file__).read_bytes()+Path(profiles.__file__).read_bytes()
                       +Path(transport.__file__).read_bytes()+Path(transport.client_layout.__file__).read_bytes()
                       +Path(transport.hello_layout.__file__).read_bytes()
                       +Path(transport.hello_steps.__file__).read_bytes()).hexdigest()[:12]
    jar=out/('bbl21-j2me-'+SHA[:10]+'-'+key+'.jar')
    if jar.exists():return jar
    with tempfile.TemporaryDirectory(dir=out) as folder:
        w=Path(folder)
        cl=w/'classes';cl.mkdir()
        names=[]
        def stage(item,data):
            item=grouped(item.encode('ascii')).decode('ascii')
            data=grouped(data)
            dest=w/item;dest.parent.mkdir(exist_ok=True,parents=True)
            data=re.sub(rb'(?<!["\w.])org\.bouncycastle\.',b'bbl21.bc.',data)
            data=re.sub(rb'(?<!["\w.])bcjavastub\.',b'bbl21.me.',data)
            # RAPC partitions by package name. Put engines after the TLS package
            # so the dispatch group stays in one COD as the UI grows. Only
            # change the Java namespace, before compilation and preverification.
            data=data.replace(b'bbl21.bc.crypto.engines',b'bbl21.bc.engines')
            dest.write_bytes(data);names.append(item)
        with zipfile.ZipFile(src) as z:
            for name in z.namelist():
                item=name.split('/',1)[-1]
                if item.startswith(('src/bcjavastub/','src/org/bouncycastle/')) and item.endswith('.java') and '..' not in Path(item).parts:
                    data=z.read(name)
                    if item==profiles.SEC+'SECNamedCurves.java':
                        stage(profiles.JAVA,profiles.select_profiles(data))
                    data=transport.adapt(item,profiles.bind_profiles(item,data))
                    stage(item,media_tls.pool(item,data) if media else data)
        if media:media_tls.emit(archive,stage)
        (w/'sources.list').write_text('\n'.join(names))
        call(home/'bin/javac','-source','1.4','-target','1.4','-Xlint:-options','-encoding','UTF-8',
             '-bootclasspath',api,'-d',cl,'@sources.list',cwd=w)
        with zipfile.ZipFile(w/'dependency.jar','w',zipfile.ZIP_DEFLATED) as z:
            for f in sorted(cl.rglob('*.class')):z.write(f,f.relative_to(cl).as_posix())
        (w/'dependency.jar').replace(jar)
    return jar
