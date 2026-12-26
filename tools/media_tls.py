"""Stage the BC 1.87 lightweight GCM provider only for media. No code from
the source archive is executed on the build host. Keep the original provider
for the rest of the application, including account data and update packages.
"""
import hashlib
import re
import zipfile
from pathlib import Path
from transport import replace, BASE

SHA='0d3ab4fc88cad5d02b30d15fa0c99d91e453ab2d46cd842919e04d14422f321e'
BC='org/bouncycastle/'
MODES='crypto/modes/'
COMPONENTS=[MODES+n for n in (
    'GCMBlockCipher','GCMModeCipher','gcm/BasicGCMExponentiator',
    'gcm/GCMExponentiator','gcm/GCMMultiplier','gcm/GCMUtil',
    'gcm/Tables4kGCMMultiplier','gcm/Tables64kGCMMultiplier'
)] + ['math/raw/Bits','math/raw/Interleave','util/Pack']

def checked(root):
    src=root/'vendor/BC-GCM-1.87.zip'
    if hashlib.sha256(src.read_bytes()).hexdigest()!=SHA:
        raise ValueError('Unexpected media GCM sources')
    return src, SHA.encode()+Path(__file__).read_bytes()

def emit(src,stage):
    with zipfile.ZipFile(src) as archive:
        def source(item):
            return archive.read(BC+item+'.java').decode().replace('\r\n','\n')
        def methods(item,*names):
            raw=source(item)
            parts=[]
            for name in names:
                [hit]=re.finditer(r'^    public static \w+ '+name+r'\(',raw,re.M)
                start=hit.start()
                parts.append(raw[start:raw.index('\n    }',start)+6])
            return '\n'.join(parts)
        files={item:source(item) for item in COMPONENTS}
        # Only pull in the complete upstream helpers needed by GCM on CLDC.
        for item,body in [
            ('util/Longs',methods('util/Longs','reverse','reverseBytes','rotateLeft')),
            ('math/raw/Nat',methods('math/raw/Nat','czero','czero64')),
            ('util/Overlap',methods('util/Arrays','segmentsOverlap'))]:
            pkg,name=item.rsplit('/',1)
            files[item]=('package org.bouncycastle.'+pkg.replace('/','.')+';\n'
                'import org.bouncycastle.math.raw.Bits;\npublic final class '+name+' {\n'+body+'\n}\n')
        # Retain the old AEADBlockCipher interface and utility Arrays. The
        # remaining components are private to this provider's namespace.
        files[MODES+'GCMBlockCipher']=replace(files[MODES+'GCMBlockCipher'],
            'Arrays.segmentsOverlap(', 'org.bouncycastle.util.Overlap.segmentsOverlap(')
        files[MODES+'GCMModeCipher']=replace(files[MODES+'GCMModeCipher'],
            'extends AEADBlockCipher','extends org.bouncycastle.crypto.modes.AEADBlockCipher')
        for item,raw in files.items():
            raw=re.sub(r'org\.bouncycastle\.(?=crypto\.modes(?!\.AEADBlockCipher)|math\.raw|util(?!\.Arrays))',
                       'org.bouncycastle.media.',raw)
            stage('src/'+BC+'media/'+item+'.java',raw.encode())

def pool(item,data):
    if item==BASE+'TlsClientProtocol.java':
        anchor='    protected TlsClient tlsClient = null;'
        return replace(data.decode(),anchor,
            '    public void enableMediaBuffer(){recordStream.media=true;}\n'+anchor).encode()
    if item!=BASE+'RecordStream.java':return data
    text=replace(data.decode(),'    private InputStream input;',
        '    private InputStream input;\n    boolean media;\n    private byte[] streamInput;')
    # Reuse only the encrypted receive scratch area after the normal header
    # checks. Pass the current record's exact length, never the array capacity.
    return replace(text,'''        byte[] buf = TlsUtils.readFully(len, input);
        byte[] decoded = readCipher.decodeCiphertext(readSeqNo++, type, buf, 0, buf.length);''',
        '''        byte[] buf;
        if (media && type == ContentType.application_data && readCipher instanceof TlsAEADCipher
            && len >= 4096 && len <= ciphertextLimit)
        {
            if (streamInput == null || streamInput.length < len)
            {
                streamInput = new byte[ciphertextLimit];
            }
            buf = streamInput;
            if (org.bouncycastle.util.io.Streams.readFully(input, buf, 0, len) != len)
            {
                throw new java.io.EOFException();
            }
        }
        else
        {
            buf = TlsUtils.readFully(len, input);
        }
        byte[] decoded = readCipher.decodeCiphertext(readSeqNo++, type, buf, 0, len);''').encode()
