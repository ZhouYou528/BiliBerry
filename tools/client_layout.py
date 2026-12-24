"""Mechanical method extraction for the pinned Java ME TlsClientProtocol.

Leave message ordering, state transitions, parsing, checks and calls to the
library intact. The two new package-private receivers only hold a reference to
the original client. The original client's protected hooks remain callable.
"""
import re


def once(s,old,new):
    if s.count(old)!=1:
        raise ValueError('Unexpected client source near '+old[:60])
    return s.replace(old,new)


def extract(s,begin,end,call,signature,returns='void',result=''):
    """Extract a contiguous range of statements, preserving their order."""
    i=s.index(begin)
    j=s.index(end,i+len(begin))
    body=s[i:j]
    method='\n    private '+returns+' '+signature+' throws IOException {\n'+body+result+'    }\n'
    return once(s,body,call+'\n'),method


def delegate(name,block):
    # Qualify previously implicit references to the protocol. Class constants
    # are still compile-time constants. No protocol state is copied.
    block=block.replace('this.', 'owner.')
    block=re.sub(r'(?<![\w.])(CS_[A-Z_]+)\b',r'TlsProtocol.\1',block)
    fields=('tlsClient|certificateRequest|keyExchange|recordStream|securityParameters|'
            'clientExtensions|serverExtensions')
    calls=('processFinishedMessage|sendFinishedMessage|completeHandshake|handleSupplementalData|'
           'receiveServerHelloMessage|applyMaxFragmentLengthExtension|getPeer|sendChangeCipherSpecMessage|'
           'invalidateSession|sendSupplementalDataMessage|sendCertificateMessage|sendClientKeyExchangeMessage|'
           'getContext|getContextAdmin|sendCertificateVerifyMessage|receiveNewSessionTicketMessage|'
           'refuseRenegotiation|processMaxFragmentLengthExtension|bbMark')
    block=re.sub(r'(?<![\w.])('+fields+r')\b',r'owner.\1',block)
    block=re.sub(r'(?<![\w.])('+calls+r')\(',r'owner.\1(',block)
    return (f'\nfinal class {name} {{\n    private final TlsClientProtocol owner;\n'
            f'    {name}(TlsClientProtocol client) {{ this.owner=client; }}\n'
            +block+'}\n')


def dispatch(body):
    # Each of the ten outer cases ends with its own unconditional break.
    # Only that outer break is removed. Keep the inner switches, including
    # all their original fall-through paths, and the outer default rejection.
    pattern=r'^        case HandshakeType\.(\w+):\n        \{\n(.*?)^            break;\n        \}\n'
    methods=[]
    names=[]
    def arm(match):
        kind,content=match.groups()
        if re.search(r'^        case ',content,re.M):
            raise ValueError('Unexpected fall-through for '+kind)
        names.append(kind)
        fn='on_'+kind
        methods.append('    private void '+fn+'(ByteArrayInputStream buf) throws IOException {\n'+content+'    }\n')
        return '        case HandshakeType.'+kind+': '+fn+'(buf); break;\n'
    body=re.sub(pattern,arm,body,flags=re.S|re.M)
    if names!=['certificate','certificate_status','finished','server_hello','supplemental_data',
                'server_hello_done','server_key_exchange','certificate_request','session_ticket','hello_request']:
        raise ValueError('Unexpected handshake cases')
    body+='\n'.join(methods)
    # The longest arm has three straight-line groups. Preserve the lifetime of
    # both local values that cross a method boundary as explicit parameters.
    body,resume=extract(body,'            if (type != HandshakeType.finished',
        '            return;\n        }\n\n        switch (type)',
        '            resumed(type,buf);','resumed(short type,ByteArrayInputStream buf)')
    body,cert=extract(body,'                TlsCredentials clientCreds = null;',
        '                this.connection_state = CS_CLIENT_CERTIFICATE;',
        '                TlsCredentials clientCreds=clientCredentials();',
        'clientCredentials()','TlsCredentials','        return clientCreds;\n')
    body,verify=extract(body,'                if (clientCreds != null && clientCreds instanceof TlsSignerCredentials)',
        '                sendChangeCipherSpecMessage();',
        '                clientVerify(clientCreds,prepareFinishHash);',
        'clientVerify(TlsCredentials clientCreds,TlsHandshakeHash prepareFinishHash)')
    body,finish=extract(body,'                this.recordStream.getHandshakeHash().sealHashAlgorithms();',
        '                break;\n            }\n            default:',
        '                finishHello();','finishHello()')
    return body+resume+cert+verify+finish


def server_hello(body):
    body,header=extract(body,'        {\n            ProtocolVersion server_version',
        '        /*\n         * Find out which CipherSuite','        readHeader(buf);',
        'readHeader(ByteArrayInputStream buf)')
    body,extensions=extract(body,'        /*\n         * RFC3546 2.2 The extended server hello',
        '        Hashtable sessionClientExtensions =','        readExtensionsChecked(buf);',
        'readExtensionsChecked(ByteArrayInputStream buf)')
    body,options=extract(body,'        if (sessionServerExtensions != null)',
        '        /*\n         * TODO[session-hash]',
        '        applyExtensions(sessionClientExtensions,sessionServerExtensions,selectedCipherSuite);',
        'applyExtensions(Hashtable sessionClientExtensions,Hashtable sessionServerExtensions,int selectedCipherSuite)')
    body=once(body,'        Hashtable sessionClientExtensions =','''        applySession(selectedCipherSuite,selectedCompressionMethod);
    }

    private void applySession(int selectedCipherSuite,short selectedCompressionMethod) throws IOException {
        Hashtable sessionClientExtensions =''')
    return body+header+extensions+options


def split(s):
    extras=''
    for method,params,args,field,cls,transform in [
        ('handleHandshakeMessage','short type, ByteArrayInputStream buf','type,buf','bbFlow','BBClientFlow',dispatch),
        ('receiveServerHelloMessage','ByteArrayInputStream buf','buf','bbHello','BBServerHello',server_hello)]:
        signature='    protected void '+method+'('+params+')\n        throws IOException\n    {\n'
        i=s.index(signature)+len(signature)
        j=s.index('\n    }\n',i)
        body=s[i:j]+'\n'
        s=s[:i]+'        '+field+'.'+method+'('+args+');'+s[j:]
        # Attach the method header after qualifying member references.
        helper=delegate(cls,'#ENTRY#'+transform(body+'    }\n'))
        extras+=once(helper,'#ENTRY#','    void '+method+'('+params+') throws IOException {\n')
    # Move the final part of the outbound message into its own method too.
    s=once(s,'        // Cipher Suites (and SCSV)','''        writeClientOptions(message,fallback);
    }

    private void writeClientOptions(BBHandshakeMessage message,boolean fallback) throws IOException {
        // Cipher Suites (and SCSV)''')
    s=once(s,'    protected TlsClient tlsClient = null;', '''    private final BBClientFlow bbFlow = makeFlow();
    private final BBServerHello bbHello = makeHello();
    private BBClientFlow makeFlow() {
        bbMark("T08f flow");
        return new BBClientFlow(this);
    }
    private BBServerHello makeHello() {
        bbMark("T08g server");
        return new BBServerHello(this);
    }
    protected TlsClient tlsClient = null;''')
    return s+extras
