package app.biliberry;

import java.io.*;
import java.util.Hashtable;
import java.util.Vector;
import bbl21.bc.crypto.tls.*;
import bbl21.bc.asn1.sec.BiliTlsCurves;
import bbl21.bc.crypto.params.ECDomainParameters;
import bbl21.bc.crypto.digests.SHA256Digest;
import bbl21.bc.crypto.prng.ThreadedSeedGenerator;
import bbl21.bc.util.Arrays;
import bbl21.bc.util.encoders.Hex;
import bbl21.me.security.SecureRandom;

/** TLS 1.2 for the API, login, and separately pinned media hosts. */
final class ApiTLS extends DefaultTlsClient implements TlsAuthentication, BiliTlsCurves.Progress {
    static final String PASSPORT="passport.bilibili.com",GAME="passport.biligame.com";
    private static final String LOGIN_GAME="230ad19c276a6d68a98c0ea0dedc4aafc8853ecce0cae229ec75bd8a3a42f656";
    static final String UPDATES="raw.githubusercontent.com";
    private static final String UPDATE_PIN="8be57550d63d668c077e57efa67a7f2be66118f3ecf5e29f92720e69e68a055a";
    static final String SITE="www.bilibili.com";
    static final String HOST="api.bilibili.com";
    // SHA-256 of the exact DER leaf validated on macOS with system trust and host verification.
    private static final String PIN="bd59d1fbd1cc232b7518eff4a604a8b1338687b3a6b7779d147eb462c9abfcd8";
    // Exact leaf pins, checked independently with a trusted CA store and SNI.
    private static final String VIDEO="b1c412753d841a927d6587c7c5e4e282b8868f814a4632ae665da4e45a09bbf7";
    private static final String BACKUP="9201f68a12943f88033d45dd5e977a651c18153aa0f74d69bbd88364bbbc554c";
    private final String host;
    static final String IMAGES="i1.hdslb.com";
    static final String IMAGE_ALT="i2.hdslb.com";
    private static boolean imageHost(String h){return IMAGES.equals(h)||IMAGE_ALT.equals(h);}
    private static final String COVER="e1adb1c66a8ff51936e0f5a084709d08a2c391ce4b16227c6a64a45bcda089ba";
    private static boolean site(String h){return HOST.equals(h)||SITE.equals(h)||PASSPORT.equals(h);}
    private static boolean allowed(String h){return UPDATES.equals(h)||site(h)||GAME.equals(h)||imageHost(h)||CaptionTrack.HOST.equals(h)||MediaUrl.allowed(h);}
    ApiTLS(){this(HOST);}
    ApiTLS(String host){
        super(MediaCiphers.forHost(host));
        if(!allowed(host))throw new IllegalArgumentException("host");
        this.host=host;
    }
    String certificateIssue;
    private volatile String checkpoint="T01 client";
    private final StringBuffer path=new StringBuffer();
    public void mark(String name){
        checkpoint=name;
        // Reserve space for the log prefix. Retain the failure end of the trace
        // even if a peer repeats messages and the initial steps no longer fit.
        if(path.length()+name.length()+3>940){
            String previous=path.toString();
            int cut=previous.indexOf(" > ",previous.length()/3);
            path.setLength(0);
            path.append("...");
            if(cut>=0)path.append(previous.substring(cut));
        }
        if(path.length()>0)path.append(" > ");
        path.append(name);
    }
    String at(){return checkpoint;}
    String trace(){return path.toString();}
    private static boolean loaded;
    // Only cache the successful local warm-up. The peer still verifies the
    // real server's certificate, dates and host-specific pin on every connection.
    private static synchronized void loadOnce(ApiTLS peer)throws IOException{
        if(!loaded){peer.prepare();loaded=true;}
    }

    // Load the same parsers and standard TLS parameters on a shallow stack.
    // The real server certificate is checked independently on every connection.
    void prepare()throws IOException{
        checkCertificate();
        verifyGroup(NamedCurve.secp256r1);
    }
    void checkCertificate()throws IOException{
        mark("T02 BBTlsUtils");
        BBTlsUtils.getDefaultSupportedSignatureAlgorithms();
        mark("T03 api.der");
        InputStream in=getClass().getResourceAsStream("/api.der");
        if(in==null)throw new IOException("local api.der");
        ByteArrayOutputStream data=new ByteArrayOutputStream();
        try{
            byte[] buf=new byte[512];int n;
            while((n=in.read(buf))>0)data.write(buf,0,n);
        }finally{in.close();}
        mark("T04 X509");
        bbl21.bc.asn1.x509.Certificate cert=bbl21.bc.asn1.x509.Certificate.getInstance(data.toByteArray());
        mark("T05 DER");
        if(!trusted(HOST,cert.getEncoded("DER")))throw new IOException("local certificate");
        mark("T06 PublicKeyFactory");
        bbl21.bc.crypto.util.PublicKeyFactory.createKey(cert.getSubjectPublicKeyInfo());
    }
    void verifyGroup(int group)throws IOException{
        mark(group==NamedCurve.secp256r1?"E00 P256":"E00 P384");
        String name=TlsECCUtils.getNameOfNamedCurve(group);
        mark("E01 provider");
        ECDomainParameters standard=BiliTlsCurves.load(name,this);
        if(standard==null)throw new IOException("missing profile");
        mark("E09 TLS lookup");
        ECDomainParameters bound=TlsECCUtils.getParametersForNamedCurve(group);
        if(bound==null || !standard.equals(bound))throw new IOException("profile mismatch");
        mark(bound.getCurve().getClass().getName().indexOf("SecP")>=0?"SEC named":"SEC generic");
        mark(group==NamedCurve.secp256r1?"P256 OK":"P384 OK");
    }
    public ProtocolVersion getMinimumVersion(){return ProtocolVersion.TLSv12;}
    public int[] getCipherSuites(){
        return new int[] {CipherSuite.TLS_ECDHE_RSA_WITH_AES_128_GCM_SHA256,
                          CipherSuite.TLS_ECDHE_RSA_WITH_AES_256_GCM_SHA384};
    }
    public Hashtable getClientExtensions() throws IOException {
        mark("T11 extensions");
        Hashtable extensions=TlsExtensionsUtils.ensureExtensionsInitialised(super.getClientExtensions());
        mark("T12 SNI");
        Vector names=new Vector();
        names.addElement(new ServerName(NameType.host_name, host));
        TlsExtensionsUtils.addServerNameExtension(extensions,new ServerNameList(names));
        return extensions;
    }
    public TlsAuthentication getAuthentication(){return this;}
    public TlsCredentials getClientCredentials(CertificateRequest request){return null;}
    public void notifyServerCertificate(Certificate chain) throws IOException {
        mark("C01 chain");
        certificateIssue="CERT";
        if(chain==null || chain.isEmpty())throw new IOException("CERT");
        bbl21.bc.asn1.x509.Certificate leaf=chain.getCertificateAt(0);
        mark("C02 pin");
        certificateIssue="CERT PIN";
        if(!trusted(host,leaf.getEncoded("DER"))) throw new IOException("CERT PIN");
        mark("C03 dates");
        certificateIssue="CERT DATE";
        String problem=dateIssue(leaf,System.currentTimeMillis());
        if(problem!=null){
            certificateIssue=problem;
            throw new IOException(problem);
        }
        certificateIssue=null;
        mark("C04 verified");
    }
    static String dateIssue(bbl21.bc.asn1.x509.Certificate leaf,long now)throws IOException{
        if(now<leaf.getStartDate().getDate().getTime())return "CERT DATE / EARLY";
        if(now>leaf.getEndDate().getDate().getTime())return "CERT DATE / LATE";
        return null;
    }
    static boolean trusted(String host, byte[] leaf){
        if(!allowed(host))return false;
        String pin=UPDATES.equals(host)?UPDATE_PIN:GAME.equals(host)?LOGIN_GAME:(imageHost(host)||CaptionTrack.HOST.equals(host))?COVER:site(host)?PIN:(MediaUrl.AKAM.equals(host)?BACKUP:VIDEO);
        SHA256Digest hash=new SHA256Digest();
        hash.update(leaf,0,leaf.length);
        byte[] digest=new byte[hash.getDigestSize()];
        hash.doFinal(digest,0);
        return Arrays.constantTimeAreEqual(Hex.decode(pin),digest);
    }
    static SecureRandom entropy() {
        SecureRandom random=SecureRandom.getInstance("SHA256PRNG");
        random.setSeed(new ThreadedSeedGenerator().generateSeed(32,false));
        return random;
    }
    BBClient openProtocol(InputStream in,OutputStream out,SecureRandom random){
        mark("T08.0 base");
        BBBase.bbLoadBase(this);
        BBClient.bbLoadClient(this);
        return new BBClient(in,out,random,this);
    }
    BBClient connect(InputStream in, OutputStream out,SecureRandom random) throws IOException {
        loadOnce(this);
        BBClient session=openProtocol(in,out,random);
        mark("T09 connect");
        session.connect(this);
        if(MediaUrl.allowed(host))session.enableMediaBuffer();
        mark("T20 ready");
        return session;
    }
}
