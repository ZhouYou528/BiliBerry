"""Cross-check Node packaging and the handset reader with a disposable test identity."""
from hashlib import sha256
import os
from pathlib import Path
from shutil import copyfile

def beta_test(folder, home, jar, root, call):
    out=jar.parent
    tmp=folder/'scratch'
    assets=tmp/'assets'
    assets.mkdir(parents=True)
    tool=tmp/'tools/beta.mjs'
    tool.parent.mkdir()
    copyfile(root/'tools/beta.mjs',tool)
    key=folder/'disposable.key'
    call('node',tool,'init',key)
    call('node',tool,'pair',key)
    version=(out/'BiliBerry.jad').read_text().split('MIDlet-Version: ')[1].splitlines()[0]
    install=tmp/'build/install'/('BiliBerry-'+version)
    ota=tmp/'build/ota'
    stable=ota/('v'+version)
    for path in (install,stable):path.mkdir(parents=True)
    rows=['BiliBerry/1',version]
    count=len((out/'modules.txt').read_text().splitlines())
    for i in range(count+1):
        name='BiliBerry.jad' if i==count else 'BiliBerry'+('-'+str(i) if i else '')+'.cod'
        data=(out/name).read_bytes()
        rows.append(str(len(data))+' '+sha256(data).hexdigest())
        for dest in (install,stable):(dest/name).write_bytes(data)
    (ota/'latest.txt').write_text('\n'.join(rows)+'\n')
    call('node',tool,'pack',key,'全屏播放测试')
    call('node',tool,'verify',key,version)
    classes=tmp/'test'
    classes.mkdir()
    cp=os.pathsep.join(map(str,[classes,folder,assets,jar]))
    call(home/'bin/javac','-encoding','UTF-8','-cp',cp,'-d',classes,
         root/'src/app/biliberry/OtaJob.java',root/'tests/BetaTest.java')
    call(home/'bin/java','-Djava.awt.headless=true','-Xmx24m','-Xverify:all','-cp',cp,'app.biliberry.BetaTest',tmp/'build',version,key)
