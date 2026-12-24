package bbl21.bc.crypto.tls;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.Hashtable;
import bbl21.bc.asn1.sec.BiliTlsCurves;
import bbl21.me.security.SecureRandom;

/** Local fixtures only. Each call has a fresh base, peer and memory streams.
 * No BBClient reference, network stream, certificate or handshake completion. */
public final class HelloProbes {
    private static final int SUITE=CipherSuite.TLS_ECDHE_RSA_WITH_AES_128_GCM_SHA256;

    public static byte[] greeting(boolean framed)throws IOException{
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        DataOutputStream d=new DataOutputStream(bytes);
        if(framed){
            d.writeByte(22);d.writeShort(0x0303);d.writeShort(49);
            d.writeByte(2);d.writeByte(0);d.writeShort(45);
        }
        d.writeShort(0x0303);
        d.write(new byte[32]); // public fixture bytes, never used on a socket
        d.writeByte(0);d.writeShort(SUITE);d.writeByte(0);
        d.writeShort(5);d.writeShort(0xff01);d.writeShort(1);d.writeByte(0);
        return bytes.toByteArray();
    }
    private static void require(boolean ok)throws IOException{
        if(!ok)throw new IOException("unexpected offline result");
    }
    public static void run(int id,TlsClient peer,SecureRandom random,BiliTlsCurves.Progress trace)throws IOException{
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        ProbeOwner p=new ProbeOwner(out,random,peer,trace);
        if(id==1){
            trace.mark("C1 start");
            p.context=BBSetup.start(p);
            BBSetup.initialize(p,peer,p.context);
            require(p.securityParameters.getClientRandom().length==32);
            return;
        }
        // Prepare each other case independently, even if C1 could not run.
        trace.mark("fixture");
        p.prepare();
        if(id==2){
            trace.mark("C2 header");
            BBHandshakeMessage msg=new BBGreeting().header(p,peer);
            require(msg.size()==39 && p.offeredCipherSuites.length==2 && p.clientExtensions!=null);
            return;
        }
        if(id==3){
            trace.mark("C3 options");
            BBOptions.writeClientOptions(p,new BBHandshakeMessage(p,HandshakeType.client_hello),false);
            byte[] wire=out.toByteArray();
            require(wire.length>9 && wire[0]==22 && wire[5]==1 && p.offeredCipherSuites.length==3);
            return;
        }
        server(id,p,trace);
    }
    private static void server(int id,ProbeOwner p,BiliTlsCurves.Progress trace)throws IOException{
        byte[] body=greeting(false);
        BBHelloData data=new BBHelloData();
        data.suite=SUITE;
        switch(id){
            case 4:
                trace.mark("S0 driver");
                ByteArrayInputStream input=new ByteArrayInputStream(body);
                new BBServerHello(p).receiveServerHelloMessage(input);
                require(input.available()==0 && p.securityParameters.getCipherSuite()==SUITE
                    && p.securityParameters.getVerifyDataLength()==12 && p.secure_renegotiation);
                break;
            case 5:
                trace.mark("S1 header");
                BBHeader.readHeader(p,new ByteArrayInputStream(body,0,35));
                require(p.securityParameters.getServerRandom().length==32 && p.selectedSessionID.length==0);
                break;
            case 6:
                trace.mark("S2 choice");
                data.suite=0;
                BBChoice.readChoice(p,new ByteArrayInputStream(body,35,3),data);
                require(data.suite==SUITE && data.compression==0);
                break;
            case 7:
                trace.mark("S3 extensions");
                BBExtensions.readExtensionsChecked(p,new ByteArrayInputStream(body,38,7));
                require(p.secure_renegotiation && p.serverExtensions.size()==1);
                break;
            case 8:
                trace.mark("S4 session");
                BBSessionChoice.applySession(p,data);
                trace.mark("S4 finish");
                BBSessionChoice.finishSession(p,data);
                require(p.securityParameters.getCipherSuite()==SUITE && p.securityParameters.getVerifyDataLength()==12);
                break;
            case 9:
                trace.mark("S5 settings");
                Hashtable options=new Hashtable();
                options.put(TlsExtensionsUtils.EXT_extended_master_secret,new byte[0]);
                BBSettings.applyExtensions(p,p.clientExtensions,options,SUITE);
                require(p.securityParameters.extendedMasterSecret);
                break;
            default:throw new IOException("unknown stage");
        }
    }
}

/** The fixture cannot complete an actual handshake or open an external stream. */
final class ProbeOwner extends BBBase {
    private final TlsClient peer;
    TlsClientContextImpl context;
    ProbeOwner(ByteArrayOutputStream out,SecureRandom random,TlsClient peer,BiliTlsCurves.Progress progress){
        super(new ByteArrayInputStream(new byte[0]),out,random,progress);
        this.peer=peer;
    }
    void prepare(){
        securityParameters=new SecurityParameters();
        securityParameters.entity=ConnectionEnd.client;
        securityParameters.clientRandom=new byte[32];
        context=new TlsClientContextImpl(secureRandom,securityParameters);
        context.setClientVersion(ProtocolVersion.TLSv12);
        context.setServerVersion(ProtocolVersion.TLSv12);
        peer.init(context);
        recordStream.init(context);
        recordStream.setReadVersion(ProtocolVersion.TLSv12);
        recordStream.setWriteVersion(ProtocolVersion.TLSv12);
        offeredCipherSuites=peer.getCipherSuites();
        offeredCompressionMethods=peer.getCompressionMethods();
        clientExtensions=new Hashtable();
    }
    protected TlsContext getContext(){return context;}
    AbstractTlsContext getContextAdmin(){return context;}
    protected TlsPeer getPeer(){return peer;}
    protected void handleHandshakeMessage(short type,ByteArrayInputStream buf)throws IOException{
        throw new IOException("local fixture only");
    }
}
