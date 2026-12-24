package app.biliberry;

import java.io.File;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.util.Arrays;
import bbl21.bc.asn1.sec.BiliTlsCurves;
import bbl21.bc.asn1.x509.Certificate;
import bbl21.bc.crypto.tls.TlsECCUtils;

/** Compare all public parameter fields against both original BC registries.
 * Desktop-only reflection isolates the full dependency from the phone's JAR. */
public final class TlsProfileTest {
    private static void require(boolean ok,String name){
        if(!ok)throw new AssertionError(name);
    }
    static Object get(Object target,String name)throws Exception{
        java.lang.reflect.Method m=target.getClass().getMethod(name);
        m.setAccessible(true);
        return m.invoke(target);
    }
    static byte[] number(Object n)throws Exception{return (byte[])get(n,"toByteArray");}
    static byte[][] fields(Object domain)throws Exception{
        Object c=get(domain,"getCurve"),g=get(domain,"getG");
        return new byte[][]{
            number(get(get(c,"getField"),"getCharacteristic")),
            number(get(get(c,"getA"),"toBigInteger")),number(get(get(c,"getB"),"toBigInteger")),
            (byte[])g.getClass().getMethod("getEncoded",Boolean.TYPE).invoke(g,false),
            number(get(domain,"getN")),number(get(domain,"getH")),(byte[])get(domain,"getSeed")};
    }
    public static void main(String[] args)throws Exception{
        URL reference=new File(args[0]).toURI().toURL();
        try(URLClassLoader full=new URLClassLoader(new URL[]{reference},null)){
            for(int id:new int[]{23,24}){
                String name=TlsECCUtils.getNameOfNamedCurve(id);
                require(name.equals(id==23?"secp256r1":"secp384r1"),"name");
                require(TlsECCUtils.getParametersForNamedCurve(id)!=null,"TLS "+name);
                Object bound=TlsECCUtils.getParametersForNamedCurve(id);
                require(bound==TlsECCUtils.getParametersForNamedCurve(id),"public parameter reuse");
                require(get(bound,"getCurve").getClass().getName().endsWith(id==23?"SecP256R1Curve":"SecP384R1Curve"),"SEC provider");
                byte[][] actual=fields(TlsECCUtils.getParametersForNamedCurve(id));
                for(String provider:new String[]{"bbl21.bc.asn1.sec.SECNamedCurves","bbl21.bc.crypto.ec.CustomNamedCurves"}){
                    Object original=full.loadClass(provider).getMethod("getByName",String.class).invoke(null,name);
                    byte[][] expected=fields(original);
                    require(Arrays.deepEquals(expected,actual),name+" / "+provider);
                }
            }
        }
        require(BiliTlsCurves.getByName("unknown")==null && TlsECCUtils.getParametersForNamedCurve(25)==null,"profile restrictions");
        Certificate cert=Certificate.getInstance(Files.readAllBytes(new File(args[1]).toPath()));
        long from=cert.getStartDate().getDate().getTime(),until=cert.getEndDate().getDate().getTime();
        long oldDate=java.time.Instant.parse("2014-10-13T10:10:11Z").toEpochMilli();
        require("CERT DATE / EARLY".equals(ApiTLS.dateIssue(cert,oldDate)),"2014 time");
        require("CERT DATE / EARLY".equals(ApiTLS.dateIssue(cert,from-1)),"before");
        require(ApiTLS.dateIssue(cert,from)==null && ApiTLS.dateIssue(cert,until)==null,"dates");
        require("CERT DATE / LATE".equals(ApiTLS.dateIssue(cert,until+1)),"after");
        System.out.println("PASS / P-256 and P-384 match both original BC profiles / 2014 clock and date boundaries");
    }
}
