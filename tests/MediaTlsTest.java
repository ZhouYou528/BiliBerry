package app.biliberry;

import bbl21.bc.crypto.tls.BBClient;
import bbl21.bc.crypto.tls.DefaultTlsCipherFactory;
import bbl21.bc.media.crypto.modes.GCMBlockCipher;
import bbl21.bc.media.crypto.modes.gcm.Tables64kGCMMultiplier;

/** Only tests perform reflection. No private fields or credentials are logged. */
public final class MediaTlsTest {
    private static Object get(Object obj,String name)throws Exception{
        for(Class<?> cls=obj.getClass();cls!=null;cls=cls.getSuperclass()){
            try{
                java.lang.reflect.Field field=cls.getDeclaredField(name);
                field.setAccessible(true);
                return field.get(obj);
            }catch(NoSuchFieldException absent){}
        }
        throw new AssertionError(name);
    }
    private static void expect(boolean value){if(!value)throw new AssertionError();}
    static void checkSession(BBClient c,boolean media)throws Exception{
        Object record=get(c,"recordStream");
        expect(media==(Boolean)get(record,"media"));
        Object cipher=get(record,"readCipher");
        Object decrypt=get(cipher,"decryptCipher");
        expect(media==(decrypt instanceof GCMBlockCipher));
        if(media)expect(get(decrypt,"multiplier") instanceof Tables64kGCMMultiplier);
    }
    static byte[] scratch(BBClient c)throws Exception{
        return (byte[])get(get(c,"recordStream"),"streamInput");
    }
    public static void main(String[] args)throws Exception{
        for(String host:new String[]{ApiTLS.HOST,ApiTLS.IMAGES,ApiTLS.PASSPORT,ApiTLS.UPDATES,ApiTLS.SITE}){
            expect(get(new ApiTLS(host),"cipherFactory").getClass()==DefaultTlsCipherFactory.class);
        }
        for(String host:new String[]{"upos-test.bilivideo.com",MediaUrl.AKAM}){
            Object factory=get(new ApiTLS(host),"cipherFactory");
            expect(factory instanceof MediaCiphers);
            Object a=((MediaCiphers)factory).createAEADBlockCipher_AES_GCM();
            Object b=((MediaCiphers)factory).createAEADBlockCipher_AES_GCM();
            expect(a instanceof GCMBlockCipher && get(a,"multiplier") instanceof Tables64kGCMMultiplier);
            expect(get(a,"multiplier")!=get(b,"multiplier"));
        }
        try{new ApiTLS("upos-test.bilivideo.com.example.org");throw new AssertionError();}
        catch(IllegalArgumentException expected){}
        System.out.println("PASS / media provider on primary and backup only, independent per-direction tables");
    }
}
