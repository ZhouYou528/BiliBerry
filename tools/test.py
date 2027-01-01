"""Desktop tests. These do not simulate the BlackBerry firmware or test its decoder."""
import os, re, subprocess, tempfile
from pathlib import Path
from build import ROOT, HOME, API, call, check, NAME, OUT, STEPS
with tempfile.TemporaryDirectory() as folder:
    w=Path(folder)
    call(HOME/'bin/javac','-encoding','UTF-8','-classpath',API,'-d',w,
         ROOT/'src/app/biliberry/Fixture.java',ROOT/'tests/ProbeStreamTest.java')
    cp=os.pathsep.join(map(str,[w,ROOT/'assets',API]))
    call(HOME/'bin/java','-cp',cp,'app.biliberry.ProbeStreamTest')
check((OUT/(NAME+'.jad')).read_bytes(),(OUT/'bundle.bin').read_bytes())
# A regression check for the new layout, not a claim about firmware limits.
for cls in ('BBClient','BBClientFlow','BBServerHello')+STEPS:
    listing=subprocess.check_output([str(HOME/'bin/javap'),'-p','-c','-classpath',
        str(OUT/'client.jar'),'bbl21.bc.crypto.tls.'+cls]).decode('utf-8','replace')
    methods=listing.split('Code:')[1:]
    assert methods and all(m.count('switch {')<=1 for m in methods),cls
    last=max(int(v) for v in re.findall(r'^\s+(\d+): [a-z]',listing,re.M))
    assert last<256,(cls,last)
    if cls in ('BBOptions','BBExtensions'):
        assert 'if_acmp' not in listing,cls
        assert re.search(r'getExtensionData:.*\n(?:\s+\d+: astore_3\s*\n\s+\d+: aload_3\s*\n)?\s+\d+: ifnonnull',listing),cls
    print('PASS /',cls,'highest instruction offset',last,flush=True)
from interface_audit import check_interfaces
check_interfaces(HOME/'bin/javap',OUT/'client.jar')
import sys
sys.path.insert(0,str(ROOT/'tests'))
from desktop import compile_test
with tempfile.TemporaryDirectory() as folder:
    w=Path(folder)
    compile_test(w,HOME/'bin/javac',API,ROOT,call)
    cp=os.pathsep.join(map(str,[w,ROOT/'assets',OUT/'client.jar',API]))
    call(HOME/'bin/java','-cp',cp,'app.biliberry.PlaybackTest')
    call(HOME/'bin/javac','-encoding','UTF-8','-classpath',cp,'-d',w,ROOT/'tests/CatalogTest.java')
    call(HOME/'bin/java','-Xverify:all','-cp',cp,'app.biliberry.CatalogTest',ROOT/'tests')
with tempfile.TemporaryDirectory() as folder:
    w=Path(folder)
    jar=OUT/'client.jar'
    call(HOME/'bin/javac','-encoding','UTF-8','-classpath',jar,'-d',w,
         ROOT/'tests/SocialTest.java',ROOT/'tests/OtaTest.java',ROOT/'tests/MetadataTest.java',ROOT/'tests/AccountTest.java',ROOT/'tests/LiveApiTest.java',ROOT/'tests/TlsProfileTest.java',
         ROOT/'tests/ClientLayoutTest.java')
    cp=os.pathsep.join(map(str,[w,jar]))
    call(HOME/'bin/java','-Xverify:all','-cp',cp,'app.biliberry.SocialTest')
    call(HOME/'bin/java','-Xverify:all','-cp',cp,'app.biliberry.OtaTest',OUT)
    call(HOME/'bin/java','-cp',cp,'app.biliberry.MetadataTest',ROOT/'tests/api-checked.der')
    call(HOME/'bin/java','-cp',cp,'app.biliberry.TlsProfileTest',OUT/(OUT/'reference.txt').read_text(),ROOT/'tests/api-checked.der')
    call(HOME/'bin/java','-cp',cp,'app.biliberry.ClientLayoutTest')
    call(HOME/'bin/java','-Xverify:all','-cp',cp,'app.biliberry.AccountTest',ROOT/'tests')
    if '--live' in sys.argv:
        call(HOME/'bin/java','-cp',cp,'app.biliberry.LiveApiTest')
with tempfile.TemporaryDirectory() as folder:
    w=Path(folder)
    deps=os.pathsep.join(map(str,[jar,API]))
    call(HOME/'bin/javac','-encoding','UTF-8','-classpath',deps,'-d',w,
        ROOT/'tests/StreamTest.java',ROOT/'tests/LiveMediaTest.java',ROOT/'tests/MediaTlsTest.java')
    cp=os.pathsep.join(map(str,[w,jar,API]))
    call(HOME/'bin/java','-Xverify:all','-cp',cp,'app.biliberry.MediaTlsTest')
    if '--media-head' in sys.argv:
        call(HOME/'bin/java','-Xverify:all','-cp',cp,'app.biliberry.LiveMediaTest','--head')
    call(HOME/'bin/java','-Xmx24m','-Xverify:all','-cp',cp,'app.biliberry.StreamTest',ROOT/'tests')
    if '--media' in sys.argv:
        call(HOME/'bin/java','-Xverify:all','-cp',cp,'app.biliberry.LiveMediaTest')
from account_flow import run_flow
with tempfile.TemporaryDirectory() as folder:
    run_flow(Path(folder),HOME,jar,ROOT,call)
from desktop import log_test, startup_test
with tempfile.TemporaryDirectory() as folder:
    startup_test(Path(folder),HOME,jar,ROOT,call,'MediaStartTest')
with tempfile.TemporaryDirectory() as folder:
    log_test(Path(folder),HOME,jar,ROOT,call)
if '--ota' in sys.argv:
    with tempfile.TemporaryDirectory() as folder:
        startup_test(Path(folder),HOME,jar,ROOT,call,'LiveOtaTest')
if '--text-start' in sys.argv:
    with tempfile.TemporaryDirectory() as folder:
        startup_test(Path(folder),HOME,jar,ROOT,call,'LiveTextStartTest')
if '--startup' in sys.argv:
    with tempfile.TemporaryDirectory() as folder:
        startup_test(Path(folder),HOME,jar,ROOT,call)
if '--account' in sys.argv:
    with tempfile.TemporaryDirectory() as folder:
        startup_test(Path(folder),HOME,jar,ROOT,call,'LiveAccountTest')
if '--social' in sys.argv:
    with tempfile.TemporaryDirectory() as folder:
        startup_test(Path(folder),HOME,jar,ROOT,call,'LiveSocialTest')
if '--community' in sys.argv:
    with tempfile.TemporaryDirectory() as folder:
        startup_test(Path(folder),HOME,jar,ROOT,call,'LiveCommunityTest')
if '--discovery' in sys.argv:
    with tempfile.TemporaryDirectory() as folder:
        startup_test(Path(folder),HOME,jar,ROOT,call,'LiveDiscoveryTest')
if '--profile' in sys.argv:
    with tempfile.TemporaryDirectory() as folder:
        startup_test(Path(folder),HOME,jar,ROOT,call,'LiveProfileTest')
if '--parts' in sys.argv:
    with tempfile.TemporaryDirectory() as folder:
        startup_test(Path(folder),HOME,jar,ROOT,call,'LivePartsTest')
if '--catalog' in sys.argv:
    with tempfile.TemporaryDirectory() as folder:
        startup_test(Path(folder),HOME,jar,ROOT,call,'LiveCatalogTest')
with tempfile.TemporaryDirectory() as folder:
    startup_test(Path(folder),HOME,jar,ROOT,call,'CoverTest')
if '--covers' in sys.argv:
    with tempfile.TemporaryDirectory() as folder:
        startup_test(Path(folder),HOME,jar,ROOT,call,'LiveCoverTest')
