package app.biliberry;

import java.io.*;
import javax.microedition.io.Connector;
import javax.microedition.io.file.FileConnection;
import bbl21.bc.crypto.digests.SHA256Digest;
import bbl21.bc.crypto.generators.PKCS5S2ParametersGenerator;
import bbl21.bc.crypto.params.KeyParameter;

/** A one-time local enrollment file. Never sent over the network. */
final class BetaPair {
    private static final String[] ROOTS={"SDCard/","store/home/user/documents/","store/home/user/"};
    private static byte[] read()throws IOException{
        for(int i=0;i<ROOTS.length;i++){
            try{
                FileConnection file=(FileConnection)Connector.open("file:///"+ROOTS[i]+"BiliBerry.pair",Connector.READ);
                try{
                    if(!file.exists() || file.fileSize()!=60)continue;
                    DataInputStream in=new DataInputStream(file.openInputStream());
                    try{byte[] packet=new byte[60];in.readFully(packet);return packet;}
                    finally{in.close();}
                }finally{file.close();}
            }catch(IOException ignored){}catch(IllegalArgumentException ignored){}
        }
        throw new IOException("未找到 BiliBerry.pair，请检查存储卡根目录");
    }
    static byte[] unlock(byte[] pin)throws IOException{
        if(pin.length!=8)throw new IOException("请输入 8 位字母");
        byte[] packet=read(),salt=new byte[16],wrapped=new byte[44],secret=null;
        System.arraycopy(packet,0,salt,0,16);
        System.arraycopy(packet,16,wrapped,0,44);
        try{
            PKCS5S2ParametersGenerator kdf=new PKCS5S2ParametersGenerator(new SHA256Digest());
            kdf.init(pin,salt,600000);
            secret=((KeyParameter)kdf.generateDerivedParameters(128)).getKey();
            return PrivateStore.crypt(false,secret,wrapped,"BiliBerry-Beta/1:pair/1".getBytes("UTF-8"));
        }catch(Exception invalid){throw new IOException("配对码或配对文件不匹配");}
        finally{PrivateStore.wipe(secret);}
    }
}
