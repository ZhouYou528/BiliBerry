"""Extract the pinned client's real greeting code into separately loadable steps.

Keep only the original protocol owner and the values that cross step boundaries.
The leaf classes never refer to the concrete client, the driver or each other.
"""
from client_layout import once

STEPS=('BBSetup','BBGreeting','BBOptions','BBHeader','BBChoice','BBExtensions','BBSessionChoice','BBSettings')


def section(src,start,end):
    i=src.index(start)
    return src[i:src.index(end,i+len(start))]


def outbound(src):
    setup=section(src,'        bbMark("T09a security");','        bbMark("T10 hello");')
    src=once(src,setup,'''        this.tlsClientContext = BBSetup.start(this);
        BBSetup.initialize(this, tlsClient, this.tlsClientContext);

''')
    first,second=setup.split('        this.tlsClientContext = new TlsClientContextImpl(secureRandom, securityParameters);\n')
    first=first.replace('bbMark(', 'owner.bbMark(').replace('this.','owner.')
    second=second.replace('bbMark(', 'owner.bbMark(').replace('this.tlsClient.', 'tlsClient.').replace('this.', 'owner.')
    start='''final class BBSetup {
    static TlsClientContextImpl start(TlsProtocol owner) {
'''+first+'''        return new TlsClientContextImpl(owner.secureRandom, owner.securityParameters);
    }
    static void initialize(TlsProtocol owner,TlsClient tlsClient,TlsClientContextImpl tlsClientContext) throws IOException {
'''+second+'''    }
}
'''
    hello=section(src,'        BBVersions.write(this,','        writeClientOptions(message,fallback);')
    src=once(src,hello+'        writeClientOptions(message,fallback);','''        BBGreeting greeting = new BBGreeting();
        BBHandshakeMessage message = greeting.header(this, this.tlsClient);
        bbMark("C3 options");
        BBOptions.writeClientOptions(this,message,greeting.fallback);''')
    hello=hello.replace('((TlsProtocol)this)','owner').replace('this.tlsClient.', 'tlsClient.').replace('this', 'owner')
    hello=hello.replace('BBResume.suite(sessionParameters)', 'BBResume.suite(owner.sessionParameters)')
    hello=hello.replace('BBResume.compression(sessionParameters)', 'BBResume.compression(owner.sessionParameters)')
    hello=once(hello,'boolean fallback =','fallback =')
    header='''final class BBGreeting {
    boolean fallback;
    BBHandshakeMessage header(TlsProtocol owner,TlsClient tlsClient) throws IOException {
'''+hello+'''        return message;
    }
}
'''
    opts=section(src,'    private void writeClientOptions(','    protected void sendClientKeyExchangeMessage()')
    src=once(src,opts,'')
    opts=once(opts,'private void writeClientOptions(', 'static void writeClientOptions(TlsProtocol owner,')
    opts=opts.replace('((TlsProtocol)this)','owner').replace('BBOffers.suite(this,','BBOffers.suite(owner,')
    return src,start+header+'final class BBOptions {\n'+opts+'}\n'


def inbound(src):
    # Keep the checks and notifications in the same order. Values local to
    # receiveServerHelloMessage/applySession are scoped to this single message.
    choice=section(src,'        readHeader(buf);\n','        readExtensionsChecked(buf);')
    choice=once(choice,'        readHeader(buf);\n','')
    session=section(src,'        Hashtable sessionClientExtensions =','        applyExtensions(sessionClientExtensions,')
    finish=section(src,'        /*\n         * TODO[session-hash]','    private void readHeader(')
    header=section(src,'    private void readHeader(','    private void readExtensionsChecked(')
    checks=section(src,'    private void readExtensionsChecked(','    private void applyExtensions(')
    options=src[src.index('    private void applyExtensions('):].rstrip()
    if not options.endswith('    }\n}'):raise ValueError('Unexpected ServerHello ending')
    for name in ('readHeader','readExtensionsChecked','applyExtensions'):
        if src.count(name+'(')!=2:raise ValueError('Unexpected calls to '+name)
    def leaf(block,method):
        return once(block,'private void '+method+'(', 'static void '+method+'(TlsProtocol owner,')
    return '''final class BBHelloData {
    int suite;
    short compression;
    Hashtable client, server;
}
final class BBServerHello {
    private final TlsProtocol owner;
    BBServerHello(TlsProtocol client) { owner=client; }
    void receiveServerHelloMessage(ByteArrayInputStream buf) throws IOException {
        BBHelloData data=new BBHelloData();
        owner.bbMark("S1 header");
        BBHeader.readHeader(owner,buf);
        owner.bbMark("S2 choice");
        BBChoice.readChoice(owner,buf,data);
        owner.bbMark("S3 extensions");
        BBExtensions.readExtensionsChecked(owner,buf);
        owner.bbMark("S4 session");
        BBSessionChoice.applySession(owner,data);
        owner.bbMark("S5 settings");
        BBSettings.applyExtensions(owner,data.client,data.server,data.suite);
        owner.bbMark("S4 finish");
        BBSessionChoice.finishSession(owner,data);
    }
}
final class BBHeader {
'''+leaf(header,'readHeader')+'''}
final class BBChoice {
    static void readChoice(TlsProtocol owner,ByteArrayInputStream buf,BBHelloData data) throws IOException {
'''+choice+'''        data.suite=selectedCipherSuite;
        data.compression=selectedCompressionMethod;
    }
}
final class BBExtensions {
'''+leaf(checks,'readExtensionsChecked')+'''}
final class BBSessionChoice {
    static void applySession(TlsProtocol owner,BBHelloData data) throws IOException {
        int selectedCipherSuite=data.suite;
        short selectedCompressionMethod=data.compression;
'''+session+'''        data.client=sessionClientExtensions;
        data.server=sessionServerExtensions;
    }
    static void finishSession(TlsProtocol owner,BBHelloData data) throws IOException {
        Hashtable sessionClientExtensions=data.client, sessionServerExtensions=data.server;
'''+finish+'''}
final class BBSettings {
'''+leaf(options,'applyExtensions')+'\n'


def split(src):
    prefix,server=src.split('final class BBServerHello {')
    server,adapters=server.split('final class BBVersions {')
    protocol,extra=outbound(prefix)
    return protocol+extra+inbound(server)+'final class BBVersions {'+adapters
