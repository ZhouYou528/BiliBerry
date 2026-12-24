"""Adapt the pinned Java ME TLS library for BBOS class loading.

Adapt construction, ownership, null checks and progress reporting. The live transcript
is obtained from the owning record stream on every write, including after
notifyPRFDetermined and prepareToFinish. No bytes or keys leave the library.
"""
import re
import client_layout,hello_layout,hello_steps

BASE='src/org/bouncycastle/crypto/tls/'
PROGRESS='org.bouncycastle.asn1.sec.BiliTlsCurves.Progress'

def replace(text,a,b,count=1):
    if text.count(a)!=count:raise ValueError('Unexpected library source near '+a[:54])
    return text.replace(a,b)

def split_protocol(name,s):
    # Avoid a superclass initializer and inherited getstatic references in the
    # BBOS client. Keep the vendor's context-independent methods together,
    # unchanged, outside the class that must be loaded before its first mark.
    methods=('assertEmpty|createRandomBlock|createRenegotiationInfo|establishMasterSecret|'
             'getCurrentPRFHash|readExtensions|readSupplementalDataMessage|writeExtensions|'
             'writeSelectedExtensions|writeSupplementalData|getPRFAlgorithm')
    extra=''
    if name=='TlsProtocol.java':
        i=s.index('    protected static void assertEmpty(')
        i=s.rindex('    /**',0,i)
        j=s.index('    class HandshakeMessage extends',i)
        helpers=s[i:j]
        if re.findall(r'protected static \S+ (\w+)\(',helpers)!=methods.split('|'):
            raise ValueError('Unexpected protocol helpers')
        s=s[:i]+s[j:]
        extra='\nfinal class BBProtocolTools {\n'+helpers+'}\n'
    inherited=name in ('TlsProtocol.java','TlsClientProtocol.java','TlsServerProtocol.java')
    prefix=r'(?<![\w.])(?:TlsProtocol\.)'+('?' if inherited else '')
    for key,ext in [('RenegotiationInfo','renegotiation_info'),('SessionTicket','session_ticket')]:
        value='Integers.valueOf(ExtensionType.'+ext+')'
        if name=='TlsProtocol.java':
            s=replace(s,'    protected static final Integer EXT_'+key+' = '+value+';\n','')
        s=re.sub(prefix+'EXT_'+key+r'\b','org.bouncycastle.util.'+value,s)
    s=re.sub(prefix+'('+methods+r')\(',r'BBProtocolTools.\1(',s)
    return s,extra

def adapt(item,data):
    # RAPC can lose methods invoked only through a subinterface. Target the
    # interface that declares the method, retaining the same receiver and call.
    if item in ('src/org/bouncycastle/asn1/ASN1Set.java','src/org/bouncycastle/asn1/ASN1Sequence.java'):
        parser=item.split('/')[-1][:-5]+'Parser'
        return replace(data.decode(),'('+parser+')obj).toASN1Primitive()',
                       '(ASN1Encodable)obj).toASN1Primitive()').encode()
    if item in ('src/org/bouncycastle/math/ec/ECAlgorithms.java','src/org/bouncycastle/math/ec/GLVMultiplier.java'):
        s=data.decode()
        for method in ('getPointMap','hasEfficientPointMap'):
            s=replace(s,'glvEndomorphism.'+method+'()',
                      '((org.bouncycastle.math.ec.endo.ECEndomorphism)glvEndomorphism).'+method+'()')
        return s.encode()
    if item==BASE+'AbstractTlsClient.java':
        return replace(data.decode(),'context.getClientVersion()', '((TlsContext)context).getClientVersion()').encode()
    if not item.startswith(BASE):return data
    name=item[len(BASE):]
    if name not in ('RecordStream.java','TlsProtocol.java','TlsClientProtocol.java','TlsServerProtocol.java','SessionParameters.java') and b'TlsProtocol.' not in data:return data
    s=data.decode('utf-8').replace('\r\n','\n')
    s,extra=split_protocol(name,s)
    if name=='RecordStream.java':
        a=s.index('    private SimpleOutputStream handshakeHashUpdater')
        b=s.index('    private ProtocolVersion readVersion',a)
        s=s[:a]+'    private final OutputStream handshakeHashUpdater;\n\n'+s[b:]
        s=replace(s,'private ByteArrayOutputStream buffer = new ByteArrayOutputStream();',
                  'private final ByteArrayOutputStream buffer;')
        s=replace(s,'        this.handler = handler;','''        this.handler = handler;
        if (handler != null) handler.bbMark("T08c buffer");
        this.buffer = new ByteArrayOutputStream();
        if (handler != null) handler.bbMark("T08d hash output");
        this.handshakeHashUpdater = new BBHashOutput(this);
        if (handler != null) handler.bbMark("T08e compression");''')
        s=s.replace('import org.bouncycastle.util.io.SimpleOutputStream;','')
        s+='''
final class BBHashOutput extends OutputStream {
    private final RecordStream owner;
    BBHashOutput(RecordStream owner) { this.owner=owner; }
    public void write(int value) throws IOException {
        byte[] one = new byte[]{ (byte)value };
        write(one,0,1);
    }
    public void write(byte[] buf,int off,int len) throws IOException {
        ((org.bouncycastle.crypto.Digest)owner.getHandshakeHash()).update(buf,off,len);
    }
}
'''
    if name=='SessionParameters.java':
        # Do not generate the Java 1.4 synthetic SessionParameters$1 access token.
        s=replace(s,'    private SessionParameters(int cipherSuite,','    SessionParameters(int cipherSuite,')
    if name=='TlsProtocol.java':
        # Replace the implicit outer reference by an explicit protocol owner.
        i=s.index('    class HandshakeMessage extends ByteArrayOutputStream')
        tail=s[i:].rstrip()
        if not tail.endswith('    }\n}'):raise ValueError('HandshakeMessage is no longer the last member')
        tail=tail[:-2]
        tail=replace(tail,'    class HandshakeMessage extends ByteArrayOutputStream\n    {',
                     'final class BBHandshakeMessage extends ByteArrayOutputStream {\n        private final TlsProtocol owner;')
        tail=replace(tail,'        HandshakeMessage(short handshakeType',
                     '        BBHandshakeMessage(TlsProtocol owner,short handshakeType',2)
        tail=replace(tail,'this(handshakeType, 60);','this(owner,handshakeType, 60);')
        tail=replace(tail,'super(length + 4);','super(length + 4);\n            this.owner=owner;')
        tail=replace(tail,'writeHandshakeMessage(buf, 0, count);','owner.writeHandshakeMessage(buf, 0, count);')
        s=s[:i]+'}\n\n'+tail+'\n'
        for var,size in [('applicationDataQueue',0),('alertQueue',2),('handshakeQueue',0)]:
            s=replace(s,'private ByteQueue %s = new ByteQueue(%d);'%(var,size),'private ByteQueue '+var+';')
        s=replace(s,'''    public TlsProtocol(InputStream input, OutputStream output, SecureRandom secureRandom)
    {
        this.blocking = true;''','''    public static void bbLoadBase(PROGRESS sink) { sink.mark("T08.1 client"); }
    private PROGRESS bbProgress;
    final void bbMark(String label) { if (bbProgress != null) bbProgress.mark(label); }
    private void bbQueues() {
        bbMark("T08a queues");
        applicationDataQueue = new ByteQueue(0);
        alertQueue = new ByteQueue(2);
        handshakeQueue = new ByteQueue(0);
    }
    public TlsProtocol(InputStream input, OutputStream output, SecureRandom secureRandom) {
        this(input,output,secureRandom,null);
    }
    TlsProtocol(InputStream input, OutputStream output, SecureRandom secureRandom, PROGRESS sink) {
        this.bbProgress=sink;
        bbMark("T08.3 ctor");
        bbQueues();
        bbMark("T08b record");
        this.blocking = true;'''.replace('PROGRESS',PROGRESS))
        s=replace(s,'        this.blocking = false;','''        bbQueues();
        this.blocking = false;''')
        s=replace(s,'            handleHandshakeMessage(type, buf);','''            bbMark("H"+type);
            handleHandshakeMessage(type, buf);
            bbMark("H"+type+" ok");''')
    if name=='TlsClientProtocol.java':
        s=replace(s,'    protected TlsClient tlsClient = null;', '''    public static void bbLoadClient(PROGRESS sink) { sink.mark("T08.2 new"); }
    public TlsClientProtocol(InputStream input, OutputStream output, SecureRandom secureRandom, PROGRESS sink) {
        super(input,output,secureRandom,sink);
    }
    protected TlsClient tlsClient = null;'''.replace('PROGRESS',PROGRESS))
        for token,label in [('this.securityParameters = new SecurityParameters();','T09a security'),
                            ('this.tlsClientContext = new TlsClientContextImpl(secureRandom, securityParameters);','T09b context'),
                            ('this.recordStream.init(tlsClientContext);','T09c record init')]:
            s=replace(s,'        '+token,'        bbMark("'+label+'");\n        '+token)
        s=replace(s,'        sendClientHelloMessage();','''        bbMark("T10 hello");
        sendClientHelloMessage();
        bbMark("T13 wait");''')
        s=replace(s,'                sendClientKeyExchangeMessage();','''                bbMark("K01 exchange");
                sendClientKeyExchangeMessage();
                bbMark("K02 sent");''')
    if name in ('TlsProtocol.java','TlsClientProtocol.java','TlsServerProtocol.java'):
        s=replace(s,'HandshakeMessage message = new HandshakeMessage(',
                  'BBHandshakeMessage message = new BBHandshakeMessage(this, ',
                  5 if name=='TlsServerProtocol.java' else 3)
    if name=='TlsClientProtocol.java':
        # Use a unary null branch on both extension byte arrays in the
        # preverified JAR. Keep the original lookup, including empty values.
        s=replace(s,'(null == renegExtData)','(renegExtData == null)')
        s=replace(s,'(null == TlsUtils.getExtensionData(this.clientExtensions, extType))',
                    '(TlsUtils.getExtensionData(this.clientExtensions, extType) == null)')
        s=hello_layout.client(client_layout.split(s),PROGRESS)
        s=replace(s,'tlsClient.shouldUseGMTUnixTime()', '((TlsPeer)tlsClient).shouldUseGMTUnixTime()')
        s=replace(s,'((TlsClient)owner.getPeer()).notifySecureRenegotiation(', 'owner.getPeer().notifySecureRenegotiation(')
        s=hello_steps.split(s)
    if name=='TlsProtocol.java':
        s=hello_layout.base(s)
    return (s+extra).encode('utf-8')
