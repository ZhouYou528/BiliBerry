package app.biliberry;

import java.io.*;
import bbl21.bc.crypto.digests.SHA256Digest;
import bbl21.bc.util.encoders.Hex;

/** The only shipped credential material is the SHA-256 fingerprint of a random key. */
final class BetaAccess {
    private static final String STORE="BiliBerryBeta";
    static final int OFF=0,STABLE=1,BETA=2;
    static final int OVERHEAD=28;
    private boolean matches(byte[] record)throws IOException{
        SHA256Digest hash=new SHA256Digest();
        hash.update(record,0,16);
        byte[] sum=new byte[32];hash.doFinal(sum,0);
        byte[] fingerprint=Hex.encode(sum);
        InputStream in=getClass().getResourceAsStream("/beta-id.txt");
        if(in==null)throw new IOException("id");
        try{
            for(int i=0;i<fingerprint.length;i++)if(in.read()!=fingerprint[i])return false;
            return true;
        }finally{in.close();}
    }
    private static byte[] record()throws Exception{
        byte[] b=PrivateStore.read(STORE);
        if(b!=null && b.length==17 && (b[16]==STABLE || b[16]==BETA) && new BetaAccess().matches(b))return b;
        PrivateStore.wipe(b);throw new IOException("inactive");
    }
    static int state(){
        byte[] b=null;
        try{b=record();return b[16];}
        catch(Exception unavailable){return OFF;}
        finally{PrivateStore.wipe(b);}
    }
    static boolean activate(byte[] key)throws Exception{
        if(key==null || key.length!=16 || !new BetaAccess().matches(key))return false;
        byte[] b=new byte[17];
        try{
            System.arraycopy(key,0,b,0,16);
            b[16]=BETA;PrivateStore.write(STORE,b);return true;
        }finally{PrivateStore.wipe(b);}
    }
    static void select(int mode)throws Exception{
        if(mode==OFF){
            if(!PrivateStore.remove(STORE))throw new IOException("storage");
            return;
        }
        if(mode!=STABLE && mode!=BETA)throw new IOException("mode");
        byte[] b=record();
        try{b[16]=(byte)mode;PrivateStore.write(STORE,b);}
        finally{PrivateStore.wipe(b);}
    }
    // An activated administrator can read the other card's manifest.
    // Decrypting any installer file still requires selecting the beta channel.
    static byte[] preview(byte[] input)throws IOException{
        return decrypt("beta.bin",input,true);
    }
    static byte[] open(String path,byte[] input)throws IOException{
        return decrypt(path,input,false);
    }
    private static byte[] decrypt(String path,byte[] input,boolean manifest)throws IOException{
        if(input.length<=OVERHEAD)throw new IOException("内测文件不完整");
        byte[] b=null,key=new byte[16];
        try{
            b=record();
            if(!manifest && b[16]!=BETA)throw new IOException();
            System.arraycopy(b,0,key,0,key.length);
            return PrivateStore.crypt(false,key,input,("BiliBerry-Beta/1:"+path).getBytes("UTF-8"));
        }catch(Exception e){throw new IOException("内测文件验证失败");}
        finally{PrivateStore.wipe(b);PrivateStore.wipe(key);}
    }
}
