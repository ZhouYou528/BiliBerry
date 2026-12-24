"""Isolate the Java ME calls common to the two failing 0.2.7 classes.

The existing library owns all state, message formats, validation and algorithms.
This pass changes which class resolves the calls, after client_layout.split().
"""
import re
from client_layout import once

# Package-private, stateless adapters have no references to the client or
# inbound handler. Each can be linked and diagnosed on its own on the phone.
ADAPTERS='''
final class BBVersions {
    static void ready(PROGRESS sink) { sink.mark("T08.s session"); }
    static void write(TlsProtocol p,ProtocolVersion value) {
        p.recordStream.setWriteVersion(value);
    }
    static void client(TlsProtocol p,ProtocolVersion value) {
        p.getContextAdmin().setClientVersion(value);
    }
    static void server(TlsProtocol p,ProtocolVersion value) {
        p.getContextAdmin().setServerVersion(value);
    }
}
final class BBResume {
    static void ready(PROGRESS sink) { sink.mark("T08.o offers"); }
    static int suite(SessionParameters p) { return p.getCipherSuite(); }
    static short compression(SessionParameters p) { return p.getCompressionAlgorithm(); }
    static byte[] id(TlsSession s) { return s.getSessionID(); }
}
final class BBOffers {
    static void ready(PROGRESS sink) { sink.mark("T08.x extension"); }
    static boolean suite(TlsProtocol p,int selected) { return Arrays.contains(p.offeredCipherSuites,selected); }
    static boolean compression(TlsProtocol p,short selected) { return Arrays.contains(p.offeredCompressionMethods,selected); }
}
final class BBExtKey {
    static void ready(PROGRESS sink) { sink.mark("T08.1 client"); }
    static Integer renegotiation() {
        return org.bouncycastle.util.Integers.valueOf(ExtensionType.renegotiation_info);
    }
}
'''


def base(s):
    # The base already owns the other session fields. Store the selected
    # identifier there as well, so the reader never needs a BBClient reference.
    s=once(s,'    protected TlsSession tlsSession = null;',
           '    protected byte[] selectedSessionID = null;\n    protected TlsSession tlsSession = null;')
    return once(s,'{ sink.mark("T08.1 client"); }','''{
        sink.mark("T08.v version");
        BBVersions.ready(sink);
        BBResume.ready(sink);
        BBOffers.ready(sink);
        BBExtKey.ready(sink);
    }''')


def client(s,progress):
    s=once(s,'    protected byte[] selectedSessionID = null;\n','')
    outbound,flow=s.split('final class BBClientFlow {')
    flow,inbound=flow.split('final class BBServerHello {')
    inbound=once(inbound,'private final TlsClientProtocol owner;', 'private final TlsProtocol owner;')
    inbound=once(inbound,'BBServerHello(TlsClientProtocol client)', 'BBServerHello(TlsProtocol client)')
    # getPeer() in the client returns exactly the same TlsClient object.
    if 'protected TlsPeer getPeer()\n    {\n        return tlsClient;' not in outbound:
        raise ValueError('Unexpected peer implementation')
    inbound=inbound.replace('owner.tlsClient.', '((TlsClient)owner.getPeer()).')
    if 'TlsClientProtocol' in inbound or 'owner.tlsClient' in inbound:
        raise ValueError('Inbound handler still depends on concrete client')

    # Resolve inherited fields against their declaring base in both directions.
    i=outbound.index('    protected void sendClientHelloMessage()')
    start,send=outbound[:i],outbound[i:]
    send=re.sub(r'(?<![\w.])(?:this\.)?(offeredCipherSuites|offeredCompressionMethods|clientExtensions)\b',
                r'((TlsProtocol)this).\1',send)
    send=once(send,'this.recordStream.setWriteVersion(', 'BBVersions.write(this,')
    send=once(send,'getContextAdmin().setClientVersion(', 'BBVersions.client(this,')
    inbound=once(inbound,'owner.recordStream.setWriteVersion(', 'BBVersions.write(owner,')
    inbound=once(inbound,'owner.getContextAdmin().setServerVersion(', 'BBVersions.server(owner,')

    def isolate(part,receiver):
        session='owner.' if receiver=='owner' else ''
        part=once(part,receiver+'.tlsSession.getSessionID()', 'BBResume.id('+receiver+'.tlsSession)')
        part=once(part,session+'sessionParameters.getCipherSuite()', 'BBResume.suite('+session+'sessionParameters)')
        part=once(part,session+'sessionParameters.getCompressionAlgorithm()', 'BBResume.compression('+session+'sessionParameters)')
        part=part.replace('org.bouncycastle.util.Integers.valueOf(ExtensionType.renegotiation_info)',
                          'BBExtKey.renegotiation()')
        for field,method in [('offeredCipherSuites','suite'),('offeredCompressionMethods','compression')]:
            ref=('owner.' if receiver=='owner' else '((TlsProtocol)this).')+field
            part=part.replace('Arrays.contains('+ref+',','BBOffers.'+method+'('+receiver+',')
        if 'Arrays.contains(' in part or 'ExtensionType.renegotiation_info' in part:
            raise ValueError('Unexpected client option call')
        return part
    return (start+isolate(send,'this')+'final class BBClientFlow {'+flow+
            'final class BBServerHello {'+isolate(inbound,'owner')+ADAPTERS.replace('PROGRESS',progress))
